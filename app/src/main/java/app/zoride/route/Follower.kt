package app.zoride.route

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import app.zoride.map.Map
import app.zoride.model.Lang
import app.zoride.ui.key
import kotlin.math.roundToInt

/** Egy útvonal követése: rátérés, menetirány, körbeérés, letérés. */
/** Kanyar: ennyire van, itt, erre visz tovább. */
data class Turn(val meters: Double, val lat: Double, val lon: Double, val bearing: Float, val left: Boolean)

class Follower(private val route: Route) {
    /** A megtett irány szerinti útvonal: visszafelé haladva a megfordított. */
    private var ridden = route

    /** Itt tértél az útvonalra (méter a rajttól); null, amíg nem voltál rajta. */
    private var joinedAt: Double? = null
    private var wrapped = false
    private var position = 0.0

    /** Az útvonalon hátrafelé megtett, még be nem igazolt táv (nulla vagy negatív). */
    private var back = 0.0
    private var alertedAt = 0L

    var progress: Progress? = null
        private set

    /** Letért az útvonalról (csak azután, hogy egyszer már rajta volt). */
    var lost = false
        private set
    val reversed: Boolean get() = ridden !== route
    val joined: Boolean get() = joinedAt != null
    val turn: Turn? get() = progress?.takeIf { joined && it.off <= 40 }?.let { ridden.nextTurn(it.along) }

    private var cached: Pair<Pair<Route, Double>, List<Height>>? = null

    /** A teljes menet profilja: a rátéréstől (körúton) vagy a rajttól a célig. */
    val profile: List<Height>
        get() {
            val key = ridden to (joinedAt ?: 0.0)
            cached?.let { if (it.first == key) return it.second }
            return ridden.profile(key.second).also { cached = key to it }
        }

    /** Ennyi van meg a menet profiljából. */
    val done: Double get() = if (!joined) 0.0 else (ridden.length - (progress?.left ?: ridden.length)).coerceIn(0.0, ridden.length)

    /** Új helyzet; igaz, ha most kell rezegni (letéréskor, utána percenként). */
    fun update(lat: Double, lon: Double, accuracy: Float, now: Long): Boolean {
        if (accuracy > 50) return false
        var next = ridden.progress(lat, lon, position)
        if (next.off <= 25) {
            lost = false
            if (joinedAt == null) joinedAt = next.along else {
                var step = next.along - position
                // A körút rajtján átlépve a méterszám körbefordul.
                if (ridden.loop && step < -ridden.length / 2) {
                    step += ridden.length
                    wrapped = true
                } else if (ridden.loop && step > ridden.length / 2) step -= ridden.length
                // Körbeértél oda, ahol ráálltál, és mész tovább: új kör kezdődik.
                joinedAt?.let { if (wrapped && next.along > it + 30 && next.along < it + 1000) wrapped = false }
                back = (back + step).coerceAtMost(0.0)
                // 150 m visszafelé már nem GPS-zaj: fordított az irány.
                if (back < -150) next = turn(lat, lon, next.along)
            }
        } else if (joinedAt != null && next.off > 40 + accuracy) lost = true
        // Letérve a megtett táv marad az utolsó ismert.
        progress = if (next.off <= 40 || progress == null) {
            position = next.along
            // Rátérés előtt az egész út hátravan.
            joinedAt?.let { ridden.toJoin(next, it, wrapped) } ?: next.copy(left = ridden.length, ascentLeft = ridden.totalAscent)
        } else progress!!.copy(off = next.off, bearing = next.bearing)
        if (!lost || now - alertedAt < 60_000) return false
        alertedAt = now
        return true
    }

    private fun turn(lat: Double, lon: Double, along: Double): Progress {
        ridden = if (reversed) route else ridden.reversed()
        back = 0.0
        val here = ridden.length - along
        var join = ridden.length - joinedAt!!
        // Körúton a vége körüli rátérés ugyanaz, mint a rajtnál.
        if (ridden.loop && join > ridden.length - 200) join = 0.0
        joinedAt = join
        wrapped = ridden.loop && here < join - 30
        return ridden.progress(lat, lon, here)
    }
}

/** Nyolcas égtáj a fokhoz. */
fun compass(bearing: Double): String {
    val names = if (Lang.en) listOf("N", "NE", "E", "SE", "S", "SW", "W", "NW")
    else listOf("É", "ÉK", "K", "DK", "D", "DNy", "Ny", "ÉNy")
    return names[((bearing + 22.5) / 45).toInt() % 8]
}

/** Az órás appnak szánt üzenet: szélesség-hosszúság párok egy sorban. */
fun routeMessage(route: Route): Map<String, Any> {
    val kept = route.simplifiedWithMeters(30)
    return mapOf(
        // Egész számként (fok × 100000): a régi óra a tizedes törteket objektumként tárolná, és betelne.
        "route" to kept.flatMap { listOf((it.first.lat * 1e5).roundToInt(), (it.first.lon * 1e5).roundToInt()) },
        // Az eredeti vonal méterei, hogy az óra ugyanazt a távot mutassa, mint a telefon.
        "at" to kept.map { it.second.roundToInt() },
    )
}

/** Üres útvonal: az óra is törli a magáét. */
val noRouteMessage: Map<String, Any> get() = mapOf("route" to emptyList<Float>())
