package app.zoride.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.zoride.ai.AiKeyPanel
import app.zoride.data.Settings
import app.zoride.garmin.GarminKeyPanel
import app.zoride.model.Bike
import app.zoride.model.Heart
import app.zoride.model.Lang
import app.zoride.model.Units
import app.zoride.model.locale
import app.zoride.model.speedUnit
import app.zoride.model.tr
import app.zoride.ui.record.number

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
