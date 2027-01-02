package app.zoride

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import app.zoride.ui.charts.chartGestures
import app.zoride.ui.detail.chart
import app.zoride.ui.key
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class GestureTest {
    @get:Rule
    val rule = createComposeRule()

    private var zoomX = 1f
    private var zoomY = 1f
    private var dragged = 0f
    private var taps = 0

    private fun chart() {
        rule.setContent {
            Box(
                Modifier.size(300.dp).testTag("chart").chartGestures(
                    key = 1,
                    verticalDrag = false,
                    onPinch = { fx, fy, _, _, _, _ -> zoomX *= fx; zoomY *= fy },
                    onDrag = { dx, _, _ -> dragged += dx },
                    onTap = { taps++ },
                )
            )
        }
    }

    private fun pinch(a: Offset, b: Offset, move: Offset) {
        rule.onNodeWithTag("chart").performTouchInput {
            down(0, center + a)
            down(1, center + b)
            repeat(5) {
                moveBy(0, -move)
                moveBy(1, move)
            }
            up(0)
            up(1)
        }
    }

    @Test
    fun horizontalPinchZoomsOnlyX() {
        chart()
        pinch(Offset(-100f, 0f), Offset(100f, 0f), Offset(20f, 0f))
        assertTrue(zoomX > 1.5f)
        assertEquals(1f, zoomY, 0.001f)
    }

    @Test
    fun verticalPinchZoomsOnlyY() {
        chart()
        pinch(Offset(0f, -100f), Offset(0f, 100f), Offset(0f, 20f))
        assertTrue(zoomY > 1.5f)
        assertEquals(1f, zoomX, 0.001f)
    }

    @Test
    fun oneFingerDragsSidewaysAndTaps() {
        chart()
        rule.onNodeWithTag("chart").performTouchInput { swipeRight() }
        rule.onNodeWithTag("chart").performTouchInput { click() }
        assertTrue(dragged > 0.5f)
        assertEquals(1, taps)
    }

    @Test
    fun verticalSwipeIsLeftForScrolling() {
        chart()
        rule.onNodeWithTag("chart").performTouchInput { swipeUp() }
        assertEquals(0f, dragged, 0.001f)
        assertEquals(0, taps)
    }
}
