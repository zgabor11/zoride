package app.zoride.ui.charts

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.zoride.model.tr
import app.zoride.ui.Ink
import app.zoride.ui.Muted
import app.zoride.ui.Raised
import app.zoride.ui.color
import app.zoride.ui.key
import kotlin.math.roundToInt

internal const val MIN_X = 0.02f

internal const val MIN_Y = 0.1f

@Composable
internal fun ChartButton(text: String, onClick: () -> Unit) = Text(
    text,
    Modifier.padding(vertical = 4.dp).clip(RoundedCornerShape(10.dp)).background(Raised)
        .clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 8.dp),
    color = Ink, fontSize = 13.sp,
)

@Composable
internal fun LineCanvas(
    values: List<Float>,
    times: List<Float>,
    color: Color,
    format: (Float) -> String,
    x: Window,
    onX: (Window) -> Unit,
    y: Window,
    onY: (Window) -> Unit,
    height: Dp,
    verticalDrag: Boolean,
    average: Float? = null,
    peaks: Boolean = false,
) {
    // A görbe balról jobbra rajzolódik ki.
    val reveal = remember(values) { Animatable(0f) }
    LaunchedEffect(values) { reveal.animateTo(1f, tween(1600, easing = FastOutSlowInEasing)) }
    var picked by remember(values) { mutableStateOf<Int?>(null) }
    val currentX by rememberUpdatedState(x)
    val currentY by rememberUpdatedState(y)
    val last = values.lastIndex
    val min = remember(values) { values.min() }
    val range = remember(values) { (values.max() - min).takeIf { it > 0f } ?: 1f }
    val mean = average ?: remember(values) { values.average().toFloat() }
    fun indexAt(fraction: Float) = ((currentX.start + fraction * currentX.size) * last).roundToInt().coerceIn(0, last)

    val route = LocalRoute.current
    val index = picked
    Text(
        if (index != null) format(values[index]) + (times.getOrNull(index)?.let { "  ·  ${axisLabel(it, route)}" } ?: "")
        else "min ${format(values.min())} · ${tr("átlag", "avg")} ${format(mean)} · max ${format(values.max())}",
        color = Ink, fontSize = 14.sp,
    )
    // Nemnegatív adatnál a skála nem megy nulla alá.
    val floor = if (min >= 0f) (min - range * 0.04f).coerceAtLeast(0f) else min - range * 0.04f
    val low = floor + y.start * (min + range - floor)
    val high = low + y.size * (min + range - floor)
    Row(Modifier.fillMaxWidth()) {
    ValueAxis(low, high, height, format)
    Canvas(
        Modifier.weight(1f).height(height).chartGestures(
            key = values,
            verticalDrag = verticalDrag,
            onPinch = { fx, fy, focusX, focusY, dx, dy ->
                onX(currentX.zoom(fx, focusX, MIN_X).pan(-dx))
                onY(if (verticalDrag) currentY.zoom(fy, focusY, MIN_Y).pan(dy) else currentY.zoom(fy, focusY, MIN_Y))
            },
            // Egy ujjal húzva nagyítva is az érték látszik.
            onDrag = { _, _, at -> picked = indexAt(at) },
            onTap = {},
            // Csak érintés közben mutat egy pontot; elengedve újra min · átlag · max.
            onPress = { picked = indexAt(it) },
            onRelease = { picked = null },
        )
    ) {
        val top = plotTop()
        val bottom = plotBottom()
        val from = x.start * last
        val span = (x.size * last).coerceAtLeast(1f)
        fun px(i: Int) = size.width * (i - from) / span
        fun py(v: Float) = bottom - (bottom - top) * (v - low) / (high - low)

        // Az ablakba eső pontok, képpontonként legfeljebb egy (a szakaszok átlaga).
        val start = from.toInt().coerceIn(0, last)
        val end = kotlin.math.ceil(from + span).toInt().coerceIn(0, last)
        val step = ((end - start) / size.width.toInt().coerceAtLeast(1)) + 1
        val line = Path()
        var i = start
        var firstX = 0f
        var lastX = 0f
        while (i <= end) {
            val upTo = minOf(i + step, end + 1)
            val part = values.subList(i, upTo)
            val pointX = px(i)
            // Nulláról induló sornál (watt, sebesség, cadence) a csúcs látszik, különben az átlag.
            val pointY = py(
                when {
                    peaks || min == 0f -> part.max()
                    min < 0f -> part.maxBy { kotlin.math.abs(it) }
                    else -> part.average().toFloat()
                },
            )
            if (i == start) { line.moveTo(pointX, pointY); firstX = pointX } else line.lineTo(pointX, pointY)
            lastX = pointX
            i = upTo
        }
        clipRect(right = size.width * reveal.value, bottom = bottom) {
            // Előjeles adatnál (lejtő, VAM) a nulla vonaltól tölt fel és le.
            val base = if (min < 0f && values.max() > 0f) py(0f).coerceIn(top, bottom) else bottom
            val fill = Path().apply {
                addPath(line)
                lineTo(lastX, base)
                lineTo(firstX, base)
                close()
            }
            drawPath(fill, color)
            drawPath(line, color, style = Stroke(1.dp.toPx(), join = StrokeJoin.Round))
            // Szaggatott átlagvonal.
            drawLine(
                Ink.copy(alpha = 0.6f), Offset(0f, py(mean)), Offset(size.width, py(mean)), 1.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 10f)),
            )
        }
        if (times.size == values.size) timeAxis { part -> axisLabel(times[(from + span * part).roundToInt().coerceIn(0, last)], route) }
        if (index != null && index in start..end) {
            val p = Offset(px(index), py(values[index]))
            drawLine(Ink, Offset(p.x, top), Offset(p.x, bottom), 1.dp.toPx())
            drawCircle(Ink, 6.dp.toPx(), p)
            drawCircle(color, 4.dp.toPx(), p)
        }
    }
    }
    if (times.size == values.size) Text(
        if (route == null) tr("Idő (ó:p:mp)", "Time (h:m:s)") else tr("Táv (km)", "Distance (km)"), Modifier.fillMaxWidth(), color = Muted, fontSize = 11.sp, textAlign = TextAlign.Center,
    )
}
