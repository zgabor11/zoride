package app.zoride.model

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import kotlin.math.sqrt

/**
 * Ütések a telefon gyorsulásmérőjéből (a kormányra rögzítve): a teljes gyorsulás G-ben, nyugalomban 1.
 * Másodpercenként 200-szor mér, és a két lekérdezés közti csúcsot adja.
 */
class Impacts(context: Context) : SensorEventListener {
    private val manager = context.getSystemService(SensorManager::class.java)
    private var peak = 0f

    fun start() {
        val sensor = manager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) ?: return
        // 5000 µs: a leggyorsabb mintavétel, amihez még nem kell külön engedély.
        manager.registerListener(this, sensor, 5000)
    }

    fun stop() = manager.unregisterListener(this)

    /** Az utolsó hívás óta mért legnagyobb érték, vagy null, ha nem jött adat. */
    fun take(): Float? = peak.takeIf { it > 0f }.also { peak = 0f }

    override fun onSensorChanged(event: SensorEvent) {
        val (x, y, z) = event.values
        peak = maxOf(peak, sqrt(x * x + y * y + z * z) / SensorManager.GRAVITY_EARTH)
    }

    override fun onAccuracyChanged(sensor: Sensor, accuracy: Int) {}
}
