package app.zoride.map

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.zoride.model.Units
import app.zoride.model.locale
import app.zoride.model.speedUnit
import app.zoride.route.Routes
import app.zoride.ui.Highlight
import app.zoride.ui.Ink
import app.zoride.ui.Label
import app.zoride.ui.Muted
import app.zoride.ui.Raised
import app.zoride.ui.Surface
import app.zoride.ui.color

/** Adatkártya a térképen: soronként két nagy érték. */
@Composable
internal fun LiveCard(live: List<Pair<String, String>>, modifier: Modifier) = Column(
    modifier.padding(start = 8.dp, end = 8.dp, bottom = 2.dp).fillMaxWidth()
        .clip(RoundedCornerShape(20.dp)).background(Surface.copy(alpha = 0.95f)).padding(horizontal = 14.dp, vertical = 8.dp),
) {
    Row(Modifier.fillMaxWidth()) {
        live.forEachIndexed { i, (label, value) ->
            Column(Modifier.weight(if (i == 0) 1.4f else 1f)) {
                Label(label)
                Text(value, color = Ink, fontSize = 26.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Black, maxLines = 1)
            }
        }
    }
}

/** Egy mért érték mostani száma és az utóbbi percek görbéje. */
class Trend(val label: String, val value: String, val history: List<Float?>, val color: Color)

@Composable
internal fun TrendCard(trend: Trend) = Column(
    Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Surface.copy(alpha = 0.92f)).padding(8.dp),
) {
    Label(trend.label)
    Text(trend.value, color = trend.color, fontSize = 34.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Black, maxLines = 1)
    Canvas(Modifier.fillMaxWidth().height(30.dp)) {
        val known = trend.history.filterNotNull()
        if (known.size < 2) return@Canvas
        val low = known.min()
        val span = (known.max() - low).coerceAtLeast(1f)
        val step = size.width / (known.size - 1)
        val line = Path()
        known.forEachIndexed { i, v ->
            val y = size.height * (1 - (v - low) / span)
            if (i == 0) line.moveTo(0f, y) else line.lineTo(i * step, y)
        }
        drawPath(line, trend.color, style = Stroke(2.dp.toPx(), join = StrokeJoin.Round))
    }
}

/** Ha letértél az útvonalról: lassan lüktető piros keret, a kijelzőt nem takarja. */
@Composable
fun Modifier.offRouteBorder(): Modifier {
    if (!Routes.lost) return this
    val alpha by rememberInfiniteTransition(label = "off").animateFloat(
        0.2f, 1f, infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "off",
    )
    return drawWithContent {
        drawContent()
        drawRect(Color(0xFFFF3B30).copy(alpha = alpha), style = Stroke(10.dp.toPx()))
    }
}

internal val speedColors = listOf(
    Color(0xFF2F6BFF), Color(0xFF00A8E0), Color(0xFF2BC24A), Color(0xFFF2C200), Color(0xFFF57C00), Color(0xFFE53935),
)

/** A lassú és gyors vég: a 5. és 95. százalék, hogy egy GPS-ugrás ne torzítson; null, ha nincs mit színezni. */
internal fun speedScale(speeds: List<Float?>): Pair<Float, Float>? {
    val sorted = speeds.filterNotNull().sorted()
    if (sorted.size < 2) return null
    val low = sorted[sorted.size * 5 / 100]
    val high = sorted[sorted.size * 95 / 100]
    return if (high - low < 0.3f) null else low to high
}

internal fun speedStep(speed: Float?, range: Pair<Float, Float>): Int =
    (((speed ?: range.first) - range.first) / (range.second - range.first) * speedColors.size)
        .toInt().coerceIn(0, speedColors.lastIndex)

@Composable
internal fun SpeedLegend(range: Pair<Float, Float>) = Row(
    Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically,
) {
    Text("%.0f ${Units.speedUnit}".format(locale, Units.speed(range.first * 3.6)), color = Muted, fontSize = 12.sp)
    Row(Modifier.weight(1f).padding(horizontal = 8.dp).height(6.dp).clip(RoundedCornerShape(3.dp))) {
        speedColors.forEach { Box(Modifier.weight(1f).fillMaxHeight().background(it)) }
    }
    Text("%.0f ${Units.speedUnit}".format(locale, Units.speed(range.second * 3.6)), color = Muted, fontSize = 12.sp)
}

@Composable
internal fun MapButton(text: String, onClick: () -> Unit) = Text(
    text,
    Modifier.padding(vertical = 4.dp).clip(RoundedCornerShape(10.dp)).background(Raised)
        .clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 8.dp),
    color = Ink, fontSize = 13.sp,
)

/** Térképréteg ikon: fehér = részletes, zöld = takarékos, narancs = offline. */
@Composable
internal fun Layers(layer: Int, onClick: () -> Unit) = Canvas(
    Modifier.padding(vertical = 4.dp).size(42.dp).clip(CircleShape).background(Raised).clickable(onClick = onClick),
) {
    val shade = when (layer) { SAVER -> Color(0xFF39D353); OFFLINE -> Color(0xFFFF7A00); else -> Ink }
    val wide = size.width * 0.28f
    val high = size.height * 0.14f
    // Három egymásra tett lap; takarékos módban kettő, offline-ban egy van kitöltve.
    listOf(0.36f, 0.50f, 0.64f).forEachIndexed { i, at ->
        val y = size.height * at
        val sheet = Path().apply {
            moveTo(center.x, y - high)
            lineTo(center.x + wide, y)
            lineTo(center.x, y + high)
            lineTo(center.x - wide, y)
            close()
        }
        drawPath(sheet, Raised)
        if (i >= layer) drawPath(sheet, shade.copy(alpha = if (i == 0) 1f else 0.6f))
        drawPath(sheet, shade, style = Stroke(1.5.dp.toPx()))
    }
}

/** Kis iránytű: a piros tű északra mutat; menetirány módban a kerete kiemelt. */
@Composable
internal fun Compass(north: Float, headingUp: Boolean, onClick: () -> Unit) = Canvas(
    Modifier.padding(vertical = 4.dp).size(42.dp).clip(CircleShape).background(Raised)
        .border(2.dp, if (headingUp) Highlight else Color.Transparent, CircleShape).clickable(onClick = onClick),
) {
    val middle = center
    val long = size.minDimension * 0.38f
    val wide = size.minDimension * 0.13f
    rotate(north, middle) {
        listOf(-long to Color(0xFFFF3B30), long to Ink).forEach { (tip, shade) ->
            drawPath(Path().apply {
                moveTo(middle.x, middle.y + tip)
                lineTo(middle.x - wide, middle.y)
                lineTo(middle.x + wide, middle.y)
                close()
            }, shade)
        }
    }
}
