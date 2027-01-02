package hu.zg.edzes

import kotlin.math.abs

/** Egy időpont a pályán: eltelt mozgási idő, megtett út, magasság. */
data class Mark(val seconds: Float, val meters: Double, val altitude: Double?, val power: Double? = null, val heart: Double? = null)

/** Egy kilométer (vagy a végén a maradék). [speed] km/h, [climb] a szintkülönbség méterben. */
data class Split(val km: Double, val seconds: Float, val speed: Float, val climb: Double?, val power: Int? = null, val heart: Int? = null)

/** [unit] méterenként egy szakasz: kilométer vagy mérföld. */
fun splits(marks: List<Mark>, unit: Double = 1000.0): List<Split> {
    if (marks.size < 2) return emptyList()
    val result = mutableListOf<Split>()
    var start = marks.first()
    var boundary = start.meters + unit
    val watts = mutableListOf<Double>()
    val beats = mutableListOf<Double>()
    fun close(end: Mark) {
        val meters = end.meters - start.meters
        val seconds = end.seconds - start.seconds
        if (meters <= 0 || seconds <= 0) return
        val from = start.altitude
        val to = end.altitude
        val climb = if (from != null && to != null) to - from else null
        val power = watts.takeIf { it.isNotEmpty() }?.average()?.toInt()
        result.add(Split(meters / unit, seconds, (meters / seconds * 3.6).toFloat(), climb, power, beats.takeIf { it.isNotEmpty() }?.average()?.toInt()))
        watts.clear()
        beats.clear()
    }
    marks.zipWithNext { a, b ->
        b.power?.let { watts.add(it) }
        b.heart?.let { beats.add(it) }
        while (b.meters >= boundary && b.meters > a.meters) {
            // A kilométerhatár ideje a két mérés között arányosan.
            val part = (boundary - a.meters) / (b.meters - a.meters)
            val at = Mark((a.seconds + (b.seconds - a.seconds) * part).toFloat(), boundary, b.altitude ?: a.altitude)
            close(at)
            start = at
            boundary += unit
        }
    }
    if (marks.last().meters - start.meters >= 50) close(marks.last())
    return result
}

/** Lejtő százalékban, legalább 50 méteres szakaszon; magasság nélkül null. */
fun grade(marks: List<Mark>): Double? {
    val last = marks.lastOrNull() ?: return null
    val to = last.altitude ?: return null
    var i = marks.lastIndex
    while (i >= 0 && last.meters - marks[i].meters < 50) i--
    val base = marks.getOrNull(i) ?: return null
    val from = base.altitude ?: return null
    return ((to - from) / (last.meters - base.meters) * 100).coerceIn(-45.0, 45.0)
}

/**
 * Becsült leadott teljesítmény wattban. Kerékpárnál a gördülési, emelkedési és légellenállásból
 * (12 kg-os géppel, szélcsendben), futásnál a tempóból. Más aktivitásnál null.
 */
fun power(sport: Sport, speed: Float, gradePercent: Double, weight: Int): Double? = when (sport) {
    Sport.BIKE -> {
        val mass = weight.toDouble() + Bike.weight
        val v = speed.toDouble()
        val force = mass * 9.81 * (Bike.rolling + gradePercent / 100) + 0.5 * 1.2 * 0.5 * v * v
        (force * v / 0.95).coerceAtLeast(0.0)
    }
    Sport.RUN -> 1.04 * weight * speed * (1 + abs(gradePercent) / 100 * 3)
    // Gyaloglásnál a sík úton vett energiaigény nagyjából fele a futásénak.
    Sport.WALK -> 0.52 * weight * speed * (1 + abs(gradePercent) / 100 * 3)
    else -> null
}

/**
 * E-bike-on a kerekek hajtásához szükséges [need] wattból ennyit ad a kerékpáros. A motor a saját erőnk
 * [assist] szerinti többszörösét teszi hozzá (Eco 50%, Tour 120%, eMTB 120–300% az erőkifejtéssel nőve,
 * Turbo 300%), legfeljebb a fokozat csúcsteljesítményéig. Ha a motor letilt ([limit]), 25 km/h fölött
 * 27 km/h-ig elfogy a rásegítés; a nem dolgozó motor ellenállását is le kell tekerni.
 */
fun riderPower(need: Double, speed: Float, assist: Int, limit: Boolean = Bike.limit): Double {
    if (need <= 0) return 0.0
    val kmh = speed * 3.6
    val drag = 8 + 0.6 * kmh
    val help = when {
        assist == 0 -> 0.0
        limit -> ((27 - kmh) / 2).coerceIn(0.0, 1.0)
        else -> 1.0
    }
    val total = need + drag * (1 - help)
    fun motor(rider: Double): Double {
        val support = when (assist) {
            1 -> 0.5
            2 -> 1.2
            3 -> 1.2 + 1.8 * ((rider - 50) / 150).coerceIn(0.0, 1.0)
            4 -> 3.0
            else -> 0.0
        }
        val peak = when (assist) { 1 -> 150.0; 2 -> 300.0; else -> 600.0 }
        return minOf(support * rider, peak) * help
    }
    // A rider + motor(rider) szigorúan nő, ezért felezéssel megtalálható.
    var low = 0.0
    var high = total
    repeat(30) {
        val middle = (low + high) / 2
        if (middle + motor(middle) < total) low = middle else high = middle
    }
    return high
}

/** Becsült energiafelhasználás kcal-ban [seconds] idő alatt. */
fun calories(sport: Sport, speed: Float, watts: Double?, weight: Int, seconds: Float): Double {
    val kmh = speed * 3.6
    // Kerékpárnál a mechanikai kJ jó közelítése a felhasznált kcal-nak.
    if (sport == Sport.BIKE && watts != null) return (watts * seconds / 1000).coerceAtLeast(weight * 1.5 * seconds / 3600)
    val met = when (sport) {
        Sport.RUN -> maxOf(2.0, kmh)
        Sport.WALK -> (1.5 + kmh * 0.6).coerceAtMost(8.0)
        Sport.SWIM -> 7.0
        Sport.CAR -> 0.0
        else -> 4.0
    }
    return met * weight * seconds / 3600
}

/**
 * VO₂max becslése (ml/kg/perc) egy aktivitás átlagaiból: a terhelés oxigénigénye (ACSM) a
 * pulzustartalék kihasznált hányadára vetítve, 60-as nyugalmi pulzussal. Nem labormérés.
 * Kerékpárnál teljesítmény kell; 6 percnél rövidebb vagy túl könnyű aktivitásnál null.
 */
fun vo2max(sport: Sport, meters: Double, seconds: Long, heartRate: Int?, watts: Int?, weight: Int, maxHeartRate: Int = Heart.max, restHeartRate: Int = Heart.rest): Double? {
    if (heartRate == null || seconds < 360 || weight <= 0) return null
    val reserve = (heartRate - restHeartRate.toDouble()) / (maxHeartRate - restHeartRate)
    if (reserve < 0.4 || reserve > 1.0) return null
    val perMinute = meters / seconds * 60
    val oxygen = when (sport) {
        Sport.RUN -> 3.5 + 0.2 * perMinute
        Sport.WALK -> 3.5 + 0.1 * perMinute
        Sport.BIKE -> 7 + 10.8 * (watts ?: return null) / weight
        else -> return null
    }
    return (3.5 + (oxygen - 3.5) / reserve).takeIf { it in 15.0..85.0 }
}

/** A leggyorsabb [meters] hosszú szakasz. */
data class Effort(val meters: Double, val seconds: Float, val speed: Float, val heart: Int?)

private fun heartBetween(marks: List<Mark>, from: Int, to: Int): Int? =
    marks.subList(from, to + 1).mapNotNull { it.heart }.takeIf { it.isNotEmpty() }?.average()?.toInt()

/** A megadott távok legjobb ideje; csak azok, amelyeknél hosszabb volt az aktivitás. Az idő a megállásokat is tartalmazza. */
fun bestEfforts(
    marks: List<Mark>,
    distances: List<Double> = listOf(400.0, 1000.0, 2000.0, 3000.0, 5000.0, 10_000.0, 20_000.0, 30_000.0, 40_000.0, 50_000.0, 75_000.0, 100_000.0),
): List<Effort> =
    distances.mapNotNull { distance ->
        var best: Effort? = null
        var i = 0
        for (j in marks.indices) {
            val from = marks[j].meters - distance
            if (marks.isEmpty() || from < marks.first().meters) continue
            while (i + 1 < j && marks[i + 1].meters <= from) i++
            val a = marks[i]
            val b = marks[i + 1]
            // A szakasz kezdetének ideje a két mérés között arányosan.
            val part = if (b.meters > a.meters) (from - a.meters) / (b.meters - a.meters) else 0.0
            val seconds = marks[j].seconds - (a.seconds + (b.seconds - a.seconds) * part).toFloat()
            if (seconds > 0 && (best == null || seconds < best.seconds)) {
                best = Effort(distance, seconds, (distance / seconds * 3.6).toFloat(), heartBetween(marks, i, j))
            }
        }
        best
    }

/** Egy emelkedő: nyert magasság, hossz, idő; [vam] az óránkénti szintemelkedés. */
data class Climb(val gain: Double, val meters: Double, val seconds: Float, val heart: Int?) {
    val grade: Double get() = gain / meters * 100
    val speed: Double get() = meters / seconds * 3.6
    val vam: Double get() = gain / seconds * 3600
}

/**
 * A legtöbb magasságot nyerő szakasz. A kisebb visszaesés (10 m, illetve a nyereség ötöde)
 * még nem szakítja meg; 20 m alatt nincs emelkedő.
 */
fun biggestClimb(marks: List<Mark>): Climb? {
    val known = marks.filter { it.altitude != null }
    if (known.size < 5) return null
    // Simítás a magasságmérő zaja ellen.
    val height = known.indices.map { i ->
        known.subList(maxOf(0, i - 2), minOf(known.size, i + 3)).map { it.altitude!! }.average()
    }
    var low = 0
    var peak = 0
    var best: Climb? = null
    fun close() {
        val gain = height[peak] - height[low]
        val meters = known[peak].meters - known[low].meters
        val seconds = known[peak].seconds - known[low].seconds
        if (gain >= 20 && meters > 0 && seconds > 0 && gain > (best?.gain ?: 0.0)) {
            best = Climb(gain, meters, seconds, heartBetween(known, low, peak))
        }
    }
    for (i in height.indices) {
        if (height[i] > height[peak]) peak = i
        if (height[i] < height[low] || height[peak] - height[i] > maxOf(10.0, 0.2 * (height[peak] - height[low]))) {
            close()
            low = i
            peak = i
        }
    }
    close()
    return best
}

/** A VO₂max becslése az addigi átlagokból, a 6. perctől; (érték, eltelt másodperc) párok. */
fun vo2maxCurve(sport: Sport, samples: List<Sample>, weight: Int): List<Pair<Float, Float>> {
    var heartSum = 0.0
    var hearts = 0
    var powerSum = 0.0
    var powers = 0
    return samples.mapNotNull { s ->
        s.heartRate?.let { heartSum += it; hearts++ }
        s.power?.let { powerSum += it; powers++ }
        val time = s.time ?: return@mapNotNull null
        val meters = s.distance?.toDouble() ?: return@mapNotNull null
        if (hearts == 0) return@mapNotNull null
        val watts = if (powers == 0) null else (powerSum / powers).toInt()
        vo2max(sport, meters, time.toLong(), (heartSum / hearts).toInt(), watts, weight)?.let { it.toFloat() to time }
    }
}

/** Lejtő (%) mérési pontonként, legalább 50 méteres szakaszon; magasság vagy táv nélkül null. */
fun gradeCurve(samples: List<Sample>): List<Float?> {
    var back = 0
    return samples.indices.map { i ->
        val meters = samples[i].distance ?: return@map null
        val to = samples[i].altitude ?: return@map null
        while (back + 1 < i && meters - (samples[back + 1].distance ?: meters) >= 50) back++
        val from = samples[back].altitude ?: return@map null
        val length = meters - (samples[back].distance ?: return@map null)
        if (length < 50) null else ((to - from) / length * 100).coerceIn(-45f, 45f)
    }
}

/** Függőleges sebesség (m/h) a lejtőből és a sebességből; lejtmenetben negatív. */
fun vamCurve(samples: List<Sample>): List<Float?> =
    gradeCurve(samples).mapIndexed { i, grade -> samples[i].speed?.let { speed -> grade?.let { speed * it * 36f } } }

/** Ahol az aktivitásban nincs teljesítmény, sebességből, lejtőből és testsúlyból becsüli (kerékpár, futás). */
fun withEstimatedPower(detail: Detail, weight: Int): Detail {
    val sport = detail.workout.sport
    if ((sport != Sport.BIKE && !sport.onFoot) || detail.samples.any { (it.power ?: 0f) > 0f }) return detail
    val grades = gradeCurve(detail.samples)
    val samples = detail.samples.mapIndexed { i, s ->
        val speed = s.speed
        if (speed == null) return@mapIndexed s
        val wheel = power(sport, speed, grades[i]?.toDouble() ?: 0.0, weight)
        // E-bike-on, mint rögzítéskor: csak a kerékpáros része.
        val own = if (wheel != null && sport == Sport.BIKE && Bike.type == 0) riderPower(wheel, speed, Bike.assist) else wheel
        s.copy(power = own?.toFloat())
    }
    return detail.copy(samples = samples, powerEstimated = true)
}

/** Az addigi teljesítmény átlaga minden pontnál. */
fun runningAverage(values: List<Float>): List<Float> {
    var sum = 0.0
    return values.mapIndexed { i, v -> sum += v; (sum / (i + 1)).toFloat() }
}
