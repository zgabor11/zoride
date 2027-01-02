package app.zoride

import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.DropdownMenu
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

class SettingsState(
    val weight: Int = 75,
    val weather: Boolean = true,
    val sensors: Boolean = false,
    val sendImpact: Boolean = false,
    val setSendImpact: (Boolean) -> Unit = {},
    val shareLog: () -> Unit = {},
    val setEnglish: (Boolean) -> Unit = {},
    val setWeight: (Int) -> Unit = {},
    val setWeather: (Boolean) -> Unit = {},
    val setSensors: (Boolean) -> Unit = {},
    val autoPause: Int = 0,
    val setAutoPause: (Int) -> Unit = {},
    val setRestHeart: (Int) -> Unit = {},
    val setMaxHeart: (Int) -> Unit = {},
    val setBike: (Int) -> Unit = {},
    val setBikeWeight: (Int) -> Unit = {},
    val setSurface: (Int) -> Unit = {},
    val setMiles: (Boolean) -> Unit = {},
    val setPounds: (Boolean) -> Unit = {},
)

@Composable
fun SettingsScreen(state: SettingsState, actions: Actions) {
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { Title(tr("Beállítások", "Settings")) }
        item {
            Panel {
                Label(tr("Kerékpár (a teljesítménybecsléshez)", "Bike (for power estimates)"))
                Pick(Bike.names, Bike.type, state.setBike)
                Label(tr("Kerékpár súlya", "Bike weight"), Modifier.padding(top = 16.dp, bottom = 4.dp))
                WeightStepper("bikeWeight${Bike.type}", Bike.weight, state.setBikeWeight)
                Label(tr("Talaj", "Surface"), Modifier.padding(top = 16.dp))
                Pick(listOf(tr("Aszfalt", "Road"), tr("Murva", "Gravel"), tr("Hegyi ösvény", "Trail"), tr("Sár", "Mud")), Bike.surface, state.setSurface)
                if (Bike.type == 0) {
                    val context = LocalContext.current
                    Option(
                        tr("Motor letilt 25 km/h-nál", "Motor cuts off at 25 km/h"),
                        tr("Kapcsold ki, ha a motorod efölött is rásegít.", "Turn off if your motor keeps assisting above it."),
                        Bike.limit,
                    ) {
                        Settings(context).assistLimit = it
                        Bike.limit = it
                    }
                }
            }
        }
        item {
            Panel {
                Label(tr("Automatikus szünet rögzítéskor", "Auto pause while recording"))
                val limits = listOf(0, 3, 4, 5)
                Pick(
                    limits.map { limit ->
                        if (limit == 0) tr("Ki", "Off") else "< " + (if (Units.miles) "%.1f".format(locale, Units.speed(limit.toDouble())) else "$limit") + " " + Units.speedUnit
                    },
                    limits.indexOf(state.autoPause),
                ) { state.setAutoPause(limits[it]) }
            }
        }
        item {
            Panel {
                Option(
                    tr("Bluetooth szenzorok", "Bluetooth sensors"),
                    tr("Pulzusmérő mellpánt és pedálfordulat-mérő keresése rögzítéskor.", "Look for a heart rate strap and cadence sensor when recording."),
                    state.sensors, state.setSensors,
                )
                Option(
                    tr("Rázkódásadat küldése az órára", "Send impact to the watch"),
                    tr("Így a Garmin Connectben is látszik, de megszakíthatja az óra kapcsolatát.", "Shows it in Garmin Connect too, but can break the watch connection."),
                    state.sendImpact, state.setSendImpact,
                )
                androidx.compose.material3.TextButton(state.shareLog) {
                    androidx.compose.material3.Text(tr("Óra-kapcsolati napló küldése", "Send watch link log"))
                }
                Option(
                    tr("Hőmérséklet az időjárásból", "Temperature from weather"),
                    tr("Rögzítéskor a kb. 10 km-re kerekített helyed az Open-Meteo szolgáltatáshoz kerül.", "While recording, your position rounded to about 10 km is sent to Open-Meteo."),
                    state.weather, state.setWeather,
                )
            }
        }
        item {
            Panel {
                Label(tr("Testsúly (a kalória- és teljesítménybecsléshez)", "Weight (for calorie and power estimates)"))
                WeightStepper("weight", state.weight, state.setWeight)
            }
        }
        item {
            Panel {
                Label(tr("Pulzus (a VO₂max és a terhelés becsléséhez)", "Heart rate (for VO₂max and load estimates)"))
                listOf(
                    Triple(tr("Nyugalmi", "Resting"), Heart.rest, state.setRestHeart),
                    Triple(tr("Maximális", "Maximum"), Heart.max, state.setMaxHeart),
                ).forEach { (name, value, set) ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(name, Modifier.weight(1f), color = Muted)
                        FilledTonalButton({ set(value - 1) }) { Text("−") }
                        Text("$value", Modifier.padding(horizontal = 20.dp), color = Ink, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                        FilledTonalButton({ set(value + 1) }) { Text("+") }
                    }
                }
            }
        }
        item {
            val context = LocalContext.current
            Panel {
                Label(tr("Háttér", "Background"))
                Pick(listOf(tr("Sötét", "Dark"), tr("Világos", "Light")), if (Light) 1 else 0) {
                    Light = it == 1
                    context.getSharedPreferences("look", 0).edit().putBoolean("light", Light).apply()
                }
            }
            Panel {
                Label(tr("Kiemelőszín", "Highlight colour"))
                Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    highlights.forEachIndexed { i, colour ->
                        val chosen = Highlight == colour
                        Box(
                            Modifier.size(52.dp).clip(RoundedCornerShape(26.dp)).background(colour)
                                .border(if (chosen) 4.dp else 0.dp, if (chosen) Ink else colour, RoundedCornerShape(26.dp))
                                .clickable {
                                    Highlight = colour
                                    context.getSharedPreferences("look", 0).edit().putInt("highlight", i).apply()
                                },
                            contentAlignment = Alignment.Center,
                        ) { if (chosen) Text("✓", color = Ink, fontSize = 22.sp, fontWeight = FontWeight.Black) }
                    }
                }
            }
        }
        item {
            Panel {
                Label(tr("Nyelv", "Language"))
                Pick(listOf("Magyar", "English"), if (Lang.en) 1 else 0) { state.setEnglish(it == 1) }
            }
        }
        item {
            Panel {
                Label(tr("Mértékegységek", "Units"))
                Pick(listOf("km · km/h", "mi · mph"), if (Units.miles) 1 else 0) { state.setMiles(it == 1) }
                Pick(listOf("kg", "lb"), if (Units.pounds) 1 else 0) { state.setPounds(it == 1) }
            }
        }
        item {
            GarminKeyPanel()
            AiKeyPanel()
            Panel {
                Label(tr("Adatok", "Data"))
                Tile("⟳", tr("Szinkron", "Sync"), tr("Aktivitások a Health Connectből", "Activities from Health Connect"), actions.sync)
                Tile("⇩", tr("Importálás", "Import"), tr("FIT, CSV vagy ZIP fájlból", "From a FIT, CSV or ZIP file"), actions.import)
                Tile("⌚", tr("Küldés az órára", "Send to watch"), tr("Összesítő a Garmin órára", "Summary to the Garmin watch"), actions.watch)
            }
        }
        item {
            var news by remember { mutableStateOf(false) }
            val context = LocalContext.current
            val version = remember(Lang.en) { installedVersion(context) }
            Panel {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("ZoRide", Modifier.weight(1f), color = Ink, fontSize = 26.sp, fontWeight = FontWeight.Black)
                    Text(
                        version, Modifier.clip(RoundedCornerShape(12.dp)).background(Highlight).padding(horizontal = 12.dp, vertical = 6.dp),
                        color = Ink, fontSize = 15.sp, fontWeight = FontWeight.Bold,
                    )
                }
                Tile("⬆", tr("Mentés fájlba", "Back up to file"), tr("Aktivitások és beállítások", "Activities and settings"), actions.backup)
                Tile("⬇", tr("Visszaállítás", "Restore"), tr("Korábbi mentés betöltése", "Load an earlier backup"), actions.restore)
                Tile("★", tr("Újdonságok", "What's new"), if (news) tr("Elrejtés", "Hide") else tr("Megmutatás", "Show")) { news = !news }
                if (news) changelog.forEach { (number, text) ->
                    Text("$number — $text", Modifier.padding(top = 6.dp), color = Muted, fontSize = 13.sp)
                }
            }
        }
    }
}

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
private fun Tile(sign: String, title: String, text: String, onClick: () -> Unit) = Row(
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
private fun WeightStepper(key: String, kg: Int, set: (Int) -> Unit) {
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
private fun Option(title: String, text: String, on: Boolean, change: (Boolean) -> Unit) =
    Row(Modifier.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, color = Ink, fontWeight = FontWeight.SemiBold)
            Text(text, color = Muted, fontSize = 12.sp)
        }
        Switch(on, change)
    }
