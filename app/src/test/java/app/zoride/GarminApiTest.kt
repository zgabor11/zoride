package app.zoride

import app.zoride.garmin.GarminApi
import app.zoride.model.Sport
import app.zoride.model.Workout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class GarminApiTest {
    @Test
    fun findsTheNewestValueAnywhereInTheAnswer() {
        val text = """[{"calendarDate":"2026-12-30","values":{"sleepTimeSeconds":25000}},
            {"calendarDate":"2026-12-29","values":{"sleepTimeSeconds":20000}}]"""
        assertEquals(25000.0, GarminApi.latest(text, "sleepTimeSeconds")!!, 0.0)
        assertNull(GarminApi.latest(text, "lastNightAvg"))
        assertNull(GarminApi.latest("nem json", "weight"))
    }

    @Test
    fun titlesFillOnlyUnnamedWorkouts() {
        val titles = GarminApi.parseTitles("""[{"activityName":"Hegyi kör","startTimeGMT":"2026-12-30 12:00:00"}]""")
        val start = titles.keys.single()
        val list = listOf(Workout(start + 60_000, Sport.BIKE, 1.0, 1, null, null), Workout(start, Sport.BIKE, 1.0, 1, null, null, name = "Saját"))
        assertEquals(listOf("Hegyi kör", "Saját"), GarminApi.named(list, titles).map { it.name })
    }
}
