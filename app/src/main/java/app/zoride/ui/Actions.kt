package app.zoride.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import app.zoride.data.Detail
import app.zoride.model.Workout
import app.zoride.model.load

class Actions(
    val sync: () -> Unit,
    val import: () -> Unit,
    val watch: () -> Unit,
    val open: (Workout) -> Unit,
    val load: suspend (Workout) -> Detail? = { null },
    val record: () -> Unit = {},
    val health: () -> Unit = {},
    val backup: () -> Unit = {},
    val restore: () -> Unit = {},
)
