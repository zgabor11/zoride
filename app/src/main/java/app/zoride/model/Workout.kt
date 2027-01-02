package app.zoride.model

import java.util.Locale

enum class Sport(private val hu: String, private val en: String) {
    RUN("Futás", "Run"), BIKE("Kerékpár", "Ride"), SWIM("Úszás", "Swim"), WALK("Séta, túra", "Walk, hike"),
    OTHER("Egyéb", "Other"), CAR("Autó", "Car");

    val label: String get() = tr(hu, en)
}

/** A sportösszesítőkbe az autózás nem számít bele. */
val List<Workout>.sports: List<Workout> get() = filter { it.sport != Sport.CAR }

data class Workout(
    val start: Long,
    val sport: Sport,
    val meters: Double,
    val seconds: Long,
    val heartRate: Int?,
    val ascent: Double?,
    /** RMSSD ms-ban, ha a fájlban voltak szívverés-közök. */
    val hrv: Double? = null,
    /** Mért teljesítmény: a legjobb átlagok a [PEAK_SECONDS] időtartamokra. */
    val peaks: List<Int> = emptyList(),
    /** Normalizált teljesítmény wattban. */
    val normalized: Int? = null,
    /** A saját vagy a Garmin Connect / Strava listából átvett név. */
    val name: String? = null,
)

data class Total(val count: Int, val meters: Double, val seconds: Long, val ascent: Double)

fun sportOf(name: String): Sport {
    val n = name.lowercase(Locale.ROOT)
    return when {
        "driv" in n || n == "car" -> Sport.CAR
        "run" in n -> Sport.RUN
        "cycl" in n || "ride" in n || "bik" in n -> Sport.BIKE
        "swim" in n -> Sport.SWIM
        "walk" in n || "hik" in n -> Sport.WALK
        else -> Sport.OTHER
    }
}
