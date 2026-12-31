package hu.zg.edzes

import java.time.temporal.ChronoUnit
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sqrt

enum class Sport(private val hu: String, private val en: String) {
    RUN("Futás", "Run"), BIKE("Kerékpár", "Ride"), SWIM("Úszás", "Swim"), WALK("Séta, túra", "Walk, hike"),
    OTHER("Egyéb", "Other"), CAR("Autó", "Car");

    val label: String get() = tr(hu, en)
}

/** A sportösszesítőkbe az autózás nem számít bele. */
val List<Workout>.sports: List<Workout> get() = filter { it.sport != Sport.CAR }

data class Workout(
    val start: Long,
    val sport: Sport,
    val meters: Double,
    val seconds: Long,
    val heartRate: Int?,
    val ascent: Double?,
    /** RMSSD ms-ban, ha a fájlban voltak szívverés-közök. */
    val hrv: Double? = null,
    /** Mért teljesítmény: a legjobb átlagok a [PEAK_SECONDS] időtartamokra. */
    val peaks: List<Int> = emptyList(),
    /** Normalizált teljesítmény wattban. */
    val normalized: Int? = null,
    /** A saját vagy a Garmin Connect / Strava listából átvett név. */
    val name: String? = null,
)

data class Total(val count: Int, val meters: Double, val seconds: Long, val ascent: Double)

fun sportOf(name: String): Sport {
    val n = name.lowercase(Locale.ROOT)
    return when {
        "driv" in n || n == "car" -> Sport.CAR
        "run" in n -> Sport.RUN
        "cycl" in n || "ride" in n || "bik" in n -> Sport.BIKE
        "swim" in n -> Sport.SWIM
        "walk" in n || "hik" in n -> Sport.WALK
        else -> Sport.OTHER
    }
}

/** Ugyanaz a sport 5 percen belüli kezdéssel, mint egy törölt ("kezdés_SPORT") bejegyzés. */
fun isDeleted(w: Workout, deleted: Set<String>): Boolean = deleted.any {
    it.substringAfter('_') == w.sport.name && abs((it.substringBefore('_').toLongOrNull() ?: 0) - w.start) < 5 * 60_000
}

/**
 * Ugyanaz az edzés két forrásból: azonos sport, és a kezdés 5 percen belül, vagy a rövidebbnek
 * több mint a fele átfed a másikkal (pl. az órát menet közben újraindítottad; ilyenkor a hosszabb marad). A korábbi listaelem marad,
 * kivéve ha az új jóval hosszabb (pl. az órás app összeomlott, a telefon végig rögzített).
 */
fun merge(old: List<Workout>, new: List<Workout>): List<Workout> {
    val result = mutableListOf<Workout>()
    // A tárolt listából csak a kétszer bejegyzett (iker) edzések vonódnak össze, a többi érintetlen marad.
    for ((w, fresh) in old.map { it to false } + new.map { it to true }) {
        val same = result.indexOfFirst { twins(it, w) || fresh && it.sport == w.sport && (abs(it.start - w.start) < 5 * 60_000 || overlapping(it, w)) }
        if (same < 0) result += w
        else result[same] = result[same].let { kept ->
            val longer = if (abs(kept.start - w.start) < 5 * 60_000) w.meters > kept.meters * 1.2 + 500 else w.meters > kept.meters
            val it = if (longer) w else kept
            @Suppress("NAME_SHADOWING")
            val w = if (longer) kept else w
            it.copy(
                sport = if (kept.sport == w.sport) it.sport else likelier(kept, w),
                heartRate = it.heartRate ?: w.heartRate, ascent = it.ascent ?: w.ascent, hrv = it.hrv ?: w.hrv,
                peaks = it.peaks.ifEmpty { w.peaks }, normalized = it.normalized ?: w.normalized,
                name = it.name ?: w.name,
            )
        }
    }
    return result.sortedByDescending { it.start }
}

/** Ugyanaz az edzés két sportágként bejegyezve: azonos kezdés, közel azonos táv és idő. */
private fun twins(a: Workout, b: Workout) = abs(a.start - b.start) < 2 * 60_000 &&
    abs(a.meters - b.meters) <= maxOf(a.meters, b.meters) * 0.05 && abs(a.seconds - b.seconds) <= maxOf(a.seconds, b.seconds) * 0.15

/** Az „egyéb” helyett a konkrét sportág; két konkrét közül az átlagsebességhez illő. */
private fun likelier(a: Workout, b: Workout): Sport {
    if (a.sport == Sport.OTHER) return b.sport
    if (b.sport == Sport.OTHER) return a.sport
    val speed = if (a.seconds > 0) a.meters / a.seconds * 3.6 else 0.0
    val fits = if (speed > 14) Sport.BIKE else if (speed > 7.5) Sport.RUN else Sport.WALK
    return if (b.sport == fits) b.sport else a.sport
}

private fun overlapping(a: Workout, b: Workout): Boolean {
    val common = minOf(a.start + a.seconds * 1000, b.start + b.seconds * 1000) - maxOf(a.start, b.start)
    return common > minOf(a.seconds, b.seconds) * 500
}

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

fun total(list: List<Workout>) = Total(
    list.size, list.sumOf { it.meters }, list.sumOf { it.seconds }, list.sumOf { it.ascent ?: 0.0 },
)

fun Workout.date(zone: ZoneId): LocalDate = Instant.ofEpochMilli(start).atZone(zone).toLocalDate()

fun monday(day: LocalDate): LocalDate = day.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))

/** Az utolsó [weeks] hét összesítése, a legrégebbitől az aktuálisig. */
fun weekly(list: List<Workout>, today: LocalDate, zone: ZoneId, weeks: Int): List<Total> {
    val byWeek = list.groupBy { monday(it.date(zone)) }
    return (weeks - 1 downTo 0).map { total(byWeek[monday(today).minusWeeks(it.toLong())].orEmpty()) }
}

/** A [days] napos időszak, amely [end] napjával zárul. */
fun window(list: List<Workout>, end: LocalDate, zone: ZoneId, days: Long): Total =
    total(list.filter { val day = it.date(zone); day > end.minusDays(days) && day <= end })

/** Évenkénti összesítés; [untilDay] esetén minden évből csak az év eleje és az adott nap közti rész. */
fun yearly(list: List<Workout>, zone: ZoneId, untilDay: LocalDate? = null): Map<Int, Total> =
    list.groupBy { it.date(zone).year }.mapValues { (_, items) ->
        total(items.filter { untilDay == null || it.date(zone).dayOfYear <= untilDay.dayOfYear })
    }.toSortedMap()

fun hours(seconds: Long): String = "%d:%02d".format(seconds / 3600, seconds % 3600 / 60)

fun km(meters: Double): String = Units.distance(meters).let {
    if (it >= 100) "${it.roundToInt()} ${Units.distanceUnit}" else "%.1f ${Units.distanceUnit}".format(locale, it)
}

// --- CSV import: Garmin Connect "Export CSV" és a Strava adatexport activities.csv fájlja ---

private fun csvRows(text: String, separator: Char): List<List<String>> {
    val rows = mutableListOf<List<String>>()
    var row = mutableListOf<String>()
    val field = StringBuilder()
    var quoted = false
    var i = 0
    while (i < text.length) {
        val c = text[i]
        when {
            quoted && c == '"' && text.getOrNull(i + 1) == '"' -> { field.append('"'); i++ }
            c == '"' -> quoted = !quoted
            !quoted && c == separator -> { row.add(field.toString()); field.clear() }
            !quoted && c == '\n' -> {
                row.add(field.toString()); field.clear()
                rows.add(row); row = mutableListOf()
            }
            c != '\r' -> field.append(c)
        }
        i++
    }
    if (field.isNotEmpty() || row.isNotEmpty()) { row.add(field.toString()); rows.add(row) }
    return rows
}

private fun number(text: String?): Double? = text?.replace(",", "")?.trim()?.toDoubleOrNull()

private fun duration(text: String): Long? {
    val parts = text.trim().split(":").map { it.toDoubleOrNull() ?: return null }
    return parts.fold(0.0) { sum, p -> sum * 60 + p }.toLong()
}

// A Connect eredeti formátuma, majd ahogy az Excel menti vissza.
private val garminDates = listOf("yyyy-MM-dd H:mm[:ss]", "d/M/yyyy H:mm[:ss]", "yyyy.MM.dd. H:mm[:ss]", "yyyy. MM. dd. H:mm[:ss]")
    .map { DateTimeFormatter.ofPattern(it, Locale.US) }

private fun garminDate(text: String): LocalDateTime =
    garminDates.firstNotNullOf { format -> runCatching { LocalDateTime.parse(text.trim(), format) }.getOrNull() }
private val stravaDate = DateTimeFormatter.ofPattern("MMM d, yyyy, h:mm:ss a", Locale.US)

fun parseCsv(text: String, zone: ZoneId): List<Workout> {
    val body = text.removePrefix("\uFEFF")
    // A Connect vesszővel tagol; a magyar Excel pontosvesszővel, a kimásolt tábla tabulátorral.
    val firstLine = body.substringBefore('\n')
    val separator = listOf(',', ';', '\t').maxBy { c -> firstLine.count { it == c } }
    val rows = csvRows(body, separator)
    // Pontosvesszős fájlban a vessző a tizedesjel.
    fun distanceText(value: String?) = if (separator == ',') value else value?.replace(',', '.')
    val header = rows.firstOrNull().orEmpty()
    val strava = "Activity Date" in header
    require(strava || ("Activity Type" in header && "Date" in header)) {
        "Ismeretlen CSV. Angol nyelvű Garmin Connect vagy Strava exportot adj meg."
    }
    return rows.drop(1).mapNotNull { row ->
        // A Strava fájlban egyes oszlopnevek kétszer szerepelnek: a második a pontos, SI-egységű érték.
        fun cell(name: String, last: Boolean = false): String? {
            val index = if (last) header.lastIndexOf(name) else header.indexOf(name)
            return row.getOrNull(index)?.takeIf { it.isNotBlank() && it != "--" }
        }
        runCatching {
            val sport = sportOf(cell("Activity Type")!!)
            if (strava) {
                val start = LocalDateTime.parse(cell("Activity Date")!!, stravaDate).toInstant(ZoneOffset.UTC)
                val precise = header.indexOf("Distance") != header.lastIndexOf("Distance")
                val distance = number(cell("Distance", last = true)) ?: 0.0
                Workout(
                    start.toEpochMilli(), sport,
                    if (precise) distance else distance * 1000,
                    (number(cell("Moving Time", true)) ?: number(cell("Elapsed Time", true)))!!.toLong(),
                    number(cell("Average Heart Rate", true))?.roundToInt(),
                    number(cell("Elevation Gain")),
                    name = cell("Activity Name"),
                )
            } else {
                val start = garminDate(cell("Date")!!).atZone(zone).toInstant()
                val distance = number(distanceText(cell("Distance"))) ?: 0.0
                // A Garmin az úszás távját méterben, minden mást kilométerben ad.
                Workout(
                    start.toEpochMilli(), sport,
                    if (sport == Sport.SWIM) distance else distance * 1000,
                    duration(cell("Time")!!)!!,
                    number(cell("Avg HR"))?.roundToInt(),
                    number(cell("Total Ascent")),
                    name = cell("Title"),
                )
            }
        }.getOrNull()
    }
}
