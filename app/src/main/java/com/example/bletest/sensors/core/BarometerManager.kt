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
import kotlin.math.abs

class BarometerManager(context: Context) : SensorEventListener {
    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val pressureSensor = sensorManager.getDefaultSensor(Sensor.TYPE_PRESSURE)

    var trackingState by mutableStateOf("Idle")
    var isTracking by mutableStateOf(false)
    var relativeAltitudeMeters by mutableStateOf(0.0)
    var pressureKilopascals by mutableStateOf(0.0)
    var verticalVelocityMetersPerSecond by mutableStateOf(0.0)
    var floorDelta by mutableStateOf(0)
    var lastUpdatedAt by mutableStateOf<Long?>(null)

    var metersPerFloor by mutableStateOf(3.0)
    private var basePressure: Float? = null
    private var lastTime: Long = 0
    private var lastAltitude: Double = 0.0

    fun startTracking() {
        if (pressureSensor == null) {
            trackingState = "Unavailable"
            Log.e("Sensors", "Barometer unavailable on device")
            return
        }
        isTracking = true
        trackingState = "Tracking"
        basePressure = null
        sensorManager.registerListener(this, pressureSensor, SensorManager.SENSOR_DELAY_UI)
        Log.i("Sensors", "Barometer tracking started")
    }

    fun stopTracking() {
        isTracking = false
        trackingState = "Idle"
        sensorManager.unregisterListener(this)
        Log.i("Sensors", "Barometer tracking stopped")
    }

    override fun onSensorChanged(event: SensorEvent?) {
        if (event?.sensor?.type == Sensor.TYPE_PRESSURE) {
            val pressure = event.values[0] // hPa (mbar)
            val kpa = pressure / 10.0

            if (basePressure == null) basePressure = pressure

            // Standart atmosfer formülü ile yükseklik hesabı
            val altitude = SensorManager.getAltitude(basePressure!!, pressure).toDouble()
            val now = System.currentTimeMillis()

            var velocity = 0.0
            if (lastTime > 0) {
                val dt = (now - lastTime) / 1000.0
                if (dt > 0) velocity = (altitude - lastAltitude) / dt
            }

            val newFloor = Math.round(altitude / Math.max(0.1, metersPerFloor)).toInt()

            val altChanged = abs(relativeAltitudeMeters - altitude) > 0.01
            val pressChanged = abs(pressureKilopascals - kpa) > 0.001

            if (altChanged || pressChanged) {
                relativeAltitudeMeters = altitude
                pressureKilopascals = kpa
                floorDelta = newFloor
                verticalVelocityMetersPerSecond = velocity
                lastUpdatedAt = now
            }

            lastAltitude = altitude
            lastTime = now
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
}