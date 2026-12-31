package hu.zg.edzes

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings as SystemSettings
import androidx.core.content.FileProvider
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date

/** Verziónként az újdonságok, a legújabb elöl. Új kiadásnál ide kerül egy sor. */
val changelog: List<Pair<String, String>>
    get() = listOf(
        "2.4" to tr("Aktivitásnév, részletes kártyák és összesítő, gyorsulás és energia, biztosabb órakapcsolat.", "Activity names, richer cards and summary, acceleration and energy, sturdier watch link."),
        "2.3" to tr("km vagy mérföld, kg vagy font; simítatlan gyorsulásgörbe, ütésmérés (G) kerékpárnál és autónál.", "km or miles, kg or lb; unsmoothed acceleration chart, impact (G) on bike and car."),
        "2.2" to tr("GPX útvonal követése: vonal a térképen, letérés-jelzés, hátralévő táv és emelkedő; küldés az órára; emelkedőprofil, következő emelkedő, várható érkezés; most/átlag/max táblák, óra hőmérséklete; tempó és lépés futásnál és sétánál; gyorsulás görbe.", "Follow a GPX route: line on the map, off-route alert, remaining distance and climb; send to the watch; climb profile, next climb, arrival time; now/avg/max tables, watch temperature; pace and steps on foot; acceleration chart."),
        "2.1" to tr("Grafikonok a Garmin Connect stílusában; VAM grafikon; idő/táv váltó; kerékpár-lista és sár talaj.", "Garmin Connect style charts; VAM chart; time or distance axis; bike list and mud surface."),
        "2.0" to tr("Kerékpáros VO₂max a számolt wattból is; értékleolvasás húzással nagyított görbén; importált aktivitás is törölhető.", "Cycling VO₂max from computed power; drag to read zoomed charts; imported activities can be deleted."),
        "1.9" to tr("Kerékpár súlya és talaj a teljesítménybecsléshez.", "Bike weight and surface for power estimates."),
        "1.8" to tr("Rögzítéskor a sebesség is nagy, VO₂max élő görbe.", "Large speed and live VO₂max chart while recording."),
        "1.7" to tr("Rögzítéskor nagy Watt és Cadence, csoportosított adatok, élő görbék.", "Large power and cadence, grouped values and live charts while recording."),
        "1.6" to tr("A törlés lekerült az aktivitáskártyáról; a részletek alján érhető el.", "Delete moved off the activity card; it is at the bottom of the details."),
        "1.5" to tr("Beállítható nyugalmi és maximális pulzus.", "Configurable resting and maximum heart rate."),
        "1.4" to tr("Kerékpárnál a VO₂max csak mért teljesítményből készül (az e-bike motorja nem torzítja).", "Cycling VO₂max only from measured power, so an e-bike motor does not inflate it."),
        "1.3" to tr("A teljesítménygörbében a számolt watt is benne van.", "The power curve includes computed power."),
        "1.2" to tr("Körtábla a Garminéhoz hasonló adatokkal, teljesítménygörbe és rekordok, TSS/IF; lejtő ±45%-ig.", "Garmin-like lap table, power curve and records, TSS/IF; grade up to ±45%."),
        "1.1" to tr(
            "Verziószám és frissítés gomb. Egységes aktivitás-részletek animált görbékkel, legjobb szakaszok, legnagyobb emelkedő, sebesség szerint színezett útvonal, összesítő mentés után, HRV-alapú elemzés, automatikus szünet.",
            "Version number and update button. Consistent activity details with animated charts, best efforts, biggest climb, speed-coloured route, end summary, HRV-based analysis, auto pause.",
        ),
        "0.1" to tr("Első változat.", "First version."),
    )

/** A telepített app verziója; a kódszám a fordítás ideje percben. */
fun installedVersion(context: Context): String {
    val info = context.packageManager.getPackageInfo(context.packageName, 0)
    val built = SimpleDateFormat("yyyy.MM.dd. HH:mm", locale).format(Date(info.longVersionCode * 60_000))
    return "${info.versionName} · $built"
}

/** Miért nem telepíthető a fájl; null, ha rendben van. */
fun updateProblem(name: String?, code: Long, ownName: String, ownCode: Long): String? = when {
    name == null -> tr("Ez nem telepíthető APK fájl.", "This is not an installable APK.")
    name != ownName -> tr("Ez nem a ZoRide telepítője.", "This is not a ZoRide package.")
    code < ownCode -> tr("Ez a fájl régebbi a telepített változatnál.", "This file is older than the installed version.")
    code == ownCode -> tr("Ez a változat már fel van telepítve.", "This version is already installed.")
    else -> null
}

/** A kiválasztott APK ellenőrzése után megnyitja a rendszer telepítőjét; hibánál a szövegét adja vissza. */
fun installUpdate(context: Context, uri: Uri): String? {
    if (Recording.track != null) return tr("Előbb állítsd le a rögzítést.", "Stop the recording first.")
    val file = File(context.cacheDir, "updates").apply { mkdirs() }.resolve("update.apk")
    runCatching { context.contentResolver.openInputStream(uri)!!.use { input -> file.outputStream().use { input.copyTo(it) } } }
        .onFailure { return tr("A fájl nem olvasható.", "Cannot read the file.") }
    val manager = context.packageManager
    val found = manager.getPackageArchiveInfo(file.path, 0)
    val own = manager.getPackageInfo(context.packageName, 0)
    updateProblem(found?.packageName, found?.longVersionCode ?: 0, context.packageName, own.longVersionCode)?.let { return it }
    if (!manager.canRequestPackageInstalls()) {
        context.startActivity(Intent(SystemSettings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}")))
        return tr("Engedélyezd a telepítést, majd koppints újra a Frissítés gombra.", "Allow installing, then tap Update again.")
    }
    val content = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
    context.startActivity(
        Intent(Intent.ACTION_VIEW).setDataAndType(content, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),
    )
    return null
}
