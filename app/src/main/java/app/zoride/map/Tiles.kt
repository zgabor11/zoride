package app.zoride.map

import android.graphics.BitmapFactory
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import app.zoride.ui.key
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import kotlin.math.PI
import kotlin.math.asinh
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.tan

/** Tesztben kikapcsolható, hogy ne menjen ki hálózati kérés. */
val LocalTiles = compositionLocalOf { true }

internal const val TILE = 256.0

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

internal const val SAVER = 1

internal const val OFFLINE = 2

/** A térképréteg (részletes, takarékos, offline); mindkét térképre érvényes, és megmarad. */
internal var mapLayer by mutableStateOf(-1)

internal var mapHeadingUp by mutableStateOf<Boolean?>(null)

/** Térképcsempe, a telefonon gyorsítótárazva. Háttérszálon hívandó. */
internal fun tile(cache: File, z: Int, x: Int, y: Int, fetch: Boolean): Result<ImageBitmap> = runCatching {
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
