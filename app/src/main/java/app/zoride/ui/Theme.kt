package app.zoride.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.zoride.model.Sport
import app.zoride.model.window

/** Világos téma; a színek ebből számolódnak, így a váltás azonnal látszik. */
var Light by mutableStateOf(false)

val Background: Color get() = if (Light) Color(0xFFF2F3F6) else Color(0xFF000000)

val Surface: Color get() = if (Light) Color(0xFFFFFFFF) else Color(0xFF0F1115)

val Raised: Color get() = if (Light) Color(0xFFE4E7EC) else Color(0xFF1F232C)

val Ink: Color get() = if (Light) Color(0xFF14171C) else Color(0xFFF2F3F5)

val Muted: Color get() = if (Light) Color(0xFF5A6270) else Color(0xFF9BA1AD)

val Accent = Color(0xFFE76624)

/** A választható kiemelőszínek; a kiválasztott beállítás kerete és kitöltése. */
val highlights = listOf(Color(0xFF1E88FF), Color(0xFF17B35A), Color(0xFFE76624), Color(0xFF9B5CFF), Color(0xFFE5383B))

var Highlight by mutableStateOf(highlights[0])

/** Sportáganként rögzített szín (sötét felületre ellenőrzött paletta). */
val Sport.color: Color
    get() = when (this) {
        Sport.BIKE -> Color(0xFF338CED)
        Sport.RUN -> Color(0xFFE76624)
        Sport.SWIM -> Color(0xFF00A888)
        Sport.WALK -> Color(0xFFD28E05)
        Sport.OTHER -> Color(0xFFE24D8B)
        Sport.CAR -> Color(0xFF8F9BB3)
    }

/** A halmozott oszlopok sorrendje: a szomszédos színek így különböztethetők meg biztosan. */
val stackOrder = listOf(Sport.BIKE, Sport.RUN, Sport.SWIM, Sport.WALK, Sport.OTHER, Sport.CAR)

@Composable
fun AppTheme(content: @Composable () -> Unit) {
    val context = LocalContext.current
    LaunchedEffect(Unit) {
        Light = context.getSharedPreferences("look", 0).getBoolean("light", false)
        Highlight = highlights.getOrElse(context.getSharedPreferences("look", 0).getInt("highlight", 0)) { highlights[0] }
    }
    // Az állapotsor ikonjai a témához igazodnak.
    val view = androidx.compose.ui.platform.LocalView.current
    val light = Light
    androidx.compose.runtime.SideEffect {
        (view.context as? android.app.Activity)?.window?.let {
            val bars = androidx.core.view.WindowCompat.getInsetsController(it, view)
            bars.isAppearanceLightStatusBars = light
            bars.isAppearanceLightNavigationBars = light
        }
    }
    Themed(content)
}

@Composable
private fun Themed(content: @Composable () -> Unit) = MaterialTheme(
    colorScheme = (if (Light) androidx.compose.material3.lightColorScheme() else darkColorScheme()).copy(
        primary = Highlight, onPrimary = Color.White, background = Background, onBackground = Ink,
        surface = Surface, onSurface = Ink, surfaceVariant = Raised, onSurfaceVariant = Muted,
        secondaryContainer = Raised, onSecondaryContainer = Ink,
        surfaceContainerLow = Surface, surfaceContainer = Surface, surfaceContainerHigh = Raised,
    ),
    content = content,
)

@Composable
fun Panel(modifier: Modifier = Modifier, vertical: androidx.compose.ui.unit.Dp = 16.dp, content: @Composable ColumnScope.() -> Unit) = Column(
    modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Surface).padding(horizontal = 16.dp, vertical = vertical),
    content = content,
)

@Composable
fun Label(text: String, modifier: Modifier = Modifier) =
    Text(text.uppercase(), modifier, color = Muted, fontSize = 11.sp, letterSpacing = 1.2.sp, fontWeight = FontWeight.SemiBold)

@Composable
fun Stat(label: String, value: String, modifier: Modifier = Modifier, unit: String = "") = Column(modifier) {
    Label(label)
    Text(
        if (unit.isEmpty()) value else "$value $unit",
        color = Ink, fontSize = 20.sp, fontWeight = FontWeight.Bold, maxLines = 1,
    )
}
