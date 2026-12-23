package app.tandem.data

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
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.ParcelUuid
import android.os.SystemClock
import app.tandem.core.heart.HeartMessage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.UUID

/** A sensor that was found. The address only ever lives in memory. */
data class FoundSensor(val address: String, val name: String)

enum class SensorLink { NONE, LOOKING, CONNECTING, CONNECTED, LOST }

data class SensorState(
    val link: SensorLink = SensorLink.NONE,
    val found: List<FoundSensor> = emptyList(),
    val beats: Int? = null,
    /** When [beats] came in, on the phone's own running clock. */
    val at: Long = 0L,
    val problem: String? = null,
)

/**
 * A heart-rate strap or arm band that sends the standard Bluetooth signal. One connection for the
 * whole app, held only while the app runs. Nothing about the sensor is saved.
 */
@SuppressLint("MissingPermission") // every way in checks allowed() first
object HeartSensor {
    private val SERVICE = UUID.fromString("0000180d-0000-1000-8000-00805f9b34fb")
    private val MEASUREMENT = UUID.fromString("00002a37-0000-1000-8000-00805f9b34fb")
    private val NOTIFY = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")
    private const val LOOK_MS = 20_000L

    val PERMISSIONS: Array<String> =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT) else emptyArray()

    private val _state = MutableStateFlow(SensorState())
    val state: StateFlow<SensorState> = _state.asStateFlow()

    private val main = Handler(Looper.getMainLooper())
    private var gatt: BluetoothGatt? = null
    private var scanning: ScanCallback? = null
    private val stopLooking = Runnable { endLooking() }
    private var app: Context? = null

    /** Older Android would need the location permission to look for sensors, and Tandem doesn't ask for that. */
    fun supported(context: Context): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && context.packageManager.hasSystemFeature(PackageManager.FEATURE_BLUETOOTH_LE)

    fun allowed(context: Context): Boolean =
        supported(context) && PERMISSIONS.all { context.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }

    private fun adapter() = (app?.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter

    /** Looks for sensors for a short while. Only ones that say they measure heart rate are listed. */
    fun look(context: Context) {
        app = context.applicationContext
        if (!allowed(context)) return
        disconnect()
        val scanner = adapter()?.takeIf { it.isEnabled }?.bluetoothLeScanner
        if (scanner == null) {
            _state.value = SensorState(problem = "Bluetooth is off. Turn it on in your phone's settings, then try again.")
            return
        }
        _state.value = SensorState(SensorLink.LOOKING)
        val callback = object : ScanCallback() {
            override fun onScanResult(callbackType: Int, result: ScanResult) {
                val s = FoundSensor(result.device.address, result.scanRecord?.deviceName ?: result.device.name ?: "Heart-rate sensor")
                _state.update { st -> if (st.found.any { it.address == s.address }) st else st.copy(found = st.found + s) }
            }

            override fun onScanFailed(errorCode: Int) {
                scanning = null
                _state.update { it.copy(link = SensorLink.NONE, problem = "The phone couldn't look for sensors. Try again in a moment.") }
            }
        }
        scanning = callback
        runCatching {
            scanner.startScan(
                listOf(ScanFilter.Builder().setServiceUuid(ParcelUuid(SERVICE)).build()),
                ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build(),
                callback,
            )
        }.onFailure { callback.onScanFailed(0) }
        main.postDelayed(stopLooking, LOOK_MS)
    }

    private fun endLooking() {
        main.removeCallbacks(stopLooking)
        val s = scanning ?: return
        scanning = null
        runCatching { adapter()?.bluetoothLeScanner?.stopScan(s) }
        _state.update {
            if (it.link != SensorLink.LOOKING) it
            else it.copy(link = SensorLink.NONE, problem = if (it.found.isEmpty()) "No sensor found. Put it on first, since most only wake up on skin." else null)
        }
    }

    fun connect(context: Context, sensor: FoundSensor) {
        app = context.applicationContext
        if (!allowed(context)) return
        endLooking()
        val device: BluetoothDevice = runCatching { adapter()?.getRemoteDevice(sensor.address) }.getOrNull() ?: return
        _state.value = SensorState(SensorLink.CONNECTING, listOf(sensor))
        gatt = device.connectGatt(app, false, callback, BluetoothDevice.TRANSPORT_LE)
    }

    fun disconnect() {
        endLooking()
        gatt?.let { runCatching { it.disconnect(); it.close() } }
        gatt = null
        _state.value = SensorState()
    }

    private val callback = object : BluetoothGattCallback() {
        override fun onConnectionStateChange(g: BluetoothGatt, status: Int, newState: Int) {
            if (g !== gatt && gatt != null) return
            if (newState == BluetoothProfile.STATE_CONNECTED) {
                g.discoverServices()
            } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                _state.update { it.copy(link = SensorLink.LOST, beats = null) }
                // Comes back by itself when the strap is in reach again.
                main.post { if (g === gatt) runCatching { g.connect() } }
            }
        }

        override fun onServicesDiscovered(g: BluetoothGatt, status: Int) {
            val c = g.getService(SERVICE)?.getCharacteristic(MEASUREMENT)
            val d = c?.getDescriptor(NOTIFY)
            if (c == null || d == null) {
                main.post { disconnect(); _state.value = SensorState(problem = "That sensor doesn't send heart rate in the standard way.") }
                return
            }
            g.setCharacteristicNotification(c, true)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                g.writeDescriptor(d, BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE)
            } else {
                @Suppress("DEPRECATION")
                d.value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
                @Suppress("DEPRECATION")
                g.writeDescriptor(d)
            }
            _state.update { it.copy(link = SensorLink.CONNECTED, problem = null) }
        }

        override fun onCharacteristicChanged(g: BluetoothGatt, c: BluetoothGattCharacteristic, value: ByteArray) = got(value)

        @Deprecated("Android 12 and older call this one")
        override fun onCharacteristicChanged(g: BluetoothGatt, c: BluetoothGattCharacteristic) {
            @Suppress("DEPRECATION")
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) got(c.value ?: return)
        }
    }

    private fun got(value: ByteArray) {
        val beats = HeartMessage.beats(value) ?: return
        reading(beats)
    }

    /** One reading. Also how tests stand in for a sensor. */
    internal fun reading(beats: Int) =
        _state.update { it.copy(link = SensorLink.CONNECTED, beats = beats, at = SystemClock.elapsedRealtime()) }
}
