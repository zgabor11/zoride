package app.zoride

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import app.zoride.data.Detail
import app.zoride.data.Health
import app.zoride.data.Lap
import app.zoride.data.Sample
import app.zoride.map.LocalTiles
import app.zoride.model.Lang
import app.zoride.model.Sport
import app.zoride.model.Workout
import app.zoride.record.Point
import app.zoride.record.Track
import app.zoride.ui.Accent
import app.zoride.ui.Actions
import app.zoride.ui.AppTheme
import app.zoride.ui.LocalStars
import app.zoride.ui.SettingsScreen
import app.zoride.ui.SettingsState
import app.zoride.ui.Shell
import app.zoride.ui.Stars
import app.zoride.ui.Tab
import app.zoride.ui.charts.FullChart
import app.zoride.ui.detail.DetailScreen
import app.zoride.ui.home.HomeScreen
import app.zoride.ui.home.StatsScreen
import app.zoride.ui.key
import app.zoride.ui.record.RecordScreen
import com.github.takahirom.roborazzi.captureRoboImage
import java.time.LocalDate
import java.time.ZoneOffset
import kotlin.math.cos
import kotlin.math.sin
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Mintaadatos képernyőképek a kinézet ellenőrzéséhez (build/screenshots). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w400dp-h1300dp-420dpi")
class ScreenshotTest {
    @get:Rule
    val rule = createComposeRule()

    private val today = LocalDate.of(2026, 12, 29)
    private val zone = ZoneOffset.UTC

    private val workouts = (0 until 150).map { i ->
        val sport = listOf(Sport.RUN, Sport.BIKE, Sport.RUN, Sport.SWIM, Sport.WALK)[i % 5]
        val meters = when (sport) {
            Sport.BIKE -> 28_000.0 + i % 7 * 3_000
            Sport.SWIM -> 1_500.0 + i % 3 * 300
            else -> 6_000.0 + i % 6 * 1_200
        }
        val day = today.minusDays(6 + if (i < 40) i * 2L else 80 + (i - 40) * 9L)
        Workout(day.atTime(7, 0).toInstant(zone).toEpochMilli(), sport, meters, (meters / 3).toLong(), 138 + i % 20, 40.0 + i % 9 * 25)
    }

    @Test
    fun dashboard() {
        val starred = Stars(setOf(workouts.first().key)) {}
        rule.setContent { androidx.compose.runtime.CompositionLocalProvider(LocalStars provides starred) { AppTheme { Shell(Tab.HOME, {}, false) { HomeScreen(workouts, today, zone, Actions({}, {}, {}, {})) } } } }
        rule.onRoot().captureRoboImage("build/screenshots/dashboard.png")
    }

    @Test
    fun expandedCards() {
        rule.setContent { AppTheme { Shell(Tab.HOME, {}, false) { HomeScreen(workouts, today, zone, Actions({}, {}, {}, {})) } } }
        rule.onNodeWithText("UTOLSÓ 30 NAP").performClick()
        rule.onRoot().captureRoboImage("build/screenshots/expanded.png")
    }

    @Test
    fun fullChart() {
        val values = (0 until 900).map { 140f + 25 * sin(it / 40f) + 6 * sin(it / 7f) }
        rule.setContent {
            AppTheme { FullChart("Pulzus", values, Accent, values.indices.map { it.toFloat() * 2 }, { "%.0f bpm".format(it) }) {} }
        }
        rule.onNodeWithText("↔ +").performClick()
        rule.onRoot().captureRoboImage("build/screenshots/fullchart.png")
    }

    @Test
    fun otherTabsInEnglish() {
        Lang.en = true
        try {
            rule.setContent { AppTheme { Shell(Tab.SETTINGS, {}, true) { SettingsScreen(SettingsState(), Actions({}, {}, {}, {})) } } }
            rule.onRoot().captureRoboImage("build/screenshots/settings-en.png")
        } finally {
            Lang.en = false
        }
    }

    @Test
    fun loadEstimate() {
        rule.setContent { AppTheme { Shell(Tab.STATS, {}, false) { StatsScreen(workouts, today, zone, Health(restingHeartRate = 54, sleepMinutes = 432, stepsToday = 6512), Actions({}, {}, {}, {})) } } }
        rule.onNode(androidx.compose.ui.test.hasScrollToNodeAction())
            .performScrollToNode(androidx.compose.ui.test.hasText("nem HRV", substring = true))
        rule.onRoot().captureRoboImage("build/screenshots/load.png")
    }

    @Test
    fun recording() {
        val track = Track(Sport.BIKE, 0L)
        for (i in 0..300) track.add(Point(i * 1000L, 47.5 + i * 0.00006, 19.0 + 0.004 * sin(i / 30f), 100.0 + i / 10.0, 5f, 7f, 142))
        rule.setContent {
            androidx.compose.runtime.CompositionLocalProvider(LocalTiles provides false) {
                AppTheme { RecordScreen(track, 301_000L, {}, {}, {}) }
            }
        }
        rule.onRoot().captureRoboImage("build/screenshots/recording.png")
    }

    @Test
    fun detail() {
        val samples = (0 until 600).map { i ->
            val a = i / 600.0 * 6.28
            Sample(
                140f + 20 * sin(a * 3).toFloat(), 3f + 0.5f * cos(a * 5).toFloat(), 150f + 40 * sin(a).toFloat(),
                84f + 3 * sin(a * 7).toFloat(), 47.5 + 0.01 * sin(a), 19.05 + 0.018 * cos(a) + 0.003 * cos(a * 3),
            )
        }
        val laps = (0 until 6).map { Lap(1000.0, 300L + it * 7 % 40, 140 + it) }
        val detail = Detail(workouts[0], listOf("avg heart rate" to "148 bpm"), laps, samples)
        rule.setContent { androidx.compose.runtime.CompositionLocalProvider(LocalTiles provides false) { AppTheme { DetailScreen(workouts[0], detail, false, zone) {} } } }
        rule.onRoot().captureRoboImage("build/screenshots/detail.png")
    }
}
