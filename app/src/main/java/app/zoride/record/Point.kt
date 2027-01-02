package app.zoride.record



data class Point(
    val time: Long,
    val lat: Double,
    val lon: Double,
    val altitude: Double?,
    val accuracy: Float,
    val speed: Float?,
    val heartRate: Int? = null,
    val cadence: Int? = null,
    /** A legnagyobb ütés az előző pont óta, G-ben. */
    val impact: Float? = null,
)
