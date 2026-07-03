package com.example.bletest.sensors.survivalmodes

import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.example.bletest.sensors.core.BarometerManager
import com.example.bletest.sensors.core.GPSManager
import com.example.bletest.sensors.core.LightSensorManager
import com.example.bletest.sensors.core.MotionManager
import kotlinx.coroutines.*
import java.util.Calendar

enum class EntombmentState(val value: String) {
    Clear("Clear"), Watch("Watch"), Probable("Probable"), Likely("Likely Buried")
}

class EntombmentDetector(
    private val motionManager: MotionManager,
    private val gpsManager: GPSManager,
    private val barometerManager: BarometerManager,
    private val lightSensorManager: LightSensorManager
) {
    var state by mutableStateOf(EntombmentState.Clear)
        private set
    var confidence by mutableStateOf(0.0)
        private set
    var reasons by mutableStateOf(listOf("Collecting sensor data"))
        private set
    var isMonitoring by mutableStateOf(false)
        private set

    private val scope = CoroutineScope(Dispatchers.Main)
    private var evalJob: Job? = null

    fun startMonitoring() {
        if (isMonitoring) return
        isMonitoring = true
        Log.i("Survival", "Entombment detector started")

        evalJob = scope.launch {
            while (isActive) {
                evaluate()
                delay(3000)
            }
        }
    }

    fun stopMonitoring() {
        isMonitoring = false
        evalJob?.cancel()
        Log.i("Survival", "Entombment detector stopped")
    }

    private fun evaluate() {
        var score = 0.0
        val reasonsBuffer = mutableListOf<String>()

        if (lightSensorManager.isDarkEnvironment) {
            score += 0.36
            reasonsBuffer.add(String.format("Low light %.1f lux", lightSensorManager.averageLux))
        }

        if (!lightSensorManager.isProximityNear) {
            score += 0.16
            reasonsBuffer.add("Proximity is far (not pocket-occluded)")
        }

        if (motionManager.isLikelyStationary || motionManager.stillnessScore > 0.72) {
            score += 0.20
            reasonsBuffer.add("Motion profile indicates stillness")
        }

        val verticalSpeed = Math.abs(barometerManager.verticalVelocityMetersPerSecond)
        if (barometerManager.trackingState == "Tracking" && verticalSpeed < 0.06) {
            score += 0.12
            reasonsBuffer.add(String.format("Pressure trend stable (v=%.2fm/s)", verticalSpeed))
        }

        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        if (hour in 10..16 && lightSensorManager.isDarkEnvironment) {
            score += 0.06
            reasonsBuffer.add("Daylight window but sensors remain dark")
        }

        confidence = score.coerceIn(0.0, 0.99)
        reasons = if (reasonsBuffer.isEmpty()) listOf("No entombment indicators active") else reasonsBuffer

        state = when {
            confidence >= 0.74 -> EntombmentState.Likely
            confidence >= 0.54 -> EntombmentState.Probable
            confidence >= 0.34 -> EntombmentState.Watch
            else -> EntombmentState.Clear
        }
    }
}