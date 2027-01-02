package app.zoride.garmin

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.zoride.model.Heart
import app.zoride.model.Workout
import app.zoride.model.date
import app.zoride.model.total
import app.zoride.model.tr
import app.zoride.ui.Ink
import app.zoride.ui.Label
import app.zoride.ui.Muted
import app.zoride.ui.Panel
import app.zoride.ui.charts.AreaChart
import app.zoride.ui.color
import java.io.File
import java.time.LocalDate
import java.time.ZoneId
import org.json.JSONArray
import org.json.JSONObject

data class Day(val date: String, val rest: Int?, val moderate: Int, val vigorous: Int, val goal: Int, val steps: Int, val stress: Double?, val kcal: Int)

data class Night(val date: String, val total: Int, val deep: Int, val rem: Int, val light: Int)

private fun JSONArray.objects() = (0 until length()).mapNotNull { optJSONObject(it) }

fun parseDays(text: String): List<Day> = runCatching {
    JSONObject(text).getJSONArray("data").objects().map { o ->
        val heart = o.optJSONObject("heartRate")
        val minutes = o.optJSONObject("intensityMinutes")
        val stress = o.optJSONObject("stress")
        Day(
            o.getString("calendarDate"),
            heart?.optInt("restingValue")?.takeIf { it > 0 },
            minutes?.optInt("moderate") ?: 0, minutes?.optInt("vigorous") ?: 0, minutes?.optInt("goal") ?: 0,
            o.optJSONObject("movement")?.optJSONObject("steps")?.optInt("value") ?: 0,
            stress?.let { (it.optDouble("mediumStressProportion", 0.0) + it.optDouble("highStressProportion", 0.0)) * 100 },
            o.optJSONObject("calories")?.optInt("burnedActive") ?: 0,
        )
    }.sortedBy { it.date }
}.getOrDefault(emptyList())

fun parseNights(text: String): List<Night> = runCatching {
    JSONArray(text).objects().filter { it.optInt("sleepTimeSeconds") > 0 }.map {
        Night(it.getString("calendarDate"), it.optInt("sleepTimeSeconds"), it.optInt("deepSleepSeconds"), it.optInt("remSleepSeconds"), it.optInt("lightSleepSeconds"))
    }.sortedBy { it.date }
}.getOrDefault(emptyList())

private fun hm(seconds: Int) = "${seconds / 3600}:%02d".format(seconds % 3600 / 60)

/** Szöveges megállapítások a Garmin napi adataiból és a saját edzéstörténetből; a szín a hangnem. */
fun findings(days: List<Day>, nights: List<Night>, list: List<Workout>, today: LocalDate, zone: ZoneId): List<Pair<String, Int>> = buildList {
    fun note(text: String, tone: Int) { add(text to tone) }
    val rest = days.mapNotNull { it.rest }
    if (rest.size >= 14) {
        val recent = rest.takeLast(7).average()
        val before = rest.dropLast(7).average()
        val change = recent - before
        note(
            tr("Nyugalmi pulzus: 7 napos átlag %.0f, előtte %.0f. ", "Resting HR: 7-day average %.0f, before %.0f. ").format(recent, before) +
                if (change >= 3) tr("Emelkedett: fáradtság, betegség vagy kevés alvás jele lehet.", "Raised: may mean fatigue, illness or poor sleep.")
                else if (change <= -2) tr("Javult, jól regenerálódsz.", "Improved, you are recovering well.")
                else tr("Stabil.", "Stable."),
            if (change >= 3) 2 else 0,
        )
    }
    if (nights.size >= 3) {
        val last = nights.takeLast(7)
        val average = last.sumOf { it.total } / last.size
        val deep = last.sumOf { it.deep } * 100 / last.sumOf { it.total }
        note(
            tr("Alvás: átlag ${hm(average)} (utolsó ${last.size} mért éjszaka), mélyalvás $deep%. ", "Sleep: ${hm(average)} on average (${last.size} nights), deep $deep%. ") +
                if (average < 7 * 3600) tr("7 óra alatt: intervall előtt aludj többet.", "Under 7 h: sleep more before hard sessions.")
                else tr("Elegendő.", "Enough."),
            if (average < 6 * 3600) 2 else if (average < 7 * 3600) 1 else 0,
        )
    }
    val week = days.takeLast(7)
    val goal = week.lastOrNull()?.goal ?: 0
    if (goal > 0) {
        val done = week.sumOf { it.moderate + 2 * it.vigorous }
        note(tr("Intenzív percek 7 nap alatt: $done a $goal perces célból.", "Intensity minutes in 7 days: $done of $goal."), if (done >= goal) 0 else 1)
    }
    fun between(from: LocalDate, until: LocalDate) = list.filter { it.date(zone) >= from && it.date(zone) < until }
    val now = total(between(today.minusDays(27), today.plusDays(1)))
    val past = total(between(today.minusYears(1).minusDays(27), today.minusYears(1).plusDays(1)))
    if (past.meters > 1000) {
        val change = (now.meters / past.meters - 1) * 100
        note(
            tr("Utolsó 28 nap: %.0f km, tavaly ilyenkor %.0f km (%+.0f%%).", "Last 28 days: %.0f km, a year ago %.0f km (%+.0f%%).")
                .format(now.meters / 1000, past.meters / 1000, change),
            if (change < -15) 1 else 0,
        )
    }
    val rated = between(today.minusDays(89), today.plusDays(1)).filter { it.heartRate != null }
    if (rated.size >= 8) {
        fun share(range: IntRange): Int {
            val seconds = rated.filter { (it.heartRate!! - Heart.rest) * 100 / (Heart.max - Heart.rest).coerceAtLeast(1) in range }.sumOf { it.seconds }
            return (seconds * 100 / rated.sumOf { it.seconds }.coerceAtLeast(1)).toInt()
        }
        val easy = share(-100..59)
        val middle = share(60..74)
        val hard = share(75..200)
        note(
            tr("Intenzitás 90 nap alatt (átlagpulzus szerint): könnyű $easy%, közepes $middle%, kemény $hard%. ", "Intensity over 90 days (by average HR): easy $easy%, moderate $middle%, hard $hard%. ") +
                if (middle > 40) tr("Sok a „se könnyű, se kemény”: a javasolt arány kb. 80% könnyű.", "Much is in between: about 80% easy is usually advised.")
                else if (hard < 5) tr("Heti egy intervall sokat adna.", "One weekly interval session would help.")
                else tr("Jó az arány.", "Good balance."),
            if (middle > 40) 1 else 0,
        )
    }
}

@Composable
fun GarminAnalysis(list: List<Workout>, today: LocalDate, zone: ZoneId) {
    val context = LocalContext.current
    if (!remember { GarminApi.hasKey(context) }) return
    fun read(name: String) = File(context.filesDir, "garmin/$name.json").takeIf { it.exists() }?.readText().orEmpty()
    val days = remember { parseDays(read("daily")) }
    val nights = remember { parseNights(read("sleep")) }
    val texts = remember(list, today) { findings(days, nights, list, today, zone) }
    if (texts.isNotEmpty()) Panel {
        Label(tr("Elemzés (Garmin + előzmények)", "Analysis (Garmin + history)"))
        texts.forEach { (text, tone) ->
            val tint = listOf(Color(0xFF39D353), Color(0xFFFF7A00), Color(0xFFFF3B30))[tone]
            Row(Modifier.padding(top = 10.dp)) {
                Box(Modifier.padding(top = 3.dp, end = 10.dp).width(5.dp).height(34.dp).clip(RoundedCornerShape(3.dp)).background(tint))
                Text(text, color = Ink, fontSize = 14.sp)
            }
        }
    }
    if (nights.isNotEmpty()) Panel {
        Label(tr("Alvásfázisok", "Sleep stages"))
        val longest = nights.maxOf { it.total }.coerceAtLeast(8 * 3600)
        nights.takeLast(14).forEach { night ->
            Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(night.date.drop(5), Modifier.width(46.dp), color = Muted, fontSize = 12.sp)
                Row(Modifier.weight(1f).height(14.dp), horizontalArrangement = Arrangement.spacedBy(1.dp)) {
                    listOf(night.deep to Color(0xFF5B3FD9), night.rem to Color(0xFF00A9FF), night.light to Color(0xFF9B7BFF)).forEach { (seconds, tint) ->
                        if (seconds > 0) Box(Modifier.weight(seconds.toFloat()).height(14.dp).background(tint))
                    }
                    if (longest > night.total) Box(Modifier.weight((longest - night.total).toFloat()))
                }
                Text(hm(night.total), Modifier.width(44.dp).padding(start = 6.dp), color = Ink, fontSize = 13.sp)
            }
        }
        Column(Modifier.fillMaxWidth().padding(top = 8.dp)) {
            val rem = if (nights.any { it.rem > 0 }) tr(" · kék: REM", " · blue: REM") else ""
            Text(tr("Sötétlila: mély$rem · világoslila: könnyű", "Dark purple: deep$rem · light purple: light"), color = Muted, fontSize = 11.sp)
        }
    }
    val rest = days.mapNotNull { it.rest?.toFloat() }
    if (rest.size > 1) Panel {
        AreaChart(tr("Nyugalmi pulzus, 28 nap", "Resting HR, 28 days"), rest, Color(0xFFFF2D2D)) { "%.0f bpm".format(it) }
    }
    val stress = days.mapNotNull { it.stress?.toFloat() }
    if (stress.size > 1) Panel {
        AreaChart(tr("Közepes és magas stressz, a nap %-a", "Medium and high stress, % of day"), stress, Color(0xFFFF7A00)) { "%.0f%%".format(it) }
    }
    if (days.size > 1) Panel {
        AreaChart(tr("Lépés naponta", "Steps per day"), days.map { it.steps.toFloat() }, Color(0xFF17C964)) { "%.0f".format(it) }
    }
}
