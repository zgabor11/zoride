package app.zoride

import app.zoride.data.Detail
import app.zoride.data.parseFit
import app.zoride.data.walk
import app.zoride.ui.detail.title
import java.io.File
import org.junit.Assume.assumeTrue
import org.junit.Test

/** Az órából lemásolt valódi fájlok ellenőrzése; ha nincs adat/ mappa, kimarad. */
class RealDataTest {
    @Test
    fun readsWatchFiles() {
        val zip = File("../adat/ora-edzesek.zip")
        assumeTrue(zip.exists())
        val found = mutableListOf<Detail>()
        var files = 0
        zip.inputStream().buffered().use { stream ->
            walk(zip.name, stream, onFit = { files++; parseFit(it)?.let(found::add) }, onCsv = {})
        }
        val report = buildString {
            appendLine("files=$files activities=${found.size}")
            found.groupBy { it.workout.sport }.forEach { (sport, list) ->
                appendLine("$sport ${list.size} km=${list.sumOf { it.workout.meters } / 1000}")
            }
            appendLine("withHeartRate=${found.count { d -> d.samples.any { it.heartRate != null } }}")
            appendLine("withGps=${found.count { d -> d.samples.any { it.lat != null } }}")
            appendLine("withSpeed=${found.count { d -> d.samples.any { it.speed != null } }}")
            appendLine("withHeartZones=${found.count { it.heartZones.isNotEmpty() }}")
            appendLine("series=" + found.flatMap { d -> d.series.map { (if (it.connectIq) "IQ " else "") + it.title } }.groupingBy { it }.eachCount())
            appendLine("withLaps=${found.count { it.laps.size > 1 }}")
        }
        File("build/real-data.txt").writeText(report)
    }
}
