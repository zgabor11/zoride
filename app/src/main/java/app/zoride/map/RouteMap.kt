package app.zoride.map

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.zoride.model.tr
import app.zoride.route.RouteCard
import app.zoride.ui.Background
import app.zoride.ui.Ink
import app.zoride.ui.Raised
import app.zoride.ui.color

@Composable
fun RouteMap(
    points: List<Pair<Double, Double>>,
    color: Color,
    live: List<Pair<String, String>> = emptyList(),
    /** Pontonkénti sebesség (m/s); ha van, az útvonal ez alapján színes. */
    speeds: List<Float?> = emptyList(),
    /** Követendő útvonal; ilyenkor a térkép a mostani helyet tartja középen. */
    planned: List<Pair<Double, Double>> = emptyList(),
    /** A nagy térkép szélén futó kis élő grafikonok. */
    trends: List<Trend> = emptyList(),
    /** Rögzítés képernyő: a kis térképen is van réteg-, észak- és középre gomb. */
    controls: Boolean = false,
    /** Rögzítés közben: a térkép magától a menetirányba fordul (az iránytűvel kapcsolható). */
    steering: Boolean = false,
    /** A kis térkép magassága; 0 esetén az alapértelmezett. */
    height: Int = 0,
) {
    var full by remember { mutableStateOf(false) }
    Column {
        // A nagy térkép gombja a térképen van, így nem foglal külön sort.
        Box {
            Map(points, color, if (height > 0) height.dp else if (controls) 280.dp else 190.dp, verticalDrag = false, speeds = speeds, planned = planned, controls = controls, steering = steering)
            // Kis jel, de a koppintható felület marad elég nagy.
            Text(
                "⤢",
                Modifier.align(androidx.compose.ui.Alignment.TopEnd).padding(6.dp).clip(RoundedCornerShape(12.dp)).background(Raised)
                    .clickable { full = true }.padding(horizontal = 22.dp, vertical = 12.dp),
                color = Ink, fontSize = 30.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
            )
        }
        speedScale(speeds)?.let { SpeedLegend(it) }
    }
    if (full) {
        Dialog({ full = false }, DialogProperties(usePlatformDefaultWidth = false)) {
            Column(Modifier.fillMaxSize().background(Background).offRouteBorder().systemBarsPadding().padding(12.dp)) {
                MapButton(tr("Bezárás", "Close")) { full = false }
                BoxWithConstraints(Modifier.weight(1f)) {
                    Map(points, color, maxHeight, verticalDrag = true, speeds = speeds, planned = planned, full = true, steering = steering)
                    Row(
                        Modifier.align(Alignment.TopCenter).padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) { trends.forEach { Box(Modifier.weight(1f)) { TrendCard(it) } } }
                    Column(Modifier.align(Alignment.BottomCenter).padding(bottom = 16.dp)) {
                        if (live.isNotEmpty()) LiveCard(live, Modifier)
                        if (planned.isNotEmpty()) RouteCard()
                    }
                }
            }
        }
    }
}
