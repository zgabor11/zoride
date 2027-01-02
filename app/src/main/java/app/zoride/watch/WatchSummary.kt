package app.zoride.watch

import android.content.Context
import app.zoride.map.Map
import app.zoride.model.Workout
import app.zoride.model.hours
import app.zoride.model.sports
import app.zoride.model.tr
import app.zoride.model.weekly
import app.zoride.model.window
import com.garmin.android.connectiq.ConnectIQ
import com.garmin.android.connectiq.IQApp
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.roundToInt

/** Meg kell egyeznie a watch/widget/manifest.xml azonosítójával. */
private const val WATCH_APP_ID = "9f3c1e7a5b2d4c8e9a1f6d0b3e7c2a51"

/** Kis csomag az órának: az aktuális hét (ha üres, az utolsó 30 nap) és az utolsó 8 hét km-ei. */
fun watchSummary(
    list: List<Workout>,
    today: LocalDate = LocalDate.now(),
    zone: ZoneId = ZoneId.systemDefault(),
): Map<String, Any> {
    val sports = list.sports
    val weeks = weekly(sports, today, zone, 8)
    val quiet = weeks.last().count == 0
    val week = if (quiet) window(sports, today, zone, 30) else weeks.last()
    return mapOf(
        // Ékezet nélkül: az óra betűkészlete miatt.
        "title" to if (quiet) "Last 30 days" else "This week",
        "count" to week.count,
        "km" to (week.meters / 100).roundToInt() / 10.0f,
        "time" to hours(week.seconds),
        "weeks" to weeks.map { (it.meters / 1000).roundToInt() },
    )
}

/** Elküldi az összesítést a párosított órára a Garmin Connect alkalmazáson keresztül. */
fun sendToWatch(
    context: Context,
    data: Map<String, Any>,
    appId: String = WATCH_APP_ID,
    openHint: String = tr("Nyisd meg rajta a ZoRide widgetet.", "Open the ZoRide widget on it."),
    report: (String) -> Unit,
) {
    WatchLink.run(context, report) { ciq, device ->
        ciq.sendMessage(device, IQApp(appId), data) { _, _, status ->
            report(
                if (status == ConnectIQ.IQMessageStatus.SUCCESS) tr("Elküldve az órára.", "Sent to the watch.")
                else tr("Az óra nem vette át ($status). $openHint", "The watch did not accept it ($status). $openHint")
            )
        }
    }
}
