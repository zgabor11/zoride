package app.zoride.ui.charts

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import app.zoride.ui.key
import kotlin.math.abs

/**
 * Egy tengely látható ablaka, 0..1 arányban a teljes tartományon belül.
 * [size] az ablak szélessége (1 = minden látszik), [start] a bal (alsó) széle.
 */
data class Window(val start: Float = 0f, val size: Float = 1f) {
    /** [factor] > 1 nagyít; a [focus] (0..1 az ablakon belül) pontja a helyén marad. */
    fun zoom(factor: Float, focus: Float, minSize: Float): Window {
        val next = (size / factor).coerceIn(minSize.coerceAtMost(1f), 1f)
        return Window(start + focus * (size - next), next).clamped()
    }

    /** [delta] az ablak szélességéhez viszonyított elmozdulás. */
    fun pan(delta: Float) = copy(start = start + delta * size).clamped()

    private fun clamped() = copy(start = start.coerceIn(0f, (1f - size).coerceAtLeast(0f)))
}

private enum class Mode { UNDECIDED, PINCH, DRAG, SCROLL }

/**
 * Két ujj: a vízszintes és a függőleges széthúzás külön nagyít. Egy ujj: húzás vagy koppintás.
 * Ha [verticalDrag] hamis, a függőleges húzás a lista görgetéséé marad.
 */
fun Modifier.chartGestures(
    key: Any?,
    verticalDrag: Boolean,
    onPinch: (factorX: Float, factorY: Float, focusX: Float, focusY: Float, panX: Float, panY: Float) -> Unit,
    onDrag: (dx: Float, dy: Float, x: Float) -> Unit,
    onTap: (x: Float) -> Unit,
    /** Két ujj elfordulása fokban, az óramutató járása szerint pozitív. */
    onTurn: (degrees: Float) -> Unit = {},
    onPress: (x: Float) -> Unit = {},
    onRelease: () -> Unit = {},
) = pointerInput(key, verticalDrag) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        var mode = Mode.UNDECIDED
        var last = down.position
        onPress((down.position.x / size.width).coerceIn(0f, 1f))
        // Akkor is lefut, ha a nagyítás miatt a figyelés újraindul.
        try {
        while (true) {
            val event = awaitPointerEvent()
            val pressed = event.changes.filter { it.pressed }
            if (pressed.isEmpty()) break
            if (pressed.size >= 2) {
                mode = Mode.PINCH
                val (a, b) = pressed
                fun factor(now: Float, before: Float) =
                    // Közel egy vonalban lévő ujjaknál az adott tengely nem változik.
                    if (abs(now) > 60f && abs(before) > 60f) abs(now) / abs(before) else 1f
                val before = a.previousPosition - b.previousPosition
                val now = a.position - b.position
                // Közel lévő ujjaknál a szög bizonytalan.
                if (now.getDistance() > 80f && before.getDistance() > 80f) {
                    var angle = Math.toDegrees((kotlin.math.atan2(now.y, now.x) - kotlin.math.atan2(before.y, before.x)).toDouble()).toFloat()
                    if (angle > 180f) angle -= 360f
                    if (angle < -180f) angle += 360f
                    onTurn(angle)
                }
                onPinch(
                    factor(a.position.x - b.position.x, a.previousPosition.x - b.previousPosition.x),
                    factor(a.position.y - b.position.y, a.previousPosition.y - b.previousPosition.y),
                    ((a.position.x + b.position.x) / 2 / size.width).coerceIn(0f, 1f),
                    (1f - (a.position.y + b.position.y) / 2 / size.height).coerceIn(0f, 1f),
                    // A két ujj együtt mozdulása.
                    (a.position.x + b.position.x - a.previousPosition.x - b.previousPosition.x) / 2 / size.width,
                    (a.position.y + b.position.y - a.previousPosition.y - b.previousPosition.y) / 2 / size.height,
                )
                pressed.forEach { it.consume() }
                continue
            }
            val change = pressed.first()
            last = change.position
            if (mode == Mode.UNDECIDED) {
                val moved = change.position - down.position
                if (change.isConsumed) mode = Mode.SCROLL
                else if (moved.getDistance() > viewConfiguration.touchSlop) {
                    mode = if (verticalDrag || abs(moved.x) > abs(moved.y)) Mode.DRAG else Mode.SCROLL
                }
            }
            if (mode == Mode.DRAG) {
                val delta = change.positionChange()
                onDrag(delta.x / size.width, delta.y / size.height, (change.position.x / size.width).coerceIn(0f, 1f))
                change.consume()
            }
        }
        if (mode == Mode.UNDECIDED) onTap((last.x / size.width).coerceIn(0f, 1f))
        } finally {
            onRelease()
        }
    }
}
