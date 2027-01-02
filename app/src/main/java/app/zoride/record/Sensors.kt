package app.zoride.record

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.os.ParcelUuid
import app.zoride.model.Sport
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID
import org.json.JSONObject

private fun uuid(short: String) = UUID.fromString("0000$short-0000-1000-8000-00805f9b34fb")

private val HEART_SERVICE = uuid("180d")

private val HEART_VALUE = uuid("2a37")

private val PEDAL_SERVICE = uuid("1816")

private val PEDAL_VALUE = uuid("2a5b")

private val NOTIFY = uuid("2902")

/** A Bluetooth pulzusmérő üzenete: pulzus és a szívverés-közök (mp). */
fun parseHeart(data: ByteArray): Pair<Int, List<Float>>? {
    if (data.size < 2) return null
    val flags = data[0].toInt()
    fun byte(i: Int) = data[i].toInt() and 0xFF
    var at = 1
    val bpm = if (flags and 1 == 0) byte(at++) else {
        if (data.size < 3) return null
        (byte(1) or (byte(2) shl 8)).also { at += 2 }
    }
    if (flags and 0x08 != 0) at += 2
    val rr = mutableListOf<Float>()
    if (flags and 0x10 != 0) {
        while (at + 1 < data.size) {
            rr.add((byte(at) or (byte(at + 1) shl 8)) / 1024f)
            at += 2
        }
    }
    return bpm to rr
}

/** Pedálfordulat két egymást követő üzenet hajtókar-adataiból. */
class Crank {
    private var revolutions = -1
    private var time = 0

    fun rpm(data: ByteArray): Int? {
        if (data.isEmpty()) return null
        val flags = data[0].toInt()
        if (flags and 2 == 0) return null
        val at = if (flags and 1 != 0) 7 else 1
        if (data.size < at + 4) return null
        fun word(i: Int) = (data[i].toInt() and 0xFF) or ((data[i + 1].toInt() and 0xFF) shl 8)
        val turns = word(at)
        val stamp = word(at + 2)
        val previousTurns = revolutions
        val previousTime = time
        revolutions = turns
        time = stamp
        if (previousTurns < 0) return null
        val ticks = (stamp - previousTime) and 0xFFFF
        if (ticks == 0) return null
        return (((turns - previousTurns) and 0xFFFF) * 1024.0 * 60 / ticks).toInt().coerceAtMost(250)
    }
}

/** A rögzítés alatti szenzorok: Bluetooth pulzus és pedál, lépésszámláló, légnyomás. */
class Sensors(
    private val context: Context,
    private val sport: Sport,
    private val onStep: () -> Unit,
    private val onBeats: (List<Float>) -> Unit,
) : SensorEventListener {
    var heartRate: Int? = null
        private set
    private var pedal: Int? = null
    private var heartAt = 0L
    private var pedalAt = 0L
    private val steps = ArrayDeque<Long>()
    private var pressureAltitude: Float? = null
    private var altitudeOffset: Double? = null
    private val connections = mutableListOf<BluetoothGatt>()
    private var scanning: ScanCallback? = null
    private val manager = context.getSystemService(SensorManager::class.java)

    val currentHeartRate: Int? get() = heartRate.takeIf { System.currentTimeMillis() - heartAt < 5000 }

    /** Kerékpárnál a pedálszenzorból, futásnál és sétánál a lépésszámlálóból. */
    val cadence: Int?
        get() {
            val now = System.currentTimeMillis()
            if (sport == Sport.BIKE) return pedal.takeIf { now - pedalAt < 5000 }
            while (steps.isNotEmpty() && now - steps.first() > 10_000) steps.removeFirst()
            return (steps.size * 6).takeIf { it > 0 }
        }

    /** A légnyomásmérő simább, mint a GPS magasság; a kezdőértéket a GPS adja. */
    fun altitude(gps: Double?): Double? {
        val pressure = pressureAltitude ?: return gps
        val offset = altitudeOffset ?: gps?.let { it - pressure }?.also { altitudeOffset = it } ?: return null
        return pressure + offset
    }

    fun start(bluetooth: Boolean) {
        manager.getDefaultSensor(Sensor.TYPE_PRESSURE)?.let { manager.registerListener(this, it, SensorManager.SENSOR_DELAY_NORMAL) }
        manager.getDefaultSensor(Sensor.TYPE_STEP_DETECTOR)?.let { manager.registerListener(this, it, SensorManager.SENSOR_DELAY_NORMAL) }
        if (bluetooth && allowed(context)) scan()
    }

    // Kapcsolat csak engedéllyel jöhetett létre.
    @SuppressLint("MissingPermission")
    fun stop() {
        manager.unregisterListener(this)
        stopScan()
        connections.forEach { runCatching { it.close() } }
        connections.clear()
    }

    override fun onSensorChanged(event: SensorEvent) {
        if (event.sensor.type == Sensor.TYPE_STEP_DETECTOR) {
            steps.addLast(System.currentTimeMillis())
            onStep()
        } else {
            val now = SensorManager.getAltitude(SensorManager.PRESSURE_STANDARD_ATMOSPHERE, event.values[0])
            // Enyhe simítás a zaj ellen.
            pressureAltitude = pressureAltitude?.let { it + (now - it) * 0.2f } ?: now
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}

    @SuppressLint("MissingPermission")
    private fun scan() {
        val scanner = context.getSystemService(BluetoothManager::class.java)?.adapter?.bluetoothLeScanner ?: return
        val wanted = listOfNotNull(HEART_SERVICE, PEDAL_SERVICE.takeIf { sport == Sport.BIKE }).toMutableList()
        val callback = object : ScanCallback() {
            override fun onScanResult(callbackType: Int, result: ScanResult) {
                val services = result.scanRecord?.serviceUuids?.map { it.uuid }.orEmpty()
                val found = wanted.filter { it in services }
                if (found.isEmpty()) return
                wanted.removeAll(found.toSet())
                connect(result.device)
                if (wanted.isEmpty()) stopScan()
            }
        }
        scanning = callback
        runCatching {
            scanner.startScan(
                wanted.map { ScanFilter.Builder().setServiceUuid(ParcelUuid(it)).build() },
                ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build(), callback,
            )
        }
    }

    @SuppressLint("MissingPermission")
    private fun stopScan() {
        val callback = scanning ?: return
        scanning = null
        runCatching { context.getSystemService(BluetoothManager::class.java)?.adapter?.bluetoothLeScanner?.stopScan(callback) }
    }

    @SuppressLint("MissingPermission")
    @Suppress("DEPRECATION")
    private fun connect(device: BluetoothDevice) {
        val crank = Crank()
        val pending = ArrayDeque<BluetoothGattDescriptor>()
        val callback = object : BluetoothGattCallback() {
            override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
                if (newState == BluetoothProfile.STATE_CONNECTED) gatt.discoverServices()
            }

            override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
                listOf(HEART_SERVICE to HEART_VALUE, PEDAL_SERVICE to PEDAL_VALUE).forEach { (service, value) ->
                    val characteristic = gatt.getService(service)?.getCharacteristic(value) ?: return@forEach
                    gatt.setCharacteristicNotification(characteristic, true)
                    characteristic.getDescriptor(NOTIFY)?.let { pending.add(it) }
                }
                next(gatt)
            }

            override fun onDescriptorWrite(gatt: BluetoothGatt, descriptor: BluetoothGattDescriptor, status: Int) = next(gatt)

            // Egyszerre csak egy írás lehet folyamatban.
            private fun next(gatt: BluetoothGatt) {
                val descriptor = pending.removeFirstOrNull() ?: return
                descriptor.value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
                gatt.writeDescriptor(descriptor)
            }

            @Deprecated("Android 12 alatt ez hívódik")
            override fun onCharacteristicChanged(gatt: BluetoothGatt, characteristic: BluetoothGattCharacteristic) {
                val data = characteristic.value ?: return
                if (characteristic.uuid == HEART_VALUE) {
                    parseHeart(data)?.let { (bpm, rr) ->
                        heartRate = bpm
                        heartAt = System.currentTimeMillis()
                        if (rr.isNotEmpty()) onBeats(rr)
                    }
                } else {
                    crank.rpm(data)?.let { pedal = it; pedalAt = System.currentTimeMillis() }
                }
            }
        }
        // autoConnect: megszakadás után magától visszacsatlakozik.
        device.connectGatt(context, true, callback)?.let { connections.add(it) }
    }

    companion object {
        val permissions: Array<String> =
            if (Build.VERSION.SDK_INT >= 31) arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
            else arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)

        fun allowed(context: Context) =
            permissions.all { context.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }
    }
}

/**
 * Levegő-hőmérséklet az Open-Meteo időjárás-szolgáltatásból. A telefonnak ritkán van hőmérője.
 * A helyet egy tizedesre (kb. 10 km) kerekítve küldjük el. Háttérszálon hívandó.
 */
fun weatherTemperature(lat: Double, lon: Double): Double? = runCatching {
    val address = "https://api.open-meteo.com/v1/forecast?latitude=%.1f&longitude=%.1f&current=temperature_2m"
        .format(java.util.Locale.US, lat, lon)
    val connection = URL(address).openConnection() as HttpURLConnection
    connection.connectTimeout = 10_000
    connection.readTimeout = 10_000
    try {
        JSONObject(connection.inputStream.bufferedReader().readText()).getJSONObject("current").getDouble("temperature_2m")
    } finally {
        connection.disconnect()
    }
}.getOrNull()
