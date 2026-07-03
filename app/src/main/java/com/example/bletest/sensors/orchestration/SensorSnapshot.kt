package com.example.bletest.sensors.orchestration

data class SensorSnapshot(
    val timestamp: String,
    val unixMillis: Long,
    val gpsLatitude: Double?,
    val gpsLongitude: Double?,
    val relativeAltitudeMeters: Double,
    val pressureKilopascals: Double,
    val ambientLux: Double,
    val accelerationMagnitudeG: Double,
    val rotationMagnitudeRadPerSec: Double,
    val magneticFieldMicrotesla: Double,
    val harState: String,
    val harLabel: String,
    val entombmentState: String
) {
    val compactSummary: String
        get() = String.format("Entombment %s • Lux %.1f", entombmentState, ambientLux)
}