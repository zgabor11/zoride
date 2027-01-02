package app.zoride

import app.zoride.data.parseFit
import app.zoride.model.Sport
import app.zoride.record.Point
import app.zoride.record.Track
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class TrackTest {
    @org.junit.Test
    fun stepsSkipPauses() {
        val track = Track(Sport.WALK, 1_700_000_000_000L)
        track.addSteps(10)
        track.pause(1_700_000_001_000L)
        track.addSteps(5)
        track.resume(1_700_000_002_000L)
        track.addSteps(3)
        org.junit.Assert.assertEquals(13, track.steps)
    }

    private val start = 1_790_000_000_000L

    // Észak felé haladunk, lépésenként kb. 11 méter, másodpercenként.
    private fun point(i: Int, second: Int = i, accuracy: Float = 5f) =
        Point(start + second * 1000L, 47.5 + i * 0.0001, 19.0, 100.0 + i, accuracy, 11f)

    @Test
    fun countsDistanceAscentAndIgnoresBadFixes() {
        val track = Track(Sport.BIKE, start)
        for (i in 0..10) track.add(point(i))
        track.add(point(500, 11, accuracy = 80f))
        assertEquals(111.2, track.meters, 1.0)
        assertEquals(10.0, track.ascent, 0.1)
        assertEquals(11, track.points.size)
    }

    @Test
    fun standingStillAddsNothing() {
        val track = Track(Sport.RUN, start)
        for (i in 0..50) track.add(Point(start + i * 1000L, 47.5 + (i % 2) * 0.00001, 19.0, null, 8f, 0f))
        assertEquals(0.0, track.meters, 0.01)
    }

    @Test
    fun pauseCountsNeitherTimeNorDistance() {
        val track = Track(Sport.BIKE, start)
        track.add(point(0))
        track.add(point(1))
        track.pause(start + 2000)
        track.add(point(50, 30))
        track.resume(start + 62_000)
        track.add(point(100, 63))
        track.add(point(101, 64))
        assertEquals(22.2, track.meters, 0.5)
        assertEquals(10L, track.elapsed(start + 70_000))
    }

    @Test
    fun savedFitIsReadBack() {
        val track = Track(Sport.BIKE, start)
        for (i in 0..20) track.add(point(i))
        val detail = parseFit(track.toFit(start + 20_000))
        assertNotNull(detail)
        assertEquals(Sport.BIKE, detail!!.workout.sport)
        assertEquals(true, detail.recorded)
        assertEquals(track.meters, detail.workout.meters, 1.0)
        assertEquals(20L, detail.workout.seconds)
        assertEquals(21, detail.samples.size)
        assertEquals(47.5, detail.samples.first().lat!!, 0.0001)
    }

    @Test
    fun interruptedRecordingIsRestoredFromTheLog() {
        val track = Track(Sport.WALK, start)
        val lines = mutableListOf("WALK $start")
        for (i in 0..10) point(i).let { track.add(it); lines.add(Track.line(it)) }
        lines.add("P broken")
        val (restored, end) = Track.restore(lines)!!
        assertEquals(track.meters, restored.meters, 0.01)
        assertEquals(start + 10_000, end)
    }
}
