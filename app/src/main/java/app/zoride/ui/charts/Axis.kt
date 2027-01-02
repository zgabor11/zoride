package app.zoride.ui.charts

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.zoride.data.Sample
import app.zoride.model.Units
import app.zoride.model.locale
import app.zoride.model.total
import app.zoride.model.tr
import app.zoride.ui.Highlight
import app.zoride.ui.Ink
import app.zoride.ui.Muted
import app.zoride.ui.Raised
import app.zoride.ui.color

/** A grafikon alatt az időtengely helye, fölötte a felső felirat fele. */
fun DrawScope.plotTop() = 8.dp.toPx()

fun DrawScope.plotBottom() = size.height - 26.dp.toPx()

fun elapsedText(seconds: Float): String {
    val s = seconds.toLong()
    return if (s >= 3600) "%d:%02d:%02d".format(s / 3600, s % 3600 / 60, s % 60) else "%d:%02d".format(s / 60, s % 60)
}

private fun DrawScope.tick(text: String, x: Float, y: Float, align: android.graphics.Paint.Align) = drawIntoCanvas {
    val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        color = Muted.toArgb()
        textSize = 10.sp.toPx()
        textAlign = align
    }
    it.nativeCanvas.drawText(text, x, y, paint)
}

/** Bal oldali értékskála hat beosztással, mint a Garmin Connectben; a mértékegység nélkül. */
@Composable
fun ValueAxis(low: Float, high: Float, height: Dp, format: (Float) -> String) {
    Canvas(Modifier.width(40.dp).height(height)) {
        (0..5).forEach { i ->
            val value = low + (high - low) * i / 5
            val y = plotBottom() - (plotBottom() - plotTop()) * i / 5
            tick(format(value).substringBefore(' '), 0f, y + 3.dp.toPx(), android.graphics.Paint.Align.LEFT)
        }
    }
}

/** Pontok és feliratok a grafikon alatt; [at] a 0..1 helyhez tartozó felirat. */
fun DrawScope.timeAxis(at: (Float) -> String) {
    val count = 4
    (0..count).forEach { i ->
        val part = i.toFloat() / count
        val x = size.width * part
        drawCircle(Muted, 2.dp.toPx(), Offset(x.coerceIn(2.dp.toPx(), size.width - 2.dp.toPx()), plotBottom() + 8.dp.toPx()))
        val align = when (i) {
            0 -> android.graphics.Paint.Align.LEFT
            count -> android.graphics.Paint.Align.RIGHT
            else -> android.graphics.Paint.Align.CENTER
        }
        tick(at(part), x, size.height - 3.dp.toPx(), align)
    }
}

/** A grafikonok vízszintes tengelye: idő vagy megtett táv; minden grafikonra közös. */
object ChartAxis {
    var distance by mutableStateOf(false)
}

/** Az aktivitás idő (mp) és táv (m) párjai, a távnövekedés sorrendjében. */
class RouteLine(val times: FloatArray, val meters: FloatArray) {
    fun at(time: Float): Float {
        val found = times.binarySearch(time)
        return meters[(if (found >= 0) found else -found - 2).coerceIn(0, meters.lastIndex)]
    }

    companion object {
        fun of(samples: List<Sample>): RouteLine? {
            var last = 0f
            val known = samples.mapNotNull { s ->
                val time = s.time ?: return@mapNotNull null
                last = maxOf(last, s.distance ?: last)
                time to last
            }
            if (last <= 0f) return null
            return RouteLine(known.map { it.first }.toFloatArray(), known.map { it.second }.toFloatArray())
        }
    }
}

/** Táv módban nem null. */
val LocalRoute = compositionLocalOf<RouteLine?> { null }

/**
 * Az időben mért sort egyenlő távközökre osztja: (értékek, méterek). Egy közbe eső minták átlaga
 * (nulláról induló sornál a csúcsa), az üres köz az előző értéket viszi tovább.
 */
fun overDistance(values: List<Float>, times: List<Float>, route: RouteLine, peaks: Boolean = false): Pair<List<Float>, List<Float>> {
    val total = route.meters.last()
    val bins = values.size.coerceIn(2, 1000)
    val min = values.minOrNull() ?: 0f
    val peak = peaks || min == 0f
    // Előjeles sornál (gyorsulás) a legnagyobb kitérés marad meg, nem az átlag.
    val signed = !peaks && min < 0f
    val sum = FloatArray(bins)
    val count = IntArray(bins)
    values.indices.forEach { i ->
        val bin = (route.at(times[i]) / total * (bins - 1)).toInt().coerceIn(0, bins - 1)
        sum[bin] = when {
            peak -> maxOf(sum[bin], values[i])
            signed -> if (kotlin.math.abs(values[i]) > kotlin.math.abs(sum[bin])) values[i] else sum[bin]
            else -> sum[bin] + values[i]
        }
        count[bin]++
    }
    var previous = values.first()
    val result = List(bins) { b ->
        if (count[b] > 0) previous = if (peak || signed) sum[b] else sum[b] / count[b]
        previous
    }
    return result to List(bins) { total * it / (bins - 1) }
}

/** A tengely egy pontjának felirata: eltelt idő, vagy táv módban km. */
fun axisLabel(position: Float, route: RouteLine?): String =
    if (route == null) elapsedText(position) else "%.1f ${Units.distanceUnit}".format(locale, Units.distance(position.toDouble()))

@Composable
fun AxisToggle() {
    // Keret nélkül: csak a kiválasztott kap színes hátteret.
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(false to tr("Idő", "Time"), true to tr("Táv", "Distance")).forEach { (distance, label) ->
            val chosen = ChartAxis.distance == distance
            Text(
                label,
                Modifier.clip(androidx.compose.foundation.shape.RoundedCornerShape(50))
                    .background(if (chosen) Highlight else Raised)
                    .clickable { ChartAxis.distance = distance }
                    .padding(horizontal = 24.dp, vertical = 10.dp),
                color = if (chosen) androidx.compose.ui.graphics.Color.White else Ink,
                fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
            )
        }
    }
}
