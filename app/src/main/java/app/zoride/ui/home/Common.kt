package app.zoride.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.zoride.model.Sport
import app.zoride.model.Workout
import app.zoride.model.date
import app.zoride.model.hours
import app.zoride.model.km
import app.zoride.model.locale
import app.zoride.model.speedText
import app.zoride.model.speedUnit
import app.zoride.model.tr
import app.zoride.ui.Background
import app.zoride.ui.Ink
import app.zoride.ui.Muted
import app.zoride.ui.Panel
import app.zoride.ui.Raised
import app.zoride.ui.StarButton
import app.zoride.ui.Surface
import app.zoride.ui.color
import app.zoride.ui.detail.title
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

internal val weekFormat get() = DateTimeFormatter.ofPattern(tr("MMM d.", "d MMM"), locale)

internal val monthFormat get() = DateTimeFormatter.ofPattern(tr("yy. MMM", "MMM yy"), locale)

@Composable
internal fun Page(content: LazyListScope.() -> Unit) = LazyColumn(
    Modifier.fillMaxSize().background(Background),
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
    content = content,
)

@Composable
internal fun EmptyCard(title: String, text: String) = Panel {
    Text(title, color = Ink, fontSize = 20.sp, fontWeight = FontWeight.Bold)
    Spacer(Modifier.height(8.dp))
    Text(text, color = Muted)
}

@Composable
internal fun SportFilter(selected: Sport?, onSport: (Sport?) -> Unit, onlyStarred: Boolean, toggleStarred: () -> Unit) {
    val colors = FilterChipDefaults.filterChipColors(labelColor = Muted, selectedContainerColor = Raised, selectedLabelColor = Ink)
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(selected = onlyStarred, onClick = toggleStarred, label = { Text(tr("★ Csillagozott", "★ Starred")) }, colors = colors)
        (listOf<Sport?>(null) + Sport.entries).forEach { s ->
            FilterChip(
                selected = s == selected,
                onClick = { onSport(s) },
                label = { Text(s?.label ?: tr("Mind", "All")) },
                leadingIcon = s?.let { { Dot(it.color, 8) } },
                colors = colors,
            )
        }
    }
}

@Composable
internal fun Dot(color: Color, size: Int) = Box(Modifier.size(size.dp).clip(CircleShape).background(color))

@Composable
internal fun Choice(name: String, selected: Boolean, onClick: () -> Unit) = Text(
    name,
    Modifier.clip(CircleShape).background(if (selected) Raised else Color.Transparent)
        .clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 6.dp),
    color = if (selected) Ink else Muted, fontSize = 13.sp,
)

@Composable
internal fun WorkoutRow(w: Workout, zone: ZoneId, open: (Workout) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Surface).clickable { open(w) }.padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(4.dp).height(40.dp).clip(CircleShape).background(w.sport.color))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(w.title, color = Ink, fontWeight = FontWeight.SemiBold, maxLines = 1)
            Text(
                w.date(zone).format(DateTimeFormatter.ofPattern(tr("yyyy. MMM d., EEE", "EEE, d MMM yyyy"), locale)) +
                    " · " + Instant.ofEpochMilli(w.start).atZone(zone).format(DateTimeFormatter.ofPattern("HH:mm")),
                color = Muted, fontSize = 12.sp,
            )
            Text(
                listOfNotNull(
                    if (w.meters > 0 && w.seconds > 0) speedText(w.sport, w.meters / w.seconds * 3.6) + " " + speedUnit(w.sport) else null,
                    w.ascent?.let { "▲ ${it.toInt()} m" },
                    w.heartRate?.let { "♥ $it" },
                    w.normalized?.let { "$it W" },
                ).joinToString(" · "),
                color = Muted, fontSize = 12.sp,
            )
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(km(w.meters), color = Ink, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Text(hours(w.seconds), color = Ink, fontSize = 14.sp)
        }
        StarButton(w)
    }
}
