package app.zoride.watch

import android.content.Context
import android.content.Intent
import app.zoride.model.tr
import java.io.File
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/** Az óra–telefon kapcsolat eseményei. Mért értéket és helyet nem tartalmaz. */
object LinkLog {
    private var file: File? = null
    private val time = DateTimeFormatter.ofPattern("MM-dd HH:mm:ss")

    fun init(context: Context) {
        if (file == null) file = File(context.applicationContext.filesDir, "link.log")
    }

    @Synchronized
    fun add(line: String) {
        val target = file ?: return
        runCatching {
            // A napló nem nő a végtelenségig: a régebbi fele elmarad.
            if (target.length() > 120_000) target.writeText(target.readText().takeLast(60_000))
            target.appendText("${LocalDateTime.now().format(time)} $line\n")
        }
    }

    fun share(context: Context) {
        init(context)
        val text = runCatching { file!!.readText() }.getOrDefault("")
        val send = Intent(Intent.ACTION_SEND).setType("text/plain")
            .putExtra(Intent.EXTRA_SUBJECT, "ZoRide link log")
            .putExtra(Intent.EXTRA_TEXT, "ZoRide ${versionName(context)}\n$text")
        context.startActivity(Intent.createChooser(send, tr("Napló küldése", "Send log")))
    }

    private fun versionName(context: Context) =
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull().orEmpty()
}
