package hu.zg.edzes

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.records.DistanceRecord
import androidx.health.connect.client.records.ElevationGainedRecord
import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.HeartRateRecord
import androidx.health.connect.client.request.AggregateRequest
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.Instant
import java.time.ZoneId
import kotlin.math.abs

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

/** FIT, CSV vagy export ZIP (Garmin, Strava). A FIT fájlokat megtartja a részletes nézethez. */
fun importFile(context: Context, uri: Uri): List<Workout> {
    val name = context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
        ?.use { if (it.moveToFirst()) it.getString(0) else null }.orEmpty()
    val input = context.contentResolver.openInputStream(uri) ?: error(tr("A fájl nem olvasható.", "The file cannot be read."))
    val fitFiles = mutableListOf<Workout>()
    val csvRows = mutableListOf<Workout>()
    input.buffered().use { stream ->
        walk(name, stream, onFit = { bytes ->
            parseFit(bytes)?.let {
                keepRicher(context, it.workout, bytes)
                fitFiles.add(it.workout)
            }
        }, onCsv = { csvRows.addAll(parseCsv(it, ZoneId.systemDefault())) })
    }
    require(fitFiles.isNotEmpty() || csvRows.isNotEmpty()) { tr("Nem találtam benne aktivitást (FIT vagy CSV).", "No activity found (FIT or CSV).") }
    // A FIT a pontosabb, ezért az kerül előre.
    return merge(fitFiles, csvRows)
}

/** Aktivitás végleges törlése a listából és a FIT fájljával együtt. */
fun deleteRecording(context: Context, w: Workout) {
    val store = Store(context)
    // Saját felvétel nem jön vissza importtal, ezért csak az importáltat kell megjegyezni.
    val fit = findFit(context, w)
    val recorded = fit?.let { runCatching { parseFit(it.readBytes()) }.getOrNull() }?.recorded == true
    if (!recorded) store.markDeleted(w)
    val left = store.update { list -> list.filterNot { it.key == w.key } }
    // Másik bejegyzés saját fájlját nem törli.
    if (fit != null && left.none { "${it.start}" == fit.nameWithoutExtension }) fit.delete()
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

fun saveFit(context: Context, start: Long, bytes: ByteArray) = fitFile(context, start).writeBytes(bytes)

private fun fitDir(context: Context) = File(context.filesDir, "fit").apply { mkdirs() }

private fun fitFile(context: Context, start: Long) = File(fitDir(context), "$start.fit")

/**
 * Ugyanannak az edzésnek a felvétele-e, ha a kezdés nem egyezik pontosan: 5 percen belüli kezdés, időben
 * legalább félig fedik egymást, és közel azonos a táv. Az egymás utáni edzések így nem keverednek.
 */
fun sameRecording(a: Workout, b: Workout): Boolean {
    val apart = abs(a.start - b.start)
    return apart == 0L || apart < 5 * 60_000 && apart < minOf(a.seconds, b.seconds) * 500 &&
        abs(a.meters - b.meters) <= maxOf(maxOf(a.meters, b.meters) * 0.1, 300.0)
}

/** Az edzéshez tartozó FIT fájl. */
fun findFit(context: Context, w: Workout): File? =
    fitDir(context).listFiles().orEmpty()
        .mapNotNull { f -> f.nameWithoutExtension.toLongOrNull()?.let { f to abs(it - w.start) } }
        .filter { it.second < 5 * 60_000 }
        .sortedBy { it.second }
        .firstOrNull { (file, apart) ->
            apart == 0L || runCatching { parseFit(file.readBytes()) }.getOrNull()?.let { sameRecording(it.workout, w) } == true
        }?.first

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

/** Egyszeri pótlás a korábban importált kerékpáros aktivitásokra; true, ha változott valami. */
/** Egyszer: visszateszi a friss saját felvételeket, amelyeket egy rövidebb bejegyzés kiszorított. */
fun restoreRecordings(context: Context): Boolean {
    val prefs = context.getSharedPreferences("garmin-zo", Context.MODE_PRIVATE)
    if (prefs.getBoolean("restore-v1", false)) return false
    val since = System.currentTimeMillis() - 3 * 24 * 3600_000L
    val found = fitDir(context).listFiles().orEmpty().filter { (it.nameWithoutExtension.toLongOrNull() ?: 0) > since }
        .mapNotNull { runCatching { parseFit(it.readBytes()) }.getOrNull() }
        .filter { it.recorded }.map { it.workout }
    val store = Store(context)
    var before = emptyList<Workout>()
    val after = store.update { before = it; merge(it, found) }
    prefs.edit().putBoolean("restore-v1", true).apply()
    return after != before
}

/** Egyszer: a már tárolt, időben átfedő bejegyzések (ugyanaz az edzés kétszer) összevonása. */
fun mergeOverlaps(context: Context): Boolean {
    val prefs = context.getSharedPreferences("garmin-zo", Context.MODE_PRIVATE)
    if (prefs.getBoolean("overlap-v3", false)) return false
    val store = Store(context)
    var before = 0
    val after = store.update { before = it.size; merge(it, emptyList()) }
    prefs.edit().putBoolean("overlap-v3", true).apply()
    return after.size != before
}

fun backfillPower(context: Context): Boolean {
    val store = Store(context)
    val prefs = context.getSharedPreferences("garmin-zo", Context.MODE_PRIVATE)
    if (prefs.getBoolean("power-v2", false)) return false
    prefs.edit().putBoolean("power-v2", true).apply()
    val found = store.load().filter { it.sport == Sport.BIKE }.mapNotNull { w ->
        val parsed = findFit(context, w)?.let { runCatching { parseFit(it.readBytes()) }.getOrNull() }
        parsed?.workout?.takeIf { it.peaks.isNotEmpty() }?.let { w.copy(peaks = it.peaks, normalized = it.normalized) }
    }
    if (found.isEmpty()) return false
    val byStart = found.associateBy { it.start }
    // Újra betölt, hogy a közben mentett aktivitás ne vesszen el.
    store.update { list -> list.map { w -> byStart[w.start]?.let { w.copy(peaks = it.peaks, normalized = it.normalized) } ?: w } }
    return true
}
