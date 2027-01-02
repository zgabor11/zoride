package hu.zg.edzes

import android.widget.Toast
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.width
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.RepeatMode
import android.graphics.BitmapFactory
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import kotlin.math.abs
import kotlin.math.PI
import kotlin.math.asinh
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.tan

/** Tesztben kikapcsolható, hogy ne menjen ki hálózati kérés. */
val LocalTiles = compositionLocalOf { true }

private const val TILE = 256.0

/** Web Mercator: a pont helye a 0 szintű (256 képpontos) világtérképen. */
fun project(lat: Double, lon: Double): Pair<Double, Double> =
    (lon + 180.0) / 360.0 * TILE to (1.0 - asinh(tan(lat * PI / 180.0)) / PI) / 2.0 * TILE

/** A legnagyobb nagyítás, amelynél a [spanX] x [spanY] (0 szintű képpont) még belefér. */
fun fitZoom(spanX: Double, spanY: Double, width: Double, height: Double): Int {
    val scale = minOf(width / spanX.coerceAtLeast(1e-9), height / spanY.coerceAtLeast(1e-9))
    return floor(ln(scale) / ln(2.0)).toInt().coerceIn(1, 17)
}

/** Ha az első szerver nem érhető el, a második (másik domain) következik. */
// Kerékpáros stílus (ösvények, utak burkolata, szintvonalak); ha nem elérhető, a HOT réteg jön.
private val servers = listOf("https://a.tile-cyclosm.openstreetmap.fr/cyclosm", "https://a.tile.openstreetmap.fr/hot")

private fun download(address: String): ByteArray {
    val connection = URL(address).openConnection() as HttpURLConnection
    connection.setRequestProperty("User-Agent", "GarminZo/0.1 (personal training app)")
    connection.connectTimeout = 10_000
    connection.readTimeout = 10_000
    return try {
        check(connection.responseCode == 200) { "A szerver válasza: ${connection.responseCode}" }
        connection.inputStream.use { it.readBytes() }
    } finally {
        connection.disconnect()
    }
}

private const val SAVER = 1
private const val OFFLINE = 2

/** A térképréteg (részletes, takarékos, offline); mindkét térképre érvényes, és megmarad. */
private var mapLayer by mutableStateOf(-1)
private var mapHeadingUp by mutableStateOf<Boolean?>(null)

/** Térképcsempe, a telefonon gyorsítótárazva. Háttérszálon hívandó. */
private fun tile(cache: File, z: Int, x: Int, y: Int, fetch: Boolean): Result<ImageBitmap> = runCatching {
    var file = File(cache, "c-$z-$x-$y.png")
    // Net nélkül a korábban letöltött, régi stílusú csempe is jobb a semminél.
    if (!fetch && !file.exists()) file = File(cache, "$z-$x-$y.png")
    if (!file.exists() && fetch) {
        val bytes = runCatching { download("${servers[0]}/$z/$x/$y.png") }
            .getOrElse { download("${servers[1]}/$z/$x/$y.png") }
        cache.mkdirs()
        file.writeBytes(bytes)
    }
    // A sérült fájlt töröljük, hogy legközelebb újra letöltse.
    BitmapFactory.decodeFile(file.path)?.asImageBitmap() ?: run { file.delete(); error("Hibás térképkép") }
}

@Composable
fun RouteMap(
    points: List<Pair<Double, Double>>,
    color: Color,
    live: List<Pair<String, String>> = emptyList(),
    /** Pontonkénti sebesség (m/s); ha van, az útvonal ez alapján színes. */
    speeds: List<Float?> = emptyList(),
    /** Követendő útvonal; ilyenkor a térkép a mostani helyet tartja középen. */
    planned: List<Pair<Double, Double>> = emptyList(),
    /** A nagy térkép szélén futó kis élő grafikonok. */
    trends: List<Trend> = emptyList(),
    /** Rögzítés képernyő: a kis térképen is van réteg-, észak- és középre gomb. */
    controls: Boolean = false,
    /** Rögzítés közben: a térkép magától a menetirányba fordul (az iránytűvel kapcsolható). */
    steering: Boolean = false,
    /** A kis térkép magassága; 0 esetén az alapértelmezett. */
    height: Int = 0,
) {
    var full by remember { mutableStateOf(false) }
    Column {
        // A nagy térkép gombja a térképen van, így nem foglal külön sort.
        Box {
            Map(points, color, if (height > 0) height.dp else if (controls) 280.dp else 190.dp, verticalDrag = false, speeds = speeds, planned = planned, controls = controls, steering = steering)
            // Kis jel, de a koppintható felület marad elég nagy.
            Text(
                "⤢",
                Modifier.align(androidx.compose.ui.Alignment.TopEnd).padding(6.dp).clip(RoundedCornerShape(12.dp)).background(Raised)
                    .clickable { full = true }.padding(horizontal = 22.dp, vertical = 12.dp),
                color = Ink, fontSize = 30.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
            )
        }
        speedScale(speeds)?.let { SpeedLegend(it) }
    }
    if (full) {
        Dialog({ full = false }, DialogProperties(usePlatformDefaultWidth = false)) {
            Column(Modifier.fillMaxSize().background(Background).offRouteBorder().systemBarsPadding().padding(12.dp)) {
                MapButton(tr("Bezárás", "Close")) { full = false }
                BoxWithConstraints(Modifier.weight(1f)) {
                    Map(points, color, maxHeight, verticalDrag = true, speeds = speeds, planned = planned, full = true, steering = steering)
                    Row(
                        Modifier.align(Alignment.TopCenter).padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) { trends.forEach { Box(Modifier.weight(1f)) { TrendCard(it) } } }
                    Column(Modifier.align(Alignment.BottomCenter).padding(bottom = 16.dp)) {
                        if (live.isNotEmpty()) LiveCard(live, Modifier)
                        if (planned.isNotEmpty()) RouteCard()
                    }
                }
            }
        }
    }
}

/** Adatkártya a térképen: soronként két nagy érték. */
@Composable
private fun LiveCard(live: List<Pair<String, String>>, modifier: Modifier) = Column(
    modifier.padding(start = 8.dp, end = 8.dp, bottom = 2.dp).fillMaxWidth()
        .clip(RoundedCornerShape(20.dp)).background(Surface.copy(alpha = 0.95f)).padding(horizontal = 14.dp, vertical = 8.dp),
) {
    Row(Modifier.fillMaxWidth()) {
        live.forEachIndexed { i, (label, value) ->
            Column(Modifier.weight(if (i == 0) 1.4f else 1f)) {
                Label(label)
                Text(value, color = Ink, fontSize = 26.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Black, maxLines = 1)
            }
        }
    }
}

/** Egy mért érték mostani száma és az utóbbi percek görbéje. */
class Trend(val label: String, val value: String, val history: List<Float?>, val color: Color)

@Composable
private fun TrendCard(trend: Trend) = Column(
    Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Surface.copy(alpha = 0.92f)).padding(8.dp),
) {
    Label(trend.label)
    Text(trend.value, color = trend.color, fontSize = 34.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Black, maxLines = 1)
    Canvas(Modifier.fillMaxWidth().height(30.dp)) {
        val known = trend.history.filterNotNull()
        if (known.size < 2) return@Canvas
        val low = known.min()
        val span = (known.max() - low).coerceAtLeast(1f)
        val step = size.width / (known.size - 1)
        val line = Path()
        known.forEachIndexed { i, v ->
            val y = size.height * (1 - (v - low) / span)
            if (i == 0) line.moveTo(0f, y) else line.lineTo(i * step, y)
        }
        drawPath(line, trend.color, style = Stroke(2.dp.toPx(), join = StrokeJoin.Round))
    }
}

/** Ha letértél az útvonalról: lassan lüktető piros keret, a kijelzőt nem takarja. */
@Composable
fun Modifier.offRouteBorder(): Modifier {
    if (!Routes.lost) return this
    val alpha by rememberInfiniteTransition(label = "off").animateFloat(
        0.2f, 1f, infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "off",
    )
    return drawWithContent {
        drawContent()
        drawRect(Color(0xFFFF3B30).copy(alpha = alpha), style = Stroke(10.dp.toPx()))
    }
}

private val speedColors = listOf(
    Color(0xFF2F6BFF), Color(0xFF00A8E0), Color(0xFF2BC24A), Color(0xFFF2C200), Color(0xFFF57C00), Color(0xFFE53935),
)

/** A lassú és gyors vég: a 5. és 95. százalék, hogy egy GPS-ugrás ne torzítson; null, ha nincs mit színezni. */
internal fun speedScale(speeds: List<Float?>): Pair<Float, Float>? {
    val sorted = speeds.filterNotNull().sorted()
    if (sorted.size < 2) return null
    val low = sorted[sorted.size * 5 / 100]
    val high = sorted[sorted.size * 95 / 100]
    return if (high - low < 0.3f) null else low to high
}

private fun speedStep(speed: Float?, range: Pair<Float, Float>): Int =
    (((speed ?: range.first) - range.first) / (range.second - range.first) * speedColors.size)
        .toInt().coerceIn(0, speedColors.lastIndex)

@Composable
private fun SpeedLegend(range: Pair<Float, Float>) = Row(
    Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically,
) {
    Text("%.0f ${Units.speedUnit}".format(locale, Units.speed(range.first * 3.6)), color = Muted, fontSize = 12.sp)
    Row(Modifier.weight(1f).padding(horizontal = 8.dp).height(6.dp).clip(RoundedCornerShape(3.dp))) {
        speedColors.forEach { Box(Modifier.weight(1f).fillMaxHeight().background(it)) }
    }
    Text("%.0f ${Units.speedUnit}".format(locale, Units.speed(range.second * 3.6)), color = Muted, fontSize = 12.sp)
}

@Composable
private fun MapButton(text: String, onClick: () -> Unit) = Text(
    text,
    Modifier.padding(vertical = 4.dp).clip(RoundedCornerShape(10.dp)).background(Raised)
        .clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 8.dp),
    color = Ink, fontSize = 13.sp,
)

/** Térképréteg ikon: fehér = részletes, zöld = takarékos, narancs = offline. */
@Composable
private fun Layers(layer: Int, onClick: () -> Unit) = Canvas(
    Modifier.padding(vertical = 4.dp).size(42.dp).clip(CircleShape).background(Raised).clickable(onClick = onClick),
) {
    val shade = when (layer) { SAVER -> Color(0xFF39D353); OFFLINE -> Color(0xFFFF7A00); else -> Ink }
    val wide = size.width * 0.28f
    val high = size.height * 0.14f
    // Három egymásra tett lap; takarékos módban kettő, offline-ban egy van kitöltve.
    listOf(0.36f, 0.50f, 0.64f).forEachIndexed { i, at ->
        val y = size.height * at
        val sheet = Path().apply {
            moveTo(center.x, y - high)
            lineTo(center.x + wide, y)
            lineTo(center.x, y + high)
            lineTo(center.x - wide, y)
            close()
        }
        drawPath(sheet, Raised)
        if (i >= layer) drawPath(sheet, shade.copy(alpha = if (i == 0) 1f else 0.6f))
        drawPath(sheet, shade, style = Stroke(1.5.dp.toPx()))
    }
}

/**
 * Előre letölti az útvonal menti csempéket (a követéskor használt szinten és egy áttekintő szinten), hogy
 * menet közben ne kelljen mobilnet. Egyesével kéri, és legfeljebb 600 csempét, hogy az ingyenes szervert ne terhelje.
 * Háttérszálon hívandó; visszaadja a megvan / összes számot.
 */
fun downloadRouteMap(context: android.content.Context, route: List<Pair<Double, Double>>, progress: (Int, Int) -> Unit): Pair<Int, Int> {
    val saver = if (context.getSharedPreferences("map", 0).getInt("layer", 0) == SAVER) 1 else 0
    val wanted = LinkedHashSet<Triple<Int, Int, Int>>()
    listOf(12 to 1, 15 - saver to 2).forEach { (zoom, around) ->
        val tiles = 2.0.pow(zoom)
        route.forEach { (lat, lon) ->
            val (x, y) = project(lat, lon)
            for (dx in -around..around) for (dy in -around..around) wanted.add(Triple(zoom, (x * tiles).toInt() + dx, (y * tiles).toInt() + dy))
        }
    }
    val list = wanted.take(600)
    val cache = File(context.cacheDir, "tiles")
    var done = 0
    var failed = 0
    for ((i, key) in list.withIndex()) {
        if (tile(cache, key.first, key.second, key.third, true).isSuccess) { done++; failed = 0 } else failed++
        // Net nélkül nem próbálkozik végig.
        if (failed >= 5) break
        if (i % 10 == 0) progress(i, list.size)
    }
    return done to list.size
}

/** Kis iránytű: a piros tű északra mutat; menetirány módban a kerete kiemelt. */
@Composable
private fun Compass(north: Float, headingUp: Boolean, onClick: () -> Unit) = Canvas(
    Modifier.padding(vertical = 4.dp).size(42.dp).clip(CircleShape).background(Raised)
        .border(2.dp, if (headingUp) Highlight else Color.Transparent, CircleShape).clickable(onClick = onClick),
) {
    val middle = center
    val long = size.minDimension * 0.38f
    val wide = size.minDimension * 0.13f
    rotate(north, middle) {
        listOf(-long to Color(0xFFFF3B30), long to Ink).forEach { (tip, shade) ->
            drawPath(Path().apply {
                moveTo(middle.x, middle.y + tip)
                lineTo(middle.x - wide, middle.y)
                lineTo(middle.x + wide, middle.y)
                close()
            }, shade)
        }
    }
}

@Composable
private fun Map(points: List<Pair<Double, Double>>, color: Color, height: Dp, verticalDrag: Boolean, speeds: List<Float?>, planned: List<Pair<Double, Double>>, full: Boolean = false, controls: Boolean = false, steering: Boolean = false) {
    val scaleOfSpeed = remember(speeds) { speedScale(speeds) }
    val context = LocalContext.current
    val look = context.getSharedPreferences("map", 0)
    val layer = if (mapLayer < 0) look.getInt("layer", 0) else mapLayer
    val world = remember(points) { points.map { project(it.first, it.second) } }
    val plan = remember(planned) { planned.map { project(it.first, it.second) } }
    val prefs = LocalContext.current.getSharedPreferences("map", 0)
    // Közös a két térképnek: amit az egyiken átállítasz, a másikon is érvényes.
    val headingUp = mapHeadingUp ?: prefs.getBoolean("headingUp", true)
    // Menetirány az utolsó legalább 8 méteres szakaszból; álló helyzetben a korábbi marad.
    var heading by remember { mutableStateOf(0f) }
    LaunchedEffect(world.size) {
        val here = world.lastOrNull() ?: return@LaunchedEffect
        val latitude = points.last().first
        val meter = 1.0 / (40_075_016.0 * kotlin.math.cos(Math.toRadians(latitude)))
        val from = world.asReversed().firstOrNull { kotlin.math.hypot(here.first - it.first, here.second - it.second) > 8 * meter }
        if (from != null) heading = Math.toDegrees(kotlin.math.atan2(here.first - from.first, from.second - here.second)).toFloat()
    }
    val auto = if (steering && (full || controls) && headingUp && world.size > 1) heading else 0f
    // A két ujjal végzett forgatás ehhez adódik.
    var twisted by remember { mutableStateOf(0f) }
    var twist by remember { mutableStateOf(0f) }
    val turned = auto + twisted
    val follow = world.isNotEmpty() && (plan.isNotEmpty() || auto != 0f)
    val area = world.ifEmpty { plan }
    val cache = File(LocalContext.current.cacheDir, "tiles")
    val online = LocalTiles.current
    val density = LocalDensity.current.density
    BoxWithConstraints(Modifier.fillMaxWidth().height(height).clip(RoundedCornerShape(12.dp)).background(Raised)) {
        val width = constraints.maxWidth.toDouble()
        val tall = constraints.maxHeight.toDouble()
        // A csempéket a képernyő sűrűségéhez nagyítva rajzoljuk, hogy a feliratok olvashatók legyenek.
        // Takarékos módban egy szinttel kisebb felbontás, kétszeresre nagyítva: kb. negyedannyi letöltés.
        val saver = if (layer == SAVER) 1 else 0
        val stretch = (density / 1.5f).coerceAtLeast(1f).toDouble() * (1 + saver)
        val minX = area.minOf { it.first }
        val maxX = area.maxOf { it.first }
        val minY = area.minOf { it.second }
        val maxY = area.maxOf { it.second }
        val base = remember(if (follow) null else area, width, tall, saver) {
            if (follow) 15 - saver else fitZoom(maxX - minX, maxY - minY, width * 0.88 / stretch, tall * 0.88 / stretch)
        }
        var extra by remember { mutableStateOf(0) }
        var pinch by remember { mutableStateOf(1f) }
        var moved by remember { mutableStateOf(0.0 to 0.0) }
        val zoom = (base + extra).coerceIn(1, 18)
        val scale = 2.0.pow(zoom) * stretch
        val centerX = (if (follow) world.last().first else (minX + maxX) / 2) + moved.first
        val centerY = (if (follow) world.last().second else (minY + maxY) / 2) + moved.second
        val left = centerX * scale - width / 2
        // A nagy térképen a helyed lejjebb van, hogy több látsszon előre.
        val pivotY = if (full && follow) tall * 0.62 else tall / 2
        val top = centerY * scale - pivotY
        // Elforgatva a sarkokba is kell csempe.
        val reach = if (turned == 0f) 0.0 else kotlin.math.hypot(width / 2, maxOf(pivotY, tall - pivotY))
        val west = if (turned == 0f) left else centerX * scale - reach
        val east = if (turned == 0f) left + width else centerX * scale + reach
        val north = if (turned == 0f) top else centerY * scale - reach
        val south = if (turned == 0f) top + tall else centerY * scale + reach
        val size = TILE * stretch
        val last = 2.0.pow(zoom).toInt() - 1
        val needed = buildList {
            for (x in floor(west / size).toInt()..floor(east / size).toInt()) {
                for (y in floor(north / size).toInt()..floor(south / size).toInt()) {
                    if (x in 0..last && y in 0..last) add(x to y)
                }
            }
        }
        val tiles = remember { mutableStateMapOf<Triple<Int, Int, Int>, ImageBitmap>() }
        var failure by remember { mutableStateOf<String?>(null) }
        var attempt by remember { mutableStateOf(0) }
        LaunchedEffect(zoom, needed, online, attempt, layer) {
            if (!online) return@LaunchedEffect
            needed.forEach { (x, y) ->
                val key = Triple(zoom, x, y)
                if (key !in tiles) {
                    withContext(Dispatchers.IO) { tile(cache, zoom, x, y, layer != OFFLINE) }
                        .onSuccess { tiles[key] = it; failure = null }
                        .onFailure {
                            if (layer != OFFLINE) failure = if (it is java.net.UnknownHostException) {
                                tr("A telefon egyik térképszervert sem éri el. Ellenőrizd a netet, a VPN-t és a reklámszűrőt.", "Neither map server is reachable. Check your connection, VPN and ad blocker.")
                            } else "${it.javaClass.simpleName}: ${it.message}"
                        }
                }
            }
        }
        fun changeZoom(step: Int) {
            extra = (extra + step).coerceIn(1 - base, 18 - base)
        }
        val currentScale by rememberUpdatedState(scale)
        val currentTurn by rememberUpdatedState(Math.toRadians(turned.toDouble()))
        // A húzás a képernyőn értendő: elforgatott térképen vissza kell forgatni.
        fun pan(dx: Double, dy: Double) {
            val c = kotlin.math.cos(currentTurn)
            val n = kotlin.math.sin(currentTurn)
            moved = moved.first - (dx * c - dy * n) / currentScale to moved.second - (dx * n + dy * c) / currentScale
        }
        Canvas(
            Modifier.fillMaxSize().chartGestures(
                key = base to width,
                verticalDrag = verticalDrag,
                onPinch = { fx, fy, _, _, panX, panY ->
                    // Két ujj minden irányba mozgatja is a térképet, a kicsit is.
                    MapTouch.holding = true
                    pan((panX * width).toDouble(), (panY * tall).toDouble())
                    pinch *= if (fx != 1f) fx else fy
                    if (pinch > 1.5f) { changeZoom(1); pinch = 1f }
                    if (pinch < 0.67f) { changeZoom(-1); pinch = 1f }
                },
                onDrag = { dx, dy, _ -> pan((dx * width).toDouble(), if (verticalDrag) (dy * tall).toDouble() else 0.0) },
                onTap = {},
                onRelease = { MapTouch.holding = false },
                // A kis remegés nagyításkor nem forgat: az első 10 fok után indul.
                onTurn = { angle ->
                    if (twisted != 0f) twisted -= angle
                    else {
                        twist += angle
                        if (abs(twist) > 10f) { twisted = -twist; twist = 0f }
                    }
                },
                onPress = { twist = 0f },
            )
        ) {
            clipRect { rotate(-turned, Offset((width / 2).toFloat(), pivotY.toFloat())) {
                // Visszafogott fényerő, hogy a sötét felületen ne vakítson.
                val dim = ColorFilter.colorMatrix(ColorMatrix().apply { setToScale(0.85f, 0.85f, 0.87f, 1f) })
                needed.forEach { (x, y) ->
                    tiles[Triple(zoom, x, y)]?.let {
                        drawImage(
                            it,
                            dstOffset = IntOffset((x * size - left).roundToInt(), (y * size - top).roundToInt()),
                            dstSize = IntSize(size.roundToInt() + 1, size.roundToInt() + 1),
                            colorFilter = dim,
                        )
                    }
                }
                fun at(i: Int) = Offset((world[i].first * scale - left).toFloat(), (world[i].second * scale - top).toFloat())
                if (plan.size > 1) {
                    val line = Path()
                    plan.forEachIndexed { i, (x, y) ->
                        val px = (x * scale - left).toFloat()
                        val py = (y * scale - top).toFloat()
                        if (i == 0) line.moveTo(px, py) else line.lineTo(px, py)
                    }
                    drawPath(line, Color.White, style = Stroke(5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                    drawPath(line, Color(0xFFD500F9), style = Stroke(3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                }
                Routes.turn?.let { turn ->
                    val (tx, ty) = project(turn.lat, turn.lon)
                    val tip = Offset((tx * scale - left).toFloat(), (ty * scale - top).toFloat())
                    val u = 1.dp.toPx()
                    val arrow = Path().apply {
                        moveTo(tip.x, tip.y - 30 * u)
                        lineTo(tip.x + 16 * u, tip.y - 8 * u)
                        lineTo(tip.x + 6 * u, tip.y - 8 * u)
                        lineTo(tip.x + 6 * u, tip.y + 10 * u)
                        lineTo(tip.x - 6 * u, tip.y + 10 * u)
                        lineTo(tip.x - 6 * u, tip.y - 8 * u)
                        lineTo(tip.x - 16 * u, tip.y - 8 * u)
                        close()
                    }
                    rotate(turn.bearing, tip) {
                        drawPath(arrow, Color.White)
                        drawPath(arrow, Color.Black, style = Stroke(2.5f * u))
                    }
                }
                if (world.isEmpty()) return@rotate
                val path = Path()
                world.indices.forEach { i -> at(i).let { if (i == 0) path.moveTo(it.x, it.y) else path.lineTo(it.x, it.y) } }
                drawPath(path, Color.Black.copy(alpha = 0.35f), style = Stroke(7.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                drawPath(path, Color.White, style = Stroke(6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                val range = scaleOfSpeed
                if (range == null || speeds.size != world.size) {
                    drawPath(path, color, style = Stroke(4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                } else {
                    // Az azonos színű, egymást követő szakaszok egy vonalban.
                    var from = 0
                    while (from < world.lastIndex) {
                        val step = speedStep(speeds[from + 1], range)
                        val part = Path()
                        at(from).let { part.moveTo(it.x, it.y) }
                        var i = from + 1
                        while (i <= world.lastIndex && speedStep(speeds[i], range) == step) {
                            at(i).let { part.lineTo(it.x, it.y) }
                            i++
                        }
                        drawPath(part, speedColors[step], style = Stroke(4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                        from = i - 1
                    }
                }
                // Rajt: teli pont, cél: karika.
                drawCircle(Color.White, 8.dp.toPx(), at(0))
                drawCircle(Color(0xFF00C853), 5.5.dp.toPx(), at(0))
                drawCircle(Color.Black, 9.dp.toPx(), at(world.lastIndex))
                drawCircle(Color.White, 7.dp.toPx(), at(world.lastIndex))
                drawCircle(Color(0xFF2979FF), 4.5.dp.toPx(), at(world.lastIndex))
            } }
        }
        failure?.let {
            Text(
                tr("A térkép nem tölthető le. $it\nKoppints ide az újrapróbáláshoz.", "Map could not be loaded. $it\nTap to retry."),
                Modifier.align(androidx.compose.ui.Alignment.Center).padding(12.dp)
                    .background(Color.Black.copy(alpha = 0.75f))
                    .clickable { failure = null; attempt++ }.padding(8.dp),
                color = Color.White, fontSize = 12.sp,
            )
        }
        val layerButton = @Composable {
            Layers(layer) {
                mapLayer = (layer + 1) % 3
                look.edit().putInt("layer", mapLayer).apply()
                val name = when (mapLayer) { SAVER -> tr("Takarékos térkép", "Data saver map"); OFFLINE -> "Offline"; else -> tr("Részletes térkép", "Detailed map") }
                Toast.makeText(context, name, Toast.LENGTH_SHORT).show()
            }
        }
        val compassButton = @Composable {
            Compass(-turned, steering && headingUp) {
                // Elforgatott térképen először visszaáll; különben rögzítés közben a menetirány kapcsol.
                if (twisted != 0f) twisted = 0f
                else if (steering) {
                    mapHeadingUp = !headingUp
                    prefs.edit().putBoolean("headingUp", !headingUp).apply()
                }
                moved = 0.0 to 0.0
            }
        }
        // Csak elhúzás után látszik.
        val recenter = @Composable { if (moved != 0.0 to 0.0) MapButton(" ◎ ") { moved = 0.0 to 0.0 } }
        if (full) Column(Modifier.align(androidx.compose.ui.Alignment.CenterStart).padding(6.dp)) {
            MapButton(" + ") { changeZoom(1) }
            MapButton(" − ") { changeZoom(-1) }
            layerButton()
            compassButton()
            recenter()
        }
        // A kis térkép alacsony, ezért ott minden gomb alul, egy sorban van.
        if (!full) Row(
            Modifier.align(androidx.compose.ui.Alignment.BottomStart).padding(6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically,
        ) {
            MapButton(" + ") { changeZoom(1) }
            MapButton(" − ") { changeZoom(-1) }
            if (controls) {
                layerButton()
                compassButton()
                recenter()
            } else if (twisted != 0f) compassButton()
        }
        Text(
            "© OpenStreetMap közreműködők · CyclOSM, OSM France",
            Modifier.align(if (full) androidx.compose.ui.Alignment.BottomEnd else androidx.compose.ui.Alignment.TopStart).background(Color.Black.copy(alpha = 0.6f)).padding(horizontal = 4.dp),
            color = Color.White, fontSize = 6.5.sp,
        )
    }
}

/** Amíg két ujj van egy térképen, az alatta lévő lap nem görög. */
object MapTouch {
    var holding by androidx.compose.runtime.mutableStateOf(false)
}
