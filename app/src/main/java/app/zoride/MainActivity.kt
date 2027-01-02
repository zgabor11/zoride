package app.zoride

import android.Manifest
import android.content.pm.PackageManager
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.PermissionController
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.DistanceRecord
import androidx.health.connect.client.records.ElevationGainedRecord
import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.HeartRateRecord
import androidx.lifecycle.lifecycleScope
import app.zoride.data.Backup
import app.zoride.data.Detail
import app.zoride.data.Health
import app.zoride.data.Settings
import app.zoride.data.Store
import app.zoride.data.backfillPower
import app.zoride.data.deleteRecording
import app.zoride.data.findFit
import app.zoride.data.healthPermissions
import app.zoride.data.importFile
import app.zoride.data.mergeOverlaps
import app.zoride.data.parseFit
import app.zoride.data.readHealth
import app.zoride.data.readHealthConnect
import app.zoride.data.restoreRecordings
import app.zoride.garmin.GarminApi
import app.zoride.model.Bike
import app.zoride.model.Heart
import app.zoride.model.Lang
import app.zoride.model.Sport
import app.zoride.model.SummaryDialog
import app.zoride.model.Units
import app.zoride.model.Workout
import app.zoride.model.load
import app.zoride.model.merge
import app.zoride.model.tr
import app.zoride.model.window
import app.zoride.record.RecorderService
import app.zoride.record.Recording
import app.zoride.record.Sensors
import app.zoride.route.Routes
import app.zoride.ui.Actions
import app.zoride.ui.AppTheme
import app.zoride.ui.Background
import app.zoride.ui.LocalDelete
import app.zoride.ui.LocalStars
import app.zoride.ui.SettingsScreen
import app.zoride.ui.SettingsState
import app.zoride.ui.Shell
import app.zoride.ui.Stars
import app.zoride.ui.Tab
import app.zoride.ui.detail.DetailScreen
import app.zoride.ui.detail.LocalRename
import app.zoride.ui.home.ActivitiesScreen
import app.zoride.ui.home.HomeScreen
import app.zoride.ui.home.StatsScreen
import app.zoride.ui.key
import app.zoride.ui.record.RecordScreen
import app.zoride.watch.LinkLog
import app.zoride.watch.WatchLive
import app.zoride.watch.sendToWatch
import app.zoride.watch.watchSummary
import java.time.LocalDate
import java.time.ZoneId
import kotlin.concurrent.thread
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val exercisePermission = HealthPermission.getReadPermission(ExerciseSessionRecord::class)

private val permissions = setOf(
    exercisePermission,
    HealthPermission.getReadPermission(DistanceRecord::class),
    HealthPermission.getReadPermission(HeartRateRecord::class),
    HealthPermission.getReadPermission(ElevationGainedRecord::class),
    "android.permission.health.READ_HEALTH_DATA_HISTORY",
)

class MainActivity : ComponentActivity() {
    private lateinit var store: Store
    private var workouts by mutableStateOf(emptyList<Workout>())
    private var sport by mutableStateOf<Sport?>(null)
    private var opened by mutableStateOf<Workout?>(null)
    /** A most mentett aktivitás; amíg nem null, látszik az összesítője. */
    private var finished by mutableStateOf<Workout?>(null)
    private var stars by mutableStateOf(emptySet<String>())
    private var tab by mutableStateOf(Tab.HOME)
    private var pending: Sport? = null
    private lateinit var settings: Settings
    private var health by mutableStateOf(Health())
    private var weight by mutableStateOf(75)
    private var weather by mutableStateOf(true)
    private var sensors by mutableStateOf(false)
    private var sendImpact by mutableStateOf(false)
    private var autoPause by mutableStateOf(0)

    private val askSensors =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
            sensors = Sensors.allowed(this)
            settings.sensors = sensors
        }

    private val askSteps = registerForActivityResult(ActivityResultContracts.RequestPermission()) {
        pending?.let { pending = null; record(it, askedSteps = true) }
    }

    private val askHealth =
        registerForActivityResult(PermissionController.createRequestPermissionResultContract()) { refreshHealth() }

    private val askLocation =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
            val sport = pending ?: return@registerForActivityResult
            pending = null
            if (hasLocation()) RecorderService.start(this, sport)
            else toast(tr("A rögzítéshez a pontos helyadat engedélye kell.", "Recording needs precise location."))
        }

    private fun hasLocation() =
        checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

    private fun record(sport: Sport, askedSteps: Boolean = false) {
        // A lépésszámhoz külön engedély kell; megtagadva is rögzít.
        if (!askedSteps && sport != Sport.CAR &&
            checkSelfPermission(Manifest.permission.ACTIVITY_RECOGNITION) != PackageManager.PERMISSION_GRANTED
        ) {
            pending = sport
            return askSteps.launch(Manifest.permission.ACTIVITY_RECOGNITION)
        }
        if (!getSystemService(LocationManager::class.java).isProviderEnabled(LocationManager.GPS_PROVIDER)) {
            return toast(tr("Kapcsold be a helymeghatározást a telefonon.", "Turn on location on the phone."))
        }
        if (hasLocation()) return RecorderService.start(this, sport)
        pending = sport
        val wanted = mutableListOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
        if (Build.VERSION.SDK_INT >= 33) wanted.add(Manifest.permission.POST_NOTIFICATIONS)
        askLocation.launch(wanted.toTypedArray())
    }

    private val askPermissions =
        registerForActivityResult(PermissionController.createRequestPermissionResultContract()) { granted ->
            if (exercisePermission in granted) sync() else toast(tr("Az aktivitások olvasása nincs engedélyezve.", "Reading activities is not allowed."))
        }

    private val pickFile = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            toast(tr("Import folyamatban, nagy exportnál percekig tarthat.", "Importing; a large export can take minutes."))
            load(tr("Import", "Import")) { importFile(this, uri) }
        }
    }

    private val pickRoute = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@registerForActivityResult
        val bytes = runCatching { contentResolver.openInputStream(uri)?.use { it.readBytes() } }.getOrNull()
        if (bytes == null || !Routes.open(this, bytes)) toast(tr("Ebben a fájlban nincs útvonal (GPX kell).", "No route in this file (GPX needed)."))
    }

    private val saveBackup = registerForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri == null) return@registerForActivityResult
        thread {
            val done = runCatching { contentResolver.openOutputStream(uri)!!.use { Backup.write(applicationContext, it) } }.isSuccess
            runOnUiThread { toast(if (done) tr("A mentés elkészült.", "Backup saved.") else tr("A mentés nem sikerült.", "Backup failed.")) }
        }
    }

    private val openBackup = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@registerForActivityResult
        if (Recording.track != null) return@registerForActivityResult toast(tr("Előbb állítsd le a rögzítést.", "Stop the recording first."))
        thread {
            val done = runCatching { contentResolver.openInputStream(uri)!!.use { Backup.read(applicationContext, it) } }.getOrDefault(false)
            runOnUiThread {
                if (done) {
                    toast(tr("Visszaállítva.", "Restored."))
                    recreate()
                } else {
                    toast(tr("Ez nem ZoRide mentés.", "This is not a ZoRide backup."))
                }
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        store = Store(this)
        settings = Settings(this)
        Lang.en = settings.english
        Units.miles = settings.miles
        Units.pounds = settings.pounds
        weight = settings.weight
        Heart.rest = settings.restHeart
        Heart.max = settings.maxHeart
        Bike.type = settings.bike
        Bike.weight = settings.bikeWeight
        Bike.surface = settings.surface
        Bike.assist = settings.assist
        Bike.limit = settings.assistLimit
        weather = settings.weather
        autoPause = settings.autoPause
        sensors = settings.sensors && Sensors.allowed(this)
        sendImpact = settings.sendImpact
        workouts = store.load()
        stars = store.stars()
        thread { if (restoreRecordings(applicationContext) or backfillPower(applicationContext) or mergeOverlaps(applicationContext)) runOnUiThread { workouts = store.load() } }
        if (Recording.recover(this)) {
            workouts = store.load()
            toast(tr("A megszakadt rögzítést elmentettem.", "Saved the interrupted recording."))
        }
        if (Recording.track != null) tab = Tab.RECORD
        val zone = ZoneId.systemDefault()
        val actions = Actions(
            sync = { sync() },
            import = { pickFile.launch(arrayOf("*/*")) },
            watch = { sendToWatch(this, watchSummary(workouts)) { msg -> runOnUiThread { toast(msg) } } },
            open = { opened = it },
            record = { tab = Tab.RECORD },
            health = { allowHealth() },
            backup = { saveBackup.launch("zoride-${java.time.LocalDate.now()}.zip") },
            restore = { openBackup.launch(arrayOf("application/zip", "application/octet-stream")) },
            load = { w -> withContext(Dispatchers.IO) { findFit(this@MainActivity, w)?.let { parseFit(it.readBytes()) } } },
        )
        setContent {
            val starred = Stars(stars) { w ->
                stars = if (w.key in stars) stars - w.key else stars + w.key
                store.saveStars(stars)
            }
            val delete: (Workout) -> Unit = { w ->
                deleteRecording(this@MainActivity, w)
                stars = stars - w.key
                store.saveStars(stars)
                workouts = store.load()
                opened = null
            }
            CompositionLocalProvider(LocalStars provides starred, LocalDelete provides delete, LocalRename provides { w, name -> store.rename(w, name); workouts = store.load() }) {
            AppTheme {
                finished?.let { done ->
                    var detail by remember(done) { mutableStateOf<Detail?>(null) }
                    LaunchedEffect(done) {
                        detail = withContext(Dispatchers.IO) { findFit(this@MainActivity, done)?.let { parseFit(it.readBytes()) } }
                    }
                    SummaryDialog(done, detail, weight, details = { opened = done; finished = null }) { finished = null }
                }
                val w = opened
                val saved = rememberSaveableStateHolder()
                if (w != null) {
                    BackHandler { opened = null }
                    var loaded by remember(w) { mutableStateOf<Pair<Detail?, Boolean>>(null to true) }
                    LaunchedEffect(w, Lang.en) {
                        val found = withContext(Dispatchers.IO) {
                            findFit(this@MainActivity, w)?.let { parseFit(it.readBytes()) }
                        }
                        loaded = found to false
                    }
                    Box(Modifier.background(Background).systemBarsPadding()) {
                        DetailScreen(w, loaded.first, loaded.second, zone) { opened = null }
                    }
                } else {
                    Shell(tab, { tab = it }, Recording.version.let { Recording.track != null }) {
                        BackHandler(tab != Tab.HOME) { tab = Tab.HOME }
                        // Fülváltásnál a görgetés és a lenyitott kártya megmarad.
                        saved.SaveableStateProvider(tab.name) {
                            val today = LocalDate.now()
                            when (tab) {
                                Tab.HOME -> HomeScreen(workouts, today, zone, actions)
                                Tab.LIST -> ActivitiesScreen(workouts, zone, sport, { sport = it }, actions)
                                Tab.RECORD -> Recorder()
                                Tab.STATS -> StatsScreen(workouts, today, zone, health, actions)
                                Tab.SETTINGS -> SettingsScreen(
                                    SettingsState(
                                        weight, weather, sensors,
                                        sendImpact = sendImpact,
                                        setSendImpact = { sendImpact = it; settings.sendImpact = it },
                                        shareLog = { LinkLog.share(this@MainActivity) },
                                        setEnglish = { Lang.en = it; settings.english = it },
                                        setMiles = { Units.miles = it; settings.miles = it },
                                        setPounds = { Units.pounds = it; settings.pounds = it },
                                        setWeight = { settings.weight = it; weight = settings.weight },
                                        setRestHeart = { settings.restHeart = it; Heart.rest = settings.restHeart },
                                        setMaxHeart = { settings.maxHeart = it; Heart.max = settings.maxHeart },
                                        setBike = { settings.bike = it; Bike.type = settings.bike; Bike.weight = settings.bikeWeight },
                                        setBikeWeight = { settings.bikeWeight = it; Bike.weight = settings.bikeWeight },
                                        setSurface = { settings.surface = it; Bike.surface = settings.surface },
                                        setWeather = { weather = it; settings.weather = it },
                                        setSensors = {
                                            if (it && !Sensors.allowed(this@MainActivity)) askSensors.launch(Sensors.permissions)
                                            else { sensors = it; settings.sensors = it }
                                        },
                                        autoPause = autoPause,
                                        setAutoPause = { settings.autoPause = it; autoPause = it },
                                    ),
                                    actions,
                                )
                            }
                        }
                    }
                }
            }
            }
        }
    }

    @androidx.compose.runtime.Composable
    private fun Recorder() {
        // Az idő másodpercenként frissül, a képernyő közben nem alszik el.
        var now by remember { mutableStateOf(System.currentTimeMillis()) }
        LaunchedEffect(Unit) {
            while (true) { now = System.currentTimeMillis(); delay(500) }
        }
        val running = Recording.version.let { Recording.track != null }
        DisposableEffect(running) {
            if (running) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            onDispose { window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
        }
        // Álló helyzetben, helyfrissítés nélkül is figyeljük, hogy megvan-e még az óra.
        LaunchedEffect(Unit) {
            while (true) { WatchLive.listen(this@MainActivity); delay(5000) }
        }
        Routes.load(this)
        RecordScreen(
            Recording.track, maxOf(now, System.currentTimeMillis()),
            start = { record(it) },
            togglePause = { Recording.togglePause(this@MainActivity) },
            finish = { save ->
                val start = Recording.track?.start
                Recording.finish(this@MainActivity, save)
                workouts = store.load()
                if (save && start != null) {
                    tab = Tab.LIST
                    finished = workouts.minByOrNull { kotlin.math.abs(it.start - start) }
                }
            },
            watch = WatchLive.fresh(now),
            autoPaused = Recording.autoPaused,
            pickRoute = { pickRoute.launch(arrayOf("*/*")) },
            removeRoute = { Routes.remove(this) },
        )
    }

    private fun refreshHealth() {
        if (HealthConnectClient.getSdkStatus(this) != HealthConnectClient.SDK_AVAILABLE) return
        val client = HealthConnectClient.getOrCreate(this)
        lifecycleScope.launch { runCatching { health = readHealth(client) } }
    }

    private fun allowHealth() {
        if (HealthConnectClient.getSdkStatus(this) != HealthConnectClient.SDK_AVAILABLE) {
            return toast(tr("A Health Connect nem érhető el ezen a telefonon.", "Health Connect is not available on this phone."))
        }
        askHealth.launch(healthPermissions)
    }

    /** Megnyitáskor csendben behúzza az új edzéseket, ha az olvasás már engedélyezve van. */
    override fun onResume() {
        super.onResume()
        refreshHealth()
        importFromGarmin()
        if (HealthConnectClient.getSdkStatus(this) != HealthConnectClient.SDK_AVAILABLE) return
        val client = HealthConnectClient.getOrCreate(this)
        lifecycleScope.launch {
            runCatching {
                if (exercisePermission in client.permissionController.getGrantedPermissions()) {
                    workouts = withContext(Dispatchers.IO) {
                        val found = readHealthConnect(client)
                        store.update { merge(it, found) }
                    }
                }
            }
        }
    }

    /** Óránként legfeljebb egyszer: az új Garmin-aktivitások maguktól bekerülnek. */
    private fun importFromGarmin() {
        if (!GarminApi.activitiesDue(this) && !GarminApi.titlesMissing(this)) return
        lifecycleScope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    val (found, ids) = GarminApi.newActivities(this@MainActivity)
                    val titles = if (GarminApi.titlesMissing(this@MainActivity)) GarminApi.titles(this@MainActivity) else emptyMap()
                    var before = 0
                    val after = store.update { before = it.size; GarminApi.named(merge(it, found), titles) }
                    GarminApi.imported(this@MainActivity, ids)
                    after to after.size - before
                }
            }.onSuccess { (list, added) ->
                workouts = list
                if (added > 0) toast(tr("Garmin: $added új aktivitás.", "Garmin: $added new activities."))
            }.onFailure { LinkLog.add("Garmin import: ${it.message}") }
        }
    }

    private fun sync() {
        if (HealthConnectClient.getSdkStatus(this) != HealthConnectClient.SDK_AVAILABLE) {
            return toast(tr("A Health Connect nem érhető el ezen a telefonon.", "Health Connect is not available on this phone."))
        }
        val client = HealthConnectClient.getOrCreate(this)
        lifecycleScope.launch {
            val granted = client.permissionController.getGrantedPermissions()
            if (exercisePermission !in granted) askPermissions.launch(permissions)
            else load(tr("Szinkron", "Sync")) { readHealthConnect(client) }
        }
    }

    private fun load(what: String, source: suspend () -> List<Workout>) {
        lifecycleScope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    val found = source()
                    found.size to store.update { merge(it, found) }
                }
            }.onSuccess { (count, merged) ->
                workouts = merged
                toast(tr("$what: $count aktivitás beolvasva.", "$what: $count activities read."))
            }.onFailure { toast(tr("$what nem sikerült: ${it.message}", "$what failed: ${it.message}")) }
        }
    }

    private fun toast(message: String) = Toast.makeText(this, message, Toast.LENGTH_LONG).show()
}
