package app.zoride.record

import app.zoride.model.Bike
import app.zoride.model.Mark
import app.zoride.model.Sport
import app.zoride.model.Workout
import app.zoride.model.calories
import app.zoride.model.grade
import app.zoride.model.power
import app.zoride.model.riderPower
import app.zoride.model.rmssd
import app.zoride.model.total
import app.zoride.ui.detail.marks
import com.garmin.fit.BufferEncoder
import com.garmin.fit.DateTime
import com.garmin.fit.DeveloperDataIdMesg
import com.garmin.fit.DeveloperField
import com.garmin.fit.Event
import com.garmin.fit.EventType
import com.garmin.fit.FieldDescriptionMesg
import com.garmin.fit.File as FitFileType
import com.garmin.fit.FileIdMesg
import com.garmin.fit.Fit
import com.garmin.fit.HrvMesg
import com.garmin.fit.LapMesg
import com.garmin.fit.Manufacturer
import com.garmin.fit.RecordMesg
import com.garmin.fit.SessionMesg
import com.garmin.fit.Sport as FitSport
import java.util.Date
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** A mentett FIT fájl ütés-mezőjének neve. */
const val IMPACT_FIELD = "Impact"

/** Egy rögzítés állása. A szünet idejét és a szünetben megtett utat nem számolja. */
class Track(val sport: Sport, val start: Long, val weight: Int = 75) {
    val marks = mutableListOf<Mark>()
    val rr = mutableListOf<Float>()
    var descent = 0.0
        private set
    var kcal = 0.0
        private set
    var maxSpeed = 0f
        private set
    var grade: Double? = null
        private set
    var maxGradeUp = 0.0
        private set
    var maxGradeDown = 0.0
        private set
    var altitude: Double? = null
        private set
    var heartRate: Int? = null
        private set
    var cadence: Int? = null
        private set
    var temperature: Double? = null
    var impact: Float? = null
        private set
    var maxImpact: Float? = null
        private set
    /** A rögzítés alatt, szüneten kívül megtett lépések. */
    var steps = 0
        private set

    fun addSteps(count: Int) {
        if (!paused) steps += count
    }
    private val watts = mutableListOf<Pair<Float, Double>>()
    private val wattsAt = mutableListOf<Int?>()
    fun powerAt(i: Int): Int? = wattsAt.getOrNull(i)
    private val temperaturesAt = mutableListOf<Double?>()
    fun temperatureAt(index: Int): Double? = temperaturesAt.getOrNull(index)
    private var previousTime = 0L
    private var heartSum = 0.0
    private var heartCount = 0

    val averageHeartRate: Int? get() = if (heartCount == 0) null else (heartSum / heartCount).roundToInt()

    /** Becsült teljesítmény: az utolsó kb. 5 másodperc átlaga. */
    val currentPower: Int? get() = if (paused) 0 else watts.takeLast(5).takeIf { it.isNotEmpty() }?.map { it.second }?.average()?.roundToInt()

    /** Becsült átlagteljesítmény a mozgási idő alatt. */
    val averagePower: Int? get() {
        val time = watts.sumOf { it.first.toDouble() }
        return if (time <= 0) null else (watts.sumOf { it.first * it.second } / time).roundToInt()
    }
    val points = mutableListOf<Point>()
    var meters = 0.0
        private set
    var ascent = 0.0
        private set
    var speed = 0f
        private set
    var paused = false
        private set

    private var anchor: Point? = null
    private var reference: Double? = null
    private var pausedSince = 0L
    private var pausedTotal = 0L

    fun elapsed(now: Long): Long = ((if (paused) pausedSince else now) - start - pausedTotal).coerceAtLeast(0) / 1000

    fun pause(now: Long) {
        if (paused) return
        paused = true
        pausedSince = now
        speed = 0f
    }

    fun resume(now: Long) {
        if (!paused) return
        paused = false
        pausedTotal += now - pausedSince
        anchor = null
        reference = null
        previousTime = 0L
    }

    fun add(p: Point) {
        // A pontatlan fix csak zajt adna a távhoz.
        if (paused || p.accuracy > 30f) return
        val seconds = if (previousTime == 0L) 0f else ((p.time - previousTime) / 1000f).coerceIn(0f, 10f)
        previousTime = p.time
        points.add(p)
        temperaturesAt.add(temperature)
        speed = p.speed ?: speed
        // Egyetlen kiugró mérés ne legyen csúcsérték.
        maxSpeed = maxOf(maxSpeed, minOf(speed, points.getOrNull(points.size - 2)?.speed ?: 0f))
        heartRate = p.heartRate
        cadence = p.cadence
        impact = p.impact
        p.impact?.let { maxImpact = maxOf(maxImpact ?: it, it) }
        p.heartRate?.let { heartSum += it; heartCount++ }
        altitude = p.altitude ?: altitude
        val from = anchor
        if (from == null) {
            anchor = p
        } else {
            val d = distance(from, p)
            // Álló helyzetben a GPS „vándorol”: csak a zajnál nagyobb elmozdulás számít.
            if (d >= maxOf(4.0, p.accuracy / 2.0)) {
                meters += d
                anchor = p
            }
        }
        marks.add(Mark((p.time - start - pausedTotal) / 1000f, meters, p.altitude))
        grade = grade(marks)
        grade?.let {
            maxGradeUp = maxOf(maxGradeUp, it)
            maxGradeDown = minOf(maxGradeDown, it)
        }
        // Gyalog egy GPS-ugrásból több száz watt lenne: a becslés ennél gyorsabbal nem számol.
        // Egyetlen kiugró GPS-mérés ne legyen csúcsérték: az előző pont sebessége is kell hozzá.
        val steady = minOf(speed, points.getOrNull(points.size - 2)?.speed ?: 0f)
        val pace = when (sport) { Sport.WALK -> minOf(steady, 3f); Sport.RUN -> minOf(steady, 7f); else -> speed }
        val wheel = power(sport, pace, grade ?: 0.0, weight).takeIf { speed > 0.5f } ?: power(sport, 0f, 0.0, weight)
        // E-bike-on a saját teljesítmény számít: ebből lesz a watt, a VO₂max és a kalória.
        val power = if (wheel != null && sport == Sport.BIKE && Bike.type == 0) riderPower(wheel, speed, Bike.assist) else wheel
        if (power != null) watts.add(seconds to power)
        wattsAt.add(power?.roundToInt())
        marks[marks.lastIndex] = marks.last().copy(power = power)
        if (speed > 0.5f) kcal += calories(sport, speed, power, weight, seconds)
        val altitude = p.altitude ?: return
        val base = reference
        // A magasság zajos, ezért csak a 4 m-nél nagyobb változás számít.
        if (base == null) reference = altitude
        else if (altitude < base - 4) {
            descent += base - altitude
            reference = altitude
        }
        else if (altitude > base + 4) {
            ascent += altitude - base
            reference = altitude
        }
    }

    fun workout(now: Long) = Workout(start, sport, meters, elapsed(now), averageHeartRate, ascent, rmssd(rr))

    /** Ugyanolyan FIT fájl, mint az óráé, így a részletes nézet is működik vele. */
    fun toFit(now: Long): ByteArray {
        val kind = when (sport) {
            Sport.RUN -> FitSport.RUNNING
            Sport.BIKE -> FitSport.CYCLING
            Sport.SWIM -> FitSport.SWIMMING
            Sport.WALK -> FitSport.WALKING
            Sport.OTHER -> FitSport.GENERIC
            Sport.CAR -> FitSport.DRIVING
        }
        val seconds = elapsed(now).toFloat()
        val encoder = BufferEncoder(Fit.ProtocolVersion.V2_0)
        encoder.write(FileIdMesg().also {
            it.type = FitFileType.ACTIVITY
            it.manufacturer = Manufacturer.DEVELOPMENT
            it.timeCreated = DateTime(Date(start))
        })
        // Az ütésnek nincs szabványos FIT mezője, ezért saját mezőbe kerül.
        val developer = DeveloperDataIdMesg().also { it.developerDataIndex = 0.toShort() }
        val impactField = FieldDescriptionMesg().also {
            it.developerDataIndex = 0.toShort()
            it.fieldDefinitionNumber = 0.toShort()
            it.fitBaseTypeId = Fit.BASE_TYPE_FLOAT32.toShort()
            it.setFieldName(0, IMPACT_FIELD)
            it.setUnits(0, "G")
        }
        if (points.any { it.impact != null }) {
            encoder.write(developer)
            encoder.write(impactField)
        }
        var total = 0.0
        var previous: Point? = null
        points.forEachIndexed { i, p ->
            previous?.let { total += distance(it, p) }
            previous = p
            encoder.write(RecordMesg().also {
                it.timestamp = DateTime(Date(p.time))
                it.positionLat = (p.lat / SEMICIRCLE).roundToInt()
                it.positionLong = (p.lon / SEMICIRCLE).roundToInt()
                it.altitude = p.altitude?.toFloat()
                it.speed = p.speed
                it.distance = total.toFloat()
                p.heartRate?.let { bpm -> it.heartRate = bpm.toShort() }
                p.cadence?.let { rpm -> it.cadence = rpm.coerceAtMost(254).toShort() }
                wattsAt.getOrNull(i)?.let { w -> it.power = w }
                temperature?.let { t -> it.temperature = t.roundToInt().toByte() }
                p.impact?.let { g -> it.addDeveloperField(DeveloperField(impactField, developer).apply { value = g }) }
            })
        }
        rr.forEach { interval -> encoder.write(HrvMesg().also { it.setTime(0, interval) }) }
        encoder.write(LapMesg().also {
            it.timestamp = DateTime(Date(now))
            it.startTime = DateTime(Date(start))
            it.totalDistance = meters.toFloat()
            it.totalTimerTime = seconds
        })
        encoder.write(SessionMesg().also {
            it.timestamp = DateTime(Date(now))
            it.startTime = DateTime(Date(start))
            it.event = Event.SESSION
            it.eventType = EventType.STOP
            it.sport = kind
            it.totalDistance = meters.toFloat()
            it.totalTimerTime = seconds
            it.totalElapsedTime = (now - start) / 1000f
            it.totalAscent = ascent.roundToInt()
            it.totalDescent = descent.roundToInt()
            // A FIT kétlépéses ciklusokban számol.
            if (steps > 0 && (sport == Sport.RUN || sport == Sport.WALK)) it.totalCycles = (steps / 2).toLong()
            if (kcal >= 1) it.totalCalories = kcal.roundToInt()
            averageHeartRate?.let { bpm -> it.avgHeartRate = bpm.toShort() }
            averagePower?.let { w -> it.avgPower = w }
            temperature?.let { t -> it.avgTemperature = t.roundToInt().toByte() }
        })
        return encoder.close()
    }

    companion object {
        private const val SEMICIRCLE = 180.0 / 2147483648.0

        /** Méterben; rövid szakaszokra a sík közelítés elég pontos. */
        fun distance(a: Point, b: Point): Double {
            val y = Math.toRadians(b.lat - a.lat)
            val x = Math.toRadians(b.lon - a.lon) * cos(Math.toRadians((a.lat + b.lat) / 2))
            return 6_371_000.0 * sqrt(x * x + y * y)
        }

        /** Egy sor a mentési naplóban; app-leállás után ebből áll helyre a rögzítés. */
        fun line(p: Point) = "P ${p.time} ${p.lat} ${p.lon} ${p.altitude ?: "-"} ${p.accuracy} ${p.speed ?: "-"} ${p.heartRate ?: "-"} ${p.cadence ?: "-"} ${p.impact ?: "-"}"

        fun restore(lines: List<String>, weight: Int = 75): Pair<Track, Long>? {
            val head = lines.firstOrNull()?.split(" ") ?: return null
            if (head.size != 2) return null
            val track = Track(
                Sport.entries.firstOrNull { it.name == head[0] } ?: return null,
                head[1].toLongOrNull() ?: return null,
                weight,
            )
            var last = track.start
            lines.drop(1).forEach { raw ->
                val f = raw.split(" ")
                runCatching {
                    when (f[0]) {
                        "P" -> {
                            val p = Point(f[1].toLong(), f[2].toDouble(), f[3].toDouble(), f[4].toDoubleOrNull(), f[5].toFloat(), f[6].toFloatOrNull(), f.getOrNull(7)?.toIntOrNull(), f.getOrNull(8)?.toIntOrNull(), f.getOrNull(9)?.toFloatOrNull())
                            track.add(p)
                            last = p.time
                        }
                        "S" -> { track.pause(f[1].toLong()); last = f[1].toLong() }
                        "R" -> { track.resume(f[1].toLong()); last = f[1].toLong() }
                        "T" -> track.addSteps(f[1].toInt())
                    }
                }
            }
            return track to last
        }
    }
}
