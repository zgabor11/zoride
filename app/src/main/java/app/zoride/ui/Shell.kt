package app.zoride.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.zoride.data.Settings
import app.zoride.model.tr

enum class Tab { HOME, LIST, RECORD, STATS, SETTINGS }

/** Az alsó menü és fölötte a kiválasztott képernyő. */
@Composable
fun Shell(tab: Tab, onTab: (Tab) -> Unit, recording: Boolean, content: @Composable () -> Unit) {
    Scaffold(
        containerColor = Background,
        bottomBar = {
            NavigationBar(containerColor = Surface) {
                listOf(
                    Triple(Tab.HOME, Icons.Filled.Home, tr("Kezdőlap", "Home")),
                    Triple(Tab.LIST, Icons.Filled.List, tr("Napló", "Log")),
                    Triple(Tab.RECORD, Icons.Filled.PlayArrow, tr("Edzés", "Workout")),
                    Triple(Tab.STATS, Icons.Filled.Star, tr("Elemzés", "Stats")),
                    Triple(Tab.SETTINGS, Icons.Filled.Settings, tr("Beállítás", "Settings")),
                ).forEach { (item, icon, name) ->
                    NavigationBarItem(
                        selected = tab == item,
                        onClick = { onTab(item) },
                        icon = {
                            BadgedBox({ if (item == Tab.RECORD && recording) Badge(Modifier.size(10.dp), containerColor = Accent) }) {
                                Icon(icon, null)
                            }
                        },
                        label = { Text(name, maxLines = 1) },
                    )
                }
            }
        },
    ) { padding -> Box(Modifier.fillMaxSize().background(Background).padding(padding)) { content() } }
}
