package app.zoride.garmin

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.zoride.model.Units
import app.zoride.model.load
import app.zoride.model.tr
import app.zoride.ui.Label
import app.zoride.ui.Muted
import app.zoride.ui.Panel
import app.zoride.ui.color
import app.zoride.ui.key
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private class GarminTile(val label: String, val value: String, val tint: Color)

/** Elemzés fül: a Garminból lekért napi értékek; kulcs nélkül nem látszik. */
@Composable
fun GarminCard() {
    val context = LocalContext.current
    if (!remember { GarminApi.hasKey(context) }) return
    var version by remember { mutableStateOf(0) }
    var errors by remember { mutableStateOf<List<String>>(emptyList()) }
    LaunchedEffect(Unit) {
        if (GarminApi.age(context) > 3 * 3_600_000L || !File(context.filesDir, "garmin/year-vo2").exists()) {
            errors = withContext(Dispatchers.IO) { GarminApi.refresh(context) }
            version++
        }
    }
    val tiles = remember(version) {
        fun read(name: String, vararg fields: String) = GarminApi.stored(context, name, *fields)
        val days = File(context.filesDir, "garmin/daily.json").takeIf { it.exists() }?.let { parseDays(it.readText()) }.orEmpty()
        val vo2 = File(context.filesDir, "garmin/vo2.json").takeIf { it.exists() }?.readText().orEmpty()
        // Csak az látszik, amire van adat.
        listOfNotNull(
            read("sleep", "sleepTimeSeconds")?.let { GarminTile(tr("Alvás", "Sleep"), "${(it / 3600).toInt()}:%02d".format((it % 3600 / 60).toInt()), Color(0xFF9B7BFF)) },
            days.lastOrNull { it.rest != null }?.let { GarminTile(tr("Nyugalmi pulzus", "Resting HR"), "${it.rest}", Color(0xFFFF3B30)) },
            GarminApi.vo2(vo2, "generic")?.let { GarminTile(tr("VO₂max futás", "VO₂max running"), "%.0f".format(it), Color(0xFF39D353)) },
            GarminApi.vo2(vo2, "cycling")?.let { GarminTile(tr("VO₂max kerékpár", "VO₂max cycling"), "%.0f".format(it), Color(0xFF00A9FF)) },
            days.lastOrNull()?.let { GarminTile(tr("Aktív kalória ma", "Active kcal today"), "${it.kcal}", Color(0xFFFF7A00)) },
            read("weight", "weight")?.let { GarminTile(tr("Testsúly", "Weight"), Units.mass(it / 1000), Color(0xFFFFB000)) },
            read("weight", "bodyFat")?.let { GarminTile(tr("Testzsír", "Body fat"), "%.1f %%".format(it), Color(0xFFFF6FAE)) },
            read("weight", "muscleMass")?.let { GarminTile(tr("Izomtömeg", "Muscle"), Units.mass(it / 1000), Color(0xFF39D353)) },
        )
    }
    Panel {
        Label("Garmin")
        tiles.chunked(2).forEach { pair ->
            Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                pair.forEach {
                    Column(Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(it.tint.copy(alpha = 0.18f)).padding(12.dp)) {
                        Text(it.label, color = Muted, fontSize = 12.sp, maxLines = 1)
                        Text(it.value, color = it.tint, fontSize = 28.sp, fontWeight = FontWeight.Black, maxLines = 1)
                    }
                }
            }
        }
        if (errors.isNotEmpty()) Text(errors.joinToString("\n"), Modifier.padding(top = 8.dp), color = Muted, fontSize = 11.sp)
    }
}

/** Beállítások: a kulcs beírása (rejtve), kipróbálása és törlése. */
@Composable
fun GarminKeyPanel() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var saved by remember { mutableStateOf(GarminApi.hasKey(context)) }
    var key by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("") }
    fun load() {
        status = tr("Lekérés…", "Fetching…")
        scope.launch {
            val errors = withContext(Dispatchers.IO) { GarminApi.refresh(context) }
            status = if (errors.isEmpty()) tr("Sikerült. Az adatok az Elemzés fülön vannak.", "Done. See the Stats tab.") else errors.joinToString("\n")
        }
    }
    Panel {
        Label(tr("Garmin személyes API-kulcs", "Garmin personal API key"))
        if (saved) Text(tr("A kulcs el van mentve, titkosítva.", "The key is saved, encrypted."), color = Muted, fontSize = 12.sp)
        else OutlinedTextField(
            key, { key = it }, Modifier.fillMaxWidth().padding(top = 8.dp), singleLine = true,
            placeholder = { Text(tr("Ide illeszd be", "Paste it here")) }, visualTransformation = PasswordVisualTransformation(),
        )
        Row {
            if (saved) {
                TextButton({ load() }) { Text(tr("Frissítés most", "Refresh now")) }
                TextButton({ GarminApi.forget(context); saved = false; status = "" }) { Text(tr("Kulcs törlése", "Remove key"), color = Muted) }
            } else TextButton({ GarminApi.saveKey(context, key); key = ""; saved = true; load() }, enabled = key.isNotBlank()) {
                Text(tr("Mentés és lekérés", "Save and fetch"))
            }
        }
        if (status.isNotEmpty()) Text(status, color = Muted, fontSize = 12.sp)
    }
}
