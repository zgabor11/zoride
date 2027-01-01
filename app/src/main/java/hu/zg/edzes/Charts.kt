package hu.zg.edzes

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlin.math.roundToInt

private fun DrawScope.axisText(text: String, x: Float, y: Float, align: android.graphics.Paint.Align) {
    val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        color = Muted.toArgb()
        textSize = 10.sp.toPx()
        textAlign = align
    }
    drawContext.canvas.nativeCanvas.drawText(text, x, y, paint)
}

/** Halmozott oszlopok a teljes előzményen: húzással lapozható, két ujjal mindkét irányban nagyítható. */
@Composable
fun StackedBars(
    columns: List<List<Pair<Color, Double>>>,
    labels: List<String>,
    window: Window,
    onWindow: (Window) -> Unit,
    zoomY: Float,
    onZoomY: (Float) -> Unit,
    selected: Int,
    onSelect: (Int) -> Unit,
    format: (Double) -> String,
    height: Dp = 180.dp,
) {
    val current by rememberUpdatedState(window)
    val currentY by rememberUpdatedState(zoomY)
    val count = columns.size
    Canvas(
        Modifier.fillMaxWidth().height(height).chartGestures(
            key = count,
            verticalDrag = false,
            onPinch = { fx, fy, focus, _, dx, _ ->
                onWindow(current.zoom(fx, focus, 4f / count).pan(-dx))
                onZoomY((currentY * fy).coerceIn(1f, 8f))
            },
            onDrag = { dx, _, _ -> onWindow(current.pan(-dx)) },
            onTap = { x -> onSelect(((current.start + x * current.size) * count).toInt().coerceIn(0, count - 1)) },
        )
    ) {
        val labelSpace = 16.dp.toPx()
        val bottom = size.height - labelSpace
        val first = current.start * count
        val visible = current.size * count
        val slot = size.width / visible
        val range = first.toInt().coerceIn(0, count - 1)..kotlin.math.ceil(first + visible).toInt().coerceIn(1, count) - 1
        val max = (range.maxOf { i -> columns[i].sumOf { it.second } } / zoomY).coerceAtLeast(0.001)
        listOf(0.5f, 1f).forEach { part ->
            val y = bottom - (bottom - labelSpace) * part
            drawLine(Raised, Offset(0f, y), Offset(size.width, y), 1.dp.toPx())
            axisText(format(max * part), 0f, y - 3.dp.toPx(), android.graphics.Paint.Align.LEFT)
        }
        drawLine(Raised, Offset(0f, bottom), Offset(size.width, bottom), 1.dp.toPx())
        val bar = (slot * 0.66f).coerceAtMost(22.dp.toPx())
        val gap = if (bar > 6.dp.toPx()) 2.dp.toPx() else 0f
        val every = kotlin.math.ceil(visible / 5f).toInt().coerceAtLeast(1)
        clipRect {
            for (i in range) {
                val x = (i - first) * slot + (slot - bar) / 2
                var base = bottom
                val segments = columns[i].filter { it.second > 0 }
                segments.forEachIndexed { k, (color, value) ->
                    val h = ((bottom - labelSpace) * (value / max)).toFloat()
                    val radius = if (k == segments.lastIndex) CornerRadius(4.dp.toPx().coerceAtMost(bar / 2)) else CornerRadius.Zero
                    val path = Path().apply {
                        addRoundRect(
                            RoundRect(
                                x, base - h, x + bar, base - if (k == 0 || h <= gap) 0f else gap,
                                topLeftCornerRadius = radius, topRightCornerRadius = radius,
                            )
                        )
                    }
                    drawPath(path, color, alpha = if (i == selected) 1f else 0.6f)
                    base -= h
                }
                if ((count - 1 - i) % every == 0) {
                    // A szélső feliratok se lógjanak ki.
                    val margin = 20.dp.toPx()
                    val center = x + bar / 2
                    if (center > 0f && center < size.width) {
                        axisText(labels[i], center.coerceIn(margin, size.width - margin), size.height - 3.dp.toPx(), android.graphics.Paint.Align.CENTER)
                    }
                }
            }
        }
    }
}

/** Vonaldiagram: koppintásra érték, két ujjal nagyítás, a „Nagyítás” gombbal teljes képernyő. */
@Composable
fun AreaChart(
    title: String,
    values: List<Float>,
    color: Color,
    times: List<Float> = emptyList(),
    /** Az aktivitás átlaga, hogy a grafikon ugyanazt mutassa, mint a táblázat. */
    average: Float? = null,
    /** Sok pontnál a csúcs maradjon meg, ne az átlag (ütés). */
    peaks: Boolean = false,
    format: (Float) -> String,
) {
    val route = LocalRoute.current
    val (shown, positions) = remember(values, times, route) {
        if (route != null && times.size == values.size && values.size > 1) overDistance(values, times, route, peaks) else values to times
    }
    var full by remember { mutableStateOf(false) }
    var x by remember(values) { mutableStateOf(Window()) }
    var y by remember(values) { mutableStateOf(Window()) }
    Column {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Label(title, Modifier.weight(1f))
            ChartButton(tr("⤢ Nagyítás", "⤢ Zoom")) { full = true }
        }
        LineCanvas(shown, positions, color, format, x, { x = it }, y, { y = it }, 180.dp, verticalDrag = false, average = average ?: values.average().toFloat(), peaks = peaks)
        if (x.size < 1f || y.size < 1f) ChartButton(tr("Alaphelyzet", "Reset")) { x = Window(); y = Window() }
    }
    if (full) {
        Dialog({ full = false }, DialogProperties(usePlatformDefaultWidth = false)) {
            FullChart(title, shown, color, positions, format, average ?: values.average().toFloat(), peaks) { full = false }
        }
    }
}

/** Teljes képernyős grafikon gombokkal is, külön vízszintes és függőleges nagyítással. */
@Composable
fun FullChart(
    title: String,
    values: List<Float>,
    color: Color,
    times: List<Float>,
    format: (Float) -> String,
    average: Float? = null,
    peaks: Boolean = false,
    close: () -> Unit,
) {
    var x by remember { mutableStateOf(Window()) }
    var y by remember { mutableStateOf(Window()) }
    Column(Modifier.fillMaxSize().background(Background).systemBarsPadding().padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, Modifier.weight(1f), color = Ink, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            ChartButton(tr("Bezárás", "Close"), close)
        }
        Text(tr("Érintés közben az érték látszik; két ujjal nagyíthatsz és mozgathatod.", "Drag with one finger to read values; use two fingers to zoom and move."), color = Muted, fontSize = 12.sp)
        BoxWithConstraints(Modifier.weight(1f).padding(vertical = 8.dp)) {
            val height = maxHeight - 40.dp
            Column { LineCanvas(values, times, color, format, x, { x = it }, y, { y = it }, height, verticalDrag = true, average = average, peaks = peaks) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            ChartButton("↔ −") { x = x.zoom(0.5f, 0.5f, MIN_X) }
            ChartButton("↔ +") { x = x.zoom(2f, 0.5f, MIN_X) }
            ChartButton("↕ −") { y = y.zoom(0.67f, 0.5f, MIN_Y) }
            ChartButton("↕ +") { y = y.zoom(1.5f, 0.5f, MIN_Y) }
            ChartButton(tr("Alaphelyzet", "Reset")) { x = Window(); y = Window() }
        }
    }
}

private const val MIN_X = 0.02f
private const val MIN_Y = 0.1f

@Composable
private fun ChartButton(text: String, onClick: () -> Unit) = Text(
    text,
    Modifier.padding(vertical = 4.dp).clip(RoundedCornerShape(10.dp)).background(Raised)
        .clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 8.dp),
    color = Ink, fontSize = 13.sp,
)

@Composable
private fun LineCanvas(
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

/** Kis vízszintes sáv a körök összehasonlításához. */
@Composable
fun Meter(fraction: Float, color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier.height(8.dp)) {
        val radius = CornerRadius(4.dp.toPx())
        drawRoundRect(Raised, size = size, cornerRadius = radius)
        drawRoundRect(color, size = Size(size.width * fraction.coerceIn(0f, 1f), size.height), cornerRadius = radius)
    }
}
