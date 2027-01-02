package app.zoride.ui.detail

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.zoride.model.MonthLoad
import app.zoride.model.Workout
import app.zoride.model.date
import app.zoride.model.estimateFtp
import app.zoride.model.locale
import app.zoride.model.monthlyStress
import app.zoride.model.powerRecords
import app.zoride.model.tr
import app.zoride.ui.Ink
import app.zoride.ui.Label
import app.zoride.ui.Muted
import app.zoride.ui.Panel
import app.zoride.ui.Raised
import app.zoride.ui.color
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle

private val RecordColor = Color(0xFF8A8F98)

private val YearColor = Color(0xFF338CED)

private fun length(seconds: Int) = when {
    seconds < 60 -> "$seconds ${tr("mp", "s")}"
    seconds < 3600 -> "${seconds / 60} ${tr("p", "m")}"
    else -> "1 ${tr("ó", "h")}"
}

private fun DrawScope.label(text: String, x: Float, y: Float, align: android.graphics.Paint.Align) = drawIntoCanvas {
    val paint = android.graphics.Paint().apply {
        isAntiAlias = true
        color = Muted.toArgb()
        textSize = 10.sp.toPx()
        textAlign = align
    }
    it.nativeCanvas.drawText(text, x, y, paint)
}

/** Teljesítménygörbe (rekord és az utolsó 12 hónap) és a rekordok táblája. */
@Composable
fun PowerCurve(list: List<Workout>, today: LocalDate, zone: ZoneId, open: (Workout) -> Unit) {
    val records = remember(list) { powerRecords(list) }
    val year = remember(list, today) { powerRecords(list.filter { it.date(zone).isAfter(today.minusYears(1)) }) }
    if (records.size < 2) return
    val reveal = remember(records) { Animatable(0f) }
    LaunchedEffect(records) { reveal.animateTo(1f, tween(1400)) }
    Panel {
        Label(tr("Teljesítménygörbe", "Power curve"))
        Text(tr("Mért és számolt watt együtt (e-bike-nál a motorral).", "Measured and computed power (including an e-bike motor)."), Modifier.padding(top = 4.dp), color = Muted, fontSize = 12.sp)
        Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            listOf(RecordColor to tr("Rekord", "Record"), YearColor to tr("12 hónap", "12 months")).forEach { (color, name) ->
                Box(Modifier.size(10.dp).clip(CircleShape).background(color))
                Text(name, Modifier.padding(start = 6.dp, end = 16.dp), color = Ink, fontSize = 12.sp)
            }
        }
        Canvas(Modifier.fillMaxWidth().padding(top = 8.dp).height(180.dp)) {
            val top = 12.dp.toPx()
            val bottom = size.height - 16.dp.toPx()
            val left = 36.dp.toPx()
            val step = (size.width - left - 12.dp.toPx()) / (records.size - 1)
            val highest = (records.maxOf { it.watts } / 100 + 1) * 100f
            fun x(i: Int) = left + step * i
            fun y(w: Int) = bottom - (bottom - top) * w / highest
            listOf(0f, 0.5f, 1f).forEach { part ->
                val height = bottom - (bottom - top) * part
                drawLine(Raised, Offset(left, height), Offset(size.width, height), 1.dp.toPx())
                label("${(highest * part).toInt()} W", 0f, height + 3.dp.toPx(), android.graphics.Paint.Align.LEFT)
            }
            records.forEachIndexed { i, r ->
                if (i % 2 == 0) label(length(r.seconds), x(i), size.height, android.graphics.Paint.Align.CENTER)
            }
            clipRect(right = size.width * reveal.value) {
                listOf(records to RecordColor, year to YearColor).forEach { (curve, color) ->
                    if (curve.isEmpty()) return@forEach
                    val line = Path()
                    curve.forEachIndexed { i, r -> if (i == 0) line.moveTo(x(i), y(r.watts)) else line.lineTo(x(i), y(r.watts)) }
                    val fill = Path().apply { addPath(line); lineTo(x(curve.lastIndex), bottom); lineTo(x(0), bottom); close() }
                    drawPath(fill, color.copy(alpha = 0.22f))
                    drawPath(line, color, style = Stroke(2.dp.toPx()))
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 12.dp)) {
            listOf(tr("Idő", "Time"), "Watt", tr("12 hó", "12 mo")).forEach { Text(it, Modifier.weight(1f), color = Muted, fontSize = 11.sp) }
            Text(tr("Rekord napja", "Record date"), Modifier.width(92.dp), color = Muted, fontSize = 11.sp)
        }
        records.forEachIndexed { i, r ->
            Row(Modifier.fillMaxWidth().clickable { open(r.workout) }.padding(top = 9.dp)) {
                Text(length(r.seconds), Modifier.weight(1f), color = Muted, fontSize = 14.sp)
                Text("${r.watts}", Modifier.weight(1f), color = Ink, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                Text(year.getOrNull(i)?.watts?.toString() ?: "–", Modifier.weight(1f), color = Ink, fontSize = 14.sp)
                Text(r.workout.date(zone).format(DateTimeFormatter.ofPattern("yyyy.MM.dd.")), Modifier.width(92.dp), color = Muted, fontSize = 13.sp)
            }
        }
    }
}

/** Havi TSS és IF, két külön grafikonon (eltérő skála). */
@Composable
fun TrainingStress(list: List<Workout>, today: LocalDate, zone: ZoneId) {
    val ftp = remember(list, today) { estimateFtp(list, today, zone) } ?: return
    val months = remember(list, today) { monthlyStress(list, today, zone, ftp) }
    Panel {
        Label("TSS / IF")
        Text(
            tr("Csak mért teljesítményből. Becsült FTP: $ftp W.", "Measured power only. Estimated FTP: $ftp W."),
            Modifier.padding(top = 4.dp), color = Muted, fontSize = 12.sp,
        )
        MonthBars(tr("Terhelés (TSS) havonta", "Stress (TSS) per month"), months, YearColor, "%.0f") { it.stress }
        MonthBars(tr("Intenzitás (IF) havi átlaga", "Average intensity (IF) per month"), months, Color(0xFFE66767), "%.2f") { it.intensity }
    }
}

@Composable
private fun MonthBars(title: String, months: List<MonthLoad>, color: Color, format: String, value: (MonthLoad) -> Float) {
    Text(title, Modifier.padding(top = 14.dp), color = Ink, fontSize = 13.sp)
    val highest = months.maxOf(value).coerceAtLeast(0.01f)
    Canvas(Modifier.fillMaxWidth().padding(top = 4.dp).height(96.dp)) {
        val top = 14.dp.toPx()
        val bottom = size.height - 14.dp.toPx()
        val slot = size.width / months.size
        months.forEachIndexed { i, month ->
            val amount = value(month)
            val height = (bottom - top) * amount / highest
            val center = slot * i + slot / 2
            if (amount > 0) {
                drawRoundRect(color, Offset(center - slot * 0.32f, bottom - height), Size(slot * 0.64f, height), CornerRadius(4.dp.toPx()))
                label(format.format(locale, amount), center, bottom - height - 3.dp.toPx(), android.graphics.Paint.Align.CENTER)
            }
            label(month.month.month.getDisplayName(TextStyle.NARROW, locale), center, size.height, android.graphics.Paint.Align.CENTER)
        }
        drawLine(Raised, Offset(0f, bottom), Offset(size.width, bottom), 1.dp.toPx())
    }
}
