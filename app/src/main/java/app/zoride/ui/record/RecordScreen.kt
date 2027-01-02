package app.zoride.ui.record

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.zoride.map.MapTouch
import app.zoride.map.RouteMap
import app.zoride.map.Trend
import app.zoride.map.offRouteBorder
import app.zoride.model.Sport
import app.zoride.model.Units
import app.zoride.model.locale
import app.zoride.model.onFoot
import app.zoride.model.power
import app.zoride.model.speedUnit
import app.zoride.model.tr
import app.zoride.record.Track
import app.zoride.route.Routes
import app.zoride.ui.Accent
import app.zoride.ui.Background
import app.zoride.ui.Ink
import app.zoride.ui.Muted
import app.zoride.ui.Panel
import app.zoride.ui.Raised
import app.zoride.ui.color
import app.zoride.ui.detail.title
import app.zoride.watch.WatchData
import app.zoride.watch.WatchLive

internal val HeartColor = Color(0xFFFF5A5F)

internal val SpeedColor = Color(0xFF4FC3F7)

internal val UpColor = Color(0xFFFF7A00)

internal val DownColor = Color(0xFF00A9FF)

internal val AverageColor = Color(0xFF4DA3FF)

internal fun timer(seconds: Long) = "%d:%02d:%02d".format(seconds / 3600, seconds % 3600 / 60, seconds % 60)

internal fun number(value: Double?, decimals: Int = 0) = value?.let { "%.${decimals}f".format(locale, it) } ?: "–"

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
