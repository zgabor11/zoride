package app.zoride.ui.home

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.zoride.data.Detail
import app.zoride.map.RouteMap
import app.zoride.model.Heart
import app.zoride.model.Sport
import app.zoride.model.Total
import app.zoride.model.Units
import app.zoride.model.Workout
import app.zoride.model.averageTitle
import app.zoride.model.date
import app.zoride.model.hours
import app.zoride.model.hrvStatus
import app.zoride.model.km
import app.zoride.model.load
import app.zoride.model.loadRatio
import app.zoride.model.metersPerBeat
import app.zoride.model.monday
import app.zoride.model.restingMeasurement
import app.zoride.model.speedText
import app.zoride.model.speedUnit
import app.zoride.model.total
import app.zoride.model.tr
import app.zoride.model.weekly
import app.zoride.model.window
import app.zoride.model.yearly
import app.zoride.ui.Accent
import app.zoride.ui.Actions
import app.zoride.ui.Ink
import app.zoride.ui.Label
import app.zoride.ui.Muted
import app.zoride.ui.Panel
import app.zoride.ui.Stat
import app.zoride.ui.Surface
import app.zoride.ui.charts.AreaChart
import app.zoride.ui.charts.Meter
import app.zoride.ui.charts.StackedBars
import app.zoride.ui.charts.Window
import app.zoride.ui.color
import app.zoride.ui.detail.title
import app.zoride.ui.key
import app.zoride.ui.stackOrder
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import kotlin.math.abs

/** Hét a héttel, hónap a hónappal: a folyó időszak az előző ugyanannyi napjával, és az utolsó nyolc időszak. */
@Composable
internal fun Compare(list: List<Workout>, today: LocalDate, zone: ZoneId) {
    var monthly by rememberSaveable { mutableStateOf(false) }
    fun start(back: Int): LocalDate =
        if (monthly) today.withDayOfMonth(1).minusMonths(back.toLong()) else monday(today).minusWeeks(back.toLong())
    fun between(from: LocalDate, until: LocalDate) = total(list.filter { it.date(zone) >= from && it.date(zone) < until })
    val days = ChronoUnit.DAYS.between(start(0), today) + 1
    val now = between(start(0), today.plusDays(1))
    // Az előző időszakból is csak ugyanannyi nap, különben a folyó mindig lemaradna.
    val before = between(start(1), minOf(start(1).plusDays(days), start(0)))
    val periods = (0 until 8).map { back ->
        start(back) to between(start(back), if (back == 0) today.plusDays(1) else start(back - 1))
    }
    val max = periods.maxOf { it.second.meters }.coerceAtLeast(1.0)
    Panel {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Label(tr("Összevetés", "Compare"), Modifier.weight(1f))
            listOf(false to tr("Hetek", "Weeks"), true to tr("Hónapok", "Months")).forEach { (value, name) ->
                Choice(name, monthly == value) { monthly = value }
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 8.dp)) {
            Spacer(Modifier.weight(1f))
            listOf(
                if (monthly) tr("Ez a hónap", "This month") else tr("Ez a hét", "This week"),
                tr("Előző, $days nap", "Previous, $days d"), tr("Változás", "Change"),
            ).forEach { Text(it, Modifier.weight(1f), color = Muted, fontSize = 11.sp, textAlign = TextAlign.End) }
        }
        listOf(
            listOf(tr("Táv", "Distance"), km(now.meters), km(before.meters)) to (now.meters to before.meters),
            listOf(tr("Idő (óra)", "Time (h)"), hours(now.seconds), hours(before.seconds)) to (now.seconds.toDouble() to before.seconds.toDouble()),
            listOf(tr("Emelkedés (m)", "Ascent (m)"), "%.0f".format(now.ascent), "%.0f".format(before.ascent)) to (now.ascent to before.ascent),
            listOf(tr("Aktivitás", "Activities"), "${now.count}", "${before.count}") to (now.count.toDouble() to before.count.toDouble()),
        ).forEach { (texts, values) ->
            val change = if (values.second > 0) (values.first / values.second - 1) * 100 else null
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(texts[0], Modifier.weight(1f), color = Muted, fontSize = 13.sp)
                Text(texts[1], Modifier.weight(1f), color = Ink, fontSize = 18.sp, fontWeight = FontWeight.Black, textAlign = TextAlign.End, maxLines = 1)
                Text(texts[2], Modifier.weight(1f), color = Muted, fontSize = 16.sp, textAlign = TextAlign.End, maxLines = 1)
                Text(
                    change?.let { (if (it >= 0) "▲ " else "▼ ") + "%.0f%%".format(kotlin.math.abs(it)) } ?: "–",
                    Modifier.weight(1f), color = if (change == null) Muted else if (change >= 0) Color(0xFF39D353) else Color(0xFFFF7A00),
                    fontSize = 16.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.End, maxLines = 1,
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        periods.forEachIndexed { back, (from, sum) ->
            Row(Modifier.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(from.format(if (monthly) monthFormat else weekFormat), Modifier.width(64.dp), color = Ink, fontSize = 12.sp, maxLines = 1)
                Box(Modifier.weight(1f)) {
                    Meter((sum.meters / max).toFloat(), if (back == 0) Accent else Accent.copy(alpha = 0.6f), Modifier.fillMaxWidth())
                }
                Text(km(sum.meters), Modifier.width(76.dp), color = Ink, fontSize = 13.sp, textAlign = TextAlign.End)
            }
        }
    }
}

@Composable
internal fun Years(
    list: List<Workout>, today: LocalDate, zone: ZoneId,
    expanded: String, toggle: (String) -> Unit, show: (Workout) -> Unit,
) {
    val toDate = remember(list, today) { yearly(list, zone, today) }
    val full = remember(list) { yearly(list, zone) }
    if (full.size < 2) return
    val max = full.values.maxOf { it.meters }.coerceAtLeast(1.0)
    Panel {
        Label(tr("Évek összevetése", "Year by year"))
        Text(tr("Kiemelve: január 1. – ${today.format(weekFormat)} · halványan: teljes év", "Solid: 1 Jan – ${today.format(weekFormat)} · faint: full year"), color = Muted, fontSize = 12.sp)
        full.keys.sortedDescending().forEach { year ->
            val part = toDate.getValue(year)
            Row(
                Modifier.clickable { toggle("y$year") }.padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("$year", Modifier.width(44.dp), color = Ink, fontSize = 13.sp)
                Box(Modifier.weight(1f)) {
                    Meter((full.getValue(year).meters / max).toFloat(), Accent.copy(alpha = 0.35f), Modifier.fillMaxWidth())
                    Canvas(Modifier.fillMaxWidth().height(8.dp)) {
                        drawRoundRect(
                            Accent, size = size.copy(width = size.width * (part.meters / max).toFloat()),
                            cornerRadius = CornerRadius(4.dp.toPx()),
                        )
                    }
                }
                Text(km(part.meters), Modifier.width(76.dp), color = Ink, fontSize = 13.sp, textAlign = TextAlign.End)
            }
            if (expanded == "y$year") Breakdown(list.filter { it.date(zone).year == year }, zone, show)
        }
    }
}

@Composable
internal fun Periods(
    list: List<Workout>, today: LocalDate, zone: ZoneId,
    expanded: String, toggle: (String) -> Unit, show: (Workout) -> Unit,
) {
    val month = remember(list, today) { total(list.filter { it.date(zone) >= today.withDayOfMonth(1) }) }
    val year = remember(list, today) { total(list.filter { it.date(zone) >= today.withDayOfYear(1) }) }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        listOf(Triple("month", tr("Ebben a hónapban", "This month"), month), Triple("year", tr("Idén", "This year"), year)).forEach { (id, title, t) ->
            Panel(Modifier.weight(1f).clip(RoundedCornerShape(20.dp)).clickable { toggle(id) }) {
                Label(title)
                Text(km(t.meters), color = Ink, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                Text(tr("${hours(t.seconds)} óra · ${t.count} aktivitás", "${hours(t.seconds)} h · ${t.count} activities"), color = Muted, fontSize = 12.sp)
            }
        }
    }
    val from = when (expanded) {
        "month" -> today.withDayOfMonth(1)
        "year" -> today.withDayOfYear(1)
        else -> null
    }
    if (from != null) Panel {
        Label(if (expanded == "month") tr("Ebben a hónapban", "This month") else tr("Idén", "This year"))
        Breakdown(list.filter { it.date(zone) >= from }, zone, show)
    }
    }
}

/** Heti oszlopok a teljes előzményen, sportáganként halmozva; táv vagy idő. */
@Composable
internal fun WeekTrend(
    list: List<Workout>, today: LocalDate, zone: ZoneId, open: Boolean, toggle: () -> Unit, show: (Workout) -> Unit,
) {
    var byTime by rememberSaveable { mutableStateOf(false) }
    val count = remember(list, today) {
        (ChronoUnit.WEEKS.between(monday(list.minOf { it.date(zone) }), monday(today)).toInt() + 1).coerceAtLeast(12)
    }
    fun last(weeks: Int) = (weeks.toFloat() / count).coerceAtMost(1f).let { Window(1f - it, it) }
    var window by remember(count) { mutableStateOf(last(12)) }
    var zoomY by remember(count) { mutableFloatStateOf(1f) }
    val present = remember(list) { stackOrder.filter { s -> list.any { it.sport == s } } }
    val perSport = remember(list, today) {
        present.associateWith { s -> weekly(list.filter { it.sport == s }, today, zone, count) }
    }
    // Alapból az utolsó olyan hét van kijelölve, amelyben volt edzés.
    var selected by remember(list, today) {
        mutableIntStateOf(weekly(list, today, zone, count).indexOfLast { it.count > 0 }.takeIf { it >= 0 } ?: (count - 1))
    }
    fun value(t: Total) = if (byTime) t.seconds / 3600.0 else Units.distance(t.meters)
    fun weekStart(i: Int) = monday(today).minusWeeks((count - 1 - i).toLong())

    Panel {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Label(tr("Heti bontás", "Weekly"), Modifier.weight(1f))
            listOf(false to tr("Táv", "Distance"), true to tr("Idő", "Time")).forEach { (time, name) -> Choice(name, byTime == time) { byTime = time } }
        }
        val week = weekStart(selected)
        val sum = present.map { perSport.getValue(it)[selected] }
        Text(
            if (byTime) hours(sum.sumOf { it.seconds }) + tr(" óra", " h") else km(sum.sumOf { it.meters }),
            color = Ink, fontSize = 28.sp, fontWeight = FontWeight.Bold,
        )
        Text("${week.year}. ${week.format(weekFormat)} – ${week.plusDays(6).format(weekFormat)}", color = Muted, fontSize = 12.sp)
        Row(Modifier.padding(vertical = 8.dp)) {
            listOf(tr("12 hét", "12 wk") to 12, tr("6 hó", "6 mo") to 26, tr("1 év", "1 yr") to 52, tr("Minden", "All") to count).forEach { (name, weeks) ->
                Choice(name, window == last(weeks)) { window = last(weeks); zoomY = 1f }
            }
        }
        StackedBars(
            columns = (0 until count).map { i -> present.map { it.color to value(perSport.getValue(it)[i]) } },
            labels = (0 until count).map { weekStart(it).format(if (window.size * count > 30) monthFormat else weekFormat) },
            window = window, onWindow = { window = it },
            zoomY = zoomY, onZoomY = { zoomY = it },
            selected = selected, onSelect = { selected = it },
            format = { if (byTime) "%.0f ".format(it) + tr("óra", "h") else "%.0f ${Units.distanceUnit}".format(it) },
        )
        Text(tr("Húzd oldalra a régebbiekhez, két ujjal nagyíthatsz.", "Swipe for older weeks, pinch to zoom."), color = Muted, fontSize = 11.sp)
        Text(
            tr("A hét részletei", "Week details") + if (open) "  ▲" else "  ▼",
            Modifier.fillMaxWidth().clickable(onClick = toggle).padding(top = 12.dp),
            color = Ink, fontSize = 13.sp,
        )
        if (open) Breakdown(list.filter { monday(it.date(zone)) == week }, zone, show)
        if (present.size > 1) {
            Spacer(Modifier.height(12.dp))
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                present.forEach { s ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Dot(s.color, 8)
                        Spacer(Modifier.width(6.dp))
                        Text(s.label, color = Muted, fontSize = 12.sp)
                    }
                }
            }
        }
    }
}

/** Sportáganként a leghosszabb edzés. */
@Composable
internal fun Records(list: List<Workout>, open: (Workout) -> Unit) {
    val best = remember(list) {
        stackOrder.filter { it != Sport.OTHER && it != Sport.CAR }.mapNotNull { s ->
            list.filter { it.sport == s && it.meters > 0 }.maxByOrNull { it.meters }
        }
    }
    if (best.isEmpty()) return
    Panel {
        Label(tr("Leghosszabb távok", "Longest distances"))
        best.forEach { w ->
            Row(
                Modifier.fillMaxWidth().clickable { open(w) }.padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Dot(w.sport.color, 10)
                Spacer(Modifier.width(10.dp))
                Text(w.sport.label, Modifier.weight(1f), color = Ink)
                Text(km(w.meters), color = Ink, fontWeight = FontWeight.Bold)
            }
        }
    }
}

/** Lenyíló rész: sportáganként összesítve, alatta a legutóbbi edzések. */
@Composable
internal fun Breakdown(items: List<Workout>, zone: ZoneId, show: (Workout) -> Unit) {
    Column(Modifier.padding(top = 8.dp)) {
        stackOrder.forEach { sport ->
            val own = items.filter { it.sport == sport }
            if (own.isEmpty()) return@forEach
            val t = total(own)
            val heart = own.mapNotNull { it.heartRate }.let { if (it.isEmpty()) "" else " · ♥ ${it.average().toInt()}" }
            Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Dot(sport.color, 8)
                Spacer(Modifier.width(8.dp))
                Column {
                    Text("${sport.label} · ${km(t.meters)}", color = Ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    Text(tr("${t.count} aktivitás · ${hours(t.seconds)} óra · ${t.ascent.toInt()} m szint$heart", "${t.count} activities · ${hours(t.seconds)} h · ${t.ascent.toInt()} m ascent$heart"), color = Muted, fontSize = 12.sp)
                }
            }
        }
        if (items.isNotEmpty()) Label(tr("Legutóbbiak", "Recent"), Modifier.padding(top = 12.dp))
        items.take(8).forEach { w ->
            Row(Modifier.fillMaxWidth().clickable { show(w) }.padding(vertical = 7.dp)) {
                Text(w.date(zone).format(weekFormat), Modifier.width(72.dp), color = Muted, fontSize = 13.sp)
                Text(w.sport.label, Modifier.weight(1f), color = Ink, fontSize = 13.sp)
                Text("${km(w.meters)}  ›", color = Ink, fontSize = 13.sp)
            }
        }
    }
}

/** Edzéskártya, ami helyben lenyílik: fő számok, útvonal, pulzus. */
@Composable
internal fun WorkoutCard(w: Workout, zone: ZoneId, actions: Actions, open: Boolean, toggle: () -> Unit) {
    Column(Modifier.clip(RoundedCornerShape(18.dp)).background(Surface)) {
        WorkoutRow(w, zone) { toggle() }
        if (!open) return@Column
        var state by remember(w) { mutableStateOf<Pair<Boolean, Detail?>>(false to null) }
        LaunchedEffect(w) { state = true to actions.load(w) }
        val detail = state.second
        Column(Modifier.padding(start = 14.dp, end = 14.dp, bottom = 14.dp)) {
            Row {
                if (w.meters > 0 && w.seconds > 0) {
                    Stat(averageTitle(w.sport), speedText(w.sport, w.meters / w.seconds * 3.6), Modifier.weight(1f), speedUnit(w.sport))
                }
                Stat(tr("Szint", "Ascent"), "${w.ascent?.toInt() ?: 0}", Modifier.weight(1f), "m")
                detail?.fields?.firstOrNull { it.first == "total calories" }?.let {
                    Stat(tr("Kalória", "Calories"), it.second, Modifier.weight(1f))
                }
            }
            if (detail != null) {
                val points = detail.samples.mapNotNull { s -> if (s.lat != null && s.lon != null) s.lat to s.lon else null }
                if (points.size > 1) RouteMap(points, w.sport.color)
                else Text(tr("Ehhez nincs GPS-útvonal. Térkép a telefonon rögzített vagy FIT fájlból importált aktivitásnál van.", "No GPS route. Maps exist for phone recordings and imported FIT files."), color = Muted, fontSize = 12.sp)
                val heart = detail.samples.mapNotNull { it.heartRate }
                if (heart.size > 1) {
                    val times = detail.samples.filter { it.heartRate != null }.map { it.time ?: 0f }
                    AreaChart(tr("Pulzus", "Heart rate"), heart, Color(0xFFEB6263), times) { "%.0f bpm".format(it) }
                }
            } else if (state.first) {
                Text(tr("Ehhez nincs FIT fájl.", "No FIT file for this."), color = Muted, fontSize = 12.sp)
            }
            Text(
                tr("Minden részlet  ›", "All details  ›"),
                Modifier.fillMaxWidth().clickable { actions.open(w) }.padding(top = 12.dp),
                color = Accent, fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

/** Nyugalmi HRV a rövid, helyben végzett mérésekből, a saját átlaghoz viszonyítva. */
@Composable
internal fun Hrv(list: List<Workout>, today: LocalDate, zone: ZoneId, open: (Workout) -> Unit) {
    val measured = remember(list) { list.filter { it.restingMeasurement }.sortedBy { it.start } }
    val status = remember(list, today) { hrvStatus(list, today, zone) }
    Panel {
        Label(tr("Nyugalmi HRV (RMSSD)", "Resting HRV (RMSSD)"))
        val latest = measured.lastOrNull()
        if (latest == null) {
            Text(
                tr("Még nincs mérés. Bluetooth mellpánttal rögzíts fekve egy 2–5 perces aktivitást (a szenzorokat a Beállításokban kapcsold be).",
                    "No measurement yet. With a Bluetooth chest strap, record 2–5 minutes lying down (enable sensors in Settings)."),
                Modifier.padding(top = 6.dp), color = Muted, fontSize = 13.sp,
            )
            return@Panel
        }
        val week = measured.filter { it.start > latest.start - 7 * 86_400_000L }.mapNotNull { it.hrv }.average()
        if (status != null) {
            Text(
                when {
                    status.percent < 85 -> tr("Fáradt, pihenj", "Tired, rest")
                    status.percent < 95 -> tr("Kissé a szokásos alatt", "Slightly below usual")
                    status.percent <= 110 -> tr("Kipihent, a szokásos", "Recovered, usual")
                    else -> tr("A szokásosnál is jobb", "Better than usual")
                },
                Modifier.padding(top = 6.dp), color = Ink, fontSize = 22.sp, fontWeight = FontWeight.Bold,
            )
            Text(
                tr("Saját átlagod ${status.baseline.toInt()} ms (60 nap), a mostani ennek ${status.percent}%-a.",
                    "Your average is ${status.baseline.toInt()} ms (60 days); now ${status.percent}% of it."),
                color = Muted, fontSize = 12.sp,
            )
        } else {
            Text(
                tr("Értékeléshez mai vagy tegnapi mérés és előtte legalább 3 korábbi kell.", "A rating needs a measurement from today or yesterday and at least 3 earlier ones."),
                Modifier.padding(top = 6.dp), color = Muted, fontSize = 12.sp,
            )
        }
        Text(
            "${latest.hrv!!.toInt()} ms",
            Modifier.clickable { open(latest) }, color = Ink, fontSize = 32.sp, fontWeight = FontWeight.Bold,
        )
        Text("${latest.date(zone).format(weekFormat)} · ${tr("7 napos átlag", "7-day average")}: ${week.toInt()} ms", color = Muted, fontSize = 12.sp)
        if (measured.size > 1) {
            AreaChart(tr("Trend", "Trend"), measured.mapNotNull { it.hrv?.toFloat() }, Color(0xFF9887EF)) { "%.0f ms".format(it) }
        }
    }
}

/** Pulzusból és időből számolt becslés a terhelésre és a regenerációra. */
@Composable
internal fun LoadEstimate(list: List<Workout>, today: LocalDate, zone: ZoneId) {
    val max = remember(list, Heart.max) { maxOf(Heart.max, list.maxOfOrNull { it.heartRate ?: 0 } ?: 0) }
    val ratio = remember(list, today) { loadRatio(list, today, zone, max) }
    val rated = remember(list, today) { hrvStatus(list, today, zone) != null }
    val weeks = remember(list, today) {
        val byWeek = list.groupBy { monday(it.date(zone)) }
        (25 downTo 0).map { i -> byWeek[monday(today).minusWeeks(i.toLong())].orEmpty().sumOf { load(it, max) }.toFloat() }
    }
    val main = remember(list) {
        list.filter { metersPerBeat(it) != null }.groupBy { it.sport }.maxByOrNull { it.value.size }
    }
    Panel {
        Label(tr("Terhelés és regeneráció (becslés)", "Load and recovery (estimate)"))
        if (ratio != null && !rated) {
            Text(
                when {
                    ratio < 0.8 -> tr("Pihentebb a szokásosnál", "Fresher than usual")
                    ratio <= 1.3 -> tr("Szokásos terhelés", "Usual load")
                    else -> tr("Magas terhelés, érdemes pihenni", "High load, consider resting")
                },
                Modifier.padding(top = 6.dp), color = Ink, fontSize = 22.sp, fontWeight = FontWeight.Bold,
            )
            Text(tr("Az utolsó 7 nap a megelőző 6 hét heti átlagának ${(ratio * 100).toInt()}%-a (100% = szokásos).", "Last 7 days: ${(ratio * 100).toInt()}% of your weekly average over the 6 weeks before (100% = usual)."), color = Muted, fontSize = 12.sp)
        }
        Spacer(Modifier.height(10.dp))
        AreaChart(tr("Heti terhelés, 26 hét", "Weekly load, 26 weeks"), weeks, Color(0xFF9887EF)) { "%.0f ".format(it) + tr("pont", "pts") }
        if (main != null && main.value.size > 1) {
            val values = main.value.sortedBy { it.start }.takeLast(60).map { metersPerBeat(it)!!.toFloat() }
            Spacer(Modifier.height(10.dp))
            AreaChart("${main.key.label}: ${tr("méter / szívverés", "metres per heartbeat")}", values, main.key.color) { "%.2f m".format(it) }
        }
        Text(
            tr("Pulzusból és időtartamból számolt becslés, nem HRV és nem orvosi adat.", "Estimated from heart rate and duration; not HRV, not medical data."),
            Modifier.padding(top = 8.dp), color = Muted, fontSize = 11.sp,
        )
    }
}
