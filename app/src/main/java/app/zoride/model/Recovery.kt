package app.zoride.model

import app.zoride.ui.key
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * RMSSD (ms) a szívverések közötti időkből (másodperc). A nyilvánvaló mérési hibákat
 * (0,3–2 mp-en kívüli vagy 20%-nál nagyobb ugrás) kihagyja; kevés adatnál null.
 */
fun rmssd(intervals: List<Float>): Double? {
    val diffs = intervals.zipWithNext().mapNotNull { (a, b) ->
        if (a in 0.3f..2f && b in 0.3f..2f && abs(b - a) <= 0.2f * a) (b - a) * 1000.0 else null
    }
    return if (diffs.size < 30) null else sqrt(diffs.sumOf { it * it } / diffs.size)
}

/**
 * Egy edzés becsült terhelése: órák × (átlagpulzus / maximum)² × 100.
 * Pulzus nélkül közepes intenzitással számol. Nem HRV, csak viszonyításra jó.
 */
fun load(w: Workout, maxHeartRate: Int): Double {
    val intensity = w.heartRate?.let { (it.toDouble() / maxHeartRate).coerceAtMost(1.0) } ?: 0.65
    return w.seconds / 3600.0 * intensity * intensity * 100
}

/** Az utolsó 7 nap terhelése a megelőző hat hét heti átlagához képest; kevés előzménynél null. */
fun loadRatio(list: List<Workout>, today: LocalDate, zone: ZoneId, maxHeartRate: Int): Double? {
    fun sum(from: Long, to: Long) = list.filter {
        val ago = ChronoUnit.DAYS.between(it.date(zone), today)
        ago in from until to
    }.sumOf { load(it, maxHeartRate) }
    val usual = sum(7, 49) / 6
    return if (usual <= 0) null else sum(0, 7) / usual
}

/** Nyugalmi mérés: rövid, helyben rögzített aktivitás szívverés-közökkel. */
val Workout.restingMeasurement: Boolean get() = hrv != null && seconds <= 15 * 60 && meters < 300

/** A friss HRV a saját korábbi átlaghoz képest (ms). */
data class HrvStatus(val latest: Double, val baseline: Double) {
    val percent: Int get() = (latest / baseline * 100).roundToInt()
}

/**
 * A mai vagy tegnapi mérés az előtte lévő 60 nap méréseinek átlagához viszonyítva;
 * null, ha nincs friss mérés, vagy háromnál kevesebb a viszonyítási alap.
 */
fun hrvStatus(list: List<Workout>, today: LocalDate, zone: ZoneId): HrvStatus? {
    val measured = list.filter { it.restingMeasurement }
    val latest = measured.maxByOrNull { it.start } ?: return null
    val day = latest.date(zone)
    if (ChronoUnit.DAYS.between(day, today) > 1) return null
    val earlier = measured.filter { ChronoUnit.DAYS.between(it.date(zone), day) in 1..60 }.mapNotNull { it.hrv }
    return if (earlier.size < 3) null else HrvStatus(latest.hrv!!, earlier.average())
}

enum class Advice { RESTART, REST, EASY, NORMAL, HARD }

/** Javasolt aktivitás: fajtája, sportja és a szokásos hossz alapján ajánlott percek (pihenésnél 0). */
data class Recommendation(val advice: Advice, val sport: Sport, val minutes: Int, val ratio: Double?, val daysInRow: Int, val hrv: HrvStatus? = null)

/**
 * Ha van friss HRV-mérés, az dönt, különben a közelmúlt terhelése; csak becslés, nem edzői vagy orvosi tanács.
 * Az autózást a hívó már kiszűrte.
 */
fun recommend(list: List<Workout>, today: LocalDate, zone: ZoneId, maxHeartRate: Int): Recommendation? {
    val status = hrvStatus(list, today, zone)
    // A nyugalmi mérés nem számít mozgásnak.
    val active = list.filterNot { it.restingMeasurement }
    if (active.isEmpty()) return null
    val byDay = active.groupBy { it.date(zone) }
    val idle = ChronoUnit.DAYS.between(byDay.keys.max(), today)
    val daysInRow = generateSequence(if (today in byDay) today else today.minusDays(1)) { it.minusDays(1) }
        .takeWhile { it in byDay }.count()
    val ratio = loadRatio(active, today, zone, maxHeartRate)
    val recent = active.filter { ChronoUnit.DAYS.between(it.date(zone), today) < 90 }.ifEmpty { active.take(20) }
    val sport = recent.groupBy { it.sport }.maxBy { it.value.size }.key
    val lengths = recent.filter { it.sport == sport }.map { it.seconds / 60 }.sorted()
    val usual = lengths[lengths.size / 2].toInt().coerceIn(20, 180)
    val advice = when {
        idle >= 14 -> Advice.RESTART
        status != null && (today in byDay || status.percent < 85) -> Advice.REST
        status != null && status.percent < 95 -> Advice.EASY
        status != null && status.percent > 110 -> Advice.HARD
        status != null -> Advice.NORMAL
        today in byDay || daysInRow >= 4 || (ratio != null && ratio > 1.5) -> Advice.REST
        daysInRow >= 2 || (ratio != null && ratio > 1.2) -> Advice.EASY
        idle >= 3 || (ratio != null && ratio < 0.8) -> Advice.HARD
        else -> Advice.NORMAL
    }
    val factor = when (advice) {
        Advice.REST -> 0.0
        Advice.RESTART -> 0.6
        Advice.EASY -> 0.7
        Advice.NORMAL -> 1.0
        Advice.HARD -> 1.2
    }
    return Recommendation(advice, sport, ((usual * factor / 5).roundToInt() * 5), ratio, daysInRow, status)
}

/** Méter egy szívverésre: minél több, annál gazdaságosabb a mozgás. */
fun metersPerBeat(w: Workout): Double? {
    val rate = w.heartRate ?: return null
    if (rate <= 0 || w.seconds < 600 || w.meters < 500) return null
    return w.meters / (rate * w.seconds / 60.0)
}
