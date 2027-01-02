package app.zoride.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.zoride.data.Health
import app.zoride.data.estimateVo2max
import app.zoride.garmin.parseDays
import app.zoride.garmin.parseNights
import app.zoride.model.Advice
import app.zoride.model.Heart
import app.zoride.model.PlanEffort
import app.zoride.model.Units
import app.zoride.model.Workout
import app.zoride.model.date
import app.zoride.model.eased
import app.zoride.model.fatigue
import app.zoride.model.hours
import app.zoride.model.locale
import app.zoride.model.monday
import app.zoride.model.recommend
import app.zoride.model.tr
import app.zoride.model.vo2max
import app.zoride.model.weekPlan
import app.zoride.model.weekly
import app.zoride.model.window
import app.zoride.ui.Accent
import app.zoride.ui.Actions
import app.zoride.ui.Ink
import app.zoride.ui.Label
import app.zoride.ui.Muted
import app.zoride.ui.Panel
import app.zoride.ui.Stat
import app.zoride.ui.Surface
import app.zoride.ui.color
import app.zoride.ui.detail.clock
import app.zoride.ui.detail.title
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import kotlin.math.abs

/** Kondíció- és egészségi adatok a Health Connectből, és amit ezekből becsülni lehet. */
/** Az utolsó 14 éjszaka és a testösszetétel, színes csempékkel. */
@Composable
internal fun SleepAndBody(health: Health) {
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
internal fun Condition(list: List<Workout>, health: Health, allow: () -> Unit) {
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

/** A fő szám: alapból az utolsó 30 nap, átkapcsolható az aktuális hétre. */
@Composable
internal fun Hero(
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
internal fun LastWorkout(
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
internal fun Plan(list: List<Workout>, today: LocalDate, zone: ZoneId) {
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

/** Mai javaslat a közelmúlt terheléséből. */
@Composable
internal fun Advise(list: List<Workout>, today: LocalDate, zone: ZoneId) {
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
