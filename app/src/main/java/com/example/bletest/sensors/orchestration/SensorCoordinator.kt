package com.example.bletest.sensors.orchestration

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.example.bletest.sensors.core.BarometerManager
import com.example.bletest.sensors.core.GPSManager
import com.example.bletest.sensors.core.LightSensorManager
import com.example.bletest.sensors.core.MotionManager
import com.example.bletest.sensors.survivalmodes.EntombmentDetector
import kotlinx.coroutines.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class SensorCoordinator(
    private val motionManager: MotionManager,
    private val gpsManager: GPSManager,
    private val barometerManager: BarometerManager,
    private val lightSensorManager: LightSensorManager,
    private val entombmentDetector: EntombmentDetector,
    private val recorder: SensorRecorder
) {
    var isSessionRunning by mutableStateOf(false)
        private set
    var isRecording by mutableStateOf(false)
        private set
    var statusDetail by mutableStateOf("Idle")
        private set
    var sampleCount by mutableIntStateOf(0)
        private set
    var latestSnapshot by mutableStateOf<SensorSnapshot?>(null)
        private set

    private var sessionLabel = "idle"
    private var snapshotJob: Job? = null
    private val scope = CoroutineScope(Dispatchers.Main)
    private val dateFormat = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US)

    private fun startCoreSensors() {
        motionManager.startHAR()
        gpsManager.startTracking()
        barometerManager.startTracking()
        lightSensorManager.startMonitoring()
        entombmentDetector.startMonitoring()
    }

    private fun stopCoreSensors() {
        motionManager.stopHAR()
        gpsManager.stopTracking()
        barometerManager.stopTracking()
        lightSensorManager.stopMonitoring()
        entombmentDetector.stopMonitoring()
    }

    fun startSession(label: String = "android-lab", recording: Boolean = true) {
        if (isSessionRunning) return
        startCoreSensors()

        isSessionRunning = true
        isRecording = recording
        sessionLabel = label
        sampleCount = 0
        statusDetail = if (recording) "Session running and recording" else "Session running"

        if (recording) recorder.startSession(label)

        snapshotJob = scope.launch {
            while (isActive) {
                captureSnapshot()
                delay(3000) // Swift'teki Timer.publish(every: 3.0) karşılığı
            }
        }
    }

    fun stopSession(stopSensors: Boolean = false) {
        if (!isSessionRunning) return

        snapshotJob?.cancel()
        snapshotJob = null

        if (isRecording) recorder.stopSession(sessionLabel, sampleCount)
        if (stopSensors) stopCoreSensors()

        isSessionRunning = false
        isRecording = false
        statusDetail = "Session stopped ($sampleCount samples)"
    }

    private fun captureSnapshot() {
        val snapshot = SensorSnapshot(
            timestamp = dateFormat.format(Date()),
            unixMillis = System.currentTimeMillis(),
            gpsLatitude = gpsManager.latitude,
            gpsLongitude = gpsManager.longitude,
            relativeAltitudeMeters = barometerManager.relativeAltitudeMeters,
            pressureKilopascals = barometerManager.pressureKilopascals,
            ambientLux = lightSensorManager.averageLux,
            accelerationMagnitudeG = motionManager.accelerationMagnitudeG,
            rotationMagnitudeRadPerSec = motionManager.rotationMagnitudeRadPerSec,
            magneticFieldMicrotesla = motionManager.magneticFieldMicrotesla,
            harState = motionManager.harStatus,
            harLabel = motionManager.lastPredictionLabel,
            entombmentState = entombmentDetector.state.name
        )

        latestSnapshot = snapshot
        sampleCount++
        statusDetail = snapshot.compactSummary

        if (isRecording) recorder.append(snapshot)
    }
}