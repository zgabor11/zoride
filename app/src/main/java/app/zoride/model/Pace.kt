package app.zoride.model

import app.zoride.data.Sample
import kotlin.math.roundToInt

/** Futásnál és sétánál a sebesség helyett tempó (perc/km) látszik, a cadence helyett a lépés. */
val Sport.onFoot: Boolean get() = this == Sport.RUN || this == Sport.WALK

/** "5:00" alakú tempó a km/h-ból; álló helyzetben (1 km/h alatt) "–". */
fun paceText(kmh: Double): String {
    if (kmh < 1) return "–"
    val seconds = (3600 / Units.speed(kmh)).roundToInt()
    return "%d:%02d".format(seconds / 60, seconds % 60)
}

/** Sebesség km/h-ban, vagy gyalog tempóként. */
fun speedText(sport: Sport, kmh: Double?): String = when {
    kmh == null -> "–"
    sport.onFoot -> paceText(kmh)
    else -> "%.1f".format(locale, Units.speed(kmh))
}

fun speedUnit(sport: Sport): String = if (sport.onFoot) "min/${Units.distanceUnit}" else Units.speedUnit

fun speedTitle(sport: Sport): String = if (sport.onFoot) tr("Tempó", "Pace") else tr("Sebesség", "Speed")

fun averageTitle(sport: Sport): String = if (sport.onFoot) tr("Átlagtempó", "Avg pace") else tr("Átlagsebesség", "Avg speed")

/**
 * Gyorsulás (m/s², lassításnál negatív) két egymást követő mérés között, simítás nélkül, hogy a
 * hirtelen váltás is látsszon. A GPS másodpercenként egyszer mér.
 */
fun accelerationCurve(samples: List<Sample>): List<Float?> = samples.indices.map { i ->
    if (i == 0) return@map null
    val now = samples[i].time ?: return@map null
    val speed = samples[i].speed ?: return@map null
    val before = samples[i - 1].speed ?: return@map null
    val elapsed = now - (samples[i - 1].time ?: return@map null)
    // Hosszabb kihagyás (szünet) után nincs értelmes gyorsulás.
    if (elapsed <= 0 || elapsed > 5) null else ((speed - before) / elapsed).coerceIn(-15f, 15f)
}

/**
 * Energiafelhasználás kcal/km-ben (vagy kcal/mérföld) pontonként, az utolsó legalább 200 méterre;
 * a kerékpárnál, futásnál és sétánál a becsült teljesítményből, illetve sebességből.
 */
fun energyCurve(sport: Sport, samples: List<Sample>, weight: Int): List<Float?> {
    val burnt = DoubleArray(samples.size)
    for (i in 1 until samples.size) {
        val speed = samples[i].speed ?: 0f
        val seconds = ((samples[i].time ?: 0f) - (samples[i - 1].time ?: 0f)).coerceIn(0f, 10f)
        burnt[i] = burnt[i - 1] + if (speed > 0.5f) calories(sport, speed, samples[i].power?.toDouble(), weight, seconds) else 0.0
    }
    var back = 0
    return samples.indices.map { i ->
        val here = samples[i].distance ?: return@map null
        while (back + 1 < i && here - (samples[back + 1].distance ?: here) >= 200) back++
        val length = here - (samples[back].distance ?: return@map null)
        if (length < 200) null else ((burnt[i] - burnt[back]) / length * Units.meters).toFloat()
    }
}
