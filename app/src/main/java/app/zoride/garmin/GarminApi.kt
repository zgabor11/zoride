package app.zoride.garmin

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import app.zoride.data.keepRicher
import app.zoride.data.parseFit
import app.zoride.data.walk
import app.zoride.map.Map
import app.zoride.model.Workout
import app.zoride.model.date
import app.zoride.model.load
import app.zoride.ui.key
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.KeyStore
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import org.json.JSONArray
import org.json.JSONObject

/**
 * Garmin Personal API: a saját adatok a felhasználó saját kulcsával (a hivatalos
 * garmin/connect-personal-api-python kliens végpontjai). A kulcs az Android Keystore-ral titkosítva marad a telefonon.
 */
object GarminApi {
    private const val BASE = "https://personal.connectapi.garmin.com"
    private const val ALIAS = "garmin-api"

    private fun prefs(context: Context) = context.getSharedPreferences(ALIAS, 0)

    private fun secret(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply {
            init(
                KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build(),
            )
        }.generateKey()
    }

    /** Titkosítás a Keystore kulcsával; a Claude API-kulcs is ezt használja. */
    internal fun seal(text: String): String {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, secret()) }
        return Base64.encodeToString(cipher.iv + cipher.doFinal(text.toByteArray()), Base64.NO_WRAP)
    }

    internal fun unseal(sealed: String): String {
        val bytes = Base64.decode(sealed, Base64.NO_WRAP)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.DECRYPT_MODE, secret(), GCMParameterSpec(128, bytes, 0, 12)) }
        return cipher.doFinal(bytes, 12, bytes.size - 12).decodeToString()
    }

    fun hasKey(context: Context) = prefs(context).contains("key")

    fun saveKey(context: Context, key: String) {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, secret()) }
        val bytes = cipher.iv + cipher.doFinal(key.trim().toByteArray())
        prefs(context).edit().putString("key", Base64.encodeToString(bytes, Base64.NO_WRAP)).apply()
    }

    fun forget(context: Context) {
        prefs(context).edit().clear().apply()
        File(context.filesDir, "garmin").deleteRecursively()
    }

    private fun key(context: Context): String {
        val bytes = Base64.decode(prefs(context).getString("key", null) ?: error("nincs kulcs"), Base64.NO_WRAP)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, secret(), GCMParameterSpec(128, bytes, 0, 12))
        return String(cipher.doFinal(bytes, 12, bytes.size - 12))
    }

    private fun request(path: String, method: String, authorization: String): String =
        bytes(path, method, authorization, if (method == "POST") "*/*" else "application/json").decodeToString()

    private fun bytes(path: String, method: String, authorization: String, accept: String): ByteArray {
        val connection = URL(BASE + path).openConnection() as HttpURLConnection
        connection.requestMethod = method
        connection.instanceFollowRedirects = false
        connection.connectTimeout = 30_000
        connection.readTimeout = 30_000
        connection.setRequestProperty("Authorization", authorization)
        connection.setRequestProperty("Accept", accept)
        return try {
            val code = connection.responseCode
            check(code in 200..299) { "HTTP $code" }
            connection.inputStream.use { it.readBytes() }
        } finally {
            connection.disconnect()
        }
    }

    /** Lekéri az adatokat, és a válaszokat a telefonon eltárolja. Háttérszálon hívandó; visszaadja a hibákat. */
    fun refresh(context: Context, today: LocalDate = LocalDate.now()): List<String> {
        val token = runCatching { token(context) }
            .getOrElse { return listOf("token: ${it.message}") }
        val from = today.minusDays(27)
        val folder = File(context.filesDir, "garmin").apply { mkdirs() }
        val errors = listOf(
            "sleep" to "/sleep-service/sleep/dailySleepSummariesByDate?startDate=$from&endDate=$today",
            "hrv" to "/hrv-service/hrv/daily/$from/$today",
            "battery" to "/wellness-service/wellness/bodyBattery/reports/daily?startDate=$from&endDate=$today",
            "weight" to "/weight-service/weight/range/${today.minusDays(60)}/$today?includeAll=true",
            "daily" to "/usersummary-service/v2/dailysummaries?startDate=$from&endDate=$today",
            "vo2" to "/metrics-service/metrics/maxmet/daily/${today.minusDays(364)}/$today",
        ).mapNotNull { (name, path) ->
            runCatching { File(folder, "$name.json").writeText(request(path, "GET", "Bearer $token")) }
                .exceptionOrNull()?.let { "$name: ${it.message}" }
        }
        File(folder, "year-vo2").writeText("1")
        prefs(context).edit().putLong("at", System.currentTimeMillis()).apply()
        return errors
    }

    private fun token(context: Context) =
        request("/personalapitoken-service/personal-api/personal-api-key/token", "POST", "ApiKey " + key(context)).trim()

    /**
     * Az utolsó 30 nap még le nem töltött aktivitásai FIT-ből. Meglévő FIT helyett csak gazdagabbat ment.
     * Háttérszálon hívandó; a hívó fűzi be őket a listába, majd [imported] jegyzi meg az azonosítókat.
     */
    fun newActivities(context: Context, today: LocalDate = LocalDate.now()): Pair<List<Workout>, Set<String>> {
        prefs(context).edit().putLong("activitiesAt", System.currentTimeMillis()).apply()
        val bearer = "Bearer " + token(context)
        val list = JSONArray(request("/activitylist-service/activities/search/activities?start=0&limit=50&startDate=${today.minusDays(30)}&endDate=$today", "GET", bearer))
        val known = prefs(context).getStringSet("imported2", emptySet()).orEmpty()
        val found = mutableListOf<Workout>()
        val ids = mutableSetOf<String>()
        for (i in 0 until list.length()) {
            val id = list.optJSONObject(i)?.optLong("activityId") ?: 0
            if (id <= 0 || id.toString() in known) continue
            // Egy hibás letöltés ne vigye el a többit; az legközelebb újra sorra kerül.
            runCatching {
                val zip = bytes("/download-service/files/activity/$id", "GET", bearer, "application/zip, application/x-zip-compressed, application/octet-stream")
                walk("activity.zip", zip.inputStream(), onFit = { fit ->
                    parseFit(fit)?.let {
                        keepRicher(context, it.workout, fit)
                        found.add(it.workout)
                    }
                }, onCsv = {})
                ids.add(id.toString())
            }
        }
        return named(found, parseTitles(list.toString())) to ids
    }

    /**
     * Az utolsó egy év Garmin-címei a kezdési időpont szerint. A válaszokat 100-asával lapozza.
     * Háttérszálon hívandó.
     */
    fun titles(context: Context, today: LocalDate = LocalDate.now()): Map<Long, String> {
        val bearer = "Bearer " + token(context)
        val found = mutableMapOf<Long, String>()
        for (page in 0 until 10) {
            val text = request("/activitylist-service/activities/search/activities?start=${page * 100}&limit=100&startDate=${today.minusDays(364)}&endDate=$today", "GET", bearer)
            val list = JSONArray(text)
            found.putAll(parseTitles(text))
            if (list.length() < 100) break
        }
        prefs(context).edit().putBoolean("titles", true).apply()
        return found
    }

    fun parseTitles(text: String): Map<Long, String> {
        val list = JSONArray(text)
        return (0 until list.length()).mapNotNull { list.optJSONObject(it) }.mapNotNull { o ->
            val name = o.optString("activityName").takeIf { it.isNotBlank() && it != "null" } ?: return@mapNotNull null
            val start = o.optLong("beginTimestamp").takeIf { it > 0 } ?: runCatching {
                LocalDateTime.parse(o.getString("startTimeGMT").replace(' ', 'T')).toInstant(ZoneOffset.UTC).toEpochMilli()
            }.getOrNull() ?: return@mapNotNull null
            start to name
        }.toMap()
    }

    fun titlesMissing(context: Context) = hasKey(context) && !prefs(context).getBoolean("titles", false)

    /** A címet csak a még névtelen edzés kapja meg, a kézzel adott név marad. */
    fun named(list: List<Workout>, titles: Map<Long, String>) = list.map { w ->
        if (w.name != null) w
        else titles.entries.firstOrNull { kotlin.math.abs(it.key - w.start) < 5 * 60_000 }?.let { w.copy(name = it.value) } ?: w
    }

    fun imported(context: Context, ids: Set<String>) =
        prefs(context).edit().putStringSet("imported2", prefs(context).getStringSet("imported2", emptySet()).orEmpty() + ids).apply()

    fun activitiesDue(context: Context) = hasKey(context) && System.currentTimeMillis() - prefs(context).getLong("activitiesAt", 0) > 3_600_000L

    fun age(context: Context) = System.currentTimeMillis() - prefs(context).getLong("at", 0)

    /**
     * A legfrissebb napi érték a megadott mezőnevek valamelyikéből. A válaszok pontos szerkezete
     * nincs dokumentálva a kliensben, ezért bárhol keresi a mezőt, a legközelebbi dátummal együtt.
     */
    fun latest(text: String, vararg names: String): Double? {
        var best: Pair<String, Double>? = null
        fun walk(node: Any?, date: String) {
            when (node) {
                is JSONArray -> for (i in 0 until node.length()) walk(node.opt(i), date)
                is JSONObject -> {
                    val day = listOf("calendarDate", "date", "summaryDate").map { node.optString(it) }.firstOrNull { it.length == 10 } ?: date
                    node.keys().forEach { name ->
                        val value = node.opt(name)
                        if (name in names && value is Number && value.toDouble() > 0 && day >= (best?.first ?: "")) best = day to value.toDouble()
                        else walk(value, day)
                    }
                }
            }
        }
        runCatching { walk(org.json.JSONTokener(text).nextValue(), "") }
        return best?.second
    }

    /** A VO₂max sportáganként: a „generic” a futásé, a „cycling” a kerékpáré. */
    fun vo2(text: String, group: String): Double? = runCatching {
        val array = JSONArray(text)
        (0 until array.length()).mapNotNull { array.optJSONObject(it)?.optJSONObject(group) }
            .maxByOrNull { it.optString("calendarDate") }
            ?.let { it.optDouble("vo2MaxPreciseValue", it.optDouble("vo2MaxValue")) }?.takeIf { it > 0 }
    }.getOrNull()

    fun stored(context: Context, name: String, vararg fields: String): Double? =
        File(context.filesDir, "garmin/$name.json").takeIf { it.exists() }?.let { latest(it.readText(), *fields) }
}
