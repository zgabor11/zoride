package app.zoride

import app.zoride.ui.charts.Window
import org.junit.Assert.assertEquals
import org.junit.Test

class ZoomTest {
    @Test
    fun zoomKeepsTheFocusedPointInPlace() {
        val w = Window().zoom(2f, 0.25f, 0.1f)
        assertEquals(0.5f, w.size, 0.001f)
        assertEquals(0.25f, w.start + 0.25f * w.size, 0.001f)
    }

    @Test
    fun windowStaysInsideTheData() {
        val w = Window().zoom(4f, 1f, 0.1f)
        assertEquals(0.75f, w.pan(5f).start, 0.001f)
        assertEquals(0f, w.pan(-5f).start, 0.001f)
        assertEquals(Window(), w.zoom(0.01f, 0.5f, 0.1f))
        assertEquals(0.1f, Window().zoom(1000f, 0f, 0.1f).size, 0.001f)
    }
}
