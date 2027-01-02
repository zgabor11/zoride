package app.zoride.model

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.util.Locale

/** A felület nyelve; Compose-állapot, így váltáskor minden képernyő frissül. */
object Lang {
    var en by mutableStateOf(false)
}

/** A felhasználó nyugalmi és maximális pulzusa a becslésekhez. */
object Heart {
    var rest by mutableStateOf(60)
    var max by mutableStateOf(190)
}

/** A kerékpár a teljesítmény becsléséhez: típus, súly (kg) és talaj (0 aszfalt, 1 murva, 2 hegyi ösvény, 3 sár). */
object Bike {
    val names = listOf("E-MTB", "MTB", "Gravel", "Road")
    val defaultWeights = listOf(24, 14, 11, 9)
    var type by mutableStateOf(0)
    var weight by mutableStateOf(24)
    var surface by mutableStateOf(2)
    /** E-bike rásegítés: 0 ki, 1 Eco, 2 Tour, 3 eMTB, 4 Turbo. */
    var assist by mutableStateOf(3)
    /** A motor 25 km/h-nál letilt-e (gyári e-bike). */
    var limit by mutableStateOf(true)
    /** Gördülési ellenállás 29×2,25-ös terepgumival. */
    val rolling: Double get() = listOf(0.008, 0.015, 0.025, 0.045).getOrElse(surface) { 0.025 }
}

/** Kijelzési mértékegységek; a tárolt adatok mindig méterben, m/s-ban és kg-ban maradnak. */
object Units {
    private const val MILE = 1609.344
    const val POUNDS_PER_KG = 2.20462
    var miles by mutableStateOf(false)
    var pounds by mutableStateOf(false)
    /** Ennyi méter egy megjelenített egység. */
    val meters: Double get() = if (miles) MILE else 1000.0
    val distanceUnit: String get() = if (miles) "mi" else "km"
    val speedUnit: String get() = if (miles) "mph" else "km/h"
    fun distance(meters: Double): Double = meters / this.meters
    fun speed(kmh: Double): Double = if (miles) kmh * 1000 / MILE else kmh
    fun speed(kmh: Float): Float = speed(kmh.toDouble()).toFloat()
    fun mass(kg: Double): String = "%.1f ".format(locale, if (pounds) kg * POUNDS_PER_KG else kg) + if (pounds) "lb" else "kg"
}

fun tr(hu: String, en: String) = if (Lang.en) en else hu

val locale: Locale get() = if (Lang.en) Locale.UK else Locale("hu", "HU")
