package app.zoride.ui.detail

import androidx.compose.foundation.clickable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import app.zoride.model.Workout
import app.zoride.model.tr
import app.zoride.ui.color

val Workout.title: String get() = name ?: sport.label

/** Az aktivitás átnevezése; a null a sportág nevét állítja vissza. */
val LocalRename = compositionLocalOf<(Workout, String?) -> Unit> { { _, _ -> } }

/** Az aktivitás neve ceruzával; koppintásra átírható. */
@Composable
fun NameTitle(w: Workout, size: TextUnit = 24.sp) {
    var editing by remember { mutableStateOf(false) }
    // A mentés után is az új név látszik, akkor is, ha a hívó még a régi adatot tartja.
    var name by remember(w) { mutableStateOf(w.name) }
    val rename = LocalRename.current
    Text("${name ?: w.sport.label}  ✎", Modifier.clickable { editing = true }, color = w.sport.color, fontSize = size, fontWeight = FontWeight.Black)
    if (editing) {
        var text by remember { mutableStateOf(name.orEmpty()) }
        AlertDialog(
            onDismissRequest = { editing = false },
            title = { Text(tr("Aktivitás neve", "Activity name")) },
            text = { OutlinedTextField(text, { text = it }, singleLine = true, placeholder = { Text(w.sport.label) }) },
            confirmButton = {
                TextButton({ name = text.trim().ifEmpty { null }; rename(w, name); editing = false }) { Text(tr("Mentés", "Save")) }
            },
            dismissButton = { TextButton({ editing = false }) { Text(tr("Mégse", "Cancel")) } },
        )
    }
}
