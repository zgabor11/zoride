package app.zoride.data

import app.zoride.map.Map
import app.zoride.model.Sport
import app.zoride.model.Workout
import app.zoride.model.calories
import app.zoride.model.date
import app.zoride.model.normalizedPower
import app.zoride.model.peakPowers
import app.zoride.model.power
import app.zoride.model.powerPerSecond
import app.zoride.model.rmssd
import app.zoride.model.sportOf
import app.zoride.model.tr
import app.zoride.record.IMPACT_FIELD
import app.zoride.ui.detail.title
import app.zoride.ui.key
import app.zoride.ui.record.number
import com.garmin.fit.DateTime
import com.garmin.fit.Decode
import com.garmin.fit.FileIdMesg
import com.garmin.fit.FileIdMesgListener
import com.garmin.fit.HrvMesg
import com.garmin.fit.HrvMesgListener
import com.garmin.fit.LapMesg
import com.garmin.fit.LapMesgListener
import com.garmin.fit.Manufacturer
import com.garmin.fit.Mesg
import com.garmin.fit.MesgBroadcaster
import com.garmin.fit.MesgNum
import com.garmin.fit.RecordMesg
import com.garmin.fit.RecordMesgListener
import com.garmin.fit.SessionMesg
import com.garmin.fit.SessionMesgListener
import com.garmin.fit.TimeInZoneMesg
import com.garmin.fit.TimeInZoneMesgListener
import java.io.ByteArrayInputStream
import java.io.InputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.GZIPInputStream
import java.util.zip.ZipInputStream
import kotlin.math.roundToInt

/** Egy mérési pont; a hiányzó érték null. */
data class Sample(
    val heartRate: Float?,
    val speed: Float?,
    val altitude: Float?,
    val cadence: Float?,
    val lat: Double?,
    val lon: Double?,
    /** Másodperc az első mérési pont óta. */
    val time: Float? = null,
    /** Mért vagy (az órás appban) becsült teljesítmény wattban. */
    val power: Float? = null,
    /** Az óra szerinti megtett út méterben. */
    val distance: Float? = null,
    val temperature: Float? = null,
    val impact: Float? = null,
)

data class Lap(
    val meters: Double,
    val seconds: Long,
    val heartRate: Int?,
    val maxHeartRate: Int? = null,
    val ascent: Int? = null,
    val descent: Int? = null,
    val calories: Int? = null,
    val temperature: Float? = null,
    val maxSpeed: Float? = null,
)

/** Egy további mért adatsor; a [connectIq] jelzésűt egy óra-alkalmazás írta a fájlba. */
data class Series(
    val title: String,
    val unit: String,
    val values: List<Float>,
    val connectIq: Boolean,
    val times: List<Float> = emptyList(),
)

/** Egy pulzus- vagy teljesítményzónában töltött idő; [upTo] a zóna felső határa. */
data class Zone(val seconds: Float, val upTo: Int?)

data class Detail(
    val workout: Workout,
    val fields: List<Pair<String, String>>,
    val laps: List<Lap>,
    val samples: List<Sample>,
    val series: List<Series> = emptyList(),
    val heartZones: List<Zone> = emptyList(),
    val powerZones: List<Zone> = emptyList(),
    /** Ezt az app maga vette fel a telefonon. */
    val recorded: Boolean = false,
    /** Az összesítő számértékei (kalória, maximumok stb.). */
    val stats: Map<String, Double> = emptyMap(),
    /** A minták teljesítményét az app számolta, nem mérés. */
    val powerEstimated: Boolean = false,
    /** A teljesítménymérő által mért minták (számolt watt nélkül). */
    val measured: List<Sample> = emptyList(),
)

private const val DEGREES = 180.0 / 2147483648.0

/** Egy FIT fájl tartalma; null, ha nem edzés (pl. napi mérés vagy beállítás). */
fun parseFit(bytes: ByteArray): Detail? {
    val decode = Decode()
    val broadcaster = MesgBroadcaster(decode)
    val sessions = mutableListOf<SessionMesg>()
    val laps = mutableListOf<Lap>()
    val samples = mutableListOf<Sample>()
    // Az érzékelő natív teljesítményét hordozó minták, a kiegészítő appok számolt mezői nélkül.
    val measured = mutableListOf<Sample>()
    val extra = LinkedHashMap<Triple<String, String, Boolean>, MutableList<Float>>()
    var heartZones = emptyList<Zone>()
    var powerZones = emptyList<Zone>()
    val extraTimes = HashMap<Triple<String, String, Boolean>, MutableList<Float>>()
    var origin: Long? = null
    var now = 0f
    fun add(title: String, unit: String, value: Number?, connectIq: Boolean = false) {
        if (value == null) return
        val key = Triple(title, unit, connectIq)
        extra.getOrPut(key) { mutableListOf() }.add(value.toFloat())
        extraTimes.getOrPut(key) { mutableListOf() }.add(now)
    }
    broadcaster.addListener(TimeInZoneMesgListener { m: TimeInZoneMesg ->
        // Körönként is van ilyen; az egész edzésre vonatkozó kell.
        if (m.referenceMesg == MesgNum.SESSION) {
            heartZones = zones(m.timeInHrZone, m.hrZoneHighBoundary)
            powerZones = zones(m.timeInPowerZone, m.powerZoneHighBoundary)
        }
    })
    broadcaster.addListener(SessionMesgListener { sessions.add(it) })
    var recorded = false
    broadcaster.addListener(FileIdMesgListener { m: FileIdMesg -> recorded = m.manufacturer == Manufacturer.DEVELOPMENT })
    // Szívverés-közök: csak akkor vannak, ha az órán be volt kapcsolva a HRV-naplózás.
    val beats = mutableListOf<Float>()
    broadcaster.addListener(HrvMesgListener { m: HrvMesg -> m.time?.forEach { t -> if (t != null) beats.add(t) } })
    broadcaster.addListener(LapMesgListener { m: LapMesg ->
        laps.add(
            Lap(
                m.totalDistance?.toDouble() ?: 0.0, m.totalTimerTime?.toLong() ?: 0, m.avgHeartRate?.toInt(),
                m.maxHeartRate?.toInt(), m.totalAscent, m.totalDescent, m.totalCalories,
                m.avgTemperature?.toFloat(), m.enhancedMaxSpeed ?: m.maxSpeed,
            )
        )
    })
    broadcaster.addListener(RecordMesgListener { m: RecordMesg ->
        m.timestamp?.date?.time?.let { at ->
            val first = origin ?: at.also { origin = it }
            now = (at - first) / 1000f
        }
        add(tr("Teljesítmény", "Power"), "W", m.power)
        add(tr("Hőmérséklet", "Temperature"), "°C", m.temperature)
        add(tr("Függőleges kitérés", "Vertical oscillation"), "mm", m.verticalOscillation)
        add(tr("Talajérintési idő", "Ground contact time"), "ms", m.stanceTime)
        add(tr("Lépéshossz", "Step length"), "mm", m.stepLength)
        m.developerFields.filter { it.name != IMPACT_FIELD }.forEach { add(it.name ?: "?", it.units ?: "", it.value as? Number, connectIq = true) }
        samples.add(
            Sample(
                m.heartRate?.toFloat(),
                m.enhancedSpeed ?: m.speed,
                m.enhancedAltitude ?: m.altitude,
                m.cadence?.toFloat(),
                m.positionLat?.let { it * DEGREES },
                m.positionLong?.let { it * DEGREES },
                now,
                m.power?.toFloat()
                    // Órás appok saját mezője: a miénk, illetve a „c Power” (pillanatnyi).
                    ?: (m.developerFields.firstOrNull { it.name == "Est Power" || it.name == "c Power" }?.value as? Number)?.toFloat(),
                m.distance,
                m.temperature?.toFloat(),
                (m.developerFields.firstOrNull { it.name == IMPACT_FIELD }?.value as? Number)?.toFloat(),
            )
        )
        if (!recorded && m.power != null && m.timestamp != null) measured.add(samples.last())
    })
    // Sérült fájlnál a Decode kivételt dob; az addig beolvasott rész megmarad.
    runCatching { decode.read(ByteArrayInputStream(bytes), broadcaster, broadcaster) }

    val first = sessions.firstOrNull() ?: return null
    val start = first.startTime?.date?.time ?: return null
    // Triatlonnál több szakasz van egy fájlban: a táv és az idő összeadódik.
    val workout = Workout(
        start,
        sportOf(first.sport?.name ?: ""),
        sessions.sumOf { it.totalDistance?.toDouble() ?: 0.0 },
        sessions.sumOf { (it.totalTimerTime ?: it.totalElapsedTime ?: 0f).toDouble() }.roundToInt().toLong(),
        first.avgHeartRate?.toInt(),
        first.totalAscent?.toDouble(),
        rmssd(beats),
    )
    // A rekordban a számolt watt is benne van (e-bike-nál a motorral együtt az 1000 W feletti érték valós);
    // a TSS a saját terhelést méri, ezért csak a mért teljesítményből készül.
    val bike = workout.sport == Sport.BIKE
    val all = if (bike) powerPerSecond(samples) else FloatArray(0)
    val own = if (bike) powerPerSecond(measured) else FloatArray(0)
    val full = workout.copy(peaks = peakPowers(all).takeIf { p -> p.any { it > 0 } }.orEmpty(), normalized = normalizedPower(own))
    val series = extra.map { (key, values) -> Series(key.first, key.second, values, key.third, extraTimes.getValue(key)) }
    val hrv = workout.hrv?.let { listOf("HRV (RMSSD)" to "%.0f ms".format(it)) }.orEmpty()
    val stats = buildMap {
        fun number(key: String, value: Number?) { if (value != null) put(key, value.toDouble()) }
        number("calories", first.totalCalories)
        number("elapsed", first.totalElapsedTime)
        number("maxSpeed", first.enhancedMaxSpeed ?: first.maxSpeed)
        number("maxHeartRate", first.maxHeartRate)
        number("descent", first.totalDescent)
        number("trainingEffect", first.totalTrainingEffect)
        number("cycles", first.totalCycles)
    }
    return Detail(full, hrv + sessions.flatMap { describe(it) }, laps, samples, series, heartZones, powerZones, recorded, stats, measured = measured)
}

private fun zones(times: Array<Float?>?, limits: Array<out Number?>?): List<Zone> {
    val list = times.orEmpty().mapIndexed { i, t -> Zone(t ?: 0f, limits?.getOrNull(i)?.toInt()) }
    return if (list.any { it.seconds > 0 }) list else emptyList()
}

/** A FIT összesítő minden kitöltött mezője, olvasható alakban. */
private fun describe(mesg: Mesg): List<Pair<String, String>> = mesg.fields.mapNotNull { field ->
    val value = field.value ?: return@mapNotNull null
    val name = field.name
    if (name == "unknown") return@mapNotNull null
    val text = when {
        name == "timestamp" || name == "start_time" ->
            SimpleDateFormat("yyyy.MM.dd. HH:mm", Locale.US)
                .format(Date((value as Number).toLong() * 1000 + DateTime.OFFSET))
        name.endsWith("_lat") || name.endsWith("_long") -> "%.5f°".format((value as Number).toLong() * DEGREES)
        value is Float || value is Double -> "%.2f %s".format((value as Number).toDouble(), field.units)
        else -> "$value ${field.units}"
    }
    name.replace('_', ' ') to text.trim()
}

/**
 * Bejárja a fájlt: FIT, FIT.GZ, activities.csv, illetve ezeket tartalmazó (akár egymásba ágyazott) ZIP.
 * A Garmin adatexport belső ZIP-ekben, a Strava export .fit.gz fájlokban tárolja az edzéseket.
 */
fun walk(name: String, input: InputStream, onFit: (ByteArray) -> Unit, onCsv: (String) -> Unit) {
    val lower = name.lowercase(Locale.ROOT)
    when {
        lower.endsWith(".zip") -> {
            val zip = ZipInputStream(input)
            while (true) {
                val entry = zip.nextEntry ?: break
                if (!entry.isDirectory) walk(entry.name, zip, onFit, onCsv)
            }
        }
        lower.endsWith(".fit") -> onFit(input.readBytes())
        lower.endsWith(".fit.gz") -> onFit(GZIPInputStream(ByteArrayInputStream(input.readBytes())).readBytes())
        lower.substringAfterLast('/').endsWith(".csv") -> {
            // A Garmin exportban sok más CSV is lehet; csak a tevékenységlista érdekes.
            val bytes = input.readBytes()
            // Az Excel a magyar Windows kódlapjával is menthet.
            val text = bytes.toString(Charsets.UTF_8).let { if ('\uFFFD' in it) String(bytes, charset("windows-1250")) else it }
            val header = text.lineSequence().firstOrNull().orEmpty()
            if ("Activity Type" in header || "Activity Date" in header) onCsv(text)
        }
    }
}
