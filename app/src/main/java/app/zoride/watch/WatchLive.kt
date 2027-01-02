package app.zoride.watch

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.zoride.map.Map
import app.zoride.model.Sport
import app.zoride.model.calories
import app.zoride.model.power
import app.zoride.model.tr
import app.zoride.ui.key
import app.zoride.ui.record.number
import com.garmin.android.connectiq.ConnectIQ
import com.garmin.android.connectiq.IQApp

/** Meg kell egyeznie a watch/app/manifest.xml azonosítójával. */
const val LIVE_APP_ID = "4b8e2d1c6f9a47e3b5c0a7d9e2f41863"

/** Az órás ZoRide app egy üzenete. A hiányzó érték null. */
data class WatchData(
    val at: Long,
    val recording: Boolean,
    val seconds: Long?,
    val meters: Double?,
    val speed: Double?,
    val heartRate: Int?,
    val cadence: Int?,
    val altitude: Double?,
    val ascent: Double?,
    val calories: Int?,
    val power: Int?,
    val averageSpeed: Double? = null,
    /** Az óra saját hőmérője; a csuklón a testmeleg is beleszól. */
    val temperature: Double? = null,
    val sport: Sport = Sport.BIKE,
    val steps: Int? = null,
)

fun parseWatch(message: Map<*, *>, now: Long): WatchData {
    fun number(key: String) = message[key] as? Number
    return WatchData(
        now, number("rec")?.toInt() == 1,
        number("time")?.toLong()?.div(1000), number("dist")?.toDouble(), number("spd")?.toDouble(),
        number("hr")?.toInt(), number("cad")?.toInt(), number("alt")?.toDouble(), number("asc")?.toDouble(),
        number("kcal")?.toInt(), number("pow")?.toInt(), number("avg")?.toDouble(), number("temp")?.toDouble(),
        listOf(Sport.BIKE, Sport.RUN, Sport.WALK).getOrElse(number("sport")?.toInt() ?: 0) { Sport.BIKE }, number("steps")?.toInt(),
    )
}

/** Az óráról érkező élő adatok, a Garmin Connect alkalmazáson keresztül. */
object WatchLive {
    private var lastRec: Any? = null
    var data by mutableStateOf<WatchData?>(null)
        private set
    private var listening = false

    private var sentAt = 0L
    private var sending = false
    private var pending = 0f

    /** A telefonon mért ütést (G) átadja az órának, amíg az rögzít, hogy az aktivitásába írja. */
    fun impact(context: Context, g: Float, now: Long = System.currentTimeMillis()) {
        if (fresh(now)?.recording != true) return
        pending = maxOf(pending, g)
        // Egyszerre egy üzenet van úton; 5 mp után elveszettnek számít.
        if (sending && now - sentAt < 5000) return
        val value = pending
        pending = 0f
        sending = true
        sentAt = now
        WatchLink.run(context, { sending = false }) { ciq, device ->
            ciq.sendMessage(device, IQApp(LIVE_APP_ID), mapOf("g" to value)) { _, _, status ->
                sending = false
                if (status != ConnectIQ.IQMessageStatus.SUCCESS) LinkLog.add("ütés küldése: $status")
            }
        }
    }

    /** Csak a friss (15 mp-nél nem régebbi) adat. */
    fun fresh(now: Long = System.currentTimeMillis()): WatchData? = data?.takeIf { now - it.at < 15_000 }

    /** Miért nem jön adat; null, ha minden rendben. */
    var problem by mutableStateOf<String?>(null)
        private set
    private var listenedAt = 0L
    private var wait = 30_000L
    private var heardAt = 0L
    private var silent = false

    /** Hibakereséshez: mit lát a telefon az óráról. */
    private var deviceLine by mutableStateOf("")
    private var appLine by mutableStateOf("")
    private var received by mutableStateOf(0)
    private var lastStatus by mutableStateOf("")

    fun diagnosis(): String = listOf(
        deviceLine, appLine,
        tr("kapott üzenet: $received", "messages received: $received") + lastStatus,
    ).filter { it.isNotEmpty() }.joinToString("\n")

    /**
     * Feliratkozik az óra üzeneteire. Ha egy ideje nem jött adat, újra feliratkozik: a Garmin Connect
     * vagy az órás app újraindulása (vagy Store-ból telepítése) után a régi feliratkozás néma maradhat.
     */
    fun listen(context: Context, now: Long = System.currentTimeMillis()) {
        LinkLog.init(context)
        WatchLink.shutDown = { listening = false }
        if (!silent && heardAt > 0 && now - heardAt > 15_000) {
            silent = true
            LinkLog.add("elnémult: ${(now - heardAt) / 1000} mp óta nincs üzenet")
        }
        if (fresh(now) != null) wait = 30_000
        if (listening && (fresh(now) != null || now - listenedAt < wait)) return
        // Ha az órán nem fut az app, egyre ritkábban próbálkozunk, legfeljebb percenként.
        if (listening) wait = (wait * 2).coerceAtMost(60_000L)
        listening = true
        listenedAt = now
        LinkLog.add("feliratkozás")
        WatchLink.run(context, { listening = false; problem = it }) { ciq, device ->
            deviceLine = "${device.friendlyName}: ${runCatching { ciq.getDeviceStatus(device) }.getOrNull() ?: "?"}"
            val app = IQApp(LIVE_APP_ID)
            runCatching { ciq.unregisterForApplicationEvents(device, app) }
            runCatching {
                ciq.getApplicationInfo(LIVE_APP_ID, device, object : ConnectIQ.IQApplicationInfoListener {
                    override fun onApplicationInfoReceived(info: IQApp) {
                        appLine = "ZoRide: ${info.status}, v${info.version()}"
                        LinkLog.add(appLine)
                    }

                    override fun onApplicationNotInstalled(applicationId: String) {
                        appLine = tr("ZoRide: nincs az órán", "ZoRide: not on the watch")
                    }
                })
            }.onFailure { appLine = "${it.javaClass.simpleName}" }
            ciq.registerForAppEvents(device, app) { _, _, messages, status ->
                received++
                lastStatus = if (status == ConnectIQ.IQMessageStatus.SUCCESS) "" else " ($status)"
                if (lastStatus.isNotEmpty()) LinkLog.add("hibás üzenet$lastStatus")
                messages.filterIsInstance<Map<*, *>>().lastOrNull()?.let {
                    val at = System.currentTimeMillis()
                    // A kilépés utáni viselkedés követéséhez: mikor állt le az üzenet, és változott-e a rögzítés.
                    if (heardAt != 0L && at - heardAt > 5_000) LinkLog.add("óra szünet: ${(at - heardAt) / 1000} mp")
                    if (it["rec"] != lastRec) LinkLog.add("óra rögzít: ${it["rec"]}")
                    lastRec = it["rec"]
                    if (heardAt == 0L || silent) LinkLog.add("üzenet jön, rögzít: ${it["rec"]}")
                    else if (received % 40 == 0) LinkLog.add("üzenetek rendben, összesen $received")
                    heardAt = at
                    silent = false
                        data = parseWatch(it, System.currentTimeMillis())
                }
            }
            runCatching {
                ciq.registerForDeviceEvents(device) { _, status -> LinkLog.add("óra állapota: $status") }
            }
            LinkLog.add(deviceLine)
            problem = null
        }
    }
}
