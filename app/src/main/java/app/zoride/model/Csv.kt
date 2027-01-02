package app.zoride.model

import app.zoride.route.distanceText
import app.zoride.ui.record.number
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

// --- CSV import: Garmin Connect "Export CSV" és a Strava adatexport activities.csv fájlja ---

private fun csvRows(text: String, separator: Char): List<List<String>> {
    val rows = mutableListOf<List<String>>()
    var row = mutableListOf<String>()
    val field = StringBuilder()
    var quoted = false
    var i = 0
    while (i < text.length) {
        val c = text[i]
        when {
            quoted && c == '"' && text.getOrNull(i + 1) == '"' -> { field.append('"'); i++ }
            c == '"' -> quoted = !quoted
            !quoted && c == separator -> { row.add(field.toString()); field.clear() }
            !quoted && c == '\n' -> {
                row.add(field.toString()); field.clear()
                rows.add(row); row = mutableListOf()
            }
            c != '\r' -> field.append(c)
        }
        i++
    }
    if (field.isNotEmpty() || row.isNotEmpty()) { row.add(field.toString()); rows.add(row) }
    return rows
}

private fun number(text: String?): Double? = text?.replace(",", "")?.trim()?.toDoubleOrNull()

private fun duration(text: String): Long? {
    val parts = text.trim().split(":").map { it.toDoubleOrNull() ?: return null }
    return parts.fold(0.0) { sum, p -> sum * 60 + p }.toLong()
}

// A Connect eredeti formátuma, majd ahogy az Excel menti vissza.
private val garminDates = listOf("yyyy-MM-dd H:mm[:ss]", "d/M/yyyy H:mm[:ss]", "yyyy.MM.dd. H:mm[:ss]", "yyyy. MM. dd. H:mm[:ss]")
    .map { DateTimeFormatter.ofPattern(it, Locale.US) }

private fun garminDate(text: String): LocalDateTime =
    garminDates.firstNotNullOf { format -> runCatching { LocalDateTime.parse(text.trim(), format) }.getOrNull() }

private val stravaDate = DateTimeFormatter.ofPattern("MMM d, yyyy, h:mm:ss a", Locale.US)

fun parseCsv(text: String, zone: ZoneId): List<Workout> {
    val body = text.removePrefix("\uFEFF")
    // A Connect vesszővel tagol; a magyar Excel pontosvesszővel, a kimásolt tábla tabulátorral.
    val firstLine = body.substringBefore('\n')
    val separator = listOf(',', ';', '\t').maxBy { c -> firstLine.count { it == c } }
    val rows = csvRows(body, separator)
    // Pontosvesszős fájlban a vessző a tizedesjel.
    fun distanceText(value: String?) = if (separator == ',') value else value?.replace(',', '.')
    val header = rows.firstOrNull().orEmpty()
    val strava = "Activity Date" in header
    require(strava || ("Activity Type" in header && "Date" in header)) {
        "Ismeretlen CSV. Angol nyelvű Garmin Connect vagy Strava exportot adj meg."
    }
    return rows.drop(1).mapNotNull { row ->
        // A Strava fájlban egyes oszlopnevek kétszer szerepelnek: a második a pontos, SI-egységű érték.
        fun cell(name: String, last: Boolean = false): String? {
            val index = if (last) header.lastIndexOf(name) else header.indexOf(name)
            return row.getOrNull(index)?.takeIf { it.isNotBlank() && it != "--" }
        }
        runCatching {
            val sport = sportOf(cell("Activity Type")!!)
            if (strava) {
                val start = LocalDateTime.parse(cell("Activity Date")!!, stravaDate).toInstant(ZoneOffset.UTC)
                val precise = header.indexOf("Distance") != header.lastIndexOf("Distance")
                val distance = number(cell("Distance", last = true)) ?: 0.0
                Workout(
                    start.toEpochMilli(), sport,
                    if (precise) distance else distance * 1000,
                    (number(cell("Moving Time", true)) ?: number(cell("Elapsed Time", true)))!!.toLong(),
                    number(cell("Average Heart Rate", true))?.roundToInt(),
                    number(cell("Elevation Gain")),
                    name = cell("Activity Name"),
                )
            } else {
                val start = garminDate(cell("Date")!!).atZone(zone).toInstant()
                val distance = number(distanceText(cell("Distance"))) ?: 0.0
                // A Garmin az úszás távját méterben, minden mást kilométerben ad.
                Workout(
                    start.toEpochMilli(), sport,
                    if (sport == Sport.SWIM) distance else distance * 1000,
                    duration(cell("Time")!!)!!,
                    number(cell("Avg HR"))?.roundToInt(),
                    number(cell("Total Ascent")),
                    name = cell("Title"),
                )
            }
        }.getOrNull()
    }
}
