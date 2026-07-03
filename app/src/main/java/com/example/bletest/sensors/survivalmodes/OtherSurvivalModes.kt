package com.example.bletest.sensors.survivalmodes

import android.content.Context
import android.content.IntentFilter
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.BatteryManager
import android.os.Build
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.*
import kotlin.math.*

// ============================================================================
// InfrasoundMonitor — Barometer high-rate sampling below 20 Hz
// ============================================================================

/**
 * Samples the barometer at maximum rate to detect infrasound pressure waves
 * (distant explosions, structural collapses, volcanic activity).
 * Mirrors iOS CMAltimeter-based implementation.
 *
 * Requires: Sensor.TYPE_PRESSURE
 */
class InfrasoundMonitor(private val context: Context) : SensorEventListener {

    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val pressureSensor = sensorManager.getDefaultSensor(Sensor.TYPE_PRESSURE)

    var isRunning         by mutableStateOf(false)   ; private set
    var statusDetail      by mutableStateOf("Idle")  ; private set
    var infrasoundDetected by mutableStateOf(false)  ; private set
    var maxAmplitudePa    by mutableStateOf(0.0)     ; private set
    var dominantFreqHz    by mutableStateOf(0.0)     ; private set

    // Circular ring buffer — ~10 s at ~25 Hz
    private val BUFFER_SIZE = 256
    private val ringBuffer  = DoubleArray(BUFFER_SIZE)
    private var writeHead   = 0
    private var sampleCount = 0
    private var baselinePressure: Float? = null

    private val scope    = CoroutineScope(Dispatchers.Default + SupervisorJob())
    private var evalJob  : Job? = null

    // Infrasound band: 0.5 – 20 Hz  (barometer cannot resolve faster)
    private val INFRASOUND_LOW_HZ  = 0.5
    private val INFRASOUND_HIGH_HZ = 20.0
    private val DETECTION_THRESHOLD_PA = 0.8  // ~0.8 Pa / 8 dB above ambient noise floor

    fun startMonitoring() {
        if (isRunning) return
        if (pressureSensor == null) { statusDetail = "Barometer unavailable"; return }
        baselinePressure = null
        writeHead        = 0
        sampleCount      = 0
        isRunning        = true
        statusDetail     = "Sampling barometer at max rate"
        // SENSOR_DELAY_FASTEST gives ~25 Hz on typical devices
        sensorManager.registerListener(this, pressureSensor, SensorManager.SENSOR_DELAY_FASTEST)

        evalJob = scope.launch {
            while (isActive) {
                delay(2_000L)
                if (sampleCount >= 32) evaluateSpectrum()
            }
        }
        Log.i(TAG, "Infrasound monitor started")
    }

    fun stopMonitoring() {
        evalJob?.cancel(); evalJob = null
        sensorManager.unregisterListener(this)
        isRunning    = false
        statusDetail = "Idle"
        Log.i(TAG, "Infrasound monitor stopped")
    }

    override fun onSensorChanged(event: SensorEvent?) {
        val p = event?.values?.getOrNull(0) ?: return
        if (baselinePressure == null) { baselinePressure = p; return }
        val deviation = (p - baselinePressure!!).toDouble() * 100.0 // hPa → Pa
        ringBuffer[writeHead % BUFFER_SIZE] = deviation
        writeHead++
        sampleCount++
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}

    private fun evaluateSpectrum() {
        val n      = minOf(sampleCount, BUFFER_SIZE)
        val signal = DoubleArray(n) { ringBuffer[(writeHead - n + it) and (BUFFER_SIZE - 1)] }
        val sampleRateHz = 25.0   // conservative estimate

        // Simple DFT over the infrasound band using Goertzel
        var maxEnergy = 0.0
        var maxFreq   = 0.0
        var freqHz    = INFRASOUND_LOW_HZ
        while (freqHz <= INFRASOUND_HIGH_HZ) {
            val energy = goertzelPower(signal, sampleRateHz, freqHz)
            if (energy > maxEnergy) { maxEnergy = energy; maxFreq = freqHz }
            freqHz += 0.5
        }

        val amplitude = sqrt(maxEnergy)
        CoroutineScope(Dispatchers.Main).launch {
            maxAmplitudePa    = amplitude
            dominantFreqHz    = maxFreq
            infrasoundDetected = amplitude > DETECTION_THRESHOLD_PA
            statusDetail = if (infrasoundDetected)
                String.format("Infrasound %.1f Hz @ %.1f Pa", maxFreq, amplitude)
            else
                String.format("Max %.2f Pa — below threshold", amplitude)
        }
    }

    private fun goertzelPower(samples: DoubleArray, sampleRate: Double, targetHz: Double): Double {
        val omega  = 2.0 * PI * targetHz / sampleRate
        val coeff  = 2.0 * cos(omega)
        var q0 = 0.0; var q1 = 0.0; var q2 = 0.0
        for (s in samples) { q0 = coeff * q1 - q2 + s; q2 = q1; q1 = q0 }
        return q1 * q1 + q2 * q2 - coeff * q1 * q2
    }

    private companion object { const val TAG = "InfrasoundMonitor" }
}

// ============================================================================
// MagneticAnomalyScanner — Ferromagnetic / metal detector
// ============================================================================

/**
 * Continuously measures the Earth's magnetic field vector.
 * Detects sudden spikes indicating ferromagnetic materials (iron, steel).
 * Useful for finding rebar/pipes or locating a dropped Kensai Hub.
 * Mirrors iOS CMMotionManager magnetometer implementation.
 */
class MagneticAnomalyScanner(private val context: Context) : SensorEventListener {

    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val magSensor = sensorManager.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD)

    var isScanning         by mutableStateOf(false)  ; private set
    var anomalyDetected    by mutableStateOf(false)  ; private set
    var currentFieldMicrotesla by mutableStateOf(0.0); private set
    var anomalyDeltaMicrotesla by mutableStateOf(0.0); private set
    var statusDetail       by mutableStateOf("Idle") ; private set

    // Earth's field ≈ 25–65 µT; spikes > THRESHOLD indicate nearby ferromagnetic material
    private val ANOMALY_THRESHOLD_UT = 15.0
    private val CALIBRATION_SAMPLES  = 60
    private val calibrationValues    = mutableListOf<Double>()
    private var backgroundField: Double? = null

    fun startScanning() {
        if (isScanning) return
        if (magSensor == null) { statusDetail = "Magnetometer unavailable"; return }
        calibrationValues.clear()
        backgroundField = null
        isScanning   = true
        statusDetail = "Calibrating baseline field…"
        sensorManager.registerListener(this, magSensor, SensorManager.SENSOR_DELAY_NORMAL)
        Log.i(TAG, "Magnetic anomaly scanner started")
    }

    fun stopScanning() {
        sensorManager.unregisterListener(this)
        isScanning    = false
        anomalyDetected = false
        statusDetail  = "Idle"
        Log.i(TAG, "Magnetic anomaly scanner stopped")
    }

    override fun onSensorChanged(event: SensorEvent?) {
        val v = event?.values ?: return
        val magnitude = sqrt((v[0] * v[0] + v[1] * v[1] + v[2] * v[2]).toDouble())
        currentFieldMicrotesla = magnitude

        if (backgroundField == null) {
            calibrationValues.add(magnitude)
            if (calibrationValues.size >= CALIBRATION_SAMPLES) {
                backgroundField = calibrationValues.average()
                statusDetail    = String.format("Background: %.1f µT — scanning", backgroundField!!)
                Log.i(TAG, "Baseline field: %.1f µT".format(backgroundField!!))
            }
            return
        }

        val delta = abs(magnitude - backgroundField!!)
        anomalyDeltaMicrotesla = delta
        anomalyDetected = delta > ANOMALY_THRESHOLD_UT
        if (anomalyDetected) {
            statusDetail = String.format("ANOMALY +%.1f µT — metal nearby!", delta)
            Log.i(TAG, "Magnetic anomaly: +%.1f µT".format(delta))
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
    private companion object { const val TAG = "MagneticAnomalyScanner" }
}

// ============================================================================
// PanicGripAnalyzer — 8-12 Hz hand-tremor biometric stress detector
// ============================================================================

/**
 * Analyzes physiological hand micro-tremors:
 *   • 8–12 Hz (physiological tremor) = stress / fear
 *   • High amplitude irregular = active flight
 *   • Sudden stillness after motion = freeze response
 * Mirrors iOS CMMotionManager tremor analysis.
 */
class PanicGripAnalyzer(private val context: Context) : SensorEventListener {

    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val accelSensor   = sensorManager.getDefaultSensor(Sensor.TYPE_LINEAR_ACCELERATION)

    var isAnalyzing      by mutableStateOf(false)        ; private set
    var stressState      by mutableStateOf(StressState.Calm); private set
    var tremorFreqHz     by mutableStateOf(0.0)          ; private set
    var tremorAmplitude  by mutableStateOf(0.0)          ; private set
    var statusDetail     by mutableStateOf("Idle")       ; private set

    enum class StressState { Calm, Stressed, ActiveFlight, FreezeResponse }

    private val SAMPLE_RATE_HZ = 100
    private val BUFFER_SIZE    = 256
    private val ringX = DoubleArray(BUFFER_SIZE)
    private val ringY = DoubleArray(BUFFER_SIZE)
    private val ringZ = DoubleArray(BUFFER_SIZE)
    private var head  = 0
    private var count = 0

    private val scope  = CoroutineScope(Dispatchers.Default + SupervisorJob())
    private var evalJob: Job? = null

    fun startAnalyzing() {
        if (isAnalyzing) return
        if (accelSensor == null) { statusDetail = "Accelerometer unavailable"; return }
        head = 0; count = 0
        isAnalyzing  = true
        statusDetail = "Analyzing hand tremor…"
        sensorManager.registerListener(this, accelSensor, 1_000_000 / SAMPLE_RATE_HZ)

        evalJob = scope.launch {
            while (isActive) {
                delay(1_500L)
                if (count >= BUFFER_SIZE / 2) evaluateTremor()
            }
        }
        Log.i(TAG, "Panic grip analyzer started")
    }

    fun stopAnalyzing() {
        evalJob?.cancel(); evalJob = null
        sensorManager.unregisterListener(this)
        isAnalyzing  = false
        stressState  = StressState.Calm
        statusDetail = "Idle"
        Log.i(TAG, "Panic grip analyzer stopped")
    }

    override fun onSensorChanged(event: SensorEvent?) {
        val v = event?.values ?: return
        ringX[head % BUFFER_SIZE] = v[0].toDouble()
        ringY[head % BUFFER_SIZE] = v[1].toDouble()
        ringZ[head % BUFFER_SIZE] = v[2].toDouble()
        head++; count++
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}

    private fun evaluateTremor() {
        val n   = minOf(count, BUFFER_SIZE)
        val mag = DoubleArray(n) {
            val i = (head - n + it) and (BUFFER_SIZE - 1)
            sqrt(ringX[i] * ringX[i] + ringY[i] * ringY[i] + ringZ[i] * ringZ[i])
        }

        val meanMag = mag.average()
        val centered = DoubleArray(n) { mag[it] - meanMag }

        // Search for dominant frequency in 8-12 Hz physiological tremor band
        var maxEnergy = 0.0; var maxFreq = 0.0
        var f = 7.0
        while (f <= 15.0) {
            val energy = goertzelPower(centered, SAMPLE_RATE_HZ.toDouble(), f)
            if (energy > maxEnergy) { maxEnergy = energy; maxFreq = f }
            f += 0.5
        }
        val amplitude = sqrt(maxEnergy / n)
        val highMotion = meanMag > 3.0   // m/s² — active running

        val state = when {
            highMotion && meanMag > 8.0                     -> StressState.ActiveFlight
            maxFreq in 7.5..12.5 && amplitude > 0.12       -> StressState.Stressed
            meanMag < 0.05 && count > BUFFER_SIZE           -> StressState.FreezeResponse
            else                                             -> StressState.Calm
        }

        CoroutineScope(Dispatchers.Main).launch {
            tremorFreqHz    = maxFreq
            tremorAmplitude = amplitude
            stressState     = state
            statusDetail = when (state) {
                StressState.Stressed      -> String.format("Physiological tremor %.1f Hz → stress detected", maxFreq)
                StressState.ActiveFlight  -> "High-amplitude irregular → active flight"
                StressState.FreezeResponse-> "Sudden stillness → freeze response"
                StressState.Calm          -> String.format("Calm (%.2f g @ %.1f Hz)", amplitude, maxFreq)
            }
        }
    }

    private fun goertzelPower(s: DoubleArray, rate: Double, hz: Double): Double {
        val omega = 2.0 * PI * hz / rate; val coeff = 2.0 * cos(omega)
        var q0 = 0.0; var q1 = 0.0; var q2 = 0.0
        for (x in s) { q0 = coeff * q1 - q2 + x; q2 = q1; q1 = q0 }
        return q1 * q1 + q2 * q2 - coeff * q1 * q2
    }

    private companion object { const val TAG = "PanicGripAnalyzer" }
}

// ============================================================================
// RemotePPGManager — Camera-based heart-rate / breathing estimation
// ============================================================================

/**
 * Remote photoplethysmography (rPPG) using the rear camera + flash.
 * Finger-over-camera mode: detects blood volume pulses → heart rate / HRV.
 * Mirrors iOS AVFoundation / Vision rPPG logic.
 *
 * Requires: CAMERA permission
 */
class RemotePPGManager(private val context: Context) {

    var isRunning       by mutableStateOf(false)  ; private set
    var statusDetail    by mutableStateOf("Idle") ; private set
    var heartRateBPM    by mutableStateOf(0.0)    ; private set
    var confidence      by mutableStateOf(0.0)    ; private set
    var lifeSignDetected by mutableStateOf(false) ; private set

    // Uses CameraX ImageAnalysis — we set up a simple frame-grab loop
    // Full CameraX setup requires a LifecycleOwner; here we expose the
    // analysis callback so the owning Activity can bind it to CameraX.
    private val SAMPLE_WINDOW = 300   // ~10 s at ~30 fps
    private val frameRingBuffer = DoubleArray(SAMPLE_WINDOW)
    private var frameHead = 0
    private var frameCount = 0

    private val scope    = CoroutineScope(Dispatchers.Default + SupervisorJob())
    private var evalJob  : Job? = null

    fun startMonitoring() {
        if (isRunning) return
        frameHead = 0; frameCount = 0
        isRunning    = true
        statusDetail = "Place finger over rear camera — keep still"
        Log.i(TAG, "rPPG monitor started")

        evalJob = scope.launch {
            while (isActive) {
                delay(2_000L)
                if (frameCount >= 60) analyzeRPPG()
            }
        }
    }

    fun stopMonitoring() {
        evalJob?.cancel(); evalJob = null
        isRunning    = false
        statusDetail = "Idle"
        Log.i(TAG, "rPPG monitor stopped")
    }

    /**
     * Feed each camera frame's mean red-channel intensity here.
     * Called from CameraX ImageAnalysis analyzer (bind in Activity/Fragment).
     */
    fun submitFrame(meanRedIntensity: Double) {
        frameRingBuffer[frameHead % SAMPLE_WINDOW] = meanRedIntensity
        frameHead++; frameCount++
    }

    private fun analyzeRPPG() {
        val n       = minOf(frameCount, SAMPLE_WINDOW)
        val signal  = DoubleArray(n) { frameRingBuffer[(frameHead - n + it) % SAMPLE_WINDOW] }
        val mean    = signal.average()
        val centered= DoubleArray(n) { signal[it] - mean }

        // Search 0.7–3.3 Hz → 42–200 BPM at ~30 fps
        val sampleRate = 30.0
        var maxEnergy = 0.0; var maxFreq = 0.7
        var f = 0.7
        while (f <= 3.3) {
            val e = goertzelPower(centered, sampleRate, f)
            if (e > maxEnergy) { maxEnergy = e; maxFreq = f }
            f += 0.02
        }

        val snr        = maxEnergy / (centered.sumOf { it * it } / n + 1e-9)
        val bpm        = maxFreq * 60.0
        val conf       = min(1.0, max(0.0, (snr - 1.0) / 9.0))
        val lifeSign   = conf >= 0.35 && bpm in 42.0..200.0

        CoroutineScope(Dispatchers.Main).launch {
            heartRateBPM     = bpm
            confidence       = conf
            lifeSignDetected = lifeSign
            statusDetail = if (lifeSign)
                String.format("Heart rate: %.0f BPM (conf %.0f%%)", bpm, conf * 100)
            else
                "Waiting for clear pulsatile signal…"
        }
    }

    private fun goertzelPower(s: DoubleArray, rate: Double, hz: Double): Double {
        val omega = 2.0 * PI * hz / rate; val coeff = 2.0 * cos(omega)
        var q0 = 0.0; var q1 = 0.0; var q2 = 0.0
        for (x in s) { q0 = coeff * q1 - q2 + x; q2 = q1; q1 = q0 }
        return q1 * q1 + q2 * q2 - coeff * q1 * q2
    }

    private companion object { const val TAG = "RemotePPGManager" }
}

// ============================================================================
// SeismicMorseCodeManager — Haptic + Accelerometer Morse transceiver
// ============================================================================

/**
 * Seismic Morse code transceiver through walls/rubble.
 * TX: Vibrator taps SOS on solid surface.
 * RX: Accelerometer at 100 Hz listens for rhythmic taps.
 * Mirrors iOS CHHapticEngine + CMMotionManager implementation.
 */
class SeismicMorseCodeManager(private val context: Context) : SensorEventListener {

    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val accelSensor   = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    private val vibrator      = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as android.os.VibratorManager).defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        context.getSystemService(Context.VIBRATOR_SERVICE) as android.os.Vibrator
    }

    var isTransmitting  by mutableStateOf(false)  ; private set
    var isListening     by mutableStateOf(false)  ; private set
    var statusDetail    by mutableStateOf("Idle") ; private set
    var detectedPattern by mutableStateOf<String?>(null); private set

    private val scope = CoroutineScope(Dispatchers.Default + SupervisorJob())
    private var txJob : Job? = null

    // RX ring buffer
    private val RX_BUFFER = 512
    private val rxMag = DoubleArray(RX_BUFFER)
    private var rxHead = 0; private var rxCount = 0
    private var evalJob: Job? = null

    // Morse timing (ms)
    private val DOT  = 150L; private val DASH = 450L
    private val GAP  = 150L; private val LGAP = 450L; private val WGAP = 1050L

    // -----------------------------------------------------------------------
    // TX
    // -----------------------------------------------------------------------

    /** Tap out SOS in Morse code repeatedly until [stopTransmitting] */
    fun startTransmitting() {
        if (isTransmitting) return
        isTransmitting = true; statusDetail = "Transmitting SOS…"
        txJob = scope.launch {
            while (isActive) {
                tapS(); delay(LGAP); tapO(); delay(LGAP); tapS(); delay(WGAP)
            }
        }
        Log.i(TAG, "Seismic TX started")
    }

    fun stopTransmitting() {
        txJob?.cancel(); txJob = null
        isTransmitting = false; statusDetail = "Idle"
        Log.i(TAG, "Seismic TX stopped")
    }

    private suspend fun tapS() { dot(); delay(GAP); dot(); delay(GAP); dot() }
    private suspend fun tapO() { dash(); delay(GAP); dash(); delay(GAP); dash() }

    private suspend fun dot()  { vibrate(DOT);  delay(GAP) }
    private suspend fun dash() { vibrate(DASH); delay(GAP) }

    private fun vibrate(ms: Long) {
        if (!vibrator.hasVibrator()) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            vibrator.vibrate(android.os.VibrationEffect.createOneShot(ms, android.os.VibrationEffect.DEFAULT_AMPLITUDE))
        } else {
            @Suppress("DEPRECATION")
            vibrator.vibrate(ms)
        }
    }

    // -----------------------------------------------------------------------
    // RX
    // -----------------------------------------------------------------------

    fun startListening() {
        if (isListening) return
        if (accelSensor == null) { statusDetail = "Accelerometer unavailable"; return }
        rxHead = 0; rxCount = 0
        isListening  = true
        statusDetail = "Listening for seismic taps…"
        sensorManager.registerListener(this, accelSensor, 10_000) // ~100 Hz

        evalJob = scope.launch {
            while (isActive) {
                delay(2_000L)
                if (rxCount >= 50) detectTaps()
            }
        }
        Log.i(TAG, "Seismic RX started")
    }

    fun stopListening() {
        evalJob?.cancel(); evalJob = null
        sensorManager.unregisterListener(this)
        isListening  = false
        statusDetail = "Idle"
        Log.i(TAG, "Seismic RX stopped")
    }

    override fun onSensorChanged(event: SensorEvent?) {
        val v = event?.values ?: return
        val mag = sqrt((v[0] * v[0] + v[1] * v[1] + v[2] * v[2]).toDouble())
        rxMag[rxHead % RX_BUFFER] = mag
        rxHead++; rxCount++
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}

    private fun detectTaps() {
        val n   = minOf(rxCount, RX_BUFFER)
        val sig = DoubleArray(n) { rxMag[(rxHead - n + it) and (RX_BUFFER - 1)] }
        val mean = sig.average()
        val std  = sqrt(sig.sumOf { (it - mean) * (it - mean) } / n)
        val threshold = mean + 2.5 * std

        // Count transient peaks above threshold
        var peakCount = 0
        var prevAbove = false
        for (v in sig) {
            val above = v > threshold
            if (above && !prevAbove) peakCount++
            prevAbove = above
        }

        if (peakCount in 3..12) {
            CoroutineScope(Dispatchers.Main).launch {
                detectedPattern = "$peakCount taps detected"
                statusDetail    = "Seismic tap pattern: $peakCount taps"
            }
            Log.i(TAG, "Seismic taps: $peakCount")
        }
    }

    private companion object { const val TAG = "SeismicMorseCode" }
}

// ============================================================================
// ThermalHazardProxy — BatteryManager thermal state vs CPU load heuristic
// ============================================================================

/**
 * Monitors device thermal throttling state vs CPU load.
 * Logic: CPU load < 10 % AND thermal = CRITICAL → ambient temp >> safe limits.
 * Infers approach toward fire or high-heat zone.
 * Mirrors iOS ProcessInfo.thermalState logic.
 */
class ThermalHazardProxy(private val context: Context) {

    var isMonitoring    by mutableStateOf(false)         ; private set
    var thermalState    by mutableStateOf(ThermalLevel.Normal); private set
    var heatWarning     by mutableStateOf(false)         ; private set
    var statusDetail    by mutableStateOf("Idle")        ; private set

    enum class ThermalLevel { Normal, Fair, Serious, Critical }

    private val scope   = CoroutineScope(Dispatchers.Default + SupervisorJob())
    private var evalJob : Job? = null

    private val batteryManager = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager

    fun startMonitoring() {
        if (isMonitoring) return
        isMonitoring = true; statusDetail = "Monitoring thermal state…"
        evalJob = scope.launch {
            while (isActive) {
                evaluate()
                delay(5_000L)
            }
        }
        Log.i(TAG, "Thermal hazard proxy started")
    }

    fun stopMonitoring() {
        evalJob?.cancel(); evalJob = null
        isMonitoring = false; heatWarning = false; statusDetail = "Idle"
        Log.i(TAG, "Thermal hazard proxy stopped")
    }

    private fun evaluate() {
        // Thermal status via PowerManager (API 29+) or battery intent fallback
        val level: ThermalLevel = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val pm = context.getSystemService(Context.POWER_SERVICE) as android.os.PowerManager
            when (pm.currentThermalStatus) {
                android.os.PowerManager.THERMAL_STATUS_NONE,
                android.os.PowerManager.THERMAL_STATUS_LIGHT  -> ThermalLevel.Normal
                android.os.PowerManager.THERMAL_STATUS_MODERATE -> ThermalLevel.Fair
                android.os.PowerManager.THERMAL_STATUS_SEVERE,
                android.os.PowerManager.THERMAL_STATUS_CRITICAL -> ThermalLevel.Serious
                android.os.PowerManager.THERMAL_STATUS_EMERGENCY,
                android.os.PowerManager.THERMAL_STATUS_SHUTDOWN  -> ThermalLevel.Critical
                else -> ThermalLevel.Normal
            }
        } else {
            // Fallback: infer from battery temperature
            val intent = context.registerReceiver(null, IntentFilter(android.content.Intent.ACTION_BATTERY_CHANGED))
            val temp   = intent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 250)?.div(10f) ?: 25f
            when {
                temp < 38f -> ThermalLevel.Normal
                temp < 44f -> ThermalLevel.Fair
                temp < 50f -> ThermalLevel.Serious
                else       -> ThermalLevel.Critical
            }
        }

        // CPU load heuristic via /proc/stat (available without root on API 24+)
        val cpuLoad = readCpuLoad()

        val warning = (level == ThermalLevel.Critical || level == ThermalLevel.Serious) && cpuLoad < 0.10

        CoroutineScope(Dispatchers.Main).launch {
            thermalState = level
            heatWarning  = warning
            statusDetail = if (warning)
                "⚠ HEAT WARNING — thermal=$level CPU=${(cpuLoad*100).toInt()}%"
            else
                "Thermal: $level  CPU: ${(cpuLoad*100).toInt()}%"
        }
        if (warning) Log.w(TAG, "Heat warning! thermal=$level cpu=${(cpuLoad*100).toInt()}%")
    }

    private fun readCpuLoad(): Double {
        return try {
            val lines1 = java.io.File("/proc/stat").readLines()
            val tokens1 = lines1[0].trim().split("\\s+".toRegex())
            val total1  = tokens1.drop(1).map { it.toLongOrNull() ?: 0L }.sum()
            val idle1   = tokens1.getOrNull(4)?.toLongOrNull() ?: 0L
            Thread.sleep(200)
            val lines2  = java.io.File("/proc/stat").readLines()
            val tokens2 = lines2[0].trim().split("\\s+".toRegex())
            val total2  = tokens2.drop(1).map { it.toLongOrNull() ?: 0L }.sum()
            val idle2   = tokens2.getOrNull(4)?.toLongOrNull() ?: 0L
            val dTotal  = (total2 - total1).toDouble()
            val dIdle   = (idle2  - idle1 ).toDouble()
            if (dTotal <= 0) 0.0 else 1.0 - (dIdle / dTotal)
        } catch (_: Exception) { 0.05 }
    }

    private companion object { const val TAG = "ThermalHazardProxy" }
}

// ============================================================================
// WiFiPassiveSensing — RSSI fluctuation human-presence detector
// ============================================================================

/**
 * Monitors Wi-Fi RSSI perturbations to detect nearby human movement.
 * Human bodies absorb/reflect RF; movement disturbs the RSSI field.
 * Mirrors iOS Network.framework WiFiPassiveSensing logic.
 *
 * Requires: ACCESS_WIFI_STATE, ACCESS_FINE_LOCATION
 */
class WiFiPassiveSensing(private val context: Context) {

    private val wifiManager =
        context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? android.net.wifi.WifiManager

    var isMonitoring      by mutableStateOf(false)   ; private set
    var humanPresence     by mutableStateOf(false)   ; private set
    var rssiVariancePct   by mutableStateOf(0.0)     ; private set
    var statusDetail      by mutableStateOf("Idle")  ; private set

    private val RSSI_HISTORY = 30
    private val rssiHistory  = ArrayDeque<Int>(RSSI_HISTORY)

    // Variance threshold: >4 dBm² fluctuation suggests human RF shadowing
    private val PRESENCE_VARIANCE_DBM2 = 4.0

    private val scope  = CoroutineScope(Dispatchers.Default + SupervisorJob())
    private var job    : Job? = null

    fun startMonitoring() {
        if (isMonitoring) return
        if (wifiManager == null) { statusDetail = "Wi-Fi not available"; return }
        rssiHistory.clear()
        isMonitoring = true
        statusDetail = "Sampling Wi-Fi RSSI…"
        job = scope.launch {
            while (isActive) {
                @Suppress("DEPRECATION")
                val rssi = wifiManager.connectionInfo?.rssi ?: -100
                rssiHistory.addLast(rssi)
                if (rssiHistory.size > RSSI_HISTORY) rssiHistory.removeFirst()
                if (rssiHistory.size >= 10) analyze()
                delay(500L)
            }
        }
        Log.i(TAG, "Wi-Fi passive sensing started")
    }

    fun stopMonitoring() {
        job?.cancel(); job = null
        isMonitoring = false; humanPresence = false; statusDetail = "Idle"
        Log.i(TAG, "Wi-Fi passive sensing stopped")
    }

    private fun analyze() {
        val values = rssiToDoubleArray(rssiHistory)
        val mean   = values.average()
        val variance = values.sumOf { v -> (v - mean) * (v - mean) } / values.size
        val presence = variance > PRESENCE_VARIANCE_DBM2
        CoroutineScope(Dispatchers.Main).launch {
            rssiVariancePct = variance
            humanPresence   = presence
            statusDetail = if (presence)
                String.format("Human presence detected (var=%.1f dBm²)", variance)
            else
                String.format("No motion (var=%.1f dBm²)", variance)
        }
    }

    private fun rssiToDoubleArray(list: ArrayDeque<Int>) = DoubleArray(list.size) { i -> list.elementAt(i).toDouble() }
    private companion object { const val TAG = "WiFiPassiveSensing" }
}