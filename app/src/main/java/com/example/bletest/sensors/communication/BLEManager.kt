package com.example.bletest.sensors.communication

import android.annotation.SuppressLint
import android.bluetooth.*
import android.bluetooth.le.*
import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.example.bletest.core.models.ConnectionStatus
import kotlinx.coroutines.*
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.UUID

// ---------------------------------------------------------------------------
// BLE UUIDs — must match ESP32 firmware
// ---------------------------------------------------------------------------
object KensaiBLEUUID {
    val SERVICE     = UUID.fromString("4b656e73-6169-4b53-0001-000000000000")
    val DEVICE_INFO = UUID.fromString("4b656e73-6169-4b53-0002-000000000000")
    val TELEMETRY   = UUID.fromString("4b656e73-6169-4b53-0003-000000000000")
    val STATUS      = UUID.fromString("4b656e73-6169-4b53-0004-000000000000")
    val SOS         = UUID.fromString("4b656e73-6169-4b53-0005-000000000000")
    val COMMAND     = UUID.fromString("4b656e73-6169-4b53-0006-000000000000")
    val ALERT       = UUID.fromString("4b656e73-6169-4b53-0007-000000000000")
    val MESSAGE     = UUID.fromString("4b656e73-6169-4b53-0008-000000000000")
    // Standard BLE CCCD descriptor for enabling notifications
    val CCCD        = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")
}

// ---------------------------------------------------------------------------
// Command byte IDs — must match ESP32 CmdId enum
// ---------------------------------------------------------------------------
object BLECommand {
    const val SET_NAME      : Byte = 0x01
    const val REQ_STATUS    : Byte = 0x02
    const val TRIGGER_SOS   : Byte = 0x03
    const val CANCEL_SOS    : Byte = 0x04
    const val SET_NODE_ID   : Byte = 0x05
    const val I_AM_SAFE     : Byte = 0x10
    const val I_NEED_HELP   : Byte = 0x11
    const val PHONE_SENSORS : Byte = 0x20
    const val SEND_MESSAGE  : Byte = 0x21
    const val SET_HUB_POWER : Byte = 0x30
}

// ---------------------------------------------------------------------------
// Hub power modes (mirrors iOS HubPowerMode enum)
// ---------------------------------------------------------------------------
enum class HubPowerMode(val raw: Byte) {
    Sleep(0x00),       // Minimum power — OLEDs off, sensors duty-cycled
    Normal(0x01),      // Full operation — all sensors, displays, fast updates
    LowPower(0x02)     // Balanced — slow sensor reads, OLEDs dim/off
}

// ---------------------------------------------------------------------------
// Hub alert types (mirrors iOS HubAlert enum)
// ---------------------------------------------------------------------------
enum class HubAlert(val raw: Byte) {
    SosActivated(0x01),
    SosCancelled(0x02),
    IAmSafe(0x10),
    INeedHelp(0x11),
    LowBattery(0x20),
    Earthquake(0x30),
    Unknown(0xFF.toByte());

    companion object {
        fun from(byte: Byte): HubAlert = values().firstOrNull { it.raw == byte } ?: Unknown
    }
}

// ---------------------------------------------------------------------------
// Data models — parsed from binary BLE notifications
// ---------------------------------------------------------------------------
data class HubTelemetry(
    val lat: Float = 0f,        val lon: Float = 0f,
    val altGps: Float = 0f,     val altBaro: Float = 0f,
    val pressure: Float = 0f,   val temperature: Float = 0f,
    val seismicSI: Float = 0f,  val seismicPGA: Float = 0f,
    val accelX: Float = 0f,     val accelY: Float = 0f,     val accelZ: Float = 0f,
    val gpsFix: Int = 0,        val satellites: Int = 0,
    val batteryPct: Int = 0,    var sosState: Int = 0,
    // Gyro data from BMI088 (bytes 48-59 in 60-byte blob)
    val gyroX: Float = 0f,      val gyroY: Float = 0f,      val gyroZ: Float = 0f
) {
    val mmiIntensity: Int get() = when {
        seismicPGA < 0.0017f -> 1;  seismicPGA < 0.014f -> 2
        seismicPGA < 0.039f  -> 3;  seismicPGA < 0.092f -> 4
        seismicPGA < 0.18f   -> 5;  seismicPGA < 0.34f  -> 6
        seismicPGA < 0.65f   -> 7;  seismicPGA < 1.24f  -> 8
        seismicPGA < 2.5f    -> 9;  else                 -> 10
    }
    val mmiLabel: String get() = when (mmiIntensity) {
        1    -> "Not Felt";   2, 3 -> "Weak";     4 -> "Light"
        5    -> "Moderate";   6    -> "Strong";    7 -> "Very Strong"
        8    -> "Severe";     9    -> "Violent";  10 -> "Extreme"
        else -> "Unknown"
    }
    companion object {
        fun from(data: ByteArray): HubTelemetry {
            if (data.size < 48) return HubTelemetry()
            val b = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN)
            return HubTelemetry(
                lat = b.getFloat(0), lon = b.getFloat(4),
                altGps = b.getFloat(8), altBaro = b.getFloat(12),
                pressure = b.getFloat(16), temperature = b.getFloat(20),
                seismicSI = b.getFloat(24), seismicPGA = b.getFloat(28),
                accelX = b.getFloat(32), accelY = b.getFloat(36), accelZ = b.getFloat(40),
                gpsFix = data[44].toInt() and 0xFF, satellites = data[45].toInt() and 0xFF,
                batteryPct = data[46].toInt() and 0xFF, sosState = data[47].toInt() and 0xFF,
                // Gyro (new in 60-byte format, backwards-compatible with 48-byte)
                gyroX = if (data.size >= 60) b.getFloat(48) else 0f,
                gyroY = if (data.size >= 60) b.getFloat(52) else 0f,
                gyroZ = if (data.size >= 60) b.getFloat(56) else 0f
            )
        }
    }
}

data class HubStatus(
    val mode: Int = 0, val gpsFix: Int = 0, val satellites: Int = 0,
    val batteryPct: Int = 100, val batteryMv: Int = 4200, val sosState: Int = 0,
    val bleConnected: Boolean = false, val loraOk: Boolean = false, val i2cOk: Boolean = false,
    val sensorFlags: Int = 0
) {
    val modeString: String get() = when (mode) { 0->"Charging"; 1->"Sleep"; 2->"Earthquake"; 3->"SOS"; else->"Unknown" }
    val d7sConnected         get() = sensorFlags and (1 shl 0) != 0
    val dps310Connected      get() = sensorFlags and (1 shl 1) != 0
    val bmi088AccelConnected get() = sensorFlags and (1 shl 2) != 0
    val bmi088GyroConnected  get() = sensorFlags and (1 shl 3) != 0
    val gpsDataReceived      get() = sensorFlags and (1 shl 4) != 0
    val loraInitOk           get() = sensorFlags and (1 shl 5) != 0
    val phoneGpsActive       get() = sensorFlags and (1 shl 6) != 0
    companion object {
        fun from(d: ByteArray): HubStatus {
            if (d.size < 10) return HubStatus()
            val b = ByteBuffer.wrap(d).order(ByteOrder.LITTLE_ENDIAN)
            return HubStatus(
                mode = d[0].toInt() and 0xFF, gpsFix = d[1].toInt() and 0xFF,
                satellites = d[2].toInt() and 0xFF, batteryPct = d[3].toInt() and 0xFF,
                batteryMv = b.getShort(4).toInt() and 0xFFFF, sosState = d[6].toInt() and 0xFF,
                bleConnected = d[7] != 0.toByte(), loraOk = d[8] != 0.toByte(), i2cOk = d[9] != 0.toByte(),
                sensorFlags = if (d.size >= 11) d[10].toInt() and 0xFF else 0
            )
        }
    }
}

data class HubDeviceInfo(
    val name: String = "", val nodeId: Int = 0,
    val firmware: String = "1.0.0", val hardware: String = "T-Beam v1.1",
    val batteryPct: Int = 100
) {
    companion object {
        fun fromJson(json: String): HubDeviceInfo = try {
            val o = org.json.JSONObject(json)
            HubDeviceInfo(o.optString("name"), o.optInt("node"), o.optString("fw"), o.optString("hw"), o.optInt("bat"))
        } catch (_: Exception) { HubDeviceInfo() }
    }
}

data class RescueMessage(val from: Int, val text: String, val receivedAt: Long = System.currentTimeMillis())

// ---------------------------------------------------------------------------
// BLEManager — real Android BLE GATT Central (mirrors iOS CoreBluetooth impl)
// ---------------------------------------------------------------------------
@SuppressLint("MissingPermission")
class BLEManager(private val context: Context) {

    var connectionState by mutableStateOf(ConnectionStatus.Disconnected)
    var isScanning      by mutableStateOf(false)
    var rssi            by mutableIntStateOf(0)
    var discoveredPeripheralName by mutableStateOf<String?>(null)
    var lastAlert       by mutableStateOf<HubAlert?>(null)
    var bleDebugLog     by mutableStateOf("Initializing…")
    var lastRescueMessage by mutableStateOf<RescueMessage?>(null)
    var hubDeviceInfo   by mutableStateOf(HubDeviceInfo())
    var hubStatus       by mutableStateOf(HubStatus())
    var hubTelemetry    by mutableStateOf(HubTelemetry())

    var gpsManager       : com.example.bletest.sensors.core.GPSManager?       = null
    var motionManager    : com.example.bletest.sensors.core.MotionManager?    = null
    var barometerManager : com.example.bletest.sensors.core.BarometerManager? = null
    var currentPowerMode by mutableStateOf(HubPowerMode.Normal)

    private val bluetoothAdapter: BluetoothAdapter? =
        (context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter
    private var bleScanner  : BluetoothLeScanner?          = null
    private var gatt        : BluetoothGatt?               = null
    private var commandChar : BluetoothGattCharacteristic? = null
    private var sosChar     : BluetoothGattCharacteristic? = null

    private val mainHandler = Handler(Looper.getMainLooper())

    // Sequential GATT write queue — one write at a time
    private val writeQueue = ArrayDeque<ByteArray>()
    private var isWriting  = false

    // FIX 2: Sequential descriptor-write queue.
    // All enableNotify() calls in onServicesDiscovered were firing back-to-back,
    // but Android BLE only allows one pending GATT write at a time. Every CCCD
    // write after the first was silently dropped, so only one characteristic
    // ever received notifications. This queue ensures each descriptor write
    // completes (onDescriptorWrite) before the next one is sent.
    private val descriptorQueue     = ArrayDeque<Pair<BluetoothGatt, BluetoothGattDescriptor>>()
    private var isWritingDescriptor = false

    private var scanTimeoutRunnable : Runnable? = null
    private var reconnectRunnable   : Runnable? = null
    private var rssiRunnable        : Runnable? = null
    private var phoneSensorRunnable : Runnable? = null

    private val TAG = "BLEManager"

    // -----------------------------------------------------------------------
    // Public API
    // -----------------------------------------------------------------------

    /** Call once after permissions are granted — auto-scans when BLE is ready. */
    fun start() {
        val adapter = bluetoothAdapter ?: return
        if (adapter.isEnabled) {
            dbg("BLE ready → auto-scanning")
            startScanning()
        } else {
            dbg("BLE off — will scan when enabled")
        }
    }

    fun startScanning() {
        val adapter = bluetoothAdapter ?: run { dbg("Bluetooth not available"); return }
        if (!adapter.isEnabled) { dbg("Bluetooth is off"); return }
        if (isScanning) return
        bleScanner = adapter.bluetoothLeScanner ?: run { dbg("LE scanner unavailable"); return }

        // FIX 1: Removed ScanFilter.setServiceUuid(KensaiBLEUUID.SERVICE).
        //
        // Root cause of "No hub detected": Android's ScanFilter only matches
        // service UUIDs found in the primary advertisement packet (ADV_IND).
        // The ESP32 BLE stack typically places the 128-bit service UUID in the
        // scan response packet instead to keep the advertisement under 31 bytes.
        // Android never receives the scan response during filtered scanning, so
        // the hub is invisible to the filter even though iOS finds it fine —
        // CoreBluetooth transparently merges both packets before matching.
        //
        // Fix: pass null (no service filter) and gate on name/UUID in onScanResult.
        val settings = ScanSettings.Builder()
            .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
            .build()

        isScanning = true
        dbg("Scanning for Kensai Hub…")
        bleScanner?.startScan(null, settings, leScanCallback)

        scanTimeoutRunnable = Runnable {
            stopScanning()
            scheduleReconnect()
        }.also { mainHandler.postDelayed(it, 15_000L) }
    }

    fun stopScanning() {
        scanTimeoutRunnable?.let { mainHandler.removeCallbacks(it) }
        bleScanner?.stopScan(leScanCallback)
        isScanning = false
    }

    fun connect() {
        if (gatt != null) { connectionState = ConnectionStatus.Connecting; gatt?.connect(); return }
        startScanning()
    }

    fun disconnect() {
        stopPhoneSensorForwarding(); stopRSSIPolling(); cancelReconnect()
        gatt?.disconnect(); gatt?.close(); gatt = null
        commandChar = null; sosChar = null
        connectionState = ConnectionStatus.Disconnected
    }

    fun sendName(name: String) {
        val nameBytes = name.toByteArray(Charsets.UTF_8).take(31).toByteArray()
        enqueueWrite(byteArrayOf(BLECommand.SET_NAME) + nameBytes)
    }
    fun requestStatus()  = enqueueWrite(byteArrayOf(BLECommand.REQ_STATUS))
    fun triggerSOS()     = enqueueWrite(byteArrayOf(BLECommand.TRIGGER_SOS))
    fun cancelSOS()      = enqueueWrite(byteArrayOf(BLECommand.CANCEL_SOS))
    fun sendIAmSafe()    = enqueueWrite(byteArrayOf(BLECommand.I_AM_SAFE))
    fun sendINeedHelp()  = enqueueWrite(byteArrayOf(BLECommand.I_NEED_HELP))

    fun setNodeID(id: Int) = enqueueWrite(byteArrayOf(BLECommand.SET_NODE_ID, id.toByte()))

    fun setHubPowerMode(mode: HubPowerMode) {
        enqueueWrite(byteArrayOf(BLECommand.SET_HUB_POWER, mode.raw))
        currentPowerMode = mode
    }

    fun setSOSState(active: Boolean) {
        val c = sosChar ?: return
        val g = gatt   ?: return
        val value = byteArrayOf(if (active) 1 else 0)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            g.writeCharacteristic(c, value, BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT)
        } else {
            @Suppress("DEPRECATION")
            c.value = value; c.writeType = BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
            @Suppress("DEPRECATION")
            g.writeCharacteristic(c)
        }
    }

    fun sendMessage(text: String) {
        val t = text.take(60).toByteArray(Charsets.UTF_8)
        enqueueWrite(byteArrayOf(BLECommand.SEND_MESSAGE, t.size.toByte()) + t)
        Log.i(TAG, "TX message (${t.size}B): ${text.take(60)}")
    }

    fun sendPhoneSensors() {
        if (connectionState != ConnectionStatus.Connected) return
        val gps = gpsManager ?: return
        val lat = gps.latitude  ?: return
        val lon = gps.longitude ?: return
        val acc = gps.accuracy  ?: 999f

        // Activity from HAR (if available — 0=stationary when HAR not running)
        val activity: Byte = when (motionManager?.lastPredictionLabel) {
            "WALKING"             -> 1; "WALKING_UPSTAIRS"   -> 2
            "WALKING_DOWNSTAIRS"  -> 3; "SITTING","STANDING" -> 0
            "LAYING"              -> 4; else                 -> 0
        }.toByte()

        // Phone battery — requires BatteryManager
        val batteryMgr = context.getSystemService(Context.BATTERY_SERVICE) as? android.os.BatteryManager
        val phoneBatt = (batteryMgr?.getIntProperty(android.os.BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: 0)
            .coerceIn(0, 100).toByte()

        // GPS altitude (was incorrectly using lat before)
        val altitude = gps.altitudeMeters ?: 0.0
        val altShort = altitude.toInt().coerceIn(-32768, 32767).toShort()

        // Fix quality from accuracy (mirrors iOS)
        val fixQuality: Byte = when { acc < 5f -> 3; acc < 20f -> 2; else -> 1 }.toByte()

        // Estimated satellite count from accuracy (iOS doesn't expose real count either)
        val satellites: Byte = when { acc < 5f -> 12; acc < 10f -> 8; acc < 20f -> 5; acc < 50f -> 3; else -> 1 }.toByte()

        // Barometric altitude (cm)
        val baroAltCm: Short = ((barometerManager?.relativeAltitudeMeters ?: 0.0) * 100).toInt()
            .coerceIn(-32768, 32767).toShort()

        // Pack 19-byte command: [0x20, lat(4), lon(4), alt(2), hacc, fix, sat, batt, act, baro(2), flags]
        val buf = ByteBuffer.allocate(19).order(ByteOrder.LITTLE_ENDIAN)
        buf.put(BLECommand.PHONE_SENSORS)
        buf.putInt((lat * 1_000_000).toInt())
        buf.putInt((lon * 1_000_000).toInt())
        buf.putShort(altShort)
        buf.put(acc.toInt().coerceIn(0, 255).toByte())
        buf.put(fixQuality)
        buf.put(satellites)
        buf.put(phoneBatt)
        buf.put(activity)
        buf.putShort(baroAltCm)
        buf.put(0) // flags (reserved for entombment)
        enqueueWrite(buf.array())
        Log.i(TAG, "Phone sensors: lat=$lat lon=$lon alt=$altitude acc=${acc}m batt=$phoneBatt%")
    }

    // -----------------------------------------------------------------------
    // Scan callback
    // -----------------------------------------------------------------------

    private val leScanCallback = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            val name = result.device.name ?: result.scanRecord?.deviceName ?: ""

            // FIX 1 (continued): Manual name/UUID gate replaces the removed ScanFilter.
            val hasKensaiName    = name.contains("Kensai", ignoreCase = true)
            val hasKensaiService = result.scanRecord?.serviceUuids
                ?.any { it.uuid == KensaiBLEUUID.SERVICE } == true
            if (!hasKensaiName && !hasKensaiService) return

            val displayName = name.ifEmpty { "Kensai Hub" }
            dbg("Discovered $displayName RSSI=${result.rssi} → connecting")
            stopScanning()
            discoveredPeripheralName = displayName
            rssi = result.rssi
            connectionState = ConnectionStatus.Connecting
            gatt = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                result.device.connectGatt(context, false, gattCallback, BluetoothDevice.TRANSPORT_LE)
            } else {
                @Suppress("DEPRECATION")
                result.device.connectGatt(context, false, gattCallback)
            }
        }
        override fun onScanFailed(errorCode: Int) {
            dbg("Scan FAILED errorCode=$errorCode"); isScanning = false
        }
    }

    // -----------------------------------------------------------------------
    // GATT callback
    // -----------------------------------------------------------------------

    private val gattCallback = object : BluetoothGattCallback() {

        override fun onConnectionStateChange(g: BluetoothGatt, status: Int, newState: Int) {
            mainHandler.post {
                when (newState) {
                    BluetoothProfile.STATE_CONNECTED -> {
                        dbg("CONNECTED → requesting MTU 247")
                        connectionState = ConnectionStatus.Connected
                        // FIX 5: MUST request larger MTU BEFORE service discovery.
                        // Default Android MTU is 23 → max ATT payload is 20 bytes.
                        // Our telemetry blob is 60 bytes — it gets TRUNCATED to 20
                        // on Android without this, so HubTelemetry.from() sees
                        // size<48 and returns all-zeros defaults. iOS auto-
                        // negotiates MTU but Android does not.
                        // discoverServices() is called from onMtuChanged below.
                        g.requestMtu(247)
                        startRSSIPolling()
                        startPhoneSensorForwarding()
                    }
                    BluetoothProfile.STATE_DISCONNECTED -> {
                        val reason = if (status == BluetoothGatt.GATT_SUCCESS) "clean disconnect" else "status=$status"
                        dbg("DISCONNECTED: $reason → reconnecting in 3s")
                        stopRSSIPolling(); stopPhoneSensorForwarding()
                        connectionState = ConnectionStatus.Disconnected
                        commandChar = null; sosChar = null
                        descriptorQueue.clear(); isWritingDescriptor = false
                        initialReadsPending = false  // FIX 4: reset for reconnect
                        scheduleReconnect()
                    }
                }
            }
        }

        // FIX 5: Called after g.requestMtu() from onConnectionStateChange.
        // Regardless of whether the MTU request succeeded, we must proceed
        // with service discovery to establish the GATT client state.
        override fun onMtuChanged(g: BluetoothGatt, mtu: Int, status: Int) {
            if (status == BluetoothGatt.GATT_SUCCESS) {
                Log.i(TAG, "MTU negotiated: $mtu (ATT payload ${mtu - 3} bytes)")
                dbg("MTU = $mtu → discovering services")
            } else {
                Log.w(TAG, "MTU request failed status=$status — using default 23")
                dbg("MTU default → discovering services")
            }
            g.discoverServices()
        }

        override fun onServicesDiscovered(g: BluetoothGatt, status: Int) {
            if (status != BluetoothGatt.GATT_SUCCESS) { dbg("Service discovery FAILED"); return }
            val svc = g.getService(KensaiBLEUUID.SERVICE) ?: run { dbg("Kensai service not found"); return }
            dbg("Services discovered (${g.services.size}) → subscribing")

            // FIX 4: Android BLE only allows ONE pending GATT operation at a time,
            // and reads SHARE the queue with descriptor writes. The previous code
            // kicked off a DEVICE_INFO read in parallel with CCCD writes, which
            // caused Android to silently drop some operations. Fix: queue ONLY
            // CCCD writes here. All reads happen after all CCCDs complete
            // (in onDescriptorWrite, below).

            // enableNotify() queues each CCCD write via descriptorQueue (FIX 2)
            svc.getCharacteristic(KensaiBLEUUID.TELEMETRY)?.let { enableNotify(g, it) }
            svc.getCharacteristic(KensaiBLEUUID.STATUS)   ?.let { enableNotify(g, it) }
            svc.getCharacteristic(KensaiBLEUUID.SOS)      ?.let { sosChar = it; enableNotify(g, it) }
            svc.getCharacteristic(KensaiBLEUUID.ALERT)    ?.let { enableNotify(g, it) }
            svc.getCharacteristic(KensaiBLEUUID.MESSAGE)  ?.let { enableNotify(g, it) }
            svc.getCharacteristic(KensaiBLEUUID.COMMAND)  ?.let { commandChar = it }

            Log.i(TAG, "Queued ${descriptorQueue.size} descriptor writes — no parallel reads")
        }

        // FIX 4b: Queue of reads to perform AFTER all CCCDs have been written.
        // Populated in onDescriptorWrite when the CCCD queue is empty.
        private var initialReadsPending = false

        override fun onCharacteristicRead(g: BluetoothGatt, c: BluetoothGattCharacteristic, status: Int) {
            if (status != BluetoothGatt.GATT_SUCCESS) return
            handleValue(c.uuid, c.value ?: return)

            // FIX 4d: Chain reads sequentially — after DEVICE_INFO lands, read
            // TELEMETRY once to seed initial UI state. After that, send the
            // user name and kick off the phone-sensor forwarding loop. No more
            // parallel GATT operations.
            mainHandler.post {
                val svc = g.getService(KensaiBLEUUID.SERVICE) ?: return@post
                when (c.uuid) {
                    KensaiBLEUUID.DEVICE_INFO -> {
                        svc.getCharacteristic(KensaiBLEUUID.TELEMETRY)?.let {
                            g.readCharacteristic(it)
                        }
                    }
                    KensaiBLEUUID.TELEMETRY -> {
                        // Initial reads complete. Now it's safe to write commands.
                        mainHandler.postDelayed({
                            val prefs = android.preference.PreferenceManager.getDefaultSharedPreferences(context)
                            sendName(prefs.getString("kensai_user_name", "Survivor") ?: "Survivor")
                            requestStatus()
                        }, 200L)
                    }
                    else -> {}
                }
            }
        }

        // FIX 3a: Legacy callback — invoked on Android < 13
        @Suppress("DEPRECATION")
        override fun onCharacteristicChanged(g: BluetoothGatt, c: BluetoothGattCharacteristic) {
            handleValue(c.uuid, c.value ?: return)
        }

        // FIX 3b: Android 13+ (API 33) callback — the OS only calls this overload
        // on API 33+; without it, all incoming notifications are silently dropped.
        override fun onCharacteristicChanged(g: BluetoothGatt, c: BluetoothGattCharacteristic, value: ByteArray) {
            handleValue(c.uuid, value)
        }

        override fun onCharacteristicWrite(g: BluetoothGatt, c: BluetoothGattCharacteristic, status: Int) {
            mainHandler.post {
                isWriting = false
                if (status != BluetoothGatt.GATT_SUCCESS) Log.w(TAG, "Write failed status=$status")
                drainWriteQueue()
            }
        }

        // FIX 2 (continued): Advance the descriptor queue after each write completes.
        override fun onDescriptorWrite(g: BluetoothGatt, d: BluetoothGattDescriptor, status: Int) {
            mainHandler.post {
                if (status != BluetoothGatt.GATT_SUCCESS) {
                    Log.w(TAG, "Descriptor write failed ${d.characteristic.uuid} status=$status")
                } else {
                    Log.i(TAG, "CCCD enabled: ${d.characteristic.uuid}")
                }
                isWritingDescriptor = false
                drainDescriptorQueue()
                // FIX 4c: All CCCDs written — now kick off the initial READ for
                // DEVICE_INFO. We do it here (not in onServicesDiscovered) to
                // avoid racing with the descriptor writes on Android's shared
                // GATT op queue. Each subsequent read chains from onCharacteristicRead.
                if (descriptorQueue.isEmpty() && !initialReadsPending) {
                    initialReadsPending = true
                    val svc = g.getService(KensaiBLEUUID.SERVICE) ?: return@post
                    svc.getCharacteristic(KensaiBLEUUID.DEVICE_INFO)?.let {
                        g.readCharacteristic(it)
                    }
                }
            }
        }

        override fun onReadRemoteRssi(g: BluetoothGatt, rssiValue: Int, status: Int) {
            if (status != BluetoothGatt.GATT_SUCCESS) return
            mainHandler.post { if (Math.abs(rssi - rssiValue) >= 2) rssi = rssiValue }
        }
    }

    // -----------------------------------------------------------------------
    // Characteristic value router
    // -----------------------------------------------------------------------

    private fun handleValue(uuid: UUID, data: ByteArray) {
        mainHandler.post {
            when (uuid) {
                KensaiBLEUUID.DEVICE_INFO -> hubDeviceInfo = HubDeviceInfo.fromJson(String(data, Charsets.UTF_8))
                KensaiBLEUUID.TELEMETRY   -> hubTelemetry  = HubTelemetry.from(data)
                KensaiBLEUUID.STATUS      -> hubStatus     = HubStatus.from(data)
                KensaiBLEUUID.SOS         -> data.firstOrNull()?.let { hubTelemetry = hubTelemetry.copy(sosState = it.toInt() and 0xFF) }
                KensaiBLEUUID.ALERT       -> data.firstOrNull()?.let {
                    lastAlert = HubAlert.from(it)
                    Log.i(TAG, "Alert: 0x${it.toString(16)}")
                }
                KensaiBLEUUID.MESSAGE -> try {
                    val o = org.json.JSONObject(String(data, Charsets.UTF_8))
                    lastRescueMessage = RescueMessage(o.optInt("from"), o.optString("msg"))
                    Log.i(TAG, "Rescue msg from ${lastRescueMessage?.from}: ${lastRescueMessage?.text}")
                } catch (_: Exception) {}
            }
        }
    }

    // -----------------------------------------------------------------------
    // GATT helpers
    // -----------------------------------------------------------------------

    // FIX 2: Enqueue rather than immediately write each CCCD descriptor.
    private fun enableNotify(g: BluetoothGatt, c: BluetoothGattCharacteristic) {
        g.setCharacteristicNotification(c, true)
        val descriptor = c.getDescriptor(KensaiBLEUUID.CCCD) ?: return
        descriptorQueue.addLast(Pair(g, descriptor))
        if (!isWritingDescriptor) drainDescriptorQueue()
    }

    @Suppress("DEPRECATION")
    private fun drainDescriptorQueue() {
        if (descriptorQueue.isEmpty()) return
        val (g, d) = descriptorQueue.removeFirst()
        isWritingDescriptor = true
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            // API 33+: non-deprecated overload takes the value directly
            g.writeDescriptor(d, BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE)
        } else {
            d.value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
            g.writeDescriptor(d)
        }
    }

    private fun enqueueWrite(data: ByteArray) {
        writeQueue.addLast(data)
        if (!isWriting) drainWriteQueue()
    }

    @Suppress("DEPRECATION")
    private fun drainWriteQueue() {
        if (writeQueue.isEmpty()) return
        val c = commandChar ?: run { writeQueue.clear(); return }
        val g = gatt        ?: run { writeQueue.clear(); return }
        val d = writeQueue.removeFirst()
        isWriting = true
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            g.writeCharacteristic(c, d, BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT)
        } else {
            c.value = d; c.writeType = BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
            if (!g.writeCharacteristic(c)) isWriting = false
        }
    }

    // -----------------------------------------------------------------------
    // Timers / housekeeping
    // -----------------------------------------------------------------------

    private fun startRSSIPolling() {
        stopRSSIPolling()
        rssiRunnable = object : Runnable {
            override fun run() { gatt?.readRemoteRssi(); mainHandler.postDelayed(this, 10_000L) }
        }.also { mainHandler.postDelayed(it, 10_000L) }
    }
    private fun stopRSSIPolling() { rssiRunnable?.let { mainHandler.removeCallbacks(it) }; rssiRunnable = null }

    private fun startPhoneSensorForwarding() {
        stopPhoneSensorForwarding()
        phoneSensorRunnable = object : Runnable {
            override fun run() { sendPhoneSensors(); mainHandler.postDelayed(this, 10_000L) }
        }
        mainHandler.postDelayed({ sendPhoneSensors(); mainHandler.postDelayed(phoneSensorRunnable!!, 10_000L) }, 2_000L)
    }
    private fun stopPhoneSensorForwarding() { phoneSensorRunnable?.let { mainHandler.removeCallbacks(it) }; phoneSensorRunnable = null }

    private fun scheduleReconnect() {
        cancelReconnect()
        reconnectRunnable = Runnable { Log.i(TAG, "Reconnecting…"); startScanning() }
            .also { mainHandler.postDelayed(it, 3_000L) }
    }
    private fun cancelReconnect() { reconnectRunnable?.let { mainHandler.removeCallbacks(it) }; reconnectRunnable = null }

    private fun dbg(msg: String) { bleDebugLog = msg; Log.i(TAG, msg) }
}
