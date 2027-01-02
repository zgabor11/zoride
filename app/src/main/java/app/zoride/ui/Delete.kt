package app.zoride.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.zoride.model.Workout
import app.zoride.model.hours
import app.zoride.model.km
import app.zoride.model.tr
import app.zoride.ui.detail.title

val LocalDelete = compositionLocalOf<(Workout) -> Unit> { {} }

/** A törlés végleges; a Garmin Connectben az aktivitás megmarad. */
@Composable
fun DeleteButton(w: Workout) {
    val delete = LocalDelete.current
    var asking by remember { mutableStateOf(false) }
    Text(
        tr("Aktivitás törlése", "Delete activity"),
        Modifier.fillMaxWidth().clickable { asking = true }.padding(vertical = 12.dp),
        color = Color(0xFFEB6263), fontSize = 14.sp,
    )
    if (asking) {
        AlertDialog(
            onDismissRequest = { asking = false },
            title = { Text(tr("Törlöd ezt az aktivitást?", "Delete this activity?")) },
            text = { Text("${w.sport.label}, ${km(w.meters)}, ${hours(w.seconds)}. ${tr("A törlés nem vonható vissza. A Garmin Connectben megmarad.", "This cannot be undone. It stays in Garmin Connect.")}") },
            confirmButton = { TextButton({ asking = false; delete(w) }) { Text(tr("Törlés", "Delete")) } },
            dismissButton = { TextButton({ asking = false }) { Text(tr("Mégse", "Cancel")) } },
        )
    }
}
