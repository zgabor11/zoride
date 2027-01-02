package app.zoride

import app.zoride.data.sameRecording
import app.zoride.map.fitZoom
import app.zoride.map.project
import app.zoride.model.Advice
import app.zoride.model.Sport
import app.zoride.model.Workout
import app.zoride.model.hrvStatus
import app.zoride.model.load
import app.zoride.model.loadRatio
import app.zoride.model.merge
import app.zoride.model.metersPerBeat
import app.zoride.model.parseCsv
import app.zoride.model.recommend
import app.zoride.model.riderPower
import app.zoride.model.rmssd
import app.zoride.model.weekly
import app.zoride.model.yearly
import app.zoride.watch.watchSummary
import java.time.LocalDate
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Test

class WorkoutsTest {
    private val zone = ZoneOffset.UTC

    @Test
    fun garminCsv() {
        val csv = "Activity Type,Date,Title,Distance,Time,Avg HR,Total Ascent\n" +
            "Running,2026-12-28 07:00:00,\"Reggeli, laza\",10.50,00:55:30,148,\"1,020\"\n" +
            "Pool Swimming,2026-12-27 18:00:00,Uszoda,\"1,500\",00:40:00,--,--\n"
        val (run, swim) = parseCsv(csv, zone)
        assertEquals(10_500.0, run.meters, 0.01)
        assertEquals(3330L, run.seconds)
        assertEquals(148, run.heartRate)
        assertEquals(1020.0, run.ascent!!, 0.01)
        assertEquals(1500.0, swim.meters, 0.01)
        assertEquals(null, swim.heartRate)
    }

    @Test
    fun stravaCsvUsesPreciseColumns() {
        val csv = "Activity ID,Activity Date,Activity Type,Elapsed Time,Distance,Elapsed Time,Moving Time,Distance\n" +
            "1,\"Dec 28, 2026, 6:00:00 AM\",Ride,3700,30.1,3700.0,3600.0,30123.4\n"
        val ride = parseCsv(csv, zone).single()
        assertEquals(Sport.BIKE, ride.sport)
        assertEquals(30123.4, ride.meters, 0.01)
        assertEquals(3600L, ride.seconds)
    }

    @Test
    fun backToBackSessionsAreDifferentRecordings() {
        val first = Workout(1_000_000, Sport.RUN, 1000.0, 240, null, null)
        val next = first.copy(start = first.start + 270_000)
        org.junit.Assert.assertFalse(sameRecording(first, next))
        org.junit.Assert.assertFalse(sameRecording(first, first.copy(start = first.start + 60_000, meters = 5000.0)))
        org.junit.Assert.assertTrue(sameRecording(first, first.copy(start = first.start + 60_000, meters = 1050.0, sport = Sport.WALK)))
    }

    @Test
    fun assistLeavesOnlyTheRidersShare() {
        // Eco 50%: 150 W-ból 100 a kerékpárosé; Turbo 300%: a negyede.
        org.junit.Assert.assertEquals(100.0, riderPower(150.0, 5f, 1), 0.1)
        org.junit.Assert.assertEquals(100.0, riderPower(400.0, 5f, 4), 0.1)
        // Csúcsnyomaték fölött a motor nem ad többet.
        org.junit.Assert.assertEquals(350.0, riderPower(500.0, 5f, 1), 0.1)
        // Korlát nélkül nagy sebességnél is rásegít; korláttal 27 km/h fölött nem.
        org.junit.Assert.assertEquals(50.0, riderPower(200.0, 12f, 4, limit = false), 0.1)
        org.junit.Assert.assertEquals(200.0 + 8 + 0.6 * 43.2, riderPower(200.0, 12f, 4, limit = true), 0.1)
        org.junit.Assert.assertEquals(200.0 + 8 + 0.6 * 28.8, riderPower(200.0, 8f, 0), 0.1)
        org.junit.Assert.assertEquals(0.0, riderPower(0.0, 5f, 3), 0.0)
    }

    @Test
    fun mergeDropsDuplicates() {
        val a = Workout(1_000_000, Sport.RUN, 5000.0, 1800, null, null)
        val b = a.copy(start = a.start + 60_000, heartRate = 150)
        assertEquals(listOf(a.copy(heartRate = 150)), merge(listOf(a), listOf(b)))
    }

    @Test
    fun yearlyUntilDayLeavesOutLaterWorkouts() {
        fun at(y: Int, m: Int) = Workout(
            LocalDate.of(y, m, 1).atStartOfDay().toInstant(zone).toEpochMilli(), Sport.RUN, 1000.0, 600, null, null,
        )
        val list = listOf(at(2026, 2), at(2025, 2), at(2025, 11))
        assertEquals(listOf(1, 1), yearly(list, zone, LocalDate.of(2026, 3, 1)).values.map { it.count })
        assertEquals(2, yearly(list, zone).getValue(2025).count)
    }

    @Test
    fun watchShowsLast30DaysInAnEmptyWeek() {
        val today = LocalDate.of(2026, 12, 29)
        val w = Workout(
            today.minusDays(6).atStartOfDay().toInstant(zone).toEpochMilli(), Sport.BIKE, 20_000.0, 3600, null, null,
        )
        val quiet = watchSummary(listOf(w), today, zone)
        assertEquals("Last 30 days", quiet["title"])
        assertEquals(20.0f, quiet["km"])
        assertEquals("This week", watchSummary(listOf(w), today.minusDays(6), zone)["title"])
    }

    @Test
    fun rmssdSkipsArtefactsAndNeedsEnoughBeats() {
        val beats = List(40) { if (it % 2 == 0) 1.00f else 1.05f }
        assertEquals(50.0, rmssd(beats)!!, 0.5)
        assertEquals(50.0, rmssd(beats + 3f + beats)!!, 0.5)
        assertEquals(null, rmssd(beats.take(10)))
    }

    @Test
    fun mapProjectionAndZoom() {
        assertEquals(128.0, project(0.0, 0.0).first, 1e-9)
        assertEquals(128.0, project(0.0, 0.0).second, 1e-9)
        assertEquals(2, fitZoom(100.0, 100.0, 400.0, 500.0))
        assertEquals(17, fitZoom(0.0, 0.0, 400.0, 400.0))
    }

    @Test
    fun loadEstimateComparesTheLastWeekWithTheUsual() {
        val zone = java.time.ZoneId.of("UTC")
        val today = java.time.LocalDate.of(2026, 12, 29)
        fun ride(daysAgo: Long) = Workout(
            today.minusDays(daysAgo).atStartOfDay(zone).toInstant().toEpochMilli(), Sport.BIKE, 20_000.0, 3600, 148, null,
        )
        assertEquals(64.0, load(ride(0), 185), 0.01)
        val steady = (0..6).map { ride(it * 7L) }
        assertEquals(1.0, loadRatio(steady, today, zone, 185)!!, 0.001)
        assertEquals(null, loadRatio(listOf(ride(1)), today, zone, 185))
        assertEquals(2.25, metersPerBeat(ride(0))!!, 0.01)
    }

    @Test
    fun freshHrvDecidesTheAdvice() {
        val day = LocalDate.of(2026, 12, 29)
        fun at(ago: Long) = day.minusDays(ago).atStartOfDay().toInstant(zone).toEpochMilli() + 3_600_000
        fun rest(ago: Long, hrv: Double) = Workout(at(ago), Sport.OTHER, 0.0, 180, null, null, hrv)
        val rides = (1..3).map { Workout(at(it * 3L), Sport.BIKE, 20000.0, 3600, 140, null) }
        val history = rides + listOf(rest(2, 60.0), rest(4, 60.0), rest(6, 60.0))
        assertEquals(null, hrvStatus(history, day, zone))
        val low = recommend(history + rest(0, 45.0), day, zone, 185)!!
        assertEquals(75, low.hrv!!.percent)
        assertEquals(Advice.REST, low.advice)
        // A mai mérés nem számít aktivitásnak, ezért jó érték mellett nem pihenést javasol.
        assertEquals(Advice.HARD, recommend(history + rest(0, 70.0), day, zone, 185)!!.advice)
    }

    @Test
    fun weeklyPutsCurrentWeekLast() {
        val day = LocalDate.of(2026, 12, 29)
        val w = Workout(day.atStartOfDay().toInstant(zone).toEpochMilli(), Sport.RUN, 5000.0, 1800, null, null)
        val weeks = weekly(listOf(w), day, zone, 4)
        assertEquals(listOf(0, 0, 0, 1), weeks.map { it.count })
    }
}
