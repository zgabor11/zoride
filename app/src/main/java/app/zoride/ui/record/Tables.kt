package app.zoride.ui.record

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.zoride.data.Detail
import app.zoride.data.Sample
import app.zoride.model.Split
import app.zoride.model.Sport
import app.zoride.model.Units
import app.zoride.model.Workout
import app.zoride.model.calories
import app.zoride.model.km
import app.zoride.model.movingSeconds
import app.zoride.model.power
import app.zoride.model.speedText
import app.zoride.model.speedUnit
import app.zoride.model.tr
import app.zoride.ui.Ink
import app.zoride.ui.Label
import app.zoride.ui.Muted
import app.zoride.ui.Panel
import app.zoride.ui.Raised
import app.zoride.ui.color
import app.zoride.ui.detail.LapRow
import app.zoride.ui.detail.LapTable
import app.zoride.ui.detail.lapRows

/** Kilométerenkénti részidők. */
@Composable
fun SplitTable(list: List<Split>, sport: Sport = Sport.BIKE) {
    if (list.isEmpty()) return
    Panel {
        Label(tr("Részidők (km)", "Splits (km)"))
        val watts = list.any { it.power != null }
        val hearts = list.any { it.heart != null }
        SplitRow(listOfNotNull(Units.distanceUnit, tr("Idő", "Time"), speedUnit(sport), "♥".takeIf { hearts }, tr("Szint", "Elev."), "W".takeIf { watts }), Muted)
        list.forEachIndexed { i, split ->
            val name = if (split.km < 0.999) number(split.km, 2) else "${i + 1}"
            val climb = split.climb?.let { (if (it >= 0) "+" else "−") + number(kotlin.math.abs(it)) + " m" } ?: "–"
            val s = split.seconds.toLong()
            SplitRow(listOfNotNull(name, "%d:%02d".format(s / 60, s % 60), speedText(sport, split.speed.toDouble()), (split.heart?.toString() ?: "–").takeIf { hearts }, climb, (split.power?.toString() ?: "–").takeIf { watts }), Ink)
        }
    }
}

@Composable
private fun SplitRow(cells: List<String>, color: Color) =
    Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(cells[0], Modifier.width(44.dp), color = Muted, fontSize = 13.sp)
        cells.drop(1).forEach { Text(it, Modifier.weight(1f), color = color, fontSize = 14.sp, textAlign = TextAlign.End) }
    }

@Composable
internal fun Big(text: String, color: Color, modifier: Modifier, size: Int = 18, onClick: () -> Unit) = Box(
    modifier.clip(RoundedCornerShape(18.dp)).background(color).clickable(onClick = onClick).padding(vertical = 18.dp),
    contentAlignment = Alignment.Center,
) {
    // Színes gombon fehér felirat mindkét témában.
    Text(text, color = if (color == Raised) Ink else Color.White, fontSize = size.sp, fontWeight = FontWeight.Bold, maxLines = 1)
}

/** Kilométeres (kézi körnél a napló szerinti) körtábla rögzítés közben, ugyanúgy, mint a naplóban. */
@Composable
internal fun LiveLaps(sport: Sport, samples: List<Sample>) {
    val meters = samples.lastOrNull()?.distance ?: return
    val seconds = samples.last().time ?: return
    val rows = lapRows(Detail(Workout(0L, sport, meters.toDouble(), seconds.toLong(), null, null), emptyList(), emptyList(), samples))
    if (rows.isEmpty()) return
    fun known(value: (Sample) -> Float?) = samples.mapNotNull(value)
    fun mean(values: List<Float>) = values.takeIf { it.isNotEmpty() }?.average()?.toInt()
    LapTable(
        rows,
        LapRow(
            seconds = seconds,
            meters = meters.toDouble(),
            heart = mean(known { it.heartRate }),
            maxHeart = known { it.heartRate }.maxOrNull()?.toInt(),
            ascent = rows.sumOf { it.ascent ?: 0 },
            descent = rows.sumOf { it.descent ?: 0 },
            calories = null,
            temperature = known { it.temperature }.takeIf { it.isNotEmpty() }?.average()?.toFloat(),
            maxSpeed = known { it.speed }.maxOrNull(),
            moving = movingSeconds(samples)?.toFloat(),
            cadence = mean(known { it.cadence }.filter { it > 0 }),
            power = mean(known { it.power }),
        ),
        sport,
    )
}
