package hu.zg.edzes

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.util.Locale
import kotlin.math.roundToInt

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

/** A felhasználó beállításai. */
class Settings(context: Context) {
    private val prefs = context.getSharedPreferences("garmin-zo", Context.MODE_PRIVATE)

    var english: Boolean
        get() = prefs.getBoolean("english", false)
        set(value) = prefs.edit().putBoolean("english", value).apply()

    /** Testsúly kg-ban, a kalória- és teljesítménybecsléshez. */
    var weight: Int
        get() = prefs.getInt("weight", 75)
        set(value) = prefs.edit().putInt("weight", value.coerceIn(35, 200)).apply()

    /** A telefonon mért ütést küldje-e az órára; a fenix 3 kapcsolatát megakaszthatja. */
    var sendImpact: Boolean
        get() = prefs.getBoolean("sendImpact", false)
        set(value) = prefs.edit().putBoolean("sendImpact", value).apply()

    var miles: Boolean
        get() = prefs.getBoolean("miles", false)
        set(value) = prefs.edit().putBoolean("miles", value).apply()

    var pounds: Boolean
        get() = prefs.getBoolean("pounds", false)
        set(value) = prefs.edit().putBoolean("pounds", value).apply()

    /** A beírt font érték, amíg egyezik a tárolt kg-mal; különben a kg átszámítva. */
    fun inPounds(key: String, kg: Int): Int {
        val typed = prefs.getInt(key + "Lb", 0)
        return if (typed > 0 && (typed / Units.POUNDS_PER_KG).roundToInt() == kg) typed else (kg * Units.POUNDS_PER_KG).roundToInt()
    }

    /** Megjegyzi a font értéket, és visszaadja kg-ban. */
    fun setPounds(key: String, value: Int): Int {
        prefs.edit().putInt(key + "Lb", value).apply()
        return (value / Units.POUNDS_PER_KG).roundToInt()
    }

    /** Ennél lassabban (km/h) automatikus szünet; 0 = kikapcsolva. */
    var autoPause: Int
        get() = prefs.getInt("autoPause", 0)
        set(value) = prefs.edit().putInt("autoPause", value).apply()

    var restHeart: Int
        get() = prefs.getInt("restHeart", 60)
        set(value) = prefs.edit().putInt("restHeart", value.coerceIn(30, 100)).apply()

    var maxHeart: Int
        get() = prefs.getInt("maxHeart", 190)
        set(value) = prefs.edit().putInt("maxHeart", value.coerceIn(140, 220)).apply()

    var bike: Int
        get() = prefs.getInt("bike", 0).coerceIn(0, Bike.names.lastIndex)
        set(value) = prefs.edit().putInt("bike", value.coerceIn(0, Bike.names.lastIndex)).apply()

    /** A kiválasztott kerékpár súlya; minden típus a sajátját jegyzi meg. */
    var bikeWeight: Int
        get() = prefs.getInt("bikeWeight$bike", if (bike == 0) prefs.getInt("bikeWeight", 24) else Bike.defaultWeights[bike])
        set(value) = prefs.edit().putInt("bikeWeight$bike", value.coerceIn(6, 40)).apply()

    var assist: Int
        get() = prefs.getInt("assist", 3)
        set(value) = prefs.edit().putInt("assist", value.coerceIn(0, 4)).apply()

    var assistLimit: Boolean
        get() = prefs.getBoolean("assistLimit", true)
        set(value) = prefs.edit().putBoolean("assistLimit", value).apply()

    var surface: Int
        get() = prefs.getInt("surface", 2)
        set(value) = prefs.edit().putInt("surface", value.coerceIn(0, 3)).apply()

    var weather: Boolean
        get() = prefs.getBoolean("weather", true)
        set(value) = prefs.edit().putBoolean("weather", value).apply()

    /** Bluetooth pulzus- és pedálszenzor keresése rögzítéskor. */
    var sensors: Boolean
        get() = prefs.getBoolean("sensors", false)
        set(value) = prefs.edit().putBoolean("sensors", value).apply()
}
