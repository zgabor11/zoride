package app.zoride.ui.detail

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.zoride.data.Sample
import app.zoride.data.Zone
import app.zoride.model.Climb
import app.zoride.model.Effort
import app.zoride.model.Mark
import app.zoride.model.Section
import app.zoride.model.Sport
import app.zoride.model.Units
import app.zoride.model.grade
import app.zoride.model.locale
import app.zoride.model.power
import app.zoride.model.speedText
import app.zoride.model.speedTitle
import app.zoride.model.speedUnit
import app.zoride.model.tr
import app.zoride.record.Point
import app.zoride.record.Track
import app.zoride.ui.Ink
import app.zoride.ui.Label
import app.zoride.ui.Muted
import app.zoride.ui.Panel
import app.zoride.ui.Stat
import app.zoride.ui.charts.AreaChart
import app.zoride.ui.charts.Meter
import app.zoride.ui.color

/** A leggyorsabb szakaszok. */
@Composable
internal fun Efforts(list: List<Effort>, sport: Sport) {
    Panel {
        Label(tr("Legjobb szakaszok", "Best efforts"))
        list.forEach { effort ->
            val s = effort.seconds.toLong()
            Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(if (effort.meters < 1000) "${effort.meters.toInt()} m" else "${(effort.meters / 1000).toInt()} km", Modifier.width(56.dp), color = Muted, fontSize = 14.sp)
                Text(
                    if (s >= 3600) "%d:%02d:%02d".format(s / 3600, s % 3600 / 60, s % 60) else clock(s),
                    Modifier.weight(1f), color = Ink, fontSize = 18.sp, fontWeight = FontWeight.Bold,
                )
                Text("${speedText(sport, effort.speed.toDouble())} ${speedUnit(sport)}", Modifier.weight(1f), color = Ink, fontSize = 14.sp)
                Text(effort.heart?.let { "♥ $it" } ?: "", color = Muted, fontSize = 13.sp)
            }
        }
    }
}

@Composable
internal fun ClimbPanel(climb: Climb, sport: Sport) {
    Panel {
        Label(tr("Legnagyobb emelkedő", "Biggest climb"))
        Row(Modifier.padding(top = 10.dp)) {
            Stat(tr("Szint", "Gain"), "%.0f".format(locale, climb.gain), Modifier.weight(1f), "m")
            Stat(tr("Hossz", "Length"), "%.2f".format(locale, Units.distance(climb.meters)), Modifier.weight(1f), Units.distanceUnit)
            Stat(tr("Meredekség", "Grade"), "%.1f".format(locale, climb.grade), Modifier.weight(1f), "%")
        }
        Row(Modifier.padding(top = 12.dp)) {
            Stat(tr("Idő", "Time"), clock(climb.seconds.toLong()), Modifier.weight(1f))
            Stat(speedTitle(sport), speedText(sport, climb.speed.toDouble()), Modifier.weight(1f), speedUnit(sport))
            Stat("VAM", "%.0f".format(locale, climb.vam), Modifier.weight(1f), "m/h")
        }
        climb.heart?.let { Text(tr("Átlagpulzus: $it bpm", "Average heart rate: $it bpm"), Modifier.padding(top = 10.dp), color = Muted, fontSize = 13.sp) }
    }
}

@Composable
internal fun StatSection(section: Section) {
    Panel {
        Label(section.title)
        section.rows.chunked(2).forEach { pair ->
            Row(Modifier.padding(top = 12.dp)) {
                pair.forEach { (label, value, unit) -> Stat(label, value, Modifier.weight(1f), if (value == "–") "" else unit) }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

internal fun androidx.compose.foundation.lazy.LazyListScope.chart(
    title: String, values: List<Float>, color: Color, times: List<Float>, average: Float?, peaks: Boolean = false, format: (Float) -> String,
) {
    if (values.size > 1) item { Panel { AreaChart(title, values, color, times, average, peaks, format) } }
}

/** A mérési pontokból a részidőkhöz szükséges idő–út–magasság sor. */
internal fun marks(samples: List<Sample>): List<Mark> {
    var meters = 0.0
    var previous: Point? = null
    return samples.mapNotNull { s ->
        val time = s.time ?: return@mapNotNull null
        val lat = s.lat
        val lon = s.lon
        val point = if (lat != null && lon != null) Point(0, lat, lon, null, 0f, null) else null
        // Az óra saját távja a pontos; ha nincs, a GPS-pontokból számoljuk.
        val watch = s.distance?.toDouble()
        if (watch != null) meters = watch
        else {
            if (point == null) return@mapNotNull null
            previous?.let { meters += Track.distance(it, point) }
        }
        previous = point ?: previous
        Mark(time, meters, s.altitude?.toDouble(), s.power?.toDouble(), s.heartRate?.toDouble())
    }
}

/** Zónánként eltöltött idő. Az első sor az 1. zóna alatti idő. */
@Composable
internal fun Zones(title: String, unit: String, zones: List<Zone>, color: Color) {
    val longest = zones.maxOf { it.seconds }.coerceAtLeast(1f)
    Panel {
        Label(title)
        zones.forEachIndexed { i, zone ->
            Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    (if (i == 0) tr("alatta", "below") else "Z$i") + (zone.upTo?.let { "  ≤$it $unit" } ?: ""),
                    Modifier.width(110.dp), color = Ink, fontSize = 13.sp,
                )
                Meter(zone.seconds / longest, color, Modifier.weight(1f))
                Text(clock(zone.seconds.toLong()), Modifier.padding(start = 10.dp), color = Muted, fontSize = 13.sp)
            }
        }
    }
}
