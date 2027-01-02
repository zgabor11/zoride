package app.zoride.model

import app.zoride.ui.detail.marks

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
