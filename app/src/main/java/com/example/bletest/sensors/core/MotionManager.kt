package com.example.bletest.sensors.core

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlin.math.sqrt

class MotionManager(context: Context) : SensorEventListener {
    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val accelSensor = sensorManager.getDefaultSensor(Sensor.TYPE_LINEAR_ACCELERATION)
    private val gyroSensor = sensorManager.getDefaultSensor(Sensor.TYPE_GYROSCOPE)
    private val magSensor = sensorManager.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD)

    var harStatus by mutableStateOf("Idle")
    var harStatusDetail by mutableStateOf("Idle")
    var lastPredictionLabel by mutableStateOf("—")
    var lastPredictionScore by mutableStateOf(0f)
    var lastPredictionUpdatedAt by mutableStateOf<Long?>(null)

    var isUserCalibrated by mutableStateOf(false)
    var accelerationMagnitudeG by mutableStateOf(0.0)
    var rotationMagnitudeRadPerSec by mutableStateOf(0.0)
    var magneticFieldMicrotesla by mutableStateOf(0.0)
    var stillnessScore by mutableStateOf(0.0)
    var isLikelyStationary by mutableStateOf(false)

    private var sampleCount = 0

    fun startHAR() {
        if (accelSensor == null) {
            harStatus = "Unavailable"
            harStatusDetail = "Device motion unavailable"
            return
        }

        harStatus = "Active"
        harStatusDetail = "Streaming at 50 Hz"

        accelSensor?.let { sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME) }
        gyroSensor?.let { sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME) }
        magSensor?.let { sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_NORMAL) }

        Log.i("Sensors", "HAR motion updates started")
    }

    fun stopHAR() {
        harStatus = "Idle"
        harStatusDetail = "Stopped"
        sensorManager.unregisterListener(this)
        Log.i("Sensors", "HAR motion updates stopped")
    }

    override fun onSensorChanged(event: SensorEvent?) {
        when (event?.sensor?.type) {
            Sensor.TYPE_LINEAR_ACCELERATION -> {
                val x = event.values[0].toDouble()
                val y = event.values[1].toDouble()
                val z = event.values[2].toDouble()
                val magnitude = sqrt(x*x + y*y + z*z) / 9.81

                sampleCount++
                if (sampleCount % 10 == 0) {
                    updateRawMotionMetrics(magnitude, rotationMagnitudeRadPerSec, magneticFieldMicrotesla)
                }
            }
            Sensor.TYPE_GYROSCOPE -> {
                val x = event.values[0].toDouble()
                val y = event.values[1].toDouble()
                val z = event.values[2].toDouble()
                rotationMagnitudeRadPerSec = sqrt(x*x + y*y + z*z)
            }
            Sensor.TYPE_MAGNETIC_FIELD -> {
                val x = event.values[0].toDouble()
                val y = event.values[1].toDouble()
                val z = event.values[2].toDouble()
                magneticFieldMicrotesla = sqrt(x*x + y*y + z*z)
            }
        }
    }

    private fun updateRawMotionMetrics(accelMag: Double, gyroMag: Double, magMag: Double) {
        val accelNormalized = Math.min(1.0, accelMag / 0.12)
        val gyroNormalized = Math.min(1.0, gyroMag / 0.8)
        val stillness = Math.max(0.0, 1.0 - ((accelNormalized * 0.55) + (gyroNormalized * 0.45)))
        val stationary = accelMag < 0.045 && gyroMag < 0.22

        accelerationMagnitudeG = accelMag
        stillnessScore = stillness
        isLikelyStationary = stationary || stillness > 0.72
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
}