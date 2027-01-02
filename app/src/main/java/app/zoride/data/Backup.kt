package app.zoride.data

import android.content.Context
import app.zoride.ui.key
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import org.json.JSONArray
import org.json.JSONObject

/**
 * Teljes mentés egyetlen ZIP fájlba: aktivitások, FIT fájlok, útvonal és beállítások.
 * A kulcsok és bejelentkezések (AI kulcs, Garmin) szándékosan kimaradnak.
 */
object Backup {
    private val stores = listOf("garmin-zo", "look", "map")
    private val skipped = setOf("link.log", "recording.log")
    private const val PREFS = "prefs/"
    private const val FILES = "files/"

    fun write(context: Context, out: OutputStream) = ZipOutputStream(out.buffered()).use { zip ->
        val root = context.filesDir
        root.walkTopDown().filter { it.isFile && it.name !in skipped }.forEach { file ->
            zip.putNextEntry(ZipEntry(FILES + file.relativeTo(root).invariantSeparatorsPath))
            file.inputStream().use { it.copyTo(zip) }
        }
        stores.forEach { name ->
            val json = JSONObject()
            context.getSharedPreferences(name, Context.MODE_PRIVATE).all.forEach { (key, value) -> json.put(key, typed(value)) }
            zip.putNextEntry(ZipEntry("$PREFS$name.json"))
            zip.write(json.toString().toByteArray())
        }
    }

    /** Visszaállítja a mentést; az azonos nevű fájlokat és beállításokat felülírja. False, ha nem ZoRide mentés. */
    fun read(context: Context, input: InputStream): Boolean {
        val staged = File(context.cacheDir, "restore").apply { deleteRecursively(); mkdirs() }
        try {
            ZipInputStream(input.buffered()).use { zip ->
                generateSequence { zip.nextEntry }.filterNot { it.isDirectory }.forEach { entry ->
                    val target = File(staged, entry.name)
                    // A mentésből nem írhatunk a saját mappánkon kívülre.
                    require(target.canonicalPath.startsWith(staged.canonicalPath + File.separator))
                    target.parentFile?.mkdirs()
                    target.outputStream().use { zip.copyTo(it) }
                }
            }
            if (!File(staged, "${PREFS}garmin-zo.json").exists()) return false
            // Előbb mindet beolvassuk, hogy hibás mentés ne hagyjon félkész állapotot.
            val prefs = stores.mapNotNull { name ->
                File(staged, "$PREFS$name.json").takeIf { it.exists() }?.let { name to JSONObject(it.readText()) }
            }
            File(staged, FILES).takeIf { it.isDirectory }?.copyRecursively(context.filesDir, overwrite = true)
            prefs.forEach { (name, json) ->
                val edit = context.getSharedPreferences(name, Context.MODE_PRIVATE).edit().clear()
                json.keys().forEach { key ->
                    val item = json.getJSONArray(key)
                    when (item.getString(0)) {
                        "b" -> edit.putBoolean(key, item.getBoolean(1))
                        "i" -> edit.putInt(key, item.getInt(1))
                        "l" -> edit.putLong(key, item.getLong(1))
                        "f" -> edit.putFloat(key, item.getDouble(1).toFloat())
                        "s" -> edit.putString(key, item.getString(1))
                        "set" -> item.getJSONArray(1).let { set -> edit.putStringSet(key, List(set.length()) { set.getString(it) }.toSet()) }
                    }
                }
                edit.commit()
            }
            return true
        } catch (_: Exception) {
            return false
        } finally {
            staged.deleteRecursively()
        }
    }

    private fun typed(value: Any?): JSONArray = when (value) {
        is Boolean -> JSONArray().put("b").put(value)
        is Int -> JSONArray().put("i").put(value)
        is Long -> JSONArray().put("l").put(value)
        is Float -> JSONArray().put("f").put(value.toDouble())
        is Set<*> -> JSONArray().put("set").put(JSONArray(value.toList()))
        else -> JSONArray().put("s").put(value.toString())
    }
}
