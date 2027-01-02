package app.zoride.route

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import java.io.InputStream
import javax.xml.parsers.DocumentBuilderFactory
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import org.w3c.dom.Element

data class RoutePoint(val lat: Double, val lon: Double, val altitude: Double?)

/** Hol tartunk a tervezett útvonalon: megtett és hátralévő méter, hátralévő emelkedő, távolság a vonaltól. */
data class Progress(
    val along: Double, val left: Double, val ascentLeft: Double, val off: Double,
    /** A vonal legközelebbi pontjának iránya fokban (0 észak, 90 kelet). */
    val bearing: Double = 0.0,
)

/** Követendő útvonal GPX fájlból. */
class Route(val points: List<RoutePoint>) {
    /** A rajttól az adott pontig, méterben. */
    private val meters = DoubleArray(points.size)

    /** Az adott ponttól a célig hátralévő emelkedő; 3 m alatti hullámzás zajnak számít. */
    private val climbLeft = DoubleArray(points.size)

    init {
        for (i in 1..points.lastIndex) {
            val (x, y) = offset(points[i - 1], points[i].lat, points[i].lon)
            meters[i] = meters[i - 1] + hypot(x, y)
        }
        val gain = DoubleArray(points.size)
        var reference = points.firstNotNullOfOrNull { it.altitude } ?: 0.0
        points.forEachIndexed { i, p ->
            val altitude = p.altitude ?: return@forEachIndexed
            if (altitude - reference >= 3) {
                gain[i] = altitude - reference
                reference = altitude
            } else if (reference - altitude >= 3) reference = altitude
        }
        for (i in points.lastIndex - 1 downTo 0) climbLeft[i] = climbLeft[i + 1] + gain[i + 1]
    }

    val length: Double get() = meters.last()
    val totalAscent: Double get() = climbLeft[0]

    /** Körút: a vége visszaér a rajthoz. */
    val loop: Boolean = offset(points.first(), points.last().lat, points.last().lon)
        .let { (x, y) -> hypot(x, y).let { gap -> gap < 100 || (gap < 300 && gap < length * 0.02) } }

    /** A következő éles kanyar [along] után, 500 méteren belül. */
    fun nextTurn(along: Double): Turn? {
        for (i in 1 until points.lastIndex) {
            val ahead = meters[i] - along
            if (ahead < 0) continue
            if (ahead > 500) break
            val corner = points[i]
            val (ax, ay) = offset(corner, pointAt((meters[i] - 25).coerceAtLeast(0.0)).lat, pointAt((meters[i] - 25).coerceAtLeast(0.0)).lon)
            val after = pointAt((meters[i] + 25).coerceAtMost(length))
            val (bx, by) = offset(corner, after.lat, after.lon)
            val out = Math.toDegrees(atan2(bx, by))
            val angle = (out - Math.toDegrees(atan2(-ax, -ay)) + 540) % 360 - 180
            if (kotlin.math.abs(angle) > 45) return Turn(ahead, corner.lat, corner.lon, out.toFloat(), angle < 0)
        }
        return null
    }

    /**
     * Körúton, ha menet közben tértél rá ([join] méternél), a cél a rátérés helye: a végpont után
     * ([wrapped]) onnan megy tovább. Más esetben [next] változatlan.
     */
    fun toJoin(next: Progress, join: Double, wrapped: Boolean): Progress {
        if (!loop || join < 200) return next
        val atJoin = progress(pointAt(join).lat, pointAt(join).lon, join)
        return if (wrapped) next.copy(
            left = (join - next.along).coerceAtLeast(0.0),
            ascentLeft = (next.ascentLeft - atJoin.ascentLeft).coerceAtLeast(0.0),
        ) else next.copy(
            left = next.left + join,
            ascentLeft = next.ascentLeft + (climbLeft[0] - atJoin.ascentLeft).coerceAtLeast(0.0),
        )
    }

    fun reversed() = Route(points.asReversed().toList())

    /** Magassági profil a menet sorrendjében; körúton a [from] méternél (a rátérésnél) kezdve. */
    fun profile(from: Double = 0.0): List<Height> {
        val all = points.indices.mapNotNull { i -> points[i].altitude?.let { Height(meters[i], it) } }
        if (!loop || from < 200 || all.size < 2) return all
        val start = Height(from, altitudeAt(all, from))
        return listOf(Height(0.0, start.altitude)) +
            all.filter { it.meters > from }.map { Height(it.meters - from, it.altitude) } +
            all.filter { it.meters < from }.map { Height(it.meters + length - from, it.altitude) } +
            Height(length, start.altitude)
    }

    private fun pointAt(at: Double): RoutePoint {
        val i = meters.indexOfLast { it <= at }.coerceIn(0, points.lastIndex - 1)
        val t = if (meters[i + 1] == meters[i]) 0.0 else ((at - meters[i]) / (meters[i + 1] - meters[i])).coerceIn(0.0, 1.0)
        val a = points[i]
        val b = points[i + 1]
        return RoutePoint(a.lat + (b.lat - a.lat) * t, a.lon + (b.lon - a.lon) * t, null)
    }

    /**
     * A vonal legközelebbi szakasza. Ahol az útvonal önmagát érinti (oda-vissza, hurok), az előző helyhez
     * ([previous], méter) legközelebbi, lehetőleg előrefelé eső szakaszt választja.
     */
    fun progress(lat: Double, lon: Double, previous: Double = 0.0): Progress {
        val distance = DoubleArray(points.size - 1)
        val along = DoubleArray(points.size - 1)
        for (i in 0 until points.lastIndex) {
            val (ax, ay) = offset(points[i], lat, lon)
            val (bx, by) = offset(points[i], points[i + 1].lat, points[i + 1].lon)
            val square = bx * bx + by * by
            val t = if (square == 0.0) 0.0 else ((ax * bx + ay * by) / square).coerceIn(0.0, 1.0)
            distance[i] = hypot(ax - t * bx, ay - t * by)
            along[i] = meters[i] + t * (meters[i + 1] - meters[i])
        }
        val best = distance.minOf { it }
        val chosen = distance.indices.filter { distance[it] <= best + 15 }
            .minBy { val step = along[it] - previous; if (step >= -30) step else 1000 - step * 3 }
        val part = meters[chosen + 1] - meters[chosen]
        val fraction = if (part == 0.0) 0.0 else (along[chosen] - meters[chosen]) / part
        val ascent = climbLeft[chosen] - (climbLeft[chosen] - climbLeft[chosen + 1]) * fraction
        val (ax, ay) = offset(points[chosen], lat, lon)
        val (bx, by) = offset(points[chosen], points[chosen + 1].lat, points[chosen + 1].lon)
        val bearing = (Math.toDegrees(atan2(fraction * bx - ax, fraction * by - ay)) + 360) % 360
        return Progress(along[chosen], length - along[chosen], ascent, distance[chosen], bearing)
    }

    /** Legfeljebb [max] pont a kanyarok megtartásával (Douglas–Peucker), az óra kevés memóriája miatt. */
    fun simplified(max: Int): List<RoutePoint> = kept(max).map { points[it] }

    /** A megtartott pontok és a rajttól mért, eredeti távjuk méterben. */
    fun simplifiedWithMeters(max: Int): List<Pair<RoutePoint, Double>> = kept(max).map { points[it] to meters[it] }

    private fun kept(max: Int): List<Int> {
        var tolerance = 5.0
        while (true) {
            val keep = sortedSetOf(0, points.lastIndex)
            val ranges = ArrayDeque(listOf(0 to points.lastIndex))
            while (ranges.isNotEmpty()) {
                val (from, to) = ranges.removeLast()
                val (bx, by) = offset(points[from], points[to].lat, points[to].lon)
                val square = bx * bx + by * by
                var far = tolerance
                var index = -1
                for (i in from + 1 until to) {
                    val (x, y) = offset(points[from], points[i].lat, points[i].lon)
                    val t = if (square == 0.0) 0.0 else ((x * bx + y * by) / square).coerceIn(0.0, 1.0)
                    val away = hypot(x - t * bx, y - t * by)
                    if (away > far) {
                        far = away
                        index = i
                    }
                }
                if (index >= 0) {
                    keep.add(index)
                    ranges.add(from to index)
                    ranges.add(index to to)
                }
            }
            if (keep.size <= max) return keep.toList()
            tolerance *= 1.5
        }
    }

    /** A [to] pont helye [from]-hoz képest méterben (kelet, észak). */
    private fun offset(from: RoutePoint, lat: Double, lon: Double): Pair<Double, Double> =
        (lon - from.lon) * 111_320.0 * cos(Math.toRadians(from.lat)) to (lat - from.lat) * 110_540.0
}

/** GPX nyomvonal (trkpt), annak híján tervezett útpontok (rtept); null, ha nincs benne legalább két pont. */
fun parseGpx(stream: InputStream): Route? = runCatching {
    val document = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(stream)
    listOf("trkpt", "rtept").firstNotNullOfOrNull { tag ->
        val nodes = document.getElementsByTagName(tag)
        val points = (0 until nodes.length).mapNotNull { i ->
            val node = nodes.item(i) as Element
            val lat = node.getAttribute("lat").toDoubleOrNull() ?: return@mapNotNull null
            val lon = node.getAttribute("lon").toDoubleOrNull() ?: return@mapNotNull null
            RoutePoint(lat, lon, node.getElementsByTagName("ele").item(0)?.textContent?.trim()?.toDoubleOrNull())
        }
        if (points.size > 1) Route(points) else null
    }
}.getOrNull()
