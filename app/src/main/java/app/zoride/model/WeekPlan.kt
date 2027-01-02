package app.zoride.model

import app.zoride.garmin.Day
import app.zoride.garmin.Night
import app.zoride.ui.key
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.roundToInt

enum class PlanEffort { EASY, HARD, LONG }

data class PlanDay(val date: LocalDate, val effort: PlanEffort, val minutes: Int, val sport: Sport, val done: Boolean)

/** [recovery]: az előző hét jóval a szokásos fölött volt, ezért könnyebb hét jön. */
data class WeekPlan(val days: List<PlanDay>, val recovery: Boolean, val usualMinutes: Int)

/**
 * A folyó hét terve a hétfő előtti aktivitásokból, így hét közben nem változik:
 * az utolsó 4 hét átlaga +10% (terhelt hét után -30%), a megszokott napokra elosztva.
 */
fun weekPlan(list: List<Workout>, today: LocalDate, zone: ZoneId): WeekPlan {
    val start = monday(today)
    fun since(weeks: Long) = list.filter { it.date(zone) >= start.minusWeeks(weeks) && it.date(zone) < start }
    val month = since(4)
    val usual = (month.sumOf { it.seconds } / 60 / 4).toInt()
    val last = (since(1).sumOf { it.seconds } / 60).toInt()
    val recovery = usual > 0 && last > usual * 1.3
    val count = if (usual == 0) 2 else (month.map { it.date(zone) }.distinct().size / 4.0).roundToInt().coerceIn(2, 5)
    val total = if (usual == 0) 60.0 else usual * if (recovery) 0.7 else 1.1
    val history = since(12)
    val sport = history.groupBy { it.sport }.maxByOrNull { it.value.size }?.key ?: Sport.BIKE
    val often = history.map { it.date(zone) }.distinct().groupingBy { it.dayOfWeek }.eachCount()
    val preferred = listOf(DayOfWeek.SATURDAY, DayOfWeek.TUESDAY, DayOfWeek.THURSDAY, DayOfWeek.SUNDAY, DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY)
    val chosen = preferred.sortedByDescending { often[it] ?: 0 }.take(count).sorted()
    val long = chosen.lastOrNull { it >= DayOfWeek.SATURDAY } ?: chosen.last()
    // A kemény nap lehetőleg ne legyen a hosszú nap szomszédja.
    val hard = if (recovery || usual == 0 || count < 3) null else
        chosen.filter { it != long }.maxByOrNull { kotlin.math.abs(it.value - long.value) }
    val weights = chosen.map { if (it == long && usual > 0) 1.8 else 1.0 }
    val active = list.map { it.date(zone) }.toSet()
    val days = chosen.mapIndexed { i, day ->
        val date = start.plusDays((day.value - 1).toLong())
        val effort = when {
            day == hard -> PlanEffort.HARD
            day == long && usual > 0 -> PlanEffort.LONG
            else -> PlanEffort.EASY
        }
        val minutes = (total * weights[i] / weights.sum() / 5).roundToInt().coerceAtLeast(4) * 5
        PlanDay(date, effort, minutes, sport, date in active)
    }
    return WeekPlan(days, recovery, usual)
}

/** Mennyire fáradt most: rövid alvás az utóbbi éjszakákon, vagy a szokásosnál magasabb nyugalmi pulzus. */
data class Fatigue(val sleepMinutes: Int?, val restingUp: Int?)

fun fatigue(days: List<Day>, nights: List<Night>, today: LocalDate): Fatigue? {
    // Csak a friss mérés számít; a régi éjszaka nem mond semmit a mai napról.
    val recent = nights.filter { LocalDate.parse(it.date) >= today.minusDays(2) }
    val sleep = if (recent.isEmpty()) null else recent.sumOf { it.total } / recent.size / 60
    val rest = days.filter { it.rest != null }
    val up = rest.lastOrNull()?.takeIf { LocalDate.parse(it.date) >= today.minusDays(1) && rest.size >= 8 }
        ?.let { last -> last.rest!! - rest.dropLast(1).map { it.rest!! }.average().roundToInt() }
    val short = sleep?.takeIf { it < 6 * 60 }
    val raised = up?.takeIf { it >= 4 }
    return if (short == null && raised == null) null else Fatigue(short, raised)
}

/** Fáradtan a mai és holnapi, még el nem végzett edzés könnyű és 20%-kal rövidebb; a többi nap marad. */
fun WeekPlan.eased(today: LocalDate) = copy(
    days = days.map {
        if (it.done || it.date < today || it.date > today.plusDays(1)) it
        else it.copy(effort = PlanEffort.EASY, minutes = (it.minutes * 0.8 / 5).roundToInt().coerceAtLeast(4) * 5)
    },
)
