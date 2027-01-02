package hu.zg.edzes

import androidx.compose.runtime.remember
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val HeartColor = Color(0xFFFF5A5F)
private val SpeedColor = Color(0xFF4FC3F7)
private val UpColor = Color(0xFFFF7A00)
private val DownColor = Color(0xFF00A9FF)
private val AverageColor = Color(0xFF4DA3FF)


private fun timer(seconds: Long) = "%d:%02d:%02d".format(seconds / 3600, seconds % 3600 / 60, seconds % 60)

private fun number(value: Double?, decimals: Int = 0) = value?.let { "%.${decimals}f".format(locale, it) } ?: "–"

@Composable
fun RecordScreen(
    track: Track?,
    now: Long,
    start: (Sport) -> Unit,
    togglePause: () -> Unit,
    finish: (save: Boolean) -> Unit,
    watch: WatchData? = null,
    autoPaused: Boolean = false,
    pickRoute: () -> Unit = {},
    removeRoute: () -> Unit = {},
) {
    var sport by rememberSaveable { mutableStateOf(Sport.BIKE) }
    var asking by rememberSaveable { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().background(Background).offRouteBorder()) {
    Column(
        Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState(), enabled = !MapTouch.holding)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // A szünet a cím helyén látszik, hogy ne tolja le a pulzust és a wattot.
        val halted = track != null && (autoPaused || track.paused)
        Text(
            when {
                halted && autoPaused -> tr("Automatikus szünet", "Auto pause")
                halted -> tr("Szünet", "Paused")
                else -> track?.sport?.label ?: tr("Új aktivitás", "New activity")
            },
            color = if (halted) Hold else track?.sport?.color ?: Ink, fontSize = 24.sp, fontWeight = FontWeight.Black, maxLines = 1,
        )
        if (track == null) {
            RoutePanel(null, 0L, now, pickRoute, removeRoute)
            Routes.current?.let { route ->
                RouteMap(emptyList(), Accent, planned = route.points.map { it.lat to it.lon }, controls = true, steering = true)
            }
            listOf(listOf(Sport.BIKE, Sport.RUN), listOf(Sport.WALK, Sport.CAR)).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { s ->
                        Big(s.label, if (s == sport) s.color else Raised, Modifier.weight(1f), 16) { sport = s }
                    }
                }
            }
            Text(
                tr("A telefon GPS-ét használja. A rögzítés kikapcsolt képernyőnél is fut.",
                    "Uses the phone's GPS. Recording continues with the screen off."),
                color = Muted, fontSize = 13.sp,
            )
        } else {
            // Szünetben a saját pulzusérték megáll, ezért az óra élő adata az első.
            // A mért értékek másolata paraméterként megy tovább, hogy minden változás látsszon.
            val data = snapshot(track, track.elapsed(now), now, watch)
            val planned = Routes.current?.points?.map { it.lat to it.lon } ?: emptyList()
            // Fent az emelkedők, alattuk a térkép.
            RoutePanel(track, track.elapsed(now), now, pickRoute, removeRoute)
            if (track.points.size > 1 || planned.isNotEmpty()) {
                // Ezek a nagy térképen is látszanak.
                val overlay = listOf(
                    tr("Idő", "Time") to data.time, Units.distanceUnit to data.distance,
                    tr("Átlag", "Avg") to data.average,
                    if (track.sport.onFoot) tr("Lépés", "Steps") to data.steps else "Cad" to (track.cadence?.toString() ?: "–"),
                )
                // Az utolsó néhány perc a kis grafikonokhoz.
                val recent = (track.points.size - 120).coerceAtLeast(0) until track.points.size
                val trends = listOfNotNull(
                    Trend(speedUnit(track.sport), data.speed, recent.map { track.points[it].speed }, Ink),
                    if (track.sport == Sport.CAR) null else Trend(tr("Pulzus", "HR"), data.heart, recent.map { track.points[it].heartRate?.toFloat() }, HeartColor),
                    if (track.sport == Sport.CAR) null else Trend("Watt", data.power, recent.map { track.powerAt(it)?.toFloat() }, Color(0xFFE24D8B)),
                )
                RouteMap(track.points.map { it.lat to it.lon }, track.sport.color, overlay, track.points.map { it.speed }, planned, trends, controls = true, steering = true)
            } else {
                Panel { Text(tr("GPS-jel keresése… A szabad ég alatt gyorsabb.", "Waiting for GPS… Faster under open sky."), color = Muted) }
            }
            Live(track.sport, data)
            LiveCharts(track.sport, liveSamples(track), track.weight)
            LiveLaps(track.sport, liveSamples(track))
        }
        // Miért nem jön adat az óráról (pulzus, hőmérséklet).
        if (track != null && track.sport != Sport.CAR && watch == null) {
            Text(
                (WatchLive.problem ?: tr("Az órától nem jön adat: nyisd meg rajta a ZoRide-ot.", "No data from the watch: open ZoRide on it.")) +
                    "\n" + WatchLive.diagnosis(),
                color = Muted, fontSize = 12.sp,
            )
        }
        // Az óra adatai alul, hogy a saját mérés legyen elöl.
        if (watch != null) WatchPanel(watch)
    }
    if (track == null) {
        Box(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
            Big(tr("● Indítás", "● Start"), Go, Modifier.fillMaxWidth()) { start(sport) }
        }
    }
    if (track != null) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Big(if (track.paused) tr("Folytatás", "Resume") else tr("Szünet", "Pause"), if (track.paused) Go else Hold, Modifier.weight(1f), onClick = togglePause)
            Big(tr("■ Leállítás", "■ Stop"), Halt, Modifier.weight(1f)) { asking = true }
        }
    }
    }
    if (asking) {
        AlertDialog(
            onDismissRequest = { asking = false },
            title = { Text(tr("Befejezed az aktivitást?", "Finish the activity?")) },
            confirmButton = { TextButton({ asking = false; finish(true) }) { Text(tr("Mentés", "Save")) } },
            dismissButton = {
                Row {
                    TextButton({ asking = false; finish(false) }) { Text(tr("Eldobás", "Discard"), color = Muted) }
                    TextButton({ asking = false }) { Text(tr("Mégse", "Cancel")) }
                }
            },
        )
    }
}

// Az indítás, szünet és leállítás erős, a háttértől jól elváló színe.
private val Go = Color(0xFF00A843)
private val Hold = Color(0xFFF57C00)
private val Halt = Color(0xFFE10600)

@Composable
private fun RouteAction(text: String, color: Color, gap: Int, onClick: () -> Unit) =
    Text(text, Modifier.clickable(onClick = onClick).padding(vertical = gap.dp), color = color, fontSize = 15.sp, fontWeight = FontWeight.Bold)

/** A követendő GPX útvonal: betöltés, hossz, rögzítés közben a hátralévő táv és emelkedő. */
@Composable
private fun RoutePanel(track: Track?, seconds: Long, now: Long, pick: () -> Unit, remove: () -> Unit) {
    val recording = track != null
    val context = androidx.compose.ui.platform.LocalContext.current
    val route = Routes.current
    if (route == null) {
        Big(tr("Útvonal betöltése (GPX)", "Load route (GPX)"), Raised, Modifier.fillMaxWidth(), 16, pick)
        return
    }
    val progress = Routes.progress.takeIf { recording }
    Panel(vertical = if (recording) 8.dp else 16.dp) {
        // Rögzítés közben a cím elmarad, hogy a térkép és a számok is kiférjenek.
        if (!recording) Label(tr("Követett útvonal", "Route to follow"))
        else if (Routes.reversed) Label(tr("Fordított irány", "Reversed"))
        val km = "%.1f ${Units.distanceUnit}".format(locale, Units.distance(progress?.left ?: route.length))
        val climb = (progress?.ascentLeft ?: route.progress(route.points[0].lat, route.points[0].lon).ascentLeft).toInt()
        val profile = if (recording && Routes.profile.isNotEmpty()) Routes.profile else remember(route) { route.profile() }
        val done = if (recording) Routes.done else 0.0
        val climbs = remember(profile, (done / 20).toInt()) { climbText(profile, done) }?.takeIf { progress == null || Routes.joined }
        val arrival = if (track == null || progress == null || !Routes.joined) null
        else secondsLeft(track.meters, track.ascent, seconds, progress.left, progress.ascentLeft)?.let { left ->
            java.text.SimpleDateFormat("HH:mm", locale).format(java.util.Date(now + left * 1000))
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                (if (progress == null) tr("$km · $climb m emelkedő", "$km · $climb m climb")
                else tr("Még $km · ▲ $climb m", "$km left · ▲ $climb m")),
                Modifier.weight(1f), color = Ink, fontSize = 22.sp, fontWeight = FontWeight.Bold, maxLines = 1,
            )
            if (arrival != null) Text("⚑ $arrival", color = Ink, fontSize = 16.sp, maxLines = 1)
        }
        if (recording) {
            // Mindig egy sor, hogy az alatta lévő rész ne ugráljon.
            val away = "${distanceText(progress?.off ?: 0.0)}, ${compass(progress?.bearing ?: 0.0)}"
            val note = when {
                Routes.lost -> tr("Letértél: $away felé", "Off route: $away")
                progress != null && !Routes.joined -> tr("Útvonalig: $away felé", "To route: $away")
                else -> climbs ?: ""
            }
            Text(note, color = if (Routes.lost) HeartColor else Ink, fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        }
        RouteProfile(profile, done, if (recording) 26 else 70, labels = !recording)
        if (!recording) climbs?.let { Text(it, color = Ink, fontSize = 16.sp, fontWeight = FontWeight.Bold) }
        var loading by androidx.compose.runtime.remember(route) { mutableStateOf<String?>(null) }
        val scope = androidx.compose.runtime.rememberCoroutineScope()
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            val gap = if (recording) 3 else 8
            RouteAction(tr("Órára", "To watch"), Ink, gap) {
                sendToWatch(
                    context, routeMessage(route), LIVE_APP_ID, tr("Nyisd meg rajta a ZoRide appot.", "Open the ZoRide app on it."),
                ) { android.widget.Toast.makeText(context, it, android.widget.Toast.LENGTH_LONG).show() }
            }
            RouteAction(loading ?: "⇩ Offline", Ink, gap) {
                if (loading?.startsWith("…") == true) return@RouteAction
                loading = "…"
                scope.launch {
                    val (done, all) = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                        downloadRouteMap(context, route.points.map { it.lat to it.lon }) { i, n -> loading = "… $i/$n" }
                    }
                    loading = if (done == all) "✓ Offline" else "⇩ $done/$all"
                }
            }
            RouteAction(tr("Másik", "Other"), Ink, gap, pick)
            RouteAction(tr("Törlés", "Remove"), Muted, gap) {
                remove()
                sendToWatch(context, noRouteMessage, LIVE_APP_ID, "") {}
            }
        }
    }
}

/** Az órás app élő adatai. */
@Composable
private fun WatchPanel(data: WatchData) {
    val values = listOf(
        Triple(tr("Idő", "Time"), data.seconds?.let { timer(it) } ?: "–", ""),
        Triple(tr("Táv", "Distance"), number(data.meters?.let { Units.distance(it) }, 2), Units.distanceUnit),
        Triple(speedTitle(data.sport), speedText(data.sport, data.speed?.times(3.6)), speedUnit(data.sport)),
        if (data.sport.onFoot) Triple(tr("Lépés", "Steps"), data.steps?.toString() ?: "–", "")
        else Triple(tr("Ütem", "Cadence"), data.cadence?.toString() ?: "–", tr("/perc", "rpm")),
        Triple(tr("Magasság", "Altitude"), number(data.altitude), "m"),
        Triple(tr("Emelkedés", "Ascent"), number(data.ascent), "m"),
        Triple(tr("Kalória", "Calories"), data.calories?.toString() ?: "–", "kcal"),
    )
    Panel {
        Label(tr("Az óráról élőben", "Live from the watch") + if (data.recording) " · REC" else "")
        Row(Modifier.padding(top = 12.dp)) {
            Giant(tr("Pulzus", "Heart rate"), data.heartRate?.toString() ?: "–", "bpm", HeartColor, Modifier.weight(1f))
            Giant(averageTitle(data.sport), speedText(data.sport, data.averageSpeed?.times(3.6)), speedUnit(data.sport), AverageColor, Modifier.weight(1f))
        }
        values.chunked(2).forEach { pair ->
            Row(Modifier.padding(top = 12.dp)) {
                pair.forEach { (label, value, unit) -> Stat(label, value, Modifier.weight(1f), unit) }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

private typealias Value = Triple<String, String, String>

/** Az élő adatok szövegként: a fő számok, majd a többi csoportokba rendezve (cím, soronként címke, érték, egység). */
private data class Snapshot(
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

private fun snapshot(track: Track, seconds: Long, now: Long, watch: WatchData?): Snapshot {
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
private fun Live(sport: Sport, data: Snapshot) {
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
private fun Giant(label: String, value: String, unit: String, color: Color, modifier: Modifier, size: Int = 28) = Column(modifier) {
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
private fun Big(text: String, color: Color, modifier: Modifier, size: Int = 18, onClick: () -> Unit) = Box(
    modifier.clip(RoundedCornerShape(18.dp)).background(color).clickable(onClick = onClick).padding(vertical = 18.dp),
    contentAlignment = Alignment.Center,
) {
    // Színes gombon fehér felirat mindkét témában.
    Text(text, color = if (color == Raised) Ink else Color.White, fontSize = size.sp, fontWeight = FontWeight.Bold, maxLines = 1)
}

/** Kilométeres (kézi körnél a napló szerinti) körtábla rögzítés közben, ugyanúgy, mint a naplóban. */
@Composable
private fun LiveLaps(sport: Sport, samples: List<Sample>) {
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
