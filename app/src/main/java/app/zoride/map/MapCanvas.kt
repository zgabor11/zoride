package app.zoride.map

import android.widget.Toast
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.zoride.model.tr
import app.zoride.route.Routes
import app.zoride.ui.Raised
import app.zoride.ui.charts.chartGestures
import app.zoride.ui.color
import app.zoride.ui.key
import java.io.File
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal fun Map(points: List<Pair<Double, Double>>, color: Color, height: Dp, verticalDrag: Boolean, speeds: List<Float?>, planned: List<Pair<Double, Double>>, full: Boolean = false, controls: Boolean = false, steering: Boolean = false) {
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
