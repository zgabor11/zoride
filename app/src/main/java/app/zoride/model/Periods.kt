package app.zoride.model

import app.zoride.map.Map
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters
import kotlin.math.roundToInt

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
