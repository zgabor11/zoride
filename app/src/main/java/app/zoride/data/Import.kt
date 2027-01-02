package app.zoride.data

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import app.zoride.model.Sport
import app.zoride.model.Workout
import app.zoride.model.load
import app.zoride.model.merge
import app.zoride.model.parseCsv
import app.zoride.model.tr
import app.zoride.ui.key
import java.io.File
import java.time.ZoneId
import kotlin.math.abs

/** FIT, CSV vagy export ZIP (Garmin, Strava). A FIT fájlokat megtartja a részletes nézethez. */
fun importFile(context: Context, uri: Uri): List<Workout> {
    val name = context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
        ?.use { if (it.moveToFirst()) it.getString(0) else null }.orEmpty()
    val input = context.contentResolver.openInputStream(uri) ?: error(tr("A fájl nem olvasható.", "The file cannot be read."))
    val fitFiles = mutableListOf<Workout>()
    val csvRows = mutableListOf<Workout>()
    input.buffered().use { stream ->
        walk(name, stream, onFit = { bytes ->
            parseFit(bytes)?.let {
                keepRicher(context, it.workout, bytes)
                fitFiles.add(it.workout)
            }
        }, onCsv = { csvRows.addAll(parseCsv(it, ZoneId.systemDefault())) })
    }
    require(fitFiles.isNotEmpty() || csvRows.isNotEmpty()) { tr("Nem találtam benne aktivitást (FIT vagy CSV).", "No activity found (FIT or CSV).") }
    // A FIT a pontosabb, ezért az kerül előre.
    return merge(fitFiles, csvRows)
}

/** Aktivitás végleges törlése a listából és a FIT fájljával együtt. */
fun deleteRecording(context: Context, w: Workout) {
    val store = Store(context)
    // Saját felvétel nem jön vissza importtal, ezért csak az importáltat kell megjegyezni.
    val fit = findFit(context, w)
    val recorded = fit?.let { runCatching { parseFit(it.readBytes()) }.getOrNull() }?.recorded == true
    if (!recorded) store.markDeleted(w)
    val left = store.update { list -> list.filterNot { it.key == w.key } }
    // Másik bejegyzés saját fájlját nem törli.
    if (fit != null && left.none { "${it.start}" == fit.nameWithoutExtension }) fit.delete()
}

fun saveFit(context: Context, start: Long, bytes: ByteArray) = fitFile(context, start).writeBytes(bytes)

private fun fitDir(context: Context) = File(context.filesDir, "fit").apply { mkdirs() }

private fun fitFile(context: Context, start: Long) = File(fitDir(context), "$start.fit")

/** Az edzéshez tartozó FIT fájl. */
fun findFit(context: Context, w: Workout): File? =
    fitDir(context).listFiles().orEmpty()
        .mapNotNull { f -> f.nameWithoutExtension.toLongOrNull()?.let { f to abs(it - w.start) } }
        .filter { it.second < 5 * 60_000 }
        .sortedBy { it.second }
        .firstOrNull { (file, apart) ->
            apart == 0L || runCatching { parseFit(file.readBytes()) }.getOrNull()?.let { sameRecording(it.workout, w) } == true
        }?.first

/** Egyszeri pótlás a korábban importált kerékpáros aktivitásokra; true, ha változott valami. */
/** Egyszer: visszateszi a friss saját felvételeket, amelyeket egy rövidebb bejegyzés kiszorított. */
fun restoreRecordings(context: Context): Boolean {
    val prefs = context.getSharedPreferences("garmin-zo", Context.MODE_PRIVATE)
    if (prefs.getBoolean("restore-v1", false)) return false
    val since = System.currentTimeMillis() - 3 * 24 * 3600_000L
    val found = fitDir(context).listFiles().orEmpty().filter { (it.nameWithoutExtension.toLongOrNull() ?: 0) > since }
        .mapNotNull { runCatching { parseFit(it.readBytes()) }.getOrNull() }
        .filter { it.recorded }.map { it.workout }
    val store = Store(context)
    var before = emptyList<Workout>()
    val after = store.update { before = it; merge(it, found) }
    prefs.edit().putBoolean("restore-v1", true).apply()
    return after != before
}

/** Egyszer: a már tárolt, időben átfedő bejegyzések (ugyanaz az edzés kétszer) összevonása. */
fun mergeOverlaps(context: Context): Boolean {
    val prefs = context.getSharedPreferences("garmin-zo", Context.MODE_PRIVATE)
    if (prefs.getBoolean("overlap-v3", false)) return false
    val store = Store(context)
    var before = 0
    val after = store.update { before = it.size; merge(it, emptyList()) }
    prefs.edit().putBoolean("overlap-v3", true).apply()
    return after.size != before
}

fun backfillPower(context: Context): Boolean {
    val store = Store(context)
    val prefs = context.getSharedPreferences("garmin-zo", Context.MODE_PRIVATE)
    if (prefs.getBoolean("power-v3", false)) return false
    prefs.edit().putBoolean("power-v3", true).apply()
    val found = store.load().filter { it.sport == Sport.BIKE }.mapNotNull { w ->
        val parsed = findFit(context, w)?.let { runCatching { parseFit(it.readBytes()) }.getOrNull() }
        parsed?.workout?.takeIf { it.peaks.isNotEmpty() }?.let { w.copy(peaks = it.peaks, normalized = it.normalized) }
    }
    if (found.isEmpty()) return false
    val byStart = found.associateBy { it.start }
    // Újra betölt, hogy a közben mentett aktivitás ne vesszen el.
    store.update { list -> list.map { w -> byStart[w.start]?.let { w.copy(peaks = it.peaks, normalized = it.normalized) } ?: w } }
    return true
}
