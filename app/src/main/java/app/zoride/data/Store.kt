package app.zoride.data

import android.content.Context
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.records.DistanceRecord
import androidx.health.connect.client.records.ElevationGainedRecord
import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.HeartRateRecord
import androidx.health.connect.client.request.AggregateRequest
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import app.zoride.model.Sport
import app.zoride.model.Workout
import app.zoride.model.isDeleted
import app.zoride.model.load
import app.zoride.model.power
import app.zoride.ui.key
import java.io.File
import java.time.Instant
import kotlin.math.abs
import org.json.JSONArray
import org.json.JSONObject

/** Az edzések a telefonon, egyetlen JSON fájlban. */
class Store(context: Context) {
    private companion object { val lock = Any() }

    private val file = File(context.filesDir, "workouts.json")

    private val prefs = context.getSharedPreferences("garmin-zo", Context.MODE_PRIVATE)

    fun stars(): Set<String> = prefs.getStringSet("stars", emptySet()).orEmpty().toSet()

    fun saveStars(keys: Set<String>) = prefs.edit().putStringSet("stars", keys).apply()

    /** A kézzel törölt importált aktivitások, hogy a következő szinkron ne hozza vissza őket. */
    fun markDeleted(w: Workout) = prefs.edit().putStringSet("deleted", prefs.getStringSet("deleted", emptySet()).orEmpty() + w.key).apply()

    fun load(): List<Workout> = stored().filterNot { isDeleted(it, prefs.getStringSet("deleted", emptySet()).orEmpty()) }

    private fun stored(): List<Workout> {
        if (!file.exists()) return emptyList()
        val array = JSONArray(file.readText())
        return List(array.length()) { i ->
            val o = array.getJSONObject(i)
            Workout(
                o.getLong("start"), Sport.valueOf(o.getString("sport")), o.getDouble("m"), o.getLong("s"),
                if (o.has("hr")) o.getInt("hr") else null,
                if (o.has("up")) o.getDouble("up") else null,
                if (o.has("hrv")) o.getDouble("hrv") else null,
                o.optJSONArray("pk")?.let { a -> List(a.length()) { a.getInt(it) } }.orEmpty(),
                if (o.has("np")) o.getInt("np") else null,
                o.optString("name").ifEmpty { null },
            )
        }
    }

    /**
     * Minden módosítás ezen megy át: a friss listán dolgozik, egyszerre csak egy szál. A lassú beolvasást
     * (Health Connect, Garmin, fájl) még előtte kell elvégezni, különben régi állapot kerülne vissza.
     */
    fun update(change: (List<Workout>) -> List<Workout>): List<Workout> = synchronized(lock) {
        save(change(load()))
        load()
    }

    fun rename(w: Workout, name: String?) {
        update { list -> list.map { if (it.key == w.key) it.copy(name = name) else it } }
    }

    private fun save(list: List<Workout>) {
        val array = JSONArray()
        list.forEach {
            array.put(
                JSONObject().put("start", it.start).put("sport", it.sport.name).put("m", it.meters)
                    .put("s", it.seconds).putOpt("hr", it.heartRate).putOpt("up", it.ascent).putOpt("hrv", it.hrv)
                    .putOpt("np", it.normalized).putOpt("name", it.name).putOpt("pk", it.peaks.takeIf { p -> p.isNotEmpty() }?.let { p -> JSONArray(p) })
            )
        }
        val temp = File(file.path + ".tmp")
        temp.writeText(array.toString())
        temp.renameTo(file)
    }
}

/** A mért adatok száma a mintákban; ezzel dől el, melyik felvétel a gazdagabb. */
private fun richness(bytes: ByteArray): Int = runCatching {
    parseFit(bytes)?.samples?.sumOf {
        listOfNotNull(it.heartRate, it.speed, it.altitude, it.cadence, it.lat, it.power, it.temperature, it.impact).size
    }
}.getOrNull() ?: 0

/** Ha már van FIT ehhez az edzéshez, csak a több adatot tartalmazó marad. */
fun keepRicher(context: Context, w: Workout, bytes: ByteArray) {
    val old = findFit(context, w) ?: return saveFit(context, w.start, bytes)
    if (richness(bytes) > richness(old.readBytes())) old.writeBytes(bytes)
}

/**
 * Ugyanannak az edzésnek a felvétele-e, ha a kezdés nem egyezik pontosan: 5 percen belüli kezdés, időben
 * legalább félig fedik egymást, és közel azonos a táv. Az egymás utáni edzések így nem keverednek.
 */
fun sameRecording(a: Workout, b: Workout): Boolean {
    val apart = abs(a.start - b.start)
    return apart == 0L || apart < 5 * 60_000 && apart < minOf(a.seconds, b.seconds) * 500 &&
        abs(a.meters - b.meters) <= maxOf(maxOf(a.meters, b.meters) * 0.1, 300.0)
}

private fun sportOfType(type: Int) = when (type) {
    ExerciseSessionRecord.EXERCISE_TYPE_RUNNING,
    ExerciseSessionRecord.EXERCISE_TYPE_RUNNING_TREADMILL -> Sport.RUN
    ExerciseSessionRecord.EXERCISE_TYPE_BIKING,
    ExerciseSessionRecord.EXERCISE_TYPE_BIKING_STATIONARY -> Sport.BIKE
    ExerciseSessionRecord.EXERCISE_TYPE_SWIMMING_POOL,
    ExerciseSessionRecord.EXERCISE_TYPE_SWIMMING_OPEN_WATER -> Sport.SWIM
    ExerciseSessionRecord.EXERCISE_TYPE_WALKING,
    ExerciseSessionRecord.EXERCISE_TYPE_HIKING -> Sport.WALK
    else -> Sport.OTHER
}

/** Az utóbbi egy év edzései a Health Connectből (előzmény-engedély nélkül csak kb. 30 nap látszik). */
suspend fun readHealthConnect(client: HealthConnectClient): List<Workout> {
    val range = TimeRangeFilter.between(Instant.now().minusSeconds(365L * 86_400), Instant.now())
    val sessions = mutableListOf<ExerciseSessionRecord>()
    var page: String? = null
    do {
        val response = client.readRecords(
            ReadRecordsRequest(ExerciseSessionRecord::class, range, pageToken = page)
        )
        sessions += response.records
        page = response.pageToken
    } while (page != null)

    return sessions.map { session ->
        // Metrikánként külön kérés: egy meg nem adott engedély ne vigye el a többit.
        val filter = TimeRangeFilter.between(session.startTime, session.endTime)
        val origin = setOf(session.metadata.dataOrigin)
        val meters = runCatching {
            client.aggregate(AggregateRequest(setOf(DistanceRecord.DISTANCE_TOTAL), filter, origin))[DistanceRecord.DISTANCE_TOTAL]?.inMeters
        }.getOrNull()
        val heartRate = runCatching {
            client.aggregate(AggregateRequest(setOf(HeartRateRecord.BPM_AVG), filter, origin))[HeartRateRecord.BPM_AVG]?.toInt()
        }.getOrNull()
        val ascent = runCatching {
            client.aggregate(AggregateRequest(setOf(ElevationGainedRecord.ELEVATION_GAINED_TOTAL), filter, origin))[ElevationGainedRecord.ELEVATION_GAINED_TOTAL]?.inMeters
        }.getOrNull()
        Workout(
            session.startTime.toEpochMilli(), sportOfType(session.exerciseType), meters ?: 0.0,
            session.endTime.epochSecond - session.startTime.epochSecond, heartRate, ascent,
        )
    }
}
