package app.zoride.ui.record

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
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
import app.zoride.map.downloadRouteMap
import app.zoride.model.Units
import app.zoride.model.averageTitle
import app.zoride.model.calories
import app.zoride.model.km
import app.zoride.model.locale
import app.zoride.model.onFoot
import app.zoride.model.speedText
import app.zoride.model.speedTitle
import app.zoride.model.speedUnit
import app.zoride.model.tr
import app.zoride.record.Track
import app.zoride.route.RouteProfile
import app.zoride.route.Routes
import app.zoride.route.climbText
import app.zoride.route.climbs
import app.zoride.route.compass
import app.zoride.route.distanceText
import app.zoride.route.noRouteMessage
import app.zoride.route.routeMessage
import app.zoride.route.secondsLeft
import app.zoride.ui.Ink
import app.zoride.ui.Label
import app.zoride.ui.Muted
import app.zoride.ui.Panel
import app.zoride.ui.Raised
import app.zoride.ui.Stat
import app.zoride.ui.color
import app.zoride.watch.LIVE_APP_ID
import app.zoride.watch.WatchData
import app.zoride.watch.sendToWatch
import kotlinx.coroutines.launch

@Composable
private fun RouteAction(text: String, color: Color, gap: Int, onClick: () -> Unit) =
    Text(text, Modifier.clickable(onClick = onClick).padding(vertical = gap.dp), color = color, fontSize = 15.sp, fontWeight = FontWeight.Bold)

/** A követendő GPX útvonal: betöltés, hossz, rögzítés közben a hátralévő táv és emelkedő. */
@Composable
internal fun RoutePanel(track: Track?, seconds: Long, now: Long, pick: () -> Unit, remove: () -> Unit) {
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
internal fun WatchPanel(data: WatchData) {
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
