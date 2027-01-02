package app.zoride.route

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.zoride.model.load
import java.io.File

/** A kiválasztott útvonal és a követés állapota a képernyőnek. */
object Routes {
    var current by mutableStateOf<Route?>(null)
        private set
    var progress by mutableStateOf<Progress?>(null)
        private set
    var lost by mutableStateOf(false)
        private set
    var joined by mutableStateOf(false)
        private set
    var reversed by mutableStateOf(false)
        private set
    private var follower: Follower? = null
    var profile by mutableStateOf<List<Height>>(emptyList())
        private set
    var done by mutableStateOf(0.0)
        private set
    var turn by mutableStateOf<Turn?>(null)
        private set

    private fun file(context: Context) = File(context.filesDir, "route.gpx")

    fun load(context: Context) {
        if (current == null) current = file(context).takeIf { it.exists() }?.inputStream()?.use { parseGpx(it) }
    }

    fun open(context: Context, bytes: ByteArray): Boolean {
        val route = parseGpx(bytes.inputStream()) ?: return false
        file(context).writeBytes(bytes)
        current = route
        reset()
        return true
    }

    fun remove(context: Context) {
        file(context).delete()
        current = null
        reset()
    }

    fun reset() {
        follower = null
        progress = null
        lost = false
        joined = false
        reversed = false
        profile = emptyList()
        done = 0.0
        turn = null
    }

    fun update(lat: Double, lon: Double, accuracy: Float, now: Long): Boolean {
        val active = follower ?: Follower(current ?: return false).also { follower = it }
        val alert = active.update(lat, lon, accuracy, now)
        progress = active.progress
        lost = active.lost
        joined = active.joined
        reversed = active.reversed
        profile = active.profile
        done = active.done
        turn = active.turn
        return alert
    }
}
