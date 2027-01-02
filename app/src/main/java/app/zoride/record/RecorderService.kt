package app.zoride.record

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import app.zoride.MainActivity
import app.zoride.data.Settings
import app.zoride.data.Store
import app.zoride.data.parseFit
import app.zoride.data.saveFit
import app.zoride.model.Impacts
import app.zoride.model.Sport
import app.zoride.model.load
import app.zoride.model.merge
import app.zoride.model.tr
import app.zoride.route.Routes
import app.zoride.watch.LinkLog
import app.zoride.watch.WatchLive
import java.io.File
import kotlin.concurrent.thread

private const val CHANNEL = "recording"

private const val START = "start"

/** A folyamatban lévő rögzítés, amit a képernyő is figyel. */
object Recording {
    var track: Track? = null
        private set

    /** Minden változásnál nő, ebből tudja a felület, hogy újra kell rajzolnia. */
    var version by mutableIntStateOf(0)
        private set

    private fun log(context: Context) = File(context.filesDir, "recording.log")

    private val auto = AutoPause()
    val autoPaused: Boolean get() = auto.paused

    fun speed(context: Context, kmh: Double) {
        val current = track ?: return
        if (auto.step(kmh, Settings(context).autoPause, current.paused)) switchPause(context)
    }

    fun begin(context: Context, sport: Sport) {
        if (track != null) return
        auto.reset()
        val now = System.currentTimeMillis()
        track = Track(sport, now, Settings(context).weight)
        log(context).writeText("${sport.name} $now\n")
        version++
    }

    fun add(context: Context, p: Point) {
        val current = track ?: return
        if (current.paused) return
        current.add(p)
        log(context).appendText(Track.line(p) + "\n")
        version++
    }

    fun beats(intervals: List<Float>) {
        val current = track ?: return
        if (!current.paused) current.rr.addAll(intervals)
    }

    fun step(context: Context) {
        val current = track ?: return
        if (current.paused) return
        current.addSteps(1)
        log(context).appendText("T 1\n")
        version++
    }

    fun temperature(value: Double) {
        track?.temperature = value
        version++
    }

    fun togglePause(context: Context) {
        auto.reset()
        switchPause(context)
    }

    private fun switchPause(context: Context) {
        val current = track ?: return
        val now = System.currentTimeMillis()
        if (current.paused) current.resume(now) else current.pause(now)
        log(context).appendText("${if (current.paused) "S" else "R"} $now\n")
        version++
    }

    /** Lezárja a rögzítést; [save] esetén az edzés a többi közé kerül. */
    fun finish(context: Context, save: Boolean) {
        val current = track ?: return
        if (save) store(context, current, System.currentTimeMillis())
        track = null
        auto.reset()
        log(context).delete()
        context.stopService(Intent(context, RecorderService::class.java))
        version++
    }

    /** Ha az app rögzítés közben állt le, az addigi adatokat elmenti. */
    fun recover(context: Context): Boolean {
        val file = log(context)
        if (track != null || !file.exists()) return false
        val saved = Track.restore(file.readLines(), Settings(context).weight)?.takeIf { it.first.points.size > 1 }
        saved?.let { (restored, last) -> store(context, restored, last) }
        file.delete()
        return saved != null
    }

    private fun store(context: Context, track: Track, end: Long) {
        val fit = track.toFit(end)
        saveFit(context, track.start, fit)
        // A csúcsértékek a saját fájlból jönnek, hogy egyezzenek a grafikonnal, ne egy másik forrásból.
        val own = parseFit(fit)?.workout
        val workout = track.workout(end).let { it.copy(peaks = own?.peaks.orEmpty(), normalized = own?.normalized) }
        val store = Store(context)
        store.update { merge(it, listOf(workout)) }
    }
}

/** Előtérben futó szolgáltatás, hogy kikapcsolt képernyőnél is mérjen. */
class RecorderService : Service(), LocationListener {
    private var wakeLock: PowerManager.WakeLock? = null
    private var sensors: Sensors? = null
    private var impacts: Impacts? = null
    private var weatherAt = 0L

    override fun onBind(intent: Intent?): IBinder? = null

    @SuppressLint("MissingPermission", "WakelockTimeout")
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action != START || wakeLock != null) return START_NOT_STICKY
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel(CHANNEL, tr("Rögzítés", "Recording"), NotificationManager.IMPORTANCE_LOW))
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = Notification.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_menu_mylocation)
            .setContentTitle(tr("ZoRide: rögzítés folyamatban", "ZoRide: recording"))
            .setContentIntent(open)
            .setOngoing(true)
            .build()
        startForeground(1, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION)
        wakeLock = getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "garminzo:recording").apply { acquire() }
        Routes.load(this)
        Routes.reset()
        val sport = Recording.track?.sport
        LinkLog.init(this)
        LinkLog.add("telefonos rögzítés indul: $sport")
        if (sport != Sport.CAR) WatchLive.listen(this)
        if (sport != null && sport != Sport.CAR) {
            sensors = Sensors(this, sport, { Recording.step(this) }) { Recording.beats(it) }.apply { start(Settings(this@RecorderService).sensors || Sensors.allowed(this@RecorderService)) }
        }
        if (sport == Sport.BIKE || sport == Sport.CAR) impacts = Impacts(this).apply { start() }
        getSystemService(LocationManager::class.java)
            .requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000L, 0f, this)
        return START_NOT_STICKY
    }

    override fun onLocationChanged(location: Location) {
        val now = System.currentTimeMillis()
        val gps = if (location.hasAltitude()) location.altitude else null
        if (location.hasSpeed()) Recording.speed(this, location.speed * 3.6)
        val impact = impacts?.take()
        // Az órán csak a kerékpáros aktivitás kapja meg.
        if (Recording.track?.let { !it.paused && it.sport == Sport.BIKE } == true && Settings(this).sendImpact) impact?.let { WatchLive.impact(this, it) }
        Recording.add(
            this,
            Point(
                now, location.latitude, location.longitude,
                sensors?.altitude(gps) ?: gps,
                if (location.hasAccuracy()) location.accuracy else 100f,
                if (location.hasSpeed()) location.speed else null,
                // Mellpánt híján az óráról érkező pulzus és ütem.
                sensors?.currentHeartRate ?: WatchLive.fresh()?.heartRate,
                sensors?.cadence ?: WatchLive.fresh()?.cadence,
                impact,
            ),
        )
        if (Routes.update(location.latitude, location.longitude, if (location.hasAccuracy()) location.accuracy else 100f, now)) {
            // Három rövid rezgés: letértél az útvonalról.
            getSystemService(Vibrator::class.java)?.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 400, 200, 400, 200, 400), -1))
        }
        if (Recording.track?.sport != Sport.CAR) WatchLive.listen(this)
        // Negyedóránként friss hőmérséklet.
        if (Settings(this).weather && now - weatherAt > 15 * 60_000) {
            weatherAt = now
            val main = Handler(Looper.getMainLooper())
            thread {
                weatherTemperature(location.latitude, location.longitude)?.let { t -> main.post { Recording.temperature(t) } }
            }
        }
    }

    // Régebbi Androidon ezeknek nincs alapértelmezése.
    override fun onProviderEnabled(provider: String) {}

    override fun onProviderDisabled(provider: String) {}

    override fun onDestroy() {
        LinkLog.add("telefonos rögzítés vége")
        getSystemService(LocationManager::class.java).removeUpdates(this)
        wakeLock?.release()
        sensors?.stop()
        impacts?.stop()
        super.onDestroy()
    }

    companion object {
        fun start(context: Context, sport: Sport) {
            Recording.begin(context, sport)
            context.startForegroundService(Intent(context, RecorderService::class.java).setAction(START))
        }
    }
}
