package app.zoride.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.zoride.data.Settings
import app.zoride.model.Units
import app.zoride.ui.detail.title

/** Választógombok kettesével; a kiválasztott kitöltött, keretes és pipás. */
@Composable
fun Pick(names: List<String>, selected: Int, select: (Int) -> Unit) =
    Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        names.withIndex().chunked(2).forEach { pair ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                pair.forEach { (i, name) ->
                    val chosen = i == selected
                    val shape = RoundedCornerShape(14.dp)
                    Box(
                        Modifier.weight(1f).heightIn(min = 52.dp).clip(shape)
                            .background(if (chosen) Highlight.copy(alpha = 0.45f) else Raised)
                            .border(if (chosen) 3.dp else 0.dp, if (chosen) Ink else Raised, shape)
                            .clickable { select(i) }.padding(horizontal = 10.dp, vertical = 8.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            if (chosen) "✓ $name" else name, color = if (chosen) Ink else Muted, fontSize = 15.sp,
                            fontWeight = if (chosen) FontWeight.Black else FontWeight.Medium,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        )
                    }
                }
                if (pair.size == 1) Box(Modifier.weight(1f))
            }
        }
    }

@Composable
internal fun Tile(sign: String, title: String, text: String, onClick: () -> Unit) = Row(
    Modifier.fillMaxWidth().padding(top = 8.dp).clip(RoundedCornerShape(14.dp)).background(Raised).clickable(onClick = onClick).padding(14.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    Text(sign, Modifier.width(34.dp), color = Highlight, fontSize = 22.sp)
    Column(Modifier.weight(1f)) {
        Text(title, color = Ink, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        Text(text, color = Muted, fontSize = 12.sp)
    }
    Text("›", color = Muted, fontSize = 22.sp)
}

/** Súlyállító kg-ban vagy fontban; a [set] mindig kg-ot kap. */
@Composable
internal fun WeightStepper(key: String, kg: Int, set: (Int) -> Unit) {
    val settings = Settings(LocalContext.current)
    // A font érték úgy is változhat, hogy a kerekített kg marad.
    var changes by remember { mutableIntStateOf(0) }
    val pounds = Units.pounds
    val shown = remember(key, kg, pounds, changes) { if (pounds) settings.inPounds(key, kg) else kg }
    fun step(by: Int) {
        if (pounds) { set(settings.setPounds(key, shown + by)); changes++ } else set(kg + by)
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        FilledTonalButton({ step(-1) }) { Text("−") }
        Text("$shown ${if (pounds) "lb" else "kg"}", Modifier.padding(horizontal = 20.dp), color = Ink, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        FilledTonalButton({ step(1) }) { Text("+") }
    }
}

@Composable
fun Title(text: String) = Text(text, color = Ink, fontSize = 28.sp, fontWeight = FontWeight.Black)

@Composable
internal fun Option(title: String, text: String, on: Boolean, change: (Boolean) -> Unit) =
    Row(Modifier.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, color = Ink, fontWeight = FontWeight.SemiBold)
            Text(text, color = Muted, fontSize = 12.sp)
        }
        Switch(on, change)
    }
