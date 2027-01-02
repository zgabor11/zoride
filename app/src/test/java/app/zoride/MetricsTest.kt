package app.zoride

import app.zoride.data.Detail
import app.zoride.data.Sample
import app.zoride.data.parseFit
import app.zoride.model.Advice
import app.zoride.model.Bike
import app.zoride.model.Mark
import app.zoride.model.PEAK_SECONDS
import app.zoride.model.Sport
import app.zoride.model.Workout
import app.zoride.model.activitySections
import app.zoride.model.bestEfforts
import app.zoride.model.biggestClimb
import app.zoride.model.calories
import app.zoride.model.grade
import app.zoride.model.gradeCurve
import app.zoride.model.isDeleted
import app.zoride.model.km
import app.zoride.model.locale
import app.zoride.model.normalizedPower
import app.zoride.model.peakPowers
import app.zoride.model.power
import app.zoride.model.powerPerSecond
import app.zoride.model.recommend
import app.zoride.model.runningAverage
import app.zoride.model.splits
import app.zoride.model.sports
import app.zoride.model.vo2max
import app.zoride.model.vo2maxCurve
import app.zoride.model.withEstimatedPower
import app.zoride.record.AutoPause
import app.zoride.record.Crank
import app.zoride.record.Point
import app.zoride.record.Track
import app.zoride.record.parseHeart
import app.zoride.ui.charts.RouteLine
import app.zoride.ui.charts.overDistance
import app.zoride.ui.detail.lapRows
import app.zoride.ui.detail.marks
import app.zoride.ui.detail.title
import app.zoride.watch.parseWatch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MetricsTest {
    // 10 m/s egyenletesen, 2% emelkedőn, másodpercenként.
    private val marks = (0..250).map { Mark(it.toFloat(), it * 10.0, 100 + it * 0.2) }

    @Test
    fun splitsPerKilometreWithTheRest() {
        val list = splits(marks)
        assertEquals(3, list.size)
        assertEquals(100f, list[0].seconds, 0.01f)
        assertEquals(36f, list[1].speed, 0.01f)
        assertEquals(20.0, list[1].climb!!, 0.3)
        assertEquals(0.5, list[2].km, 0.001)
    }

    @Test
    fun splitsAveragePower() {
        val list = splits(marks.map { it.copy(power = if (it.meters <= 1000) 150.0 else 210.0) })
        assertEquals(150, list[0].power)
        assertEquals(210, list[1].power)
    }

    @Test
    fun vo2maxNeedsEffortAndTime() {
        // 3 m/s futás 150-es pulzussal: 39,5 ml/kg/perc igény a tartalék 72%-án.
        assertEquals(53.5, vo2max(Sport.RUN, 5400.0, 1800, 150, null, 75, 185, 60)!!, 0.1)
        assertNull(vo2max(Sport.RUN, 900.0, 300, 150, null, 75, 185, 60))
        assertNull(vo2max(Sport.BIKE, 10_000.0, 1800, 150, null, 75, 185, 60))
        assertNull(vo2max(Sport.RUN, 5400.0, 1800, 90, null, 75, 185, 60))
    }

    @Test
    fun autoPauseStopsAndResumesButKeepsManualPause() {
        val auto = AutoPause()
        assertEquals(listOf(false, false, false, true), (1..4).map { auto.step(1.0, 3, false) })
        assertEquals(listOf(false, true), (1..2).map { auto.step(8.0, 3, true) })
        assertEquals(false, auto.step(8.0, 3, true))
        assertEquals(false, (1..9).any { auto.step(1.0, 0, false) })
    }

    @Test
    fun everyActivityHasTheSameRows() {
        val bare = activitySections(Workout(0, Sport.RUN, 5000.0, 1500, null, null), null, 75)
        val full = activitySections(
            Workout(0, Sport.RUN, 20_000.0, 3600, 140, 200.0), Detail(Workout(0, Sport.RUN, 20_000.0, 3600, 140, 200.0), emptyList(), emptyList(), emptyList()), 75,
        )
        assertEquals(bare.map { s -> s.title to s.rows.map { it.first } }, full.map { s -> s.title to s.rows.map { it.first } })
    }

    @Test
    fun bestEffortFindsTheFastestKilometre() {
        // 1 km 5 m/s-mal, majd 1 km 10 m/s-mal, 100 méterenként mérve.
        val track = (0..20).map { Mark(if (it <= 10) it * 20f else 200f + (it - 10) * 10f, it * 100.0, null) }
        val efforts = bestEfforts(track)
        assertEquals(listOf(400.0, 1000.0, 2000.0), efforts.map { it.meters })
        assertEquals(100f, efforts[1].seconds, 0.01f)
        assertEquals(36f, efforts[1].speed, 0.01f)
    }

    @Test
    fun biggestClimbIgnoresSmallDipsAndPicksTheLarger() {
        val heights = listOf(100.0, 110.0, 120.0, 130.0, 126.0, 140.0, 150.0, 160.0, 130.0, 100.0, 105.0, 115.0, 125.0, 130.0, 130.0)
        // Sűrűn mérve, a pontok között egyenletesen.
        val dense = heights.zipWithNext().flatMap { (a, b) -> (0 until 20).map { a + (b - a) * it / 20 } }
        val climb = biggestClimb(dense.mapIndexed { i, h -> Mark(i * 3f, i * 10.0, h) })!!
        assertEquals(60.0, climb.gain, 2.0)
        assertNull(biggestClimb((0..10).map { Mark(it * 60f, it * 200.0, 100.0) }))
    }

    @Test
    fun missingPowerIsEstimatedFromSpeedAndGrade() {
        // 5% emelkedő, 5 m/s, másodpercenként mérve.
        val samples = (0 until 60).map { Sample(null, 5f, 100f + it * 0.25f, null, null, null, it.toFloat(), distance = it * 5f) }
        assertEquals(5f, gradeCurve(samples)[30]!!, 0.01f)
        assertNull(gradeCurve(samples)[5])
        val ride = Detail(Workout(0, Sport.BIKE, 295.0, 60, null, null), emptyList(), emptyList(), samples)
        val type = Bike.type
        try {
            Bike.type = 1
            val detail = withEstimatedPower(ride, 75)
            assertTrue(detail.powerEstimated)
            assertTrue(detail.samples[30].power!! > 200f)
            // E-bike-on a motor része nem számít bele.
            Bike.type = 0
            assertTrue(withEstimatedPower(ride, 75).samples[30].power!! < detail.samples[30].power!!)
        } finally {
            Bike.type = type
        }
        assertEquals(listOf(100f, 150f), runningAverage(listOf(100f, 200f)))
    }

    @Test
    fun lapsFallBackToKilometres() {
        // 2,5 km 5 m/s-mal, másodpercenként mérve.
        val samples = (0..500).map { Sample(150f, 5f, 100f, null, null, null, it.toFloat(), distance = it * 5f) }
        val rows = lapRows(Detail(Workout(0, Sport.BIKE, 2500.0, 500, 150, null), emptyList(), emptyList(), samples))
        assertEquals(listOf(1000.0, 1000.0, 500.0), rows.map { it.meters })
        assertEquals(200f, rows[0].seconds, 0.1f)
        assertEquals(150, rows[0].maxHeart)
        assertEquals(0, rows[0].ascent)
    }

    @Test
    fun peakAndNormalizedPower() {
        // 10 perc 100 W, majd 10 perc 300 W.
        val samples = (0 until 1200).map { Sample(null, null, null, null, null, null, it.toFloat(), power = if (it < 600) 100f else 300f) }
        val watts = powerPerSecond(samples)
        val peaks = peakPowers(watts)
        assertEquals(PEAK_SECONDS.indexOf(1200) + 1, peaks.size)
        assertEquals(300, peaks[PEAK_SECONDS.indexOf(600)])
        assertEquals(200, peaks[PEAK_SECONDS.indexOf(1200)])
        assertTrue(normalizedPower(watts)!! in 245..255)
        assertNull(normalizedPower(FloatArray(100)))
    }

    @Test
    fun cyclingVo2maxUsesComputedPowerAndMatchesTheCurve() {
        val samples = (0..600).map { Sample(150f, 5f, 100f, null, null, null, it.toFloat(), distance = it * 5f, power = 200f) }
        val detail = Detail(Workout(0, Sport.BIKE, 3000.0, 600, 150, null), emptyList(), emptyList(), samples)
        val shown = activitySections(detail.workout, detail, 75).flatMap { it.rows }.filterIsInstance<Triple<*, *, *>>()
            .first { (it.first as String).startsWith("VO") }.second
        assertEquals("%.1f".format(locale, vo2maxCurve(Sport.BIKE, samples, 75).last().first), shown)
    }

    @Test
    fun trailAndOwnRecordingsAffectPower() {
        val trail = power(Sport.BIKE, 5f, 0.0, 75)!!
        Bike.surface = 0
        assertTrue(power(Sport.BIKE, 5f, 0.0, 75)!! < trail / 2)
        Bike.surface = 2
        val start = 1_790_000_000_000L
        val track = Track(Sport.BIKE, start)
        for (i in 0..60) track.add(Point(start + i * 1000L, 47.5 + i * 0.00006, 19.0, 100.0, 5f, 6f))
        assertTrue(parseFit(track.toFit(start + 61_000L))!!.measured.isEmpty())
    }

    @Test
    fun deletedImportStaysHidden() {
        val w = Workout(1_000_000, Sport.BIKE, 100.0, 60, null, null)
        assertTrue(isDeleted(w.copy(start = 1_060_000), setOf("1000000_BIKE")))
        assertTrue(!isDeleted(w.copy(sport = Sport.RUN), setOf("1000000_BIKE")))
        assertTrue(!isDeleted(w.copy(start = 2_000_000), setOf("1000000_BIKE")))
    }

    @Test
    fun chartsSpreadOverDistance() {
        // 10 mp alatt 0..90 m, majd 10 mp állás.
        val samples = (0 until 20).map { Sample(null, null, null, null, null, null, it.toFloat(), distance = minOf(it, 9) * 10f) }
        val route = RouteLine.of(samples)!!
        val (values, meters) = overDistance(samples.map { it.time!! + 1 }, samples.map { it.time!! }, route)
        assertEquals(90f, meters.last(), 0.01f)
        assertEquals(1f, values.first(), 0.01f)
        // Az állás mintái mind az utolsó távközbe esnek.
        assertEquals(20f, values.size.toFloat(), 0.01f)
        assertTrue(values.last() > 10f)
    }

    @Test
    fun gradeNeedsFiftyMetres() {
        assertEquals(2.0, grade(marks)!!, 0.001)
        assertNull(grade(marks.take(4)))
    }

    @Test
    fun powerRisesUphillAndCarBurnsNothing() {
        // Országúti gép aszfalton.
        Bike.surface = 0
        Bike.weight = 12
        val flat = power(Sport.BIKE, 7f, 0.0, 75)!!
        assertTrue(flat in 100.0..160.0)
        assertTrue(power(Sport.BIKE, 7f, 5.0, 75)!! > flat * 2)
        assertNull(power(Sport.CAR, 20f, 0.0, 75))
        assertEquals(0.0, calories(Sport.CAR, 20f, null, 75, 600f), 0.001)
        Bike.surface = 2
        Bike.weight = 23
    }

    @Test
    fun bluetoothMessagesAreDecoded() {
        val (bpm, rr) = parseHeart(byteArrayOf(0x10, 72, 0x00, 0x04))!!
        assertEquals(72, bpm)
        assertEquals(listOf(1f), rr)
        val crank = Crank()
        assertNull(crank.rpm(byteArrayOf(2, 10, 0, 0, 0)))
        // Egy fordulat 1024 tick, azaz 1 mp alatt: 60 /perc.
        assertEquals(60, crank.rpm(byteArrayOf(2, 11, 0, 0, 4)))
    }

    @Test
    fun recommendationFollowsRecentLoad() {
        val zone = java.time.ZoneId.of("UTC")
        val today = java.time.LocalDate.of(2026, 12, 29)
        fun ride(ago: Long) = Workout(
            today.minusDays(ago).atStartOfDay(zone).toInstant().toEpochMilli(), Sport.BIKE, 20_000.0, 3600, 140, null,
        )
        fun advice(vararg ago: Long) = recommend(ago.map { ride(it) }, today, zone, 185)!!.advice
        assertEquals(Advice.RESTART, advice(20, 27))
        assertEquals(Advice.REST, advice(1, 2, 3, 4))
        assertEquals(Advice.EASY, advice(1, 2, 8, 9, 15, 16, 22, 23, 29, 30, 36, 37, 43, 44))
        assertEquals(Advice.HARD, advice(4, 11, 18, 25, 32, 39, 46))
        assertNull(recommend(emptyList(), today, zone, 185))
    }

    @Test
    fun watchMessagesMayMissValues() {
        val data = parseWatch(mapOf("rec" to 1, "hr" to 141, "time" to 65_000, "dist" to 1234.5f), 100L)
        assertTrue(data.recording)
        assertEquals(141, data.heartRate)
        assertEquals(65L, data.seconds)
        assertEquals(1234.5, data.meters!!, 0.01)
        assertNull(data.speed)
    }

    @Test
    fun carTripsStayOutOfSportTotals() {
        val trip = Workout(0L, Sport.CAR, 50_000.0, 3600, null, null)
        assertTrue(listOf(trip).sports.isEmpty())
    }

    @Test
    fun recordedSensorDataReachesTheFit() {
        // A FIT 1989 előtti időt nem tud tárolni.
        val start = 1_790_000_000_000L
        val track = Track(Sport.BIKE, start, 75)
        for (i in 0..60) track.add(Point(start + i * 1000L, 47.5 + i * 0.0001, 19.0, 100.0, 5f, 11f, 140, 85))
        track.temperature = 21.0
        repeat(40) { track.rr.add(if (it % 2 == 0) 1.0f else 1.05f) }
        val detail = parseFit(track.toFit(start + 60_000L))!!
        assertEquals(140, detail.workout.heartRate)
        assertEquals(50.0, detail.workout.hrv!!, 1.0)
        assertEquals(85f, detail.samples.last().cadence!!, 0.1f)
        assertTrue(detail.series.any { it.title == "Teljesítmény" })
        assertTrue(detail.fields.any { it.first == "total calories" })
    }
}
