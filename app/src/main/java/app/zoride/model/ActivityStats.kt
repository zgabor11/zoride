package app.zoride.model

import app.zoride.data.Detail
import app.zoride.data.Sample
import app.zoride.ui.detail.title

/** Egy adatcsoport: cím és (címke, érték, egység) sorok. */
data class Section(val title: String, val rows: List<Triple<String, String, String>>)

private fun text(value: Double?, decimals: Int = 0) = value?.let { "%.${decimals}f".format(locale, it) } ?: "–"

private fun duration(seconds: Long?) =
    seconds?.let { "%d:%02d:%02d".format(it / 3600, it % 3600 / 60, it % 60) } ?: "–"

/** Mozgásban töltött idő: a 1,8 km/h-nál gyorsabb szakaszok összege. */
fun movingSeconds(samples: List<Sample>): Long? {
    var total = 0.0
    var seen = false
    samples.zipWithNext { a, b ->
        val speed = b.speed
        val from = a.time
        val to = b.time
        if (speed != null && from != null && to != null) {
            seen = true
            // A 10 mp-nél hosszabb lyuk szünet volt.
            if (speed > 0.5f && to - from <= 10f) total += to - from
        }
    }
    return if (seen) total.toLong() else null
}

/**
 * Minden aktivitáshoz ugyanazok a csoportok és sorok, ugyanabban a sorrendben;
 * ami nincs meg, „–”. Így egy adat csak egyszer, egy mértékegységben jelenik meg.
 */
fun activitySections(w: Workout, detail: Detail?, weight: Int): List<Section> {
    val samples = detail?.samples.orEmpty()
    val session = detail?.stats.orEmpty()
    fun all(value: (Sample) -> Float?) = samples.mapNotNull(value)
    fun highest(value: (Sample) -> Float?) = all(value).maxOrNull()?.toDouble()
    fun lowest(value: (Sample) -> Float?) = all(value).minOrNull()?.toDouble()
    fun mean(values: List<Float>) = values.takeIf { it.isNotEmpty() }?.average()

    // Mozgási idő nem lehet több a mért időnél.
    val moving = movingSeconds(samples)?.coerceAtMost(w.seconds)
    val average = if (w.seconds > 0 && w.meters > 0) w.meters / w.seconds * 3.6 else null
    val pedalling = all { it.cadence }.filter { it > 0 }
    val power = all { it.power }
    // Ugyanaz az érték, ahol a görbe véget ér; minták nélkül az összesítő adatokból.
    val vo2 = vo2maxCurve(w.sport, samples, weight).lastOrNull()?.first?.toDouble()
        ?: vo2max(w.sport, w.meters, w.seconds, w.heartRate, mean(power)?.toInt(), weight)
    val steps = session["cycles"]?.takeIf { w.sport == Sport.RUN || w.sport == Sport.WALK }?.times(2)

    return listOf(
        Section(
            tr("Táv és idő", "Distance and time"),
            listOf(
                Triple(tr("Táv", "Distance"), text(Units.distance(w.meters), 2), Units.distanceUnit),
                Triple(tr("Idő", "Time"), duration(w.seconds), ""),
                Triple(tr("Mozgási idő", "Moving time"), duration(moving), ""),
                Triple(tr("Teljes idő", "Elapsed time"), duration(session["elapsed"]?.toLong() ?: samples.lastOrNull()?.time?.toLong()), ""),
                Triple(tr("Kalória", "Calories"), text(session["calories"]), "kcal"),
                Triple(tr("Lépés", "Steps"), text(steps), ""),
            ),
        ),
        Section(
            speedTitle(w.sport),
            listOf(
                Triple(tr("Átlag", "Average"), speedText(w.sport, average), speedUnit(w.sport)),
                Triple(tr("Mozgási átlag", "Moving average"), speedText(w.sport, moving?.takeIf { it > 0 }?.let { w.meters / it * 3.6 }), speedUnit(w.sport)),
                Triple(tr("Maximum", "Max"), speedText(w.sport, (highest { it.speed } ?: session["maxSpeed"])?.times(3.6)), speedUnit(w.sport)),
            ) + (if (w.sport.onFoot) emptyList() else listOf(Triple(tr("Átlagtempó", "Avg pace"), average?.let { paceText(it) } ?: "–", "/" + Units.distanceUnit))),
        ),
        Section(
            tr("Pulzus és kondíció", "Heart rate and fitness"),
            listOf(
                Triple(tr("Átlagpulzus", "Avg HR"), w.heartRate?.toString() ?: "–", "bpm"),
                Triple(tr("Max. pulzus", "Max HR"), text(highest { it.heartRate } ?: session["maxHeartRate"]), "bpm"),
                Triple("Training effect", text(session["trainingEffect"], 1), ""),
                Triple(tr("VO₂max (becs.)", "VO₂max (est.)"), text(vo2, 1), ""),
                Triple("HRV (RMSSD)", text(w.hrv), "ms"),
            ),
        ),
        Section(
            tr("Magasság", "Elevation"),
            listOf(
                Triple(tr("Emelkedés", "Ascent"), text(w.ascent), "m"),
                Triple(tr("Ereszkedés", "Descent"), text(session["descent"]), "m"),
                Triple(tr("Legalacsonyabb", "Lowest"), text(lowest { it.altitude }), "m"),
                Triple(tr("Legmagasabb", "Highest"), text(highest { it.altitude }), "m"),
            ),
        ),
        Section(
            tr("Cadence és teljesítmény", "Cadence and power"),
            listOf(
                Triple(tr("Átlag cadence", "Avg cadence"), text(mean(pedalling).takeIf { !w.sport.onFoot }), tr("/perc", "rpm")),
                Triple(tr("Max. cadence", "Max cadence"), text(pedalling.maxOrNull()?.toDouble().takeIf { !w.sport.onFoot }), tr("/perc", "rpm")),
                Triple(tr("Átlagteljesítmény", "Avg power"), text(mean(power)), "W"),
                Triple(tr("Max. teljesítmény", "Max power"), text(power.maxOrNull()?.toDouble()), "W"),
            ),
        ),
        Section(
            tr("Hőmérséklet", "Temperature"),
            listOf(
                Triple(tr("Átlag", "Average"), text(mean(all { it.temperature }), 1), "°C"),
                Triple(tr("Minimum", "Min"), text(lowest { it.temperature }), "°C"),
                Triple(tr("Maximum", "Max"), text(highest { it.temperature }), "°C"),
            ),
        ),
    )
}
