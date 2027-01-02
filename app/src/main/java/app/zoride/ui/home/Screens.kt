package app.zoride.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import app.zoride.ai.AiCard
import app.zoride.data.Health
import app.zoride.garmin.GarminAnalysis
import app.zoride.garmin.GarminCard
import app.zoride.model.Sport
import app.zoride.model.Total
import app.zoride.model.Workout
import app.zoride.model.locale
import app.zoride.model.sports
import app.zoride.model.tr
import app.zoride.ui.Actions
import app.zoride.ui.Label
import app.zoride.ui.LocalStars
import app.zoride.ui.Title
import app.zoride.ui.detail.PowerCurve
import app.zoride.ui.detail.TrainingStress
import app.zoride.ui.key
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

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
            item { WeekTrend(list, today, zone, expanded == "trend", { toggle("trend") }, actions.open) }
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
