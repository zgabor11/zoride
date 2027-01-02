package app.zoride

import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import kotlin.math.abs

private val weekFormat get() = DateTimeFormatter.ofPattern(tr("MMM d.", "d MMM"), locale)
private val monthFormat get() = DateTimeFormatter.ofPattern(tr("yy. MMM", "MMM yy"), locale)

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

/** Kezdőlap: a fő számok, az utolsó aktivitás, a hónap, az év és a heti bontás. */
@Composable
fun HomeScreen(workouts: List<Workout>, today: LocalDate, zone: ZoneId, actions: Actions) {
    val list = remember(workouts) { workouts.sports }
    var expanded by rememberSaveable { mutableStateOf("") }
    val toggle = { key: String -> expanded = if (expanded == key) "" else key }
    Page {
        item {
            Column {
                Label(today.format(DateTimeFormatter.ofPattern(tr("MMM d., EEEE", "EEEE, d MMM"), locale)))
                Title("ZoRide")
            }
        }
        if (workouts.isEmpty()) item { EmptyCard(tr("Még nincs adat", "No data yet"), tr("A Beállításokban szinkronizálhatsz vagy importálhatsz.", "Sync or import in Settings.")) }
        if (list.isNotEmpty()) item { Hero(list, today, zone, expanded == "hero", { toggle("hero") }, actions.open) }
        if (list.isNotEmpty()) item { Advise(list, today, zone) }
        workouts.firstOrNull()?.let { last ->
            item { LastWorkout(last, today, zone, actions, expanded == "last") { toggle("last") } }
        }
        if (list.isNotEmpty()) {
            item { Periods(list, today, zone, expanded, toggle, actions.open) }
            item { Trend(list, today, zone, expanded == "trend", { toggle("trend") }, actions.open) }
        }
    }
}

/** Napló: minden aktivitás, sportágra és csillagra szűrve. */
@Composable
fun ActivitiesScreen(workouts: List<Workout>, zone: ZoneId, sport: Sport?, onSport: (Sport?) -> Unit, actions: Actions) {
    var onlyStarred by rememberSaveable { mutableStateOf(false) }
    val stars = LocalStars.current.keys
    val list = remember(workouts, sport, onlyStarred, stars) {
        workouts.filter { (sport == null || it.sport == sport) && (!onlyStarred || it.key in stars) }
    }
    var expanded by rememberSaveable { mutableStateOf("") }
    Page {
        item { Title(tr("Aktivitások", "Activities")) }
        item { SportFilter(sport, onSport, onlyStarred) { onlyStarred = !onlyStarred } }
        if (list.isEmpty()) {
            item {
                if (onlyStarred) EmptyCard(tr("Nincs csillagozott aktivitás", "No starred activities"), tr("A ☆ jelre koppintva csillagozhatsz.", "Tap ☆ to star one."))
                else EmptyCard(tr("Még nincs adat", "No data yet"), tr("A Beállításokban szinkronizálhatsz vagy importálhatsz.", "Sync or import in Settings."))
            }
        }
        item { Label("${tr("Összesen", "Total")} · ${list.size}") }
        items(list) { w ->
            val key = "w${w.start}${w.sport}"
            WorkoutCard(w, zone, actions, expanded == key) { expanded = if (expanded == key) "" else key }
        }
    }
}

/** Elemzés: egészség és kondíció, terhelés, HRV, évek, rekordok. */
@Composable
fun StatsScreen(workouts: List<Workout>, today: LocalDate, zone: ZoneId, health: Health, actions: Actions) {
    val list = remember(workouts) { workouts.sports }
    var expanded by rememberSaveable { mutableStateOf("") }
    val toggle = { key: String -> expanded = if (expanded == key) "" else key }
    Page {
        item { Title(tr("Elemzés", "Stats")) }
        item { Condition(list, health, actions.health) }
        item { AiCard(list, today, zone) }
        item { GarminCard() }
        item { Column(verticalArrangement = Arrangement.spacedBy(12.dp)) { GarminAnalysis(list, today, zone) } }
        item { SleepAndBody(health) }
        if (list.isNotEmpty()) {
            item { Plan(list, today, zone) }
            item { Compare(list, today, zone) }
            item { Hrv(list, today, zone, actions.open) }
            item { LoadEstimate(list, today, zone) }
            item { PowerCurve(list, today, zone, actions.open) }
            item { TrainingStress(list, today, zone) }
            item { Years(list, today, zone, expanded, toggle, actions.open) }
            item { Records(list, actions.open) }
        }
    }
}

@Composable
private fun Page(content: LazyListScope.() -> Unit) = LazyColumn(
    Modifier.fillMaxSize().background(Background),
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
    content = content,
)

@Composable
private fun EmptyCard(title: String, text: String) = Panel {
    Text(title, color = Ink, fontSize = 20.sp, fontWeight = FontWeight.Bold)
    Spacer(Modifier.height(8.dp))
    Text(text, color = Muted)
}

/** Kondíció- és egészségi adatok a Health Connectből, és amit ezekből becsülni lehet. */
/** Az utolsó 14 éjszaka és a testösszetétel, színes csempékkel. */
@Composable
private fun SleepAndBody(health: Health) {
    fun clock(minutes: Long) = "${minutes / 60}:%02d".format(minutes % 60)
    val known = health.nights.filter { it.second > 0 }
    Panel {
        Label(tr("Alvás és testösszetétel", "Sleep and body"))
        val tiles = listOf(
            Triple(tr("Múlt éjjel", "Last night"), health.sleepMinutes?.let { clock(it) } ?: "–", Color(0xFF9B7BFF)),
            Triple(tr("Átlag, 14 nap", "14-day average"), if (known.isEmpty()) "–" else clock(known.sumOf { it.second } / known.size), Color(0xFF00A9FF)),
            Triple(tr("Testzsír", "Body fat"), health.bodyFat?.let { "%.1f %%".format(it) } ?: "–", Color(0xFFFF7A00)),
            Triple(tr("Zsírmentes tömeg", "Lean mass"), health.leanMass?.let { Units.mass(it) } ?: "–", Color(0xFF39D353)),
        )
        tiles.chunked(2).forEach { pair ->
            Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                pair.forEach { (label, value, tint) ->
                    Column(Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(tint.copy(alpha = 0.18f)).padding(12.dp)) {
                        Text(label, color = Muted, fontSize = 12.sp, maxLines = 1)
                        Text(value, color = tint, fontSize = 28.sp, fontWeight = FontWeight.Black, maxLines = 1)
                    }
                }
            }
        }
        if (known.isNotEmpty()) {
            val longest = maxOf(known.maxOf { it.second }, 480L)
            Row(Modifier.fillMaxWidth().padding(top = 12.dp).height(80.dp), horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.Bottom) {
                health.nights.forEach { (_, minutes) ->
                    // Zöld: legalább 7 óra, narancs: 6-7 óra, piros: kevesebb.
                    val tint = if (minutes >= 420) Color(0xFF39D353) else if (minutes >= 360) Color(0xFFFF7A00) else Color(0xFFFF3B30)
                    Box(Modifier.weight(1f).height((80 * minutes / longest).toInt().dp).clip(RoundedCornerShape(3.dp)).background(tint))
                }
            }
            Text(tr("14 éjszaka · zöld: 7 óra felett, narancs: 6–7, piros: 6 alatt", "14 nights · green: 7 h+, orange: 6–7, red: under 6"), color = Muted, fontSize = 11.sp)
        }
    }
}

@Composable
private fun Condition(list: List<Workout>, health: Health, allow: () -> Unit) {
    val max = maxOf(Heart.max, list.maxOfOrNull { it.heartRate ?: 0 } ?: 0)
    val estimate = health.vo2max == null
    val vo2 = health.vo2max ?: estimateVo2max(max, health.restingHeartRate ?: Heart.rest.toLong())
    val values = listOf(
        (if (estimate) tr("VO₂max (becsült)", "VO₂max (est.)") else "VO₂max") to (vo2?.let { "%.0f".format(it) } ?: "–"),
        tr("Nyugalmi pulzus", "Resting HR") to ("${health.restingHeartRate ?: Heart.rest} bpm"),
        tr("Alvás", "Sleep") to (health.sleepMinutes?.let { "${it / 60}:%02d".format(it % 60) } ?: "–"),
        tr("Lépés ma", "Steps today") to (health.stepsToday?.toString() ?: "–"),
        tr("Testsúly", "Weight") to (health.weight?.let { Units.mass(it) } ?: "–"),
    )
    Panel {
        Label(tr("Kondíció és egészség", "Fitness and health"))
        values.chunked(2).forEach { pair ->
            Row(Modifier.padding(top = 12.dp)) {
                pair.forEach { (label, value) -> Stat(label, value, Modifier.weight(1f)) }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
        Text(
            tr("Adatok engedélyezése a Health Connectben  ›", "Allow data in Health Connect  ›"),
            Modifier.fillMaxWidth().clickable(onClick = allow).padding(top = 14.dp), color = Accent, fontWeight = FontWeight.SemiBold,
        )
        Text(
            tr("Csak az látszik, amit a telefon vagy más app (pl. Garmin Connect) beír a Health Connectbe.",
                "Only what your phone or other apps (e.g. Garmin Connect) write to Health Connect is shown."),
            Modifier.padding(top = 6.dp), color = Muted, fontSize = 11.sp,
        )
    }
}

@Composable
private fun SportFilter(selected: Sport?, onSport: (Sport?) -> Unit, onlyStarred: Boolean, toggleStarred: () -> Unit) {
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
private fun Dot(color: Color, size: Int) = Box(Modifier.size(size.dp).clip(CircleShape).background(color))

/** A fő szám: alapból az utolsó 30 nap, átkapcsolható az aktuális hétre. */
@Composable
private fun Hero(
    list: List<Workout>, today: LocalDate, zone: ZoneId, open: Boolean, toggle: () -> Unit, show: (Workout) -> Unit,
) {
    val week = remember(list, today) { weekly(list, today, zone, 2) }
    var thisWeek by rememberSaveable { mutableStateOf(false) }
    val quiet = !thisWeek
    val now = if (quiet) window(list, today, zone, 30) else week[1]
    val before = if (quiet) window(list, today.minusDays(30), zone, 30) else week[0]
    val difference = Units.distance(now.meters - before.meters)
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp))
            .background(Brush.linearGradient(listOf(Color(0xFF3A2116), Surface)))
            .clickable(onClick = toggle)
            .padding(20.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Label(if (quiet) tr("Utolsó 30 nap", "Last 30 days") else tr("Ezen a héten", "This week"), Modifier.weight(1f))
            Choice(tr("30 nap", "30 days"), !thisWeek) { thisWeek = false }
            Choice(tr("Hét", "Week"), thisWeek) { thisWeek = true }
        }
        Row(verticalAlignment = Alignment.Bottom) {
            Text("%.1f".format(locale, Units.distance(now.meters)), color = Ink, fontSize = 56.sp, fontWeight = FontWeight.Black)
            Text(" " + Units.distanceUnit, color = Muted, fontSize = 20.sp, modifier = Modifier.padding(bottom = 12.dp))
        }
        Text(
            (if (difference >= 0) "▲ " else "▼ ") + "%.1f ${Units.distanceUnit} ".format(locale, abs(difference)) +
                if (quiet) tr("az azt megelőző 30 naphoz képest", "vs the 30 days before") else tr("az előző héthez képest", "vs last week"),
            color = Muted, fontSize = 13.sp,
        )
        if (week[1].count == 0) Text(tr("Ezen a héten még nem volt aktivitás.", "No activity this week yet."), color = Muted, fontSize = 13.sp)
        Spacer(Modifier.height(16.dp))
        Row {
            Stat(tr("Idő", "Time"), hours(now.seconds), Modifier.weight(1f), tr("óra", "h"))
            Stat(tr("Aktivitás", "Activities"), "${now.count}", Modifier.weight(1f), tr("db", ""))
            Stat(tr("Szint", "Ascent"), "${now.ascent.toInt()}", Modifier.weight(1f), "m")
        }
        if (open) {
            val from = if (quiet) today.minusDays(29) else monday(today)
            Breakdown(list.filter { it.date(zone) in from..today }, zone, show)
        }
    }
}

@Composable
private fun LastWorkout(
    w: Workout, today: LocalDate, zone: ZoneId, actions: Actions, open: Boolean, toggle: () -> Unit,
) {
    val days = ChronoUnit.DAYS.between(w.date(zone), today)
    Column {
        Label(
            tr("Utolsó aktivitás", "Last activity") + " · " + when (days) { 0L -> tr("ma", "today"); 1L -> tr("tegnap", "yesterday"); else -> tr("$days napja", "$days days ago") },
            Modifier.padding(bottom = 6.dp),
        )
        WorkoutCard(w, zone, actions, open, toggle)
    }
}

/** Évek egymás mellett, mindegyikből az év eleje és a mai nap közti rész. */
/** Heti edzésterv a saját előzményekből; a pulzustartomány a nyugalmi és max. pulzusból (Karvonen). */
@Composable
private fun Plan(list: List<Workout>, today: LocalDate, zone: ZoneId) {
    val context = androidx.compose.ui.platform.LocalContext.current
    fun read(name: String) = java.io.File(context.filesDir, "garmin/$name.json").takeIf { it.exists() }?.readText().orEmpty()
    val tired = remember(today) { fatigue(parseDays(read("daily")), parseNights(read("sleep")), today) }
    val plan = remember(list, today, tired) { weekPlan(list, today, zone).let { if (tired == null) it else it.eased(today) } }
    fun beats(low: Int, high: Int) = "${Heart.rest + (Heart.max - Heart.rest) * low / 100}–${Heart.rest + (Heart.max - Heart.rest) * high / 100}"
    Panel {
        Label(tr("Heti terv (becslés)", "Week plan (estimate)"))
        Text(
            if (plan.recovery) tr("Az előző hét erős volt: most könnyebb hét.", "Last week was heavy: take it easier.")
            else if (plan.usualMinutes == 0) tr("Kevés a friss adat: óvatos újrakezdés.", "Little recent data: ease back in.")
            else tr("Az utolsó 4 hét átlaga (${plan.usualMinutes} perc) kicsit megemelve.", "Your 4-week average (${plan.usualMinutes} min), slightly raised."),
            color = Muted, fontSize = 12.sp,
        )
        tired?.let {
            val why = listOfNotNull(
                it.sleepMinutes?.let { m -> tr("kevés alvás (${m / 60}:%02d)".format(m % 60), "short sleep (${m / 60}:%02d)".format(m % 60)) },
                it.restingUp?.let { up -> tr("nyugalmi pulzus +$up", "resting HR +$up") },
            ).joinToString(", ")
            Text(tr("Ma és holnap csak könnyű: $why.", "Easy today and tomorrow: $why."), Modifier.padding(top = 6.dp), color = Color(0xFFFF7A00), fontSize = 14.sp, fontWeight = FontWeight.Bold)
        }
        plan.days.forEach { day ->
            val (name, tint, range) = when (day.effort) {
                PlanEffort.EASY -> Triple(tr("Könnyű", "Easy"), Color(0xFF39D353), beats(60, 70))
                PlanEffort.HARD -> Triple(tr("Intervall", "Intervals"), Color(0xFFFF3B30), beats(80, 90))
                PlanEffort.LONG -> Triple(tr("Hosszú", "Long"), Color(0xFF00A9FF), beats(65, 75))
            }
            Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    (if (day.done) "✓ " else "") + day.date.format(DateTimeFormatter.ofPattern("EEEE", locale)),
                    Modifier.weight(1.2f), color = if (day.date == today) Ink else Muted,
                    fontSize = 14.sp, fontWeight = if (day.date == today) FontWeight.Black else FontWeight.Normal,
                )
                Column(Modifier.weight(1.2f)) {
                    Text(name, color = tint, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    Text(tr("pulzus $range", "HR $range"), color = Muted, fontSize = 11.sp)
                }
                Text("${day.minutes} " + tr("perc", "min"), color = Ink, fontSize = 20.sp, fontWeight = FontWeight.Black)
            }
        }
        Text(
            tr("✓ = azon a napon volt aktivitás. Nem orvosi tanács.", "✓ = you were active that day. Not medical advice."),
            Modifier.padding(top = 8.dp), color = Muted, fontSize = 11.sp,
        )
    }
}

/** Hét a héttel, hónap a hónappal: a folyó időszak az előző ugyanannyi napjával, és az utolsó nyolc időszak. */
@Composable
private fun Compare(list: List<Workout>, today: LocalDate, zone: ZoneId) {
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
private fun Years(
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
private fun Periods(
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
private fun Trend(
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

@Composable
private fun Choice(name: String, selected: Boolean, onClick: () -> Unit) = Text(
    name,
    Modifier.clip(CircleShape).background(if (selected) Raised else Color.Transparent)
        .clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 6.dp),
    color = if (selected) Ink else Muted, fontSize = 13.sp,
)

/** Sportáganként a leghosszabb edzés. */
@Composable
private fun Records(list: List<Workout>, open: (Workout) -> Unit) {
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

@Composable
private fun WorkoutRow(w: Workout, zone: ZoneId, open: (Workout) -> Unit) {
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

/** Lenyíló rész: sportáganként összesítve, alatta a legutóbbi edzések. */
@Composable
private fun Breakdown(items: List<Workout>, zone: ZoneId, show: (Workout) -> Unit) {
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
private fun WorkoutCard(w: Workout, zone: ZoneId, actions: Actions, open: Boolean, toggle: () -> Unit) {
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
private fun Hrv(list: List<Workout>, today: LocalDate, zone: ZoneId, open: (Workout) -> Unit) {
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
private fun LoadEstimate(list: List<Workout>, today: LocalDate, zone: ZoneId) {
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

/** Mai javaslat a közelmúlt terheléséből. */
@Composable
private fun Advise(list: List<Workout>, today: LocalDate, zone: ZoneId) {
    val r = remember(list, today) {
        recommend(list, today, zone, maxOf(Heart.max, list.maxOfOrNull { it.heartRate ?: 0 } ?: 0))
    } ?: return
    val title = when (r.advice) {
        Advice.RESTART -> tr("Könnyű újrakezdés", "Ease back in")
        Advice.REST -> tr("Ma pihenj", "Rest today")
        Advice.EASY -> tr("Könnyű aktivitás", "Take it easy")
        Advice.NORMAL -> tr("Szokásos aktivitás", "A normal session")
        Advice.HARD -> tr("Mehet intenzívebben", "Good day to push")
    }
    val why = when {
        r.hrv != null -> tr("HRV ${r.hrv.latest.toInt()} ms, a saját átlagod ${r.hrv.baseline.toInt()} ms (${r.hrv.percent}%).",
            "HRV ${r.hrv.latest.toInt()} ms vs your average ${r.hrv.baseline.toInt()} ms (${r.hrv.percent}%).")
        r.advice == Advice.RESTART -> tr("Két hétnél régebben mozogtál utoljára.", "Your last activity was over two weeks ago.")
        r.daysInRow >= 2 -> tr("${r.daysInRow} egymást követő napon mozogtál.", "You have been active ${r.daysInRow} days in a row.")
        r.ratio != null -> tr("Az utolsó 7 nap a szokásos terhelés ${(r.ratio * 100).toInt()}%-a.", "Last 7 days: ${(r.ratio * 100).toInt()}% of your usual load.")
        else -> tr("A legutóbbi aktivitásaid alapján.", "Based on your recent activities.")
    }
    Panel {
        Label(tr("Mai javaslat (becslés)", "Today's suggestion (estimate)"))
        Text(title, Modifier.padding(top = 6.dp), color = Ink, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        if (r.minutes > 0) Text("${r.sport.label} · ${tr("kb.", "about")} ${r.minutes} ${tr("perc", "min")}", color = r.sport.color, fontSize = 15.sp)
        Text(why, color = Muted, fontSize = 12.sp)
    }
}
