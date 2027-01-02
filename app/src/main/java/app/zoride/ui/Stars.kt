package app.zoride.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.zoride.model.Workout
import app.zoride.model.tr

/** Egy edzés azonosítója a csillagozáshoz. */
val Workout.key: String get() = "${start}_${sport.name}"

class Stars(val keys: Set<String>, val toggle: (Workout) -> Unit)

val LocalStars = compositionLocalOf { Stars(emptySet()) {} }

@Composable
fun StarButton(w: Workout) {
    val stars = LocalStars.current
    val on = w.key in stars.keys
    Text(
        if (on) "★" else "☆",
        Modifier.clip(CircleShape).clickable { stars.toggle(w) }.padding(horizontal = 10.dp, vertical = 4.dp)
            .semantics { contentDescription = if (on) tr("Csillag törlése", "Unstar") else tr("Becsillagozás", "Star") },
        color = if (on) Color(0xFFF2B01E) else Muted,
        fontSize = 24.sp,
    )
}
