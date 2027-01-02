package app.zoride.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import app.zoride.model.Bike
import app.zoride.model.Units
import app.zoride.ui.key
import kotlin.math.roundToInt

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
