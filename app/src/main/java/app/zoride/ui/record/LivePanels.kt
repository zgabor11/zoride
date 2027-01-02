package app.zoride.ui.record

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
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
import app.zoride.data.Settings
import app.zoride.model.Bike
import app.zoride.model.Heart
import app.zoride.model.Sport
import app.zoride.model.Units
import app.zoride.model.accelerationCurve
import app.zoride.model.energyCurve
import app.zoride.model.grade
import app.zoride.model.onFoot
import app.zoride.model.power
import app.zoride.model.speedText
import app.zoride.model.speedTitle
import app.zoride.model.speedUnit
import app.zoride.model.tr
import app.zoride.model.vo2maxCurve
import app.zoride.record.Track
import app.zoride.ui.Ink
import app.zoride.ui.Label
import app.zoride.ui.Muted
import app.zoride.ui.Panel
import app.zoride.ui.Pick
import app.zoride.ui.color
import app.zoride.ui.detail.title
import app.zoride.watch.WatchData

private typealias Value = Triple<String, String, String>

/** Az élő adatok szövegként: a fő számok, majd a többi csoportokba rendezve (cím, soronként címke, érték, egység). */
internal data class Snapshot(
    val time: String,
    val speed: String,
    val distance: String,
    val groups: List<Pair<String, List<Value>>>,
    val heart: String,
    val average: String,
    val power: String,
    val cadence: String,
    val steps: String,
    val impact: List<Pair<String, String>>,
    /** Lejtő: cím, érték - max le, most, max fel. */
    val slope: List<Pair<String, String>>,
    /** Sor: név, most, átlag, max. */
    val effort: List<List<String>>,
    val energy: List<List<String>>,
    /** Gyorsulás és lassulás: cím, most, max. */
    val motion: List<Triple<String, String, String>>,
    val fromWatch: Boolean = false,
)

internal fun snapshot(track: Track, seconds: Long, now: Long, watch: WatchData?): Snapshot {
    val watchTemperature = watch?.temperature
    val watchHeart = watch?.heartRate
    // GPS nélkül (beltérben) az utolsó érték ragadna kint.
    val lost = track.points.lastOrNull()?.let { now - it.time > 10_000 } ?: false
    val own = if (lost) 0f else track.speed
    // Gyalog, ha a telefon nem mér mozgást (zsebben sincs, futópad), az óra tempója látszik.
    val speed = (watch?.speed?.toFloat()?.takeIf { track.sport.onFoot && !track.paused && own < 0.5f } ?: own) * 3.6
    // Az óra táva és lépése csak akkor számít, ha a telefon gyakorlatilag nem mért utat.
    val still = track.sport.onFoot && track.meters < 50
    val steps = maxOf(track.steps, watch?.steps?.takeIf { still } ?: 0)
    // Álló telefon 0 wattot számolna: gyalog ilyenkor az óráé látszik.
    val watchPower = watch?.power?.takeIf { track.sport.onFoot && !track.paused && own < 0.5f }
    val power = (watchPower ?: if (lost) 0 else track.currentPower)?.toString() ?: "–"
    // GPS-jel előtt is látszik az óra pulzusa.
    val heart = if (track.paused) watchHeart ?: track.heartRate else track.heartRate ?: watchHeart
    val samples = liveSamples(track)
    val fitness = vo2maxCurve(track.sport, samples, track.weight).map { it.first.toDouble() }
    // Ha gyalog az óra messzebb jutott (a telefon egy helyben van), az ő távja és átlaga látszik.
    val far = watch?.takeIf { still && it.recording && (it.meters ?: 0.0) > track.meters }
    val meters = far?.meters ?: track.meters
    val average = far?.averageSpeed?.times(3.6) ?: if (seconds > 0) meters / seconds * 3.6 else 0.0
    val grade = track.grade?.let { (if (it >= 0) "▲ " else "▼ ") + number(kotlin.math.abs(it), 1) } ?: "–"
    val moving = track.sport != Sport.CAR
    val groups = buildList {
        add(tr("Emelkedő és lejtő", "Climb and descent") to listOf(
            Value(tr("▲ Emelkedés", "▲ Ascent"), number(track.ascent), "m"),
            Value(tr("▼ Ereszkedés", "▼ Descent"), number(track.descent), "m"),
            Value(tr("Magasság", "Altitude"), number(track.altitude), "m"),
            Value(tr("Max. magasság", "Max altitude"), number(samples.mapNotNull { it.altitude }.maxOrNull()?.toDouble()), "m"),
        ))
        if (moving) {
            // Zsír és szénhidrát aránya az átlagpulzus intenzitásából: durva becslés.
            val effort = track.averageHeartRate?.let { (it - Heart.rest).toDouble() / (Heart.max - Heart.rest).coerceAtLeast(1) }
            val fat = effort?.let { if (it < 0.6) 0.55 else if (it < 0.75) 0.4 else 0.2 }
            add(tr("Test", "Body") to listOf(
                Value(tr("Kalória (becs.)", "Calories (est.)"), number(track.kcal), "kcal"),
                Value(tr("Óránként", "Per hour"), number(if (seconds >= 60) track.kcal * 3600 / seconds else null), "kcal"),
                Value(tr("Zsír (becs.)", "Fat (est.)"), number(fat?.let { track.kcal * it / 9 }), "g"),
                Value(tr("Szénhidrát (becs.)", "Carbs (est.)"), number(fat?.let { track.kcal * (1 - it) / 4 }), "g"),
            ))
        }
        add(tr("Hőmérséklet", "Temperature") to listOf(
            Value(tr("Külső (időjárás)", "Outside (weather)"), number(track.temperature), "°C"),
            Value(tr("Óra szenzora", "Watch sensor"), number(watchTemperature), "°C"),
            Value(tr("Leghidegebb", "Lowest"), number(samples.mapNotNull { it.temperature }.minOrNull()?.toDouble()), "°C"),
            Value(tr("Legmelegebb", "Highest"), number(samples.mapNotNull { it.temperature }.maxOrNull()?.toDouble()), "°C"),
        ))
    }
    return Snapshot(
        timer(seconds), speedText(track.sport, speed), number(Units.distance(meters), 2), groups,
        heart?.toString() ?: "–", speedText(track.sport, average),
        power, track.cadence?.toString() ?: "–",
        steps = steps.toString(),
        fromWatch = far != null || steps > track.steps || (watchPower ?: 0) > 0 ||
            (track.sport.onFoot && !track.paused && own < 0.5f && (watch?.speed ?: 0.0) >= 0.5),
        impact = if (track.sport != Sport.BIKE && track.sport != Sport.CAR) emptyList() else listOf(
            tr("Most", "Now") to number(track.impact?.toDouble(), 1),
            tr("Max", "Max") to number(track.maxImpact?.toDouble(), 1),
        ),
        slope = listOf(
            tr("▼ Max. le %", "▼ Max down %") to number(kotlin.math.abs(track.maxGradeDown), 1),
            tr("Lejtő most %", "Grade now %") to grade,
            tr("▲ Max. fel %", "▲ Max up %") to number(track.maxGradeUp, 1),
        ),
        effort = listOfNotNull(
            listOf(
                speedTitle(track.sport) + " " + speedUnit(track.sport), speedText(track.sport, speed),
                speedText(track.sport, average), speedText(track.sport, track.maxSpeed * 3.6),
            ),
            listOf(
                tr("Pulzus", "Heart rate"), heart?.toString() ?: "–", track.averageHeartRate?.toString() ?: "–",
                number(samples.mapNotNull { it.heartRate }.maxOfOrNull { it.toDouble() }),
            ).takeIf { moving },
            listOf(
                tr("Watt (becs.)", "Watt (est.)"), track.currentPower?.toString() ?: "–", track.averagePower?.toString() ?: "–",
                number(samples.mapNotNull { it.power }.maxOfOrNull { it.toDouble() }),
            ).takeIf { moving },
            listOf(
                "VO₂max", number(fitness.lastOrNull(), 1),
                number(fitness.takeIf { it.isNotEmpty() }?.average(), 1), number(fitness.maxOrNull(), 1),
            ).takeIf { moving },
        ),
        energy = if (!moving) emptyList() else listOf(
            energyCurve(track.sport, samples, track.weight).filterNotNull().map { it.toDouble() }.let { curve ->
                val average = track.meters.takeIf { it >= 200 }?.let { track.kcal / Units.distance(it) }
                listOf("kcal/${Units.distanceUnit}", number(curve.lastOrNull()), number(average), number(curve.maxOrNull()))
            },
        ),
        motion = if (track.sport != Sport.BIKE && track.sport != Sport.CAR) emptyList() else {
            val curve = accelerationCurve(samples)
            val now = curve.lastOrNull()?.toDouble() ?: 0.0
            val known = curve.filterNotNull().map { it.toDouble() }
            listOf(
                Triple(tr("Gyorsulás", "Acceleration"), number(maxOf(now, 0.0), 1), number(known.maxOrNull()?.coerceAtLeast(0.0), 1)),
                Triple(tr("Lassulás", "Braking"), number(maxOf(-now, 0.0), 1), number(known.minOrNull()?.let { maxOf(-it, 0.0) }, 1)),
            )
        },
    )
}

@Composable
internal fun Live(sport: Sport, data: Snapshot) {
    Panel {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Giant(speedTitle(sport) + " " + speedUnit(sport), data.speed, "", SpeedColor, Modifier.weight(1.2f), 60)
            Column(Modifier.weight(1f)) {
                Giant(tr("Idő", "Time"), data.time, "", Ink, Modifier, 32)
                Giant(tr("Táv", "Distance") + " " + Units.distanceUnit, data.distance, "", Ink, Modifier, 32)
            }
        }
        Row(Modifier.padding(top = 4.dp)) {
            if (sport != Sport.CAR) Giant(tr("Pulzus", "Heart rate"), data.heart, "", HeartColor, Modifier.weight(1f), 40)
            if (sport != Sport.CAR) Giant("Watt", data.power, "", Color(0xFFE24D8B), Modifier.weight(1f), 40)
            Giant(tr("Átlag", "Avg"), data.average, "", AverageColor, Modifier.weight(1.2f), 40)
            if (sport.onFoot) Giant(tr("Lépés", "Steps"), data.steps, "", Color(0xFF9887EF), Modifier.weight(1.2f), 32)
            else if (sport != Sport.CAR) Giant("Cadence", data.cadence, "", Color(0xFF9887EF), Modifier.weight(0.95f), 40)
        }
        if (data.fromWatch) Text(tr("Részben az óráról – ez nem mentődik a telefon naplójába", "Partly from the watch – not saved in the phone log"), color = Muted, fontSize = 12.sp)
    }
    // Talaj menet közben is váltható: a wattbecslés rögtön ezzel számol tovább.
    if (sport == Sport.BIKE) Panel {
        val context = androidx.compose.ui.platform.LocalContext.current
        Label(tr("Talaj", "Surface"))
        Pick(listOf(tr("Aszfalt", "Road"), tr("Murva", "Gravel"), tr("Hegyi ösvény", "Trail"), tr("Sár", "Mud")), Bike.surface) {
            Settings(context).surface = it
            Bike.surface = Settings(context).surface
        }
        if (Bike.type == 0) {
            Label(tr("E-bike rásegítés", "E-bike assist"), Modifier.padding(top = 16.dp))
            Pick(listOf(tr("Ki", "Off"), "Eco", "Tour", "eMTB", "Turbo"), Bike.assist) {
                Settings(context).assist = it
                Bike.assist = Settings(context).assist
            }
        }
    }
    if (data.impact.isNotEmpty() || data.motion.isNotEmpty()) Panel {
        // Ugyanaz a stílus, mint az alatta lévő táblázaté: színes sorok, nagy számok.
        Row(Modifier.fillMaxWidth()) {
            Spacer(Modifier.weight(1.3f))
            listOf(tr("Most", "Now"), "Max").forEach {
                Text(it, Modifier.weight(1f), color = Muted, fontSize = 12.sp, textAlign = TextAlign.End)
            }
        }
        data.motion.forEachIndexed { n, (title, now, max) ->
            MotionRow(title + " m/s²", now, max, if (n == 0) Color(0xFF39D353) else Color(0xFFFF7A00))
        }
        if (data.impact.size == 2) MotionRow(tr("Rázkódás (G)", "Impact (G)"), data.impact[0].second, data.impact[1].second, Color(0xFFFF3B30))
    }
    Panel { Table(data.effort + data.energy.filter { it[0] == "VO₂max" }) }
    data.groups.forEach { (title, values) ->
        Panel {
            Label(title)
            // Az emelkedő és lejtő kártya színes, nagy számokkal: narancs felfelé, kék lefelé.
            val climb = title == tr("Emelkedő és lejtő", "Climb and descent")
            if (climb) {
                val tints = listOf(UpColor, DownColor, Color(0xFF39D353), Color(0xFFB58CFF))
                values.withIndex().chunked(2).forEach { pair ->
                    Row(Modifier.padding(top = 10.dp)) {
                        pair.forEach { (i, v) -> Giant(v.first + " " + v.third, v.second, "", tints[i % 4], Modifier.weight(1f), 34) }
                    }
                }
                Row(Modifier.padding(top = 10.dp)) {
                    data.slope.forEachIndexed { i, (label, value) ->
                        Giant(label, value, "", listOf(DownColor, Ink, UpColor)[i % 3], Modifier.weight(1f), 30)
                    }
                }
            }
            // Test és hőmérséklet: színes csempék.
            if (!climb) {
                val tints = if (title == tr("Test", "Body")) listOf(Color(0xFFFF7A00), Color(0xFFFF3B30), Color(0xFFFFD000), Color(0xFF39D353))
                else listOf(Color(0xFFFFB000), Color(0xFFFF6FAE), Color(0xFF00A9FF), Color(0xFFFF3B30))
                values.withIndex().chunked(2).forEach { pair ->
                    Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        pair.forEach { (i, v) ->
                            val tint = tints[i % 4]
                            Column(Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(tint.copy(alpha = 0.18f)).padding(12.dp)) {
                                Text(v.first, color = Muted, fontSize = 12.sp, maxLines = 1)
                                Text("${v.second} ${v.third}", color = tint, fontSize = 30.sp, fontWeight = FontWeight.Black, maxLines = 1)
                            }
                        }
                    }
                }
            }
            if (title == tr("Test", "Body")) Table(data.energy)
        }
    }
}

@Composable
private fun MotionRow(title: String, now: String, max: String, tint: Color) =
    Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1.3f), color = tint, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        Text(now, Modifier.weight(1f), color = tint, fontSize = 34.sp, fontWeight = FontWeight.Black, textAlign = TextAlign.End, maxLines = 1)
        Text(max, Modifier.weight(1f), color = Ink, fontSize = 30.sp, fontWeight = FontWeight.Black, textAlign = TextAlign.End, maxLines = 1)
    }

/** Most / átlag / max oszlopok; az első cella a sor neve. */
@Composable
private fun Table(rows: List<List<String>>) {
    Row(Modifier.fillMaxWidth().padding(top = 6.dp)) {
        Spacer(Modifier.weight(1.3f))
        listOf(tr("Most", "Now"), tr("Átlag", "Avg"), "Max").forEach {
            Text(it, Modifier.weight(1f), color = Muted, fontSize = 12.sp, textAlign = TextAlign.End)
        }
    }
    rows.forEachIndexed { n, row ->
        val tint = listOf(SpeedColor, HeartColor, Color(0xFFE24D8B), Color(0xFF2BC24A))[n % 4]
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(row[0], Modifier.weight(1.1f), color = tint, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            row.drop(1).forEachIndexed { i, value ->
                Text(value, Modifier.weight(1f), color = if (i == 0) tint else Ink, fontSize = if (i == 0) 30.sp else 24.sp, fontWeight = FontWeight.Black, textAlign = TextAlign.End, maxLines = 1)
            }
        }
    }
}

/** A két legfontosabb szám: pulzus és átlagsebesség, az órával egyező színekkel. */
@Composable
internal fun Giant(label: String, value: String, unit: String, color: Color, modifier: Modifier, size: Int = 28) = Column(modifier) {
    Text(label, color = Muted, fontSize = 12.sp, maxLines = 1)
    Text(value, color = color, fontSize = size.sp, lineHeight = (size * 1.05f).sp, fontWeight = FontWeight.Black, maxLines = 1)
    if (unit.isNotEmpty()) Text(unit, color = Muted, fontSize = 13.sp)
}

@Composable
private fun Huge(label: String, value: String, unit: String, modifier: Modifier) = Column(modifier) {
    Label(label)
    Text(value, color = Ink, fontSize = 40.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    Text(unit, color = Muted, fontSize = 12.sp)
}
