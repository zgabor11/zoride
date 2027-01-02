package app.zoride.ui.detail

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.zoride.data.Detail
import app.zoride.data.Sample
import app.zoride.model.Sport
import app.zoride.model.Units
import app.zoride.model.calories
import app.zoride.model.locale
import app.zoride.model.movingSeconds
import app.zoride.model.onFoot
import app.zoride.model.power
import app.zoride.model.speedText
import app.zoride.model.speedUnit
import app.zoride.model.total
import app.zoride.model.tr
import app.zoride.ui.Ink
import app.zoride.ui.Label
import app.zoride.ui.Muted
import app.zoride.ui.Panel
import app.zoride.ui.color
import app.zoride.ui.record.number

/** A körtábla egy sora; ami nem ismert, null. A sebesség m/s. */
data class LapRow(
    val seconds: Float,
    val meters: Double,
    val heart: Int? = null,
    val maxHeart: Int? = null,
    val ascent: Int? = null,
    val descent: Int? = null,
    val calories: Int? = null,
    val temperature: Float? = null,
    val maxSpeed: Float? = null,
    val moving: Float? = null,
    val cadence: Int? = null,
    val power: Int? = null,
)

/**
 * Az órán jelölt körök; ha nincs legalább kettő, kilométerenkénti körök a mérési pontokból.
 * Ami a fájl körösszesítőjében nincs benne, azt a kör mintáiból számolja.
 */
fun lapRows(detail: Detail): List<LapRow> {
    var last = 0f
    val timed = detail.samples.filter { it.time != null }
    val meters = timed.map { s -> (s.distance ?: last).also { last = it } }
    if (timed.size < 2 || last <= 0f) return emptyList()
    val fromWatch = detail.laps.size > 1
    val ends = if (fromWatch) {
        detail.laps.runningFold(0.0) { sum, lap -> sum + lap.meters }.drop(1)
    } else {
        generateSequence(1000.0) { it + 1000 }.takeWhile { it < last }.toList() + last.toDouble()
    }
    var from = 0
    return ends.mapIndexedNotNull { i, end ->
        var to = from
        while (to < timed.lastIndex && (i == ends.lastIndex || meters[to] < end)) to++
        val part = timed.subList(from, to + 1)
        val begin = if (from == 0) 0.0 else meters[from].toDouble()
        val startTime = part.first().time!!
        from = to
        val lap = detail.laps.getOrNull(i).takeIf { fromWatch }
        val seconds = lap?.seconds?.toFloat() ?: (part.last().time!! - startTime)
        if (seconds <= 0) return@mapIndexedNotNull null
        fun values(value: (Sample) -> Float?) = part.mapNotNull(value)
        fun mean(values: List<Float>) = values.takeIf { it.isNotEmpty() }?.average()
        // Kétméteres küszöb, hogy a magasságmérő remegése ne halmozódjon.
        var reference: Float? = null
        var up = 0f
        var down = 0f
        part.forEach { s ->
            val height = s.altitude ?: return@forEach
            val base = reference
            if (base == null) reference = height
            else if (height - base >= 2) { up += height - base; reference = height }
            else if (base - height >= 2) { down += base - height; reference = height }
        }
        LapRow(
            seconds = seconds,
            meters = lap?.meters ?: (meters[to] - begin),
            heart = lap?.heartRate ?: mean(values { it.heartRate })?.toInt(),
            maxHeart = lap?.maxHeartRate ?: values { it.heartRate }.maxOrNull()?.toInt(),
            ascent = lap?.ascent ?: reference?.let { up.toInt() },
            descent = lap?.descent ?: reference?.let { down.toInt() },
            calories = lap?.calories,
            temperature = lap?.temperature ?: mean(values { it.temperature })?.toFloat(),
            maxSpeed = lap?.maxSpeed ?: values { it.speed }.maxOrNull(),
            moving = movingSeconds(part)?.toFloat()?.coerceAtMost(seconds),
            cadence = mean(values { it.cadence }.filter { it > 0 })?.toInt(),
            power = mean(values { it.power })?.toInt(),
        )
    }
}

private fun time(seconds: Float): String {
    val s = seconds.toLong()
    return if (s >= 3600) "%d:%02d:%02d".format(s / 3600, s % 3600 / 60, s % 60) else "%d:%02d".format(s / 60, s % 60)
}

private fun kmh(sport: Sport, meters: Double, seconds: Float?) =
    speedText(sport, seconds?.takeIf { it > 0 && meters > 0 }?.let { meters / it * 3.6 })

/** Oldalra görgethető körtábla, az első oszlop (kör) helyben marad; alul az összesítés. */
@Composable
fun LapTable(rows: List<LapRow>, total: LapRow, sport: Sport = Sport.BIKE) {
    val all = remember(rows, total) { rows + total }
    var elapsed = 0f
    val times = rows.map { elapsed += it.seconds; elapsed }
    fun number(value: Int?) = value?.toString() ?: "–"
    val base: List<Pair<String, (Int, LapRow) -> String>> = listOf(
        tr("Idő", "Time") to { _, r -> time(r.seconds) },
        tr("Összes idő", "Cumulative") to { i, r -> time(times.getOrNull(i) ?: r.seconds) },
        tr("Táv ", "Dist ") + Units.distanceUnit to { _, r -> "%.2f".format(locale, Units.distance(r.meters)) },
        speedUnit(sport) to { _, r -> kmh(sport, r.meters, r.seconds) },
        tr("Pulzus", "Avg HR") to { _, r -> number(r.heart) },
        tr("Max pulzus", "Max HR") to { _, r -> number(r.maxHeart) },
        tr("Emelk. m", "Ascent m") to { _, r -> number(r.ascent) },
        tr("Ereszk. m", "Descent m") to { _, r -> number(r.descent) },
        "kcal" to { _, r -> number(r.calories) },
        "°C" to { _, r -> r.temperature?.let { "%.1f".format(locale, it) } ?: "–" },
        "Max " + speedUnit(sport) to { _, r -> speedText(sport, r.maxSpeed?.let { it * 3.6 }) },
        tr("Mozg. idő", "Moving") to { _, r -> r.moving?.let { time(it) } ?: "–" },
        tr("Mozg. ", "Moving ") + speedUnit(sport) to { _, r -> kmh(sport, r.meters, r.moving) },
        "Watt" to { _, r -> number(r.power) },
    )
    // Gyalog a cadence nem fontos.
    val columns = if (sport.onFoot) base else base + ("Cadence" to { _: Int, r: LapRow -> number(r.cadence) })
    Panel {
        Label(tr("Körök", "Laps"))
        Text(tr("Oldalra görgetve a többi adat.", "Scroll sideways for more."), color = Muted, fontSize = 11.sp)
        Row(Modifier.padding(top = 4.dp)) {
            Column(Modifier.width(44.dp)) {
                Cell(tr("Kör", "Lap"), header = true, align = TextAlign.Start)
                all.indices.forEach { i ->
                    Cell(if (i == rows.size) tr("Össz.", "All") else "${i + 1}", bold = i == rows.size, align = TextAlign.Start)
                }
            }
            Row(Modifier.horizontalScroll(rememberScrollState())) {
                columns.forEach { (title, value) ->
                    Column(Modifier.width(86.dp)) {
                        Cell(title, header = true)
                        all.forEachIndexed { i, row -> Cell(value(i, row), bold = i == rows.size) }
                    }
                }
            }
        }
    }
}

@Composable
private fun Cell(text: String, header: Boolean = false, bold: Boolean = false, align: TextAlign = TextAlign.End) = Text(
    text, Modifier.width(86.dp).padding(top = 9.dp), color = if (header) Muted else Ink, fontSize = if (header) 11.sp else 14.sp,
    fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal, textAlign = align, maxLines = 1,
)
