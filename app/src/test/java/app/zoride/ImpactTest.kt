package app.zoride

import app.zoride.data.parseFit
import app.zoride.model.Sport
import app.zoride.model.Workout
import app.zoride.model.merge
import app.zoride.model.parseCsv
import app.zoride.record.Point
import app.zoride.record.Track
import org.junit.Assert.assertEquals
import org.junit.Test

class ImpactTest {
    @Test
    fun impactSurvivesSavingAndTheRecordingLog() {
        val track = Track(Sport.BIKE, 1_700_000_000_000L)
        listOf(1.2f, 4.5f, 2.0f).forEachIndexed { i, g ->
            track.add(Point(track.start + (i + 1) * 1000L, 47.0 + i * 0.0001, 19.0, 200.0, 5f, 3f, impact = g))
        }
        assertEquals(4.5f, track.maxImpact)
        val detail = parseFit(track.toFit(track.start + 4000))!!
        assertEquals(listOf(1.2f, 4.5f, 2.0f), detail.samples.map { it.impact })
        val lines = listOf("BIKE ${track.start}") + track.points.map { Track.line(it) }
        assertEquals(4.5f, Track.restore(lines)!!.first.maxImpact)
    }
}

class NameTest {
    @Test
    fun csvTitleFillsTheNameOfAnExistingActivity() {
        val csv = "Activity Type,Date,Title,Distance,Time,Avg HR,Total Ascent\nCycling,2026-12-01 10:00:00,Etyek loop,28.5,01:30:00,130,250\n"
        val imported = parseCsv(csv, java.time.ZoneId.of("UTC"))
        val own = Workout(imported.single().start, Sport.BIKE, 28_400.0, 5400, 130, 250.0)
        assertEquals("Etyek loop", merge(listOf(own), imported).single().name)
    }

    @Test
    fun excelSavedListIsReadToo() {
        val zone = java.time.ZoneId.of("UTC")
        val header = listOf("Activity Type", "Date", "Title", "Distance", "Time")
        val row = listOf("Cycling", "23/12/2026 13:59", "Etyek Cycling", "45,79", "01:43:44")
        listOf(";", "\t").forEach { separator ->
            val parsed = parseCsv(header.joinToString(separator) + "\n" + row.joinToString(separator) + "\n", zone).single()
            assertEquals("Etyek Cycling", parsed.name)
            assertEquals(45_790.0, parsed.meters, 0.1)
            assertEquals(java.time.Instant.parse("2026-12-23T13:59:00Z").toEpochMilli(), parsed.start)
        }
    }

    @Test
    fun restartedWatchRecordingIsMergedByOverlap() {
        val phone = Workout(0L, Sport.BIKE, 44_500.0, 8400, 146, 800.0)
        val watch = Workout(600_000L, Sport.BIKE, 42_200.0, 7880, 146, 793.0)
        val next = Workout(9_000_000L, Sport.BIKE, 5_000.0, 900, null, null)
        assertEquals(listOf(next, phone), merge(emptyList(), listOf(next, watch, phone)))
    }

    @Test
    fun longerRecordingWinsOverTheCrashedShortOne() {
        val short = Workout(1_000_000L, Sport.BIKE, 2_400.0, 469, 120, null)
        val long = Workout(998_000L, Sport.BIKE, 45_480.0, 9400, null, null)
        val merged = merge(listOf(short), listOf(long)).single()
        assertEquals(45_480.0, merged.meters, 0.1)
        assertEquals(120, merged.heartRate)
        assertEquals(45_480.0, merge(listOf(long), listOf(short)).single().meters, 0.1)
    }
}
