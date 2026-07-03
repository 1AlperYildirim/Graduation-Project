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

class LightSensorManager(context: Context) : SensorEventListener {
    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val lightSensor = sensorManager.getDefaultSensor(Sensor.TYPE_LIGHT)
    private val proximitySensor = sensorManager.getDefaultSensor(Sensor.TYPE_PROXIMITY)

    var isMonitoring by mutableStateOf(false)
    var averageLux by mutableStateOf(0.0)
    var isDarkEnvironment by mutableStateOf(false)
    var isProximityNear by mutableStateOf(false)
    var lightSource = "Hardware Sensor"

    var darknessLuxThreshold by mutableStateOf(14.0)

    fun startMonitoring() {
        isMonitoring = true
        lightSensor?.let { sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_NORMAL) }
        proximitySensor?.let { sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_NORMAL) }
        Log.i("Sensors", "Light/proximity monitoring started")
    }

    fun stopMonitoring() {
        isMonitoring = false
        sensorManager.unregisterListener(this)
        Log.i("Sensors", "Light/proximity monitoring stopped")
    }

    override fun onSensorChanged(event: SensorEvent?) {
        when (event?.sensor?.type) {
            Sensor.TYPE_LIGHT -> {
                val lux = event.values[0].toDouble()
                averageLux = lux
                isDarkEnvironment = lux <= darknessLuxThreshold
            }
            Sensor.TYPE_PROXIMITY -> {
                val distance = event.values[0]
                isProximityNear = distance < (proximitySensor?.maximumRange ?: 5f)
            }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
}