package app.zoride.model

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import app.zoride.data.Detail
import app.zoride.map.RouteMap
import app.zoride.ui.Label
import app.zoride.ui.Stat
import app.zoride.ui.color
import app.zoride.ui.detail.NameTitle
import app.zoride.ui.detail.title

/** Mentés utáni összesítő: név, térkép és a mért adatok. */
@Composable
fun SummaryDialog(w: Workout, detail: Detail?, weight: Int, details: () -> Unit, close: () -> Unit) {
    val full = detail?.let { withEstimatedPower(it, weight) }
    // A részletek csoportjai, csak azok a sorok, amelyeknek van értéke.
    val sections = activitySections(w, full, weight)
    val extra = listOfNotNull(
        full?.samples?.mapNotNull { it.impact }?.maxOrNull()?.let { Triple(tr("Max. rázkódás", "Max impact"), "%.1f".format(locale, it), "G") },
        full?.let { d -> accelerationCurve(d.samples).filterNotNull().takeIf { it.isNotEmpty() && w.sport == Sport.BIKE || w.sport == Sport.CAR } }
            ?.maxOrNull()?.let { Triple(tr("Max. gyorsulás", "Max acceleration"), "%.1f".format(locale, it), "m/s²") },
        full?.let { d -> accelerationCurve(d.samples).filterNotNull().takeIf { it.isNotEmpty() && w.sport == Sport.BIKE || w.sport == Sport.CAR } }
            ?.minOrNull()?.let { Triple(tr("Max. lassulás", "Max braking"), "%.1f".format(locale, -it), "m/s²") },
    )
    val points = full?.samples?.mapNotNull { s -> if (s.lat != null && s.lon != null) s.lat to s.lon else null }.orEmpty()
    AlertDialog(
        onDismissRequest = close,
        properties = DialogProperties(usePlatformDefaultWidth = false),
        modifier = Modifier.padding(12.dp),
        title = { NameTitle(w, 22.sp) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                if (points.size > 1) RouteMap(points, w.sport.color, speeds = full!!.samples.filter { it.lat != null && it.lon != null }.map { it.speed })
                val groups = sections.map { it.title to it.rows.filter { row -> row.second != "–" } } +
                    (tr("Rázkódás és gyorsulás", "Impact and acceleration") to extra)
                groups.filter { it.second.isNotEmpty() }.forEach { (title, rows) ->
                    Label(title, Modifier.padding(top = 16.dp))
                    rows.chunked(2).forEach { pair ->
                        Row(Modifier.fillMaxWidth().padding(top = 8.dp)) {
                            pair.forEach { (label, value, unit) -> Stat(label, value, Modifier.weight(1f), unit) }
                            if (pair.size == 1) Column(Modifier.weight(1f)) {}
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(details) { Text(tr("Részletek", "Details")) } },
        dismissButton = { TextButton(close) { Text(tr("Kész", "Done")) } },
    )
}
