package app.zoride.ui.record

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.zoride.data.Sample
import app.zoride.model.Heart
import app.zoride.model.Sport
import app.zoride.model.Units
import app.zoride.model.accelerationCurve
import app.zoride.model.averageTitle
import app.zoride.model.energyCurve
import app.zoride.model.gradeCurve
import app.zoride.model.locale
import app.zoride.model.onFoot
import app.zoride.model.paceText
import app.zoride.model.power
import app.zoride.model.runningAverage
import app.zoride.model.speedTitle
import app.zoride.model.speedUnit
import app.zoride.model.tr
import app.zoride.model.vamCurve
import app.zoride.model.vo2maxCurve
import app.zoride.record.Track
import app.zoride.ui.Ink
import app.zoride.ui.Label
import app.zoride.ui.Muted
import app.zoride.ui.Panel
import app.zoride.ui.charts.AxisToggle
import app.zoride.ui.charts.ChartAxis
import app.zoride.ui.charts.RouteLine
import app.zoride.ui.charts.ValueAxis
import app.zoride.ui.charts.axisLabel
import app.zoride.ui.charts.overDistance
import app.zoride.ui.charts.plotBottom
import app.zoride.ui.charts.plotTop
import app.zoride.ui.charts.timeAxis
import app.zoride.ui.color
import app.zoride.ui.detail.marks
import app.zoride.ui.detail.title
import kotlin.math.abs

/** A futó rögzítés mérési pontjai, a görbékhez. A pontok és a jelek párban keletkeznek. */
fun liveSamples(track: Track): List<Sample> = track.points.indices.map { i ->
    val p = track.points[i]
    val mark = track.marks[i]
    Sample(
        p.heartRate?.toFloat(), p.speed, p.altitude?.toFloat(), p.cadence?.toFloat(), p.lat, p.lon, mark.seconds,
        power = mark.power?.toFloat(), distance = mark.meters.toFloat(), temperature = track.temperatureAt(i)?.toFloat(), impact = p.impact,
    )
}

/** Az aktivitás közben pontról pontra továbbrajzolódó görbék; ami nincs mérve, kimarad. */
@Composable
fun LiveCharts(sport: Sport, samples: List<Sample>, weight: Int) {
    if (samples.size < 2) return
    fun values(value: (Sample) -> Float?) = samples.mapNotNull(value)
    val route = if (ChartAxis.distance) RouteLine.of(samples) else null
    val line = LiveLine(samples.mapNotNull { it.time }, route)
    AxisToggle()
    // Gyalog km/h marad, a tempó formázó számolja át.
    fun shown(kmh: Float) = if (sport.onFoot) kmh else Units.speed(kmh)
    val speed = values { s -> s.speed?.let { shown(it * 3.6f) } }
    // Átlagsebesség az addig megtett útból és időből.
    val average = samples.mapNotNull { s ->
        val time = s.time ?: return@mapNotNull null
        if (time < 5) null else shown((s.distance ?: 0f) / time * 3.6f)
    }
    val watts = values { it.power }
    val pace: ((Float) -> String)? = if (sport.onFoot) { v -> paceText(v.toDouble()) } else null
    LiveChart(speedTitle(sport), speed, Color(0xFF00A9FF), speedUnit(sport), 1, line, pace)
    LiveChart(averageTitle(sport), average, Color(0xFF2F7BFF), speedUnit(sport), 1, line, pace)
    if (sport != Sport.CAR) LiveChart(tr("Pulzus", "Heart rate"), values { it.heartRate }, Color(0xFFFF2D2D), "bpm", 0, line)
    if (sport != Sport.CAR) {
        LiveChart(tr("Energia", "Energy"), energyCurve(sport, samples, weight).filterNotNull(), Color(0xFFFF5A00), "kcal/${Units.distanceUnit}", 0, line)
    }
    LiveChart(tr("Magasság", "Elevation"), values { it.altitude }, Color(0xFF17C964), "m", 0, line)
    if (sport == Sport.BIKE || sport == Sport.CAR) {
        LiveChart(tr("Gyorsulás és lassulás", "Acceleration and braking"), accelerationCurve(samples).filterNotNull(), Color(0xFF39D353), "m/s²", 1, line)
    }
    LiveChart(tr("Rázkódás", "Impact"), values { it.impact }, Color(0xFFFF3B30), "G", 1, line, peaks = true)
    val grades = gradeCurve(samples).filterNotNull()
    if (grades.size < 2) Panel {
        Label(tr("Lejtő és VAM", "Grade and VAM"))
        Text(tr("50 méter megtétele után rajzolódik.", "Draws after the first 50 metres."), color = Muted, fontSize = 12.sp)
    }
    LiveChart(tr("Lejtő", "Grade"), grades, Color(0xFFFF7A00), "%", 1, line)
    LiveChart("VAM", vamCurve(samples).filterNotNull(), Color(0xFFE0103A), "m/h", 0, line)
    if (sport != Sport.CAR) {
        LiveChart(tr("Teljesítmény (becs.)", "Power (est.)"), watts, Color(0xFFFF00FF), "W", 0, line)
        LiveChart(tr("Átlagteljesítmény (becs.)", "Avg power (est.)"), runningAverage(watts), Color(0xFFB100FF), "W", 0, line)
        if (!sport.onFoot) LiveChart("Cadence", values { it.cadence }, Color(0xFF9B7BFF), tr("/perc", "rpm"), 0, line)
    }
    // Fittség: mennyi teljesítmény jut egy szívverésre, az utolsó 60 mérés átlagában; minél magasabb, annál jobb.
    if (sport != Sport.CAR) {
        val pairs = samples.mapNotNull { s -> s.power?.let { w -> s.heartRate?.takeIf { it > Heart.rest + 20 && w > 0 }?.let { w to it } } }
        var watts60 = 0.0
        var beats60 = 0.0
        val fitness = pairs.mapIndexed { i, (w, h) ->
            watts60 += w.toDouble()
            beats60 += h.toDouble()
            if (i >= 60) {
                watts60 -= pairs[i - 60].first.toDouble()
                beats60 -= pairs[i - 60].second.toDouble()
            }
            (watts60 / beats60).toFloat()
        }
        if (fitness.size < 2) Panel {
            Label(tr("Fittség (becs.)", "Fitness (est.)"))
            Text(tr("Pulzusadattal rajzolódik (óra vagy mellpánt).", "Draws once there is heart rate (watch or strap)."), color = Muted, fontSize = 12.sp)
        }
        LiveChart(tr("Fittség (becs., watt / szívverés)", "Fitness (est., watts / beat)"), fitness, Color(0xFF00E0B0), "W/bpm", 2, line)
    }
    LiveChart(tr("Hőmérséklet", "Temperature"), values { it.temperature }, Color(0xFFFFB000), "°C", 1, line)
    if (sport == Sport.BIKE || sport == Sport.RUN || sport == Sport.WALK) {
        val curve = vo2maxCurve(sport, samples, weight).map { it.first }
        val title = tr("VO₂max (becs.)", "VO₂max (est.)")
        if (curve.size < 2) Panel {
            Label(title)
            Text(tr("A 6. perctől rajzolódik, ha van elég magas pulzus.", "Draws from minute 6 when there is a high enough heart rate."), color = Muted, fontSize = 12.sp)
        }
        LiveChart(title, curve, Color(0xFF00A8E0), "", 1, line)
    }
}

private class LiveLine(val times: List<Float>, val route: RouteLine?)

@Composable
private fun LiveChart(title: String, values: List<Float>, color: Color, unit: String, decimals: Int, line: LiveLine, label: ((Float) -> String)? = null, peaks: Boolean = false) {
    if (values.size < 2) return
    // A rövidebb sorok (pl. átlag, pulzus) az aktivitás végéhez igazodnak.
    val times = line.times.takeLast(values.size)
    val route = line.route
    val (shown, positions) = if (route != null && times.size == values.size) overDistance(values, times, route, peaks) else values to times
    val min = values.min()
    val max = values.max()
    val format: (Float) -> String = label ?: { v -> "%.${decimals}f".format(locale, v) }
    Panel {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Label(title, Modifier.weight(1f))
            Text("${format(values.last())} $unit", color = color, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        }
        Text("min ${format(min)} · ${tr("átlag", "avg")} ${format(values.average().toFloat())} · max ${format(max)}", color = Muted, fontSize = 11.sp)
        val below = min - ((max - min).takeIf { it > 0f } ?: 1f) * 0.04f
        val floor = if (min >= 0f) below.coerceAtLeast(0f) else below
        val top = if (max > floor) max else floor + 1f
        Row(Modifier.fillMaxWidth().padding(top = 6.dp)) {
        ValueAxis(floor, top, 150.dp, format)
        Canvas(Modifier.weight(1f).height(150.dp)) {
            // Képpontonként legfeljebb egy pont: a szakasz átlaga.
            val step = (shown.size - 1) / size.width.toInt().coerceAtLeast(1) + 1
            val points = shown.chunked(step).map { when {
                peaks || min == 0f -> it.max()
                min < 0f -> it.maxBy { v -> abs(v) }
                else -> it.average().toFloat()
            } }
            fun x(i: Int) = if (points.size < 2) 0f else size.width * i / (points.size - 1)
            fun y(v: Float) = plotBottom() - (plotBottom() - plotTop()) * (v - floor) / (top - floor)
            val line = Path()
            points.forEachIndexed { i, v -> if (i == 0) line.moveTo(x(i), y(v)) else line.lineTo(x(i), y(v)) }
            // Előjeles adatnál (lejtő, VAM) a nulla vonaltól tölt fel és le.
            val base = if (min < 0f && max > 0f) y(0f) else plotBottom()
            val fill = Path().apply { addPath(line); lineTo(x(points.lastIndex), base); lineTo(0f, base); close() }
            drawPath(fill, color)
            drawPath(line, color, style = Stroke(1.dp.toPx(), join = StrokeJoin.Round))
            timeAxis { part -> if (positions.isEmpty()) "" else axisLabel(positions[(part * (positions.size - 1)).toInt()], route) }
            drawCircle(Ink, 4.dp.toPx(), Offset(x(points.lastIndex), y(points.last())))
        }
        }
    }
}
