package app.zoride.route

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.zoride.model.Units
import app.zoride.model.grade
import app.zoride.model.locale
import app.zoride.model.tr
import app.zoride.ui.Ink
import app.zoride.ui.Muted
import app.zoride.ui.Surface
import app.zoride.ui.color

/** Az útvonal magassága a menet szerinti [meters] távnál. */
data class Height(val meters: Double, val altitude: Double)

/** Egy emelkedő: hol kezdődik és ér fel (méter a menet elejétől), és mennyit mászik. */
data class RouteClimb(val start: Double, val top: Double, val gain: Double)

/** Legalább [minimum] métert mászó szakaszok; a 10 m-nél kisebb visszaesés még ugyanaz az emelkedő. */
fun climbs(profile: List<Height>, minimum: Double = 30.0): List<RouteClimb> {
    if (profile.size < 2) return emptyList()
    val found = mutableListOf<RouteClimb>()
    var low = profile.first()
    var high = low
    fun close() {
        if (high.altitude - low.altitude >= minimum) found.add(RouteClimb(low.meters, high.meters, high.altitude - low.altitude))
    }
    for (point in profile) {
        if (point.altitude > high.altitude) high = point
        // A lapos rávezetés nem része az emelkedőnek.
        if (point.altitude <= low.altitude + 2 && high.altitude - low.altitude < minimum) {
            low = point
            high = point
        } else if (point.altitude < high.altitude - 10 || point.altitude < low.altitude) {
            close()
            low = point
            high = point
        }
    }
    close()
    return found
}

/** A magasság a [at] méternél, a két szomszédos pont között arányosan. */
fun altitudeAt(profile: List<Height>, at: Double): Double {
    val next = profile.indexOfFirst { it.meters >= at }
    if (next == 0) return profile.first().altitude
    if (next < 0) return profile.last().altitude
    val a = profile[next - 1]
    val b = profile[next]
    return a.altitude + (b.altitude - a.altitude) * if (b.meters == a.meters) 0.0 else (at - a.meters) / (b.meters - a.meters)
}

/** A következő vagy éppen mászott emelkedő szövege; null, ha nincs több. */
fun climbText(profile: List<Height>, done: Double): String? {
    val climb = climbs(profile).firstOrNull { it.top > done + 20 } ?: return null
    return if (done >= climb.start) {
        val left = (climb.top - done).toInt()
        val up = (climb.gain - (altitudeAt(profile, done) - altitudeAt(profile, climb.start))).coerceAtLeast(0.0).toInt()
        tr("Emelkedő: a tetejéig ${distanceText(left.toDouble())}, még ▲ $up m", "Climb: ${distanceText(left.toDouble())} to the top, ▲ $up m to go")
    } else {
        val ahead = distanceText(climb.start - done)
        val length = distanceText(climb.top - climb.start)
        tr("$ahead múlva ▲ ${climb.gain.toInt()} m emelkedő ($length)", "In $ahead: ▲ ${climb.gain.toInt()} m climb ($length)")
    }
}

/**
 * Hátralévő másodpercek az eddigi tempóból. Minden emelkedő méter 8 méter sík útnak számít,
 * így a még előtted álló hegy hosszabb időt ad. Fél kilométer és három perc előtt null.
 */
fun secondsLeft(covered: Double, climbed: Double, seconds: Long, left: Double, ascentLeft: Double): Long? {
    if (covered < 500 || seconds < 180) return null
    val pace = (covered + 8 * climbed) / seconds
    return ((left + 8 * ascentLeft) / pace).toLong()
}

fun distanceText(meters: Double) =
    // Rövid távon mindig méter, mint a magasságnál.
    if (meters < if (Units.miles) 160 else 1000) "${meters.toInt()} m" else "%.1f ${Units.distanceUnit}".format(locale, Units.distance(meters))

/** Meredekség (%) → szín; a köztes értékek finoman átmennek egymásba. */
private val Slopes = listOf(
    -8f to Color(0xFF2F6BFF), -3f to Color(0xFF22B8E6), 0f to Color(0xFF2ED573),
    3f to Color(0xFFFFD32A), 6f to Color(0xFFFF8C1A), 10f to Color(0xFFFF3B30),
)

private val Done = Color(0xFF5A6070)

private fun slopeColor(grade: Float): Color {
    val above = Slopes.indexOfFirst { grade < it.first }
    if (above == 0) return Slopes.first().second
    if (above < 0) return Slopes.last().second
    val (from, low) = Slopes[above - 1]
    val (to, high) = Slopes[above]
    return lerp(low, high, (grade - from) / (to - from))
}

/** Magassági profil: sima görbe, meredekség szerint színezve; a megtett rész szürke, a pont a helyed. */
@Composable
fun RouteProfile(profile: List<Height>, done: Double, tall: Int = 110, labels: Boolean = true) {
    if (profile.size < 2) return
    val length = profile.last().meters
    if (length <= 0) return
    val low = profile.minOf { it.altitude }
    val high = maxOf(profile.maxOf { it.altitude }, low + 50)
    // A görbe és a színek csak az útvonallal változnak, menet közben nem számolódnak újra.
    val shape = androidx.compose.runtime.remember(profile) {
        val steps = 160
        val raw = FloatArray(steps + 1) { altitudeAt(profile, length * it / steps).toFloat() }
        val heights = FloatArray(steps + 1) { i -> (raw[maxOf(i - 1, 0)] + 2 * raw[i] + raw[minOf(i + 1, steps)]) / 4 }
        // A meredekség legalább 200 méteres szakaszon mérve, hogy a mérési zaj ne tarkítsa.
        val span = maxOf(1, Math.ceil(100.0 / (length / steps)).toInt())
        val colors = Array(steps + 1) { i ->
            val a = maxOf(i - span, 0)
            val b = minOf(i + span, steps)
            val grade = ((heights[b] - heights[a]) / (length * (b - a) / steps) * 100).toFloat()
            (i.toFloat() / steps) to slopeColor(grade)
        }
        heights to colors
    }
    Canvas(Modifier.fillMaxWidth().height(tall.dp)) {
        val (heights, colors) = shape
        val top = 6.dp.toPx()
        fun y(altitude: Double) = (size.height - 2.dp.toPx() - (altitude - low) / (high - low) * (size.height - top - 2.dp.toPx())).toFloat()
        val xs = FloatArray(heights.size) { size.width * it / (heights.size - 1) }
        val ys = FloatArray(heights.size) { y(heights[it].toDouble()) }
        val line = Path().apply {
            moveTo(xs[0], ys[0])
            for (i in 1 until xs.size) {
                val middle = (xs[i - 1] + xs[i]) / 2
                cubicTo(middle, ys[i - 1], middle, ys[i], xs[i], ys[i])
            }
        }
        val area = Path().apply { addPath(line); lineTo(size.width, size.height); lineTo(0f, size.height); close() }
        for (k in 1..2) drawLine(Ink.copy(alpha = 0.08f), Offset(0f, size.height * k / 3), Offset(size.width, size.height * k / 3), 1.dp.toPx())
        val ride = Brush.horizontalGradient(colorStops = colors, startX = 0f, endX = size.width)
        val stroke = Stroke(3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        val here = (done.coerceIn(0.0, length) / length * size.width).toFloat()
        clipRect(left = here) {
            drawPath(area, ride, alpha = 0.55f)
            // Lefelé halványodó kitöltés.
            drawPath(area, Brush.verticalGradient(listOf(Color.Transparent, Surface.copy(alpha = 0.85f)), startY = 0f, endY = size.height))
            drawPath(line, ride, style = stroke)
        }
        if (done > 0) clipRect(right = here) {
            drawPath(area, Done, alpha = 0.35f)
            drawPath(line, Done, style = stroke)
        }
        val at = Offset(here, y(altitudeAt(profile, done.coerceIn(0.0, length))))
        drawLine(Ink.copy(alpha = 0.5f), Offset(at.x, 0f), Offset(at.x, size.height), 1.dp.toPx())
        drawCircle(Ink.copy(alpha = 0.25f), 9.dp.toPx(), at)
        drawCircle(Ink, 5.dp.toPx(), at)
    }
    if (labels) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("${low.toInt()}–${high.toInt()} m", color = Muted, fontSize = 11.sp, modifier = Modifier.weight(1f))
        listOf(tr("lejtő", "down") to -5f, tr("sík", "flat") to 0f, "3%" to 3f, "6%" to 6f, "10%+" to 10f).forEach { (name, grade) ->
            Text("● $name", color = slopeColor(grade), fontSize = 11.sp)
        }
    }
}

/** A teljes képernyős térkép kis kártyája: hátralévő táv, következő emelkedő, profil. */
@Composable
fun RouteCard(modifier: Modifier = Modifier) {
    val route = Routes.current ?: return
    val own = androidx.compose.runtime.remember(route) { route.profile() }
    val profile = Routes.profile.ifEmpty { own }
    val progress = Routes.progress
    val done = Routes.done
    // Alapból összezárva, hogy több térkép látsszon; koppintásra nyílik a magassági profil.
    val flat = androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(true) }
    androidx.compose.foundation.layout.Column(
        modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 2.dp)
            .clip(RoundedCornerShape(16.dp)).background(Surface.copy(alpha = 0.95f)).clickable { flat.value = !flat.value }.padding(8.dp),
    ) {
        val left = distanceText(progress?.left ?: route.length)
        val up = progress?.ascentLeft?.toInt()
        val turn = Routes.turn?.let { (if (it.left) "↰ " else "↱ ") + distanceText(it.meters) }
        Row(Modifier.fillMaxWidth()) {
            Text(
                tr("Még $left", "$left left") + (up?.let { "  ·  ▲ $it m" } ?: ""),
                Modifier.weight(1f), color = Ink, fontSize = 17.sp, fontWeight = FontWeight.Bold,
            )
            turn?.let { Text(it, color = Ink, fontSize = 24.sp, fontWeight = FontWeight.Black) }
        }
        if (progress != null && !Routes.joined) {
            Text(
                tr("Az útvonalig ${distanceText(progress.off)} ${compass(progress.bearing)} felé", "${distanceText(progress.off)} ${compass(progress.bearing)} to the route"),
                color = Ink, fontSize = 15.sp,
            )
        }
        if (!flat.value) RouteProfile(profile, done, 30)
    }
}
