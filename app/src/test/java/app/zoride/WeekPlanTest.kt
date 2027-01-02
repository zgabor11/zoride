package app.zoride

import app.zoride.garmin.Night
import app.zoride.model.PlanDay
import app.zoride.model.PlanEffort
import app.zoride.model.Sport
import app.zoride.model.WeekPlan
import app.zoride.model.Workout
import app.zoride.model.date
import app.zoride.model.eased
import app.zoride.model.fatigue
import app.zoride.model.monday
import app.zoride.model.weekPlan
import java.time.LocalDate
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WeekPlanTest {
    private val today = LocalDate.of(2026, 12, 31)
    private fun ride(date: LocalDate, minutes: Long) =
        Workout(date.atTime(10, 0).toInstant(ZoneOffset.UTC).toEpochMilli(), Sport.BIKE, 20_000.0, minutes * 60, 130, 200.0)

    @Test
    fun planFollowsTheUsualDaysAndVolume() {
        // Négy héten át kedd, csütörtök, szombat, egyenként 60 perc.
        val list = (1L..4L).flatMap { w -> listOf(1L, 3L, 5L).map { ride(monday(today).minusWeeks(w).plusDays(it), 60) } }
        val plan = weekPlan(list, today, ZoneOffset.UTC)
        assertEquals(listOf(2, 4, 6), plan.days.map { it.date.dayOfWeek.value })
        assertEquals(listOf(PlanEffort.HARD, PlanEffort.EASY, PlanEffort.LONG), plan.days.map { it.effort })
        assertEquals(180, plan.usualMinutes)
        assertTrue(plan.days.sumOf { it.minutes } in 185..215)
    }

    @Test
    fun withoutRecentDataItStartsGently() {
        val plan = weekPlan(emptyList(), today, ZoneOffset.UTC)
        assertEquals(2, plan.days.size)
        assertTrue(plan.days.all { it.effort == PlanEffort.EASY && it.minutes == 30 })
    }

    @Test
    fun shortSleepEasesOnlyTodayAndTomorrow() {
        val nights = listOf(Night("2026-12-31", 5 * 3600, 0, 0, 0))
        assertEquals(300, fatigue(emptyList(), nights, today)!!.sleepMinutes)
        assertEquals(null, fatigue(emptyList(), nights, today.plusDays(5)))
        val day = { date: LocalDate -> PlanDay(date, PlanEffort.HARD, 60, Sport.BIKE, false) }
        val eased = WeekPlan(listOf(day(today), day(today.plusDays(2))), false, 120).eased(today)
        assertEquals(listOf(PlanEffort.EASY, PlanEffort.HARD), eased.days.map { it.effort })
        assertEquals(listOf(50, 60), eased.days.map { it.minutes })
    }
}
