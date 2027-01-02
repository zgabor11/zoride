package hu.zg.edzes

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val whenFormat get() = DateTimeFormatter.ofPattern(tr("yyyy. MMMM d., EEEE · HH:mm", "EEEE, d MMMM yyyy · HH:mm"), locale)

private fun clock(seconds: Long) = "%d:%02d".format(seconds / 60, seconds % 60)

/** Egy edzés: fő számok, és ha van FIT, útvonal, görbék, körök, minden mező. */
@Composable
fun DetailScreen(w: Workout, measured: Detail?, loading: Boolean, zone: ZoneId, back: () -> Unit) {
    val riderWeight = Settings(androidx.compose.ui.platform.LocalContext.current).weight
    val detail = remember(measured, riderWeight) { measured?.let { withEstimatedPower(it, riderWeight) } }
    var all by remember { mutableStateOf(false) }
    val line = remember(detail) { detail?.let { RouteLine.of(it.samples) } }
    androidx.compose.runtime.CompositionLocalProvider(LocalRoute provides line.takeIf { ChartAxis.distance }) {
    LazyColumn(
        Modifier.fillMaxSize().background(Background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        userScrollEnabled = !MapTouch.holding,
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(back) { Icon(Icons.Filled.ArrowBack, tr("Vissza", "Back"), tint = Ink) }
                Column(Modifier.weight(1f)) {
                    NameTitle(w)
                    Text(Instant.ofEpochMilli(w.start).atZone(zone).format(whenFormat), color = Muted, fontSize = 12.sp)
                }
                StarButton(w)
            }
        }
        item {
            // A fő számok, mindig ugyanabban a sorrendben.
            Panel {
                val average = if (w.seconds > 0 && w.meters > 0) "%.1f".format(locale, w.meters / w.seconds * 3.6) else "–"
                Row {
                    Stat(tr("Táv", "Distance"), km(w.meters), Modifier.weight(1f))
                    Stat(tr("Idő", "Time"), hours(w.seconds), Modifier.weight(1f), tr("óra", "h"))
                }
                Spacer(Modifier.height(14.dp))
                Row {
                    Stat(
                        averageTitle(w.sport),
                        if (w.meters > 0 && w.seconds > 0) speedText(w.sport, w.meters / w.seconds * 3.6) else "–",
                        Modifier.weight(1f), speedUnit(w.sport),
                    )
                    Stat(tr("Átlagpulzus", "Avg HR"), w.heartRate?.toString() ?: "–", Modifier.weight(1f), "bpm")
                }
                val samples = detail?.samples.orEmpty()
                val top = samples.mapNotNull { it.altitude }.maxOrNull()
                val cadence = samples.mapNotNull { it.cadence }.filter { it > 0 }.takeIf { it.isNotEmpty() }?.average()
                val power = samples.mapNotNull { it.power }.takeIf { it.isNotEmpty() }?.average()
                val degrees = samples.mapNotNull { it.temperature }.takeIf { it.isNotEmpty() }?.average()
                Spacer(Modifier.height(14.dp))
                Row {
                    Stat(tr("Emelkedés", "Ascent"), w.ascent?.let { "%.0f".format(locale, it) } ?: "–", Modifier.weight(1f), "m")
                    Stat(tr("Max. magasság", "Max altitude"), top?.let { "%.0f".format(locale, it) } ?: "–", Modifier.weight(1f), "m")
                }
                Spacer(Modifier.height(14.dp))
                Row {
                    Stat("Cadence", cadence?.let { "%.0f".format(locale, it) } ?: "–", Modifier.weight(1f), tr("/perc", "rpm"))
                    Stat(tr("Teljesítmény", "Power") + if (detail?.powerEstimated == true) tr(" (becs.)", " (est.)") else "", power?.let { "%.0f".format(locale, it) } ?: "–", Modifier.weight(1f), "W")
                }
                Spacer(Modifier.height(14.dp))
                Row {
                    Stat(tr("Hőmérséklet", "Temperature"), degrees?.let { "%.1f".format(locale, it) } ?: "–", Modifier.weight(1f), if (degrees == null) "" else "°C")
                    Spacer(Modifier.weight(1f))
                }
            }
        }
        if (detail == null) {
            item {
                Panel {
                    Text(
                        if (loading) tr("Részletek betöltése…", "Loading…")
                        else tr("Ehhez nincs FIT fájl. A görbékhez importáld a Garmin adatexport ZIP-jét.", "No FIT file. Import your Garmin data export ZIP for charts."),
                        color = Muted,
                    )
                }
            }
        } else {
            val points = detail.samples.mapNotNull { s -> if (s.lat != null && s.lon != null) s.lat to s.lon else null }
            val efforts = bestEfforts(marks(detail.samples))
            if (efforts.isNotEmpty()) item { Efforts(efforts, w.sport) }
            if (points.size > 1) item {
                Panel {
                    Label(tr("Útvonal", "Route"))
                    RouteMap(points, w.sport.color, speeds = detail.samples.filter { it.lat != null && it.lon != null }.map { it.speed }, controls = true, height = 420)
                }
            }

        }
        item {
            val weight = Settings(androidx.compose.ui.platform.LocalContext.current).weight
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                activitySections(w, detail, weight).forEach { StatSection(it) }
            }
        }
        if (detail != null) {
            if (line != null) item { AxisToggle() }

            // Görbék: mindig ebben a sorrendben, egy adat egyszer.
            fun sensor(title: String, color: Color, unit: String, decimals: Int, average: Float?, value: (Sample) -> Float?) {
                val known = detail.samples.mapNotNull { sample -> value(sample)?.let { it to (sample.time ?: 0f) } }
                if (known.any { it.first != 0f }) {
                    chart(title, known.map { it.first }, color, known.map { it.second }, average) { "%.${decimals}f $unit".format(locale, it) }
                }
            }
            val speed = if (w.seconds > 0 && w.meters > 0) (w.meters / w.seconds * 3.6).toFloat() else null
            if (w.sport.onFoot) {
                val known = detail.samples.mapNotNull { s -> s.speed?.let { it * 3.6f to (s.time ?: 0f) } }
                if (known.any { it.first > 0f }) {
                    chart(speedTitle(w.sport) + " (" + speedUnit(w.sport) + ")", known.map { it.first }, Color(0xFF338CED), known.map { it.second }, speed) { paceText(it.toDouble()) }
                }
            } else sensor(tr("Sebesség", "Speed"), Color(0xFF338CED), Units.speedUnit, 1, speed?.let { Units.speed(it) }) { s -> s.speed?.let { Units.speed(it * 3.6f) } }
            sensor(tr("Pulzus", "Heart rate"), Color(0xFFEB6263), "bpm", 0, w.heartRate?.toFloat()) { it.heartRate }
            sensor(tr("Magasság", "Elevation"), Color(0xFF00A888), "m", 0, null) { it.altitude }
            if (w.sport == Sport.BIKE || w.sport == Sport.CAR) {
                val curve = accelerationCurve(detail.samples)
                val known = detail.samples.mapIndexedNotNull { i, s -> curve[i]?.let { it to (s.time ?: 0f) } }
                if (known.any { it.first != 0f }) {
                    chart(tr("Gyorsulás és lassulás", "Acceleration and braking"), known.map { it.first }, Color(0xFF2BC24A), known.map { it.second }, null) { "%.1f m/s²".format(locale, it) }
                }
            }
            val hits = detail.samples.mapNotNull { s -> s.impact?.let { it to (s.time ?: 0f) } }
            if (hits.isNotEmpty()) {
                chart(tr("Rázkódás (max ", "Impact (max ") + "%.1f G)".format(locale, hits.maxOf { it.first }), hits.map { it.first }, Color(0xFFE5383B), hits.map { it.second }, null, peaks = true) { "%.1f G".format(locale, it) }
            }
            val estimated = if (detail.powerEstimated) tr(" (becs.)", " (est.)") else ""
            sensor(tr("Teljesítmény", "Power") + estimated, Color(0xFFFF00FF), "W", 0, null) { it.power }
            val watts = detail.samples.mapNotNull { s -> s.power?.let { it to (s.time ?: 0f) } }
            if (watts.any { it.first > 0f }) {
                val averages = runningAverage(watts.map { it.first })
                chart(tr("Átlagteljesítmény", "Average power") + estimated, averages, Color(0xFFAA00FF), watts.map { it.second }, averages.lastOrNull()) {
                    "%.0f W".format(locale, it)
                }
            }
            val grades = gradeCurve(detail.samples)
            val slope = detail.samples.indices.mapNotNull { i -> grades[i]?.let { it to (detail.samples[i].time ?: 0f) } }
            if (slope.any { it.first != 0f }) {
                chart(tr("Lejtő", "Grade"), slope.map { it.first }, Color(0xFFFF6A13), slope.map { it.second }, null) { "%.1f %%".format(locale, it) }
            }
            val vams = vamCurve(detail.samples)
            val vam = detail.samples.indices.mapNotNull { i -> vams[i]?.let { it to (detail.samples[i].time ?: 0f) } }
            if (vam.any { it.first != 0f }) {
                chart("VAM", vam.map { it.first }, Color(0xFFAA0000), vam.map { it.second }, null) { "%.0f m/h".format(locale, it) }
            }
            val pedalling = detail.samples.mapNotNull { it.cadence }.filter { it > 0 }
            if (!w.sport.onFoot) sensor("Cadence", Color(0xFF9887EF), tr("/perc", "rpm"), 0, pedalling.takeIf { it.isNotEmpty() }?.average()?.toFloat()) { it.cadence }
            if (w.sport != Sport.CAR) {
                val energy = energyCurve(w.sport, detail.samples, riderWeight)
                val known = detail.samples.mapIndexedNotNull { i, s -> energy[i]?.let { it to (s.time ?: 0f) } }
                if (known.any { it.first > 0f }) {
                    chart(tr("Energia", "Energy"), known.map { it.first }, Color(0xFFFF8A00), known.map { it.second }, null) { "%.0f kcal/${Units.distanceUnit}".format(locale, it) }
                }
            }
            sensor(tr("Hőmérséklet", "Temperature"), Color(0xFFD28E05), "°C", 1, null) { it.temperature }
            item {
                val weight = Settings(androidx.compose.ui.platform.LocalContext.current).weight
                val curve = remember(detail, weight) { vo2maxCurve(w.sport, detail.samples, weight) }
                if (curve.size > 1) Panel {
                    AreaChart(tr("VO₂max (becs.)", "VO₂max (est.)"), curve.map { it.first }, Color(0xFF00A8E0), curve.map { it.second }, curve.last().first) {
                        "%.1f".format(locale, it)
                    }
                }
            }
        }
        if (detail != null) {
            val track = marks(detail.samples)
            biggestClimb(track)?.let { item { ClimbPanel(it, w.sport) } }
            val rows = lapRows(detail)
            if (rows.isNotEmpty()) item {
                val samples = detail.samples
                LapTable(
                    rows,
                    // Az összesítő sor ugyanazokat mutatja, mint a fenti csoportok.
                    LapRow(
                        seconds = w.seconds.toFloat(),
                        meters = w.meters,
                        heart = w.heartRate,
                        maxHeart = samples.mapNotNull { it.heartRate }.maxOrNull()?.toInt(),
                        ascent = w.ascent?.toInt(),
                        descent = detail.stats["descent"]?.toInt(),
                        calories = detail.stats["calories"]?.toInt(),
                        temperature = samples.mapNotNull { it.temperature }.takeIf { it.isNotEmpty() }?.average()?.toFloat(),
                        maxSpeed = samples.mapNotNull { it.speed }.maxOrNull(),
                        moving = movingSeconds(samples)?.coerceAtMost(w.seconds)?.toFloat(),
                        cadence = samples.mapNotNull { it.cadence }.filter { it > 0 }.takeIf { it.isNotEmpty() }?.average()?.toInt(),
                        power = samples.mapNotNull { it.power }.takeIf { it.isNotEmpty() }?.average()?.toInt(),
                    ),
                    w.sport,
                )
            }
            if (detail.heartZones.isNotEmpty()) item { Zones(tr("Pulzuszónák", "Heart rate zones"), "bpm", detail.heartZones, Color(0xFFEB6263)) }
            if (detail.powerZones.isNotEmpty()) item { Zones(tr("Teljesítményzónák", "Power zones"), "W", detail.powerZones, Color(0xFFFF00FF)) }

            // Órás appok további mezői, alapból összecsukva.
            val shown = setOf("Est Power", "c Power", "Grade", "Vam", "VAM", tr("Teljesítmény", "Power"), tr("Hőmérséklet", "Temperature"))
            val extra = detail.series.filter { it.title !in shown && it.values.size > 1 }
            if (extra.isNotEmpty()) {
                item {
                    Panel {
                        Text(
                            tr("További mérések", "More measurements") + " (${extra.size})  " + if (all) "▲" else "▼",
                            Modifier.fillMaxWidth().clickable { all = !all },
                            color = Ink, fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
                if (all) extra.forEach { s ->
                    chart(s.title, s.values, Color(0xFFD28E05), s.times, null) { "%.1f %s".format(locale, it, s.unit) }
                }
            }
        }
        if (!loading) item {
            // Távol minden mástól, hogy ne lehessen véletlenül megnyomni.
            Column(Modifier.padding(top = 48.dp, bottom = 24.dp)) { DeleteButton(w) }
        }
    }
    }
}

/** A leggyorsabb szakaszok. */
@Composable
private fun Efforts(list: List<Effort>, sport: Sport) {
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
private fun ClimbPanel(climb: Climb, sport: Sport) {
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
private fun StatSection(section: Section) {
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

private fun androidx.compose.foundation.lazy.LazyListScope.chart(
    title: String, values: List<Float>, color: Color, times: List<Float>, average: Float?, peaks: Boolean = false, format: (Float) -> String,
) {
    if (values.size > 1) item { Panel { AreaChart(title, values, color, times, average, peaks, format) } }
}

/** A mérési pontokból a részidőkhöz szükséges idő–út–magasság sor. */
private fun marks(samples: List<Sample>): List<Mark> {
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
private fun Zones(title: String, unit: String, zones: List<Zone>, color: Color) {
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
