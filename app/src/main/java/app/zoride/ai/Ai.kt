package app.zoride.ai

import android.content.Context
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.zoride.garmin.Day
import app.zoride.garmin.GarminApi
import app.zoride.garmin.Night
import app.zoride.garmin.parseDays
import app.zoride.garmin.parseNights
import app.zoride.model.Effort
import app.zoride.model.Heart
import app.zoride.model.Sport
import app.zoride.model.Workout
import app.zoride.model.date
import app.zoride.model.monday
import app.zoride.model.total
import app.zoride.model.tr
import app.zoride.ui.Ink
import app.zoride.ui.Label
import app.zoride.ui.Muted
import app.zoride.ui.Panel
import app.zoride.ui.color
import app.zoride.ui.key
import app.zoride.watch.LinkLog
import com.anthropic.client.okhttp.AnthropicOkHttpClient
import com.anthropic.errors.AnthropicIoException
import com.anthropic.errors.AnthropicServiceException
import com.anthropic.errors.RateLimitException
import com.anthropic.errors.UnauthorizedException
import com.anthropic.models.beta.AnthropicBeta
import com.anthropic.models.beta.messages.BetaOutputConfig
import com.anthropic.models.beta.messages.BetaStopReason
import com.anthropic.models.beta.messages.MessageCreateParams
import java.io.File
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Claude Opus 5.6 összegzés a saját edzésadatokról, a felhasználó saját API-kulcsával. */
object Ai {
    private fun prefs(context: Context) = context.getSharedPreferences("claude-api", 0)

    fun hasKey(context: Context) = prefs(context).contains("key")
    fun saveKey(context: Context, key: String) = prefs(context).edit().putString("key", GarminApi.seal(key.trim())).apply()
    fun forget(context: Context) = prefs(context).edit().remove("key").apply()

    // A kérés a képernyőtől függetlenül fut tovább, ha közben fület váltasz.
    private val scope = CoroutineScope(Dispatchers.Main)
    var busy by mutableStateOf(false)
        private set
    var problem by mutableStateOf("")
        private set
    var version by mutableStateOf(0)
        private set

    fun answer(context: Context) = File(context.filesDir, "ai.txt").takeIf { it.exists() }?.readText().orEmpty()

    fun ask(context: Context, data: String) {
        if (busy) return
        busy = true
        problem = ""
        val app = context.applicationContext
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    File(app.filesDir, "ai.txt").writeText(request(GarminApi.unseal(prefs(app).getString("key", null)!!), data))
                }
                version++
            }.onFailure {
                LinkLog.add("Claude: ${it.javaClass.simpleName}")
                problem = when (it) {
                    is UnauthorizedException -> tr("Az API-kulcs nem jó.", "The API key is not valid.")
                    is RateLimitException -> tr("Túl sok kérés, próbáld később.", "Too many requests, try later.")
                    is AnthropicServiceException -> tr("A Claude API hibát adott (${it.statusCode()}): ${it.message}", "Claude API error (${it.statusCode()}): ${it.message}")
                    is AnthropicIoException -> tr("Nincs kapcsolat a szerverrel.", "Cannot reach the server.")
                    else -> it.message ?: it.javaClass.simpleName
                }
            }
            busy = false
        }
    }

    private fun request(key: String, data: String): String {
        val client = AnthropicOkHttpClient.builder().apiKey(key).build()
        try {
            val message = client.beta().messages().create(
                MessageCreateParams.builder()
                    .model("claude-opus-5-6")
                    .maxTokens(16000L)
                    .outputConfig(BetaOutputConfig.builder().effort(BetaOutputConfig.Effort.HIGH).build())
                    // Ha a biztonsági szűrő visszautasítaná, a szerver másik modellel próbálja újra.
                    .fallbacksDefault()
                    .addBeta(AnthropicBeta.SERVER_SIDE_FALLBACK_2026_07_01)
                    .system(
                        tr(
                            "Tapasztalt állóképességi edző vagy. A felhasználó saját edzés- és regenerációs adatait kapod. Válaszolj magyarul, sima szövegben (markdown jelölés nélkül), legfeljebb 250 szóban, három részben ezekkel a címekkel: ÖSSZEGZÉS, ELEMZÉS, JAVASLAT (a következő 7 napra, konkrét napokkal). Csak az adatokból következtess; ha valami hiányzik, mondd meg. Orvosi diagnózist ne adj.",
                            "You are an experienced endurance coach. You get the user's own training and recovery data. Answer in English, plain text (no markdown), at most 250 words, in three parts titled SUMMARY, ANALYSIS, ADVICE (for the next 7 days, with concrete days). Only draw conclusions from the data; say what is missing. Do not give medical diagnoses.",
                        ),
                    )
                    .addUserMessage(data)
                    .build(),
            )
            val stop = message.stopReason().orElse(null)
            check(stop != BetaStopReason.REFUSAL) { tr("Claude nem válaszolt erre a kérésre.", "Claude declined this request.") }
            val text = message.content().mapNotNull { it.text().orElse(null)?.text() }.joinToString("\n").trim()
            check(text.isNotEmpty()) { tr("Üres válasz érkezett.", "Empty answer.") }
            return if (stop == BetaStopReason.MAX_TOKENS) "$text\n…" else text
        } finally {
            client.close()
        }
    }
}

/** Ami a telefonról elmegy: számok és dátumok; név, útvonal és hely nem. */
fun aiData(list: List<Workout>, days: List<Day>, nights: List<Night>, today: LocalDate, zone: ZoneId): String = buildString {
    appendLine("today=$today (${today.dayOfWeek}), restHR=${Heart.rest}, maxHR=${Heart.max}")
    appendLine("weekly totals, last 26 weeks (weekStart, count, km, hours, ascent m):")
    val monday = today.minusDays(today.dayOfWeek.value - 1L)
    for (week in 25 downTo 0) {
        val from = monday.minusWeeks(week.toLong())
        val found = list.filter { it.sport != Sport.CAR && it.date(zone) >= from && it.date(zone) < from.plusWeeks(1) }
        appendLine("$from, ${found.size}, ${(found.sumOf { it.meters } / 1000).toInt()}, ${found.sumOf { it.seconds } / 3600}, ${found.sumOf { it.ascent ?: 0.0 }.toInt()}")
    }
    appendLine("activities, last 6 weeks (date, sport, km, minutes, avgHR, ascent m, normalized W):")
    list.filter { it.sport != Sport.CAR && it.date(zone) > today.minusWeeks(6) }.sortedBy { it.start }.forEach {
        appendLine("${it.date(zone)}, ${it.sport.name}, ${"%.1f".format(java.util.Locale.ROOT, it.meters / 1000)}, ${it.seconds / 60}, ${it.heartRate ?: "-"}, ${it.ascent?.toInt() ?: "-"}, ${it.normalized ?: "-"}")
    }
    appendLine("sleep, last 14 nights (date, total h, deep h):")
    nights.filter { LocalDate.parse(it.date) > today.minusDays(14) }.forEach {
        appendLine("${it.date}, ${"%.1f".format(java.util.Locale.ROOT, it.total / 3600.0)}, ${"%.1f".format(java.util.Locale.ROOT, it.deep / 3600.0)}")
    }
    appendLine("daily, last 14 days (date, restingHR, moderate min, vigorous min, steps, stress):")
    days.filter { LocalDate.parse(it.date) > today.minusDays(14) }.forEach {
        appendLine("${it.date}, ${it.rest ?: "-"}, ${it.moderate}, ${it.vigorous}, ${it.steps}, ${it.stress?.toInt() ?: "-"}")
    }
}

@Composable
fun AiCard(list: List<Workout>, today: LocalDate, zone: ZoneId) {
    val context = LocalContext.current
    val answer = remember(Ai.version) { Ai.answer(context) }
    Panel {
        Label(tr("AI edző · Claude Opus 5.6", "AI coach · Claude Opus 5.6"))
        if (answer.isNotEmpty()) SelectionContainer { Text(answer, Modifier.padding(top = 8.dp), color = Ink, fontSize = 15.sp) }
        if (!Ai.hasKey(context)) {
            Text(tr("Add meg a Claude API-kulcsot a Beállítás fülön.", "Add your Claude API key on the Settings tab."), color = Muted, fontSize = 13.sp)
        } else {
            TextButton({
                fun file(name: String) = File(context.filesDir, "garmin/$name.json").takeIf { it.exists() }?.readText().orEmpty()
                Ai.ask(context, aiData(list, parseDays(file("daily")), parseNights(file("sleep")), today, zone))
            }, enabled = !Ai.busy) {
                Text(if (Ai.busy) tr("Elemzés készül…", "Analysing…") else if (answer.isEmpty()) tr("Elemzés kérése", "Ask for analysis") else tr("Új elemzés", "New analysis"))
            }
            Text(tr("Az edzés- és alvásszámok az Anthropichoz mennek; nevek és útvonalak nem.", "Training and sleep numbers are sent to Anthropic; names and routes are not."), color = Muted, fontSize = 11.sp)
        }
        if (Ai.problem.isNotEmpty()) Text(Ai.problem, color = Color(0xFFFF3B30), fontSize = 13.sp)
    }
}

@Composable
fun AiKeyPanel() {
    val context = LocalContext.current
    var saved by remember { mutableStateOf(Ai.hasKey(context)) }
    var key by remember { mutableStateOf("") }
    Panel {
        Label(tr("Claude API-kulcs (AI edző)", "Claude API key (AI coach)"))
        if (saved) Text(tr("A kulcs el van mentve, titkosítva.", "The key is saved, encrypted."), color = Muted, fontSize = 12.sp)
        else OutlinedTextField(
            key, { key = it }, Modifier.fillMaxWidth().padding(top = 8.dp), singleLine = true,
            placeholder = { Text(tr("Ide illeszd be", "Paste it here")) }, visualTransformation = PasswordVisualTransformation(),
        )
        Row {
            if (saved) TextButton({ Ai.forget(context); saved = false }) { Text(tr("Kulcs törlése", "Remove key"), color = Muted) }
            else TextButton({ Ai.saveKey(context, key); key = ""; saved = true }, enabled = key.isNotBlank()) { Text(tr("Mentés", "Save")) }
        }
    }
}
