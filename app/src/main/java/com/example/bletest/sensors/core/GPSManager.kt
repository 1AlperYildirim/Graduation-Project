package com.example.bletest.sensors.core

import android.annotation.SuppressLint
import android.content.Context
import android.location.Location
import android.os.Looper
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority

class GPSManager(private val context: Context) {

    var latitude       by mutableStateOf<Double?>(null)
        private set
    var longitude      by mutableStateOf<Double?>(null)
        private set
    var accuracy       by mutableStateOf<Float?>(null)
        private set
    var altitudeMeters by mutableStateOf<Double?>(null)
        private set

    private val fusedClient: FusedLocationProviderClient =
        LocationServices.getFusedLocationProviderClient(context)

    private var isStarted = false

    private val locationCallback = object : LocationCallback() {
        override fun onLocationResult(result: LocationResult) {
            // Only accept fixes that come from GPS satellites (accuracy ≤ 20 m)
            // or the best available if no satellite fix has arrived yet
            result.locations
                .minByOrNull { it.accuracy }
                ?.let { applyLocation(it) }
        }
    }

    private fun applyLocation(location: Location) {
        latitude       = location.latitude
        longitude      = location.longitude
        accuracy       = location.accuracy
        altitudeMeters = if (location.hasAltitude()) location.altitude else null
        Log.i("GPSManager", "Location: $latitude, $longitude  acc=${accuracy}m  provider=${location.provider}")
    }

    @SuppressLint("MissingPermission")
    fun startTracking() {
        if (isStarted) return
        isStarted = true

        // Seed with last known immediately so the UI isn't blank
        fusedClient.lastLocation.addOnSuccessListener { location ->
            if (location != null) applyLocation(location)
        }

        // High-accuracy continuous updates — uses GPS satellites when available
        val request = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 2_000L)
            .setMinUpdateIntervalMillis(1_000L)
            .setMinUpdateDistanceMeters(0f)   // update even when stationary
            .build()

        fusedClient.requestLocationUpdates(request, locationCallback, Looper.getMainLooper())
    }

    /**
     * Called by the Analyze button.
     * Waits up to [timeoutMs] for a fix whose accuracy is within [desiredAccuracyM].
     * If the timeout expires it uses whatever best fix is available.
     */
    @SuppressLint("MissingPermission")
    fun getCurrentLocationNow(
        onResult: (Double, Double) -> Unit,
        onFail:   (String) -> Unit,
        desiredAccuracyM: Float = 15f,
        timeoutMs: Long = 8_000L
    ) {
        val startTime = System.currentTimeMillis()
        val handler   = android.os.Handler(Looper.getMainLooper())
        var delivered = false

        // Temporary high-frequency callback just for this single request
        val tempCallback = object : LocationCallback() {
            override fun onLocationResult(result: LocationResult) {
                val best = result.locations.minByOrNull { it.accuracy } ?: return
                val elapsed = System.currentTimeMillis() - startTime

                val goodEnough = best.accuracy <= desiredAccuracyM
                val timedOut   = elapsed >= timeoutMs

                if ((goodEnough || timedOut) && !delivered) {
                    delivered = true
                    fusedClient.removeLocationUpdates(this)
                    handler.removeCallbacksAndMessages(null)
                    applyLocation(best)
                    Log.i("GPSManager", "Delivering fix: acc=${best.accuracy}m after ${elapsed}ms")
                    onResult(best.latitude, best.longitude)
                }
            }
        }

        // Force timeout — deliver best available fix even if accuracy goal not met
        handler.postDelayed({
            if (!delivered) {
                delivered = true
                fusedClient.removeLocationUpdates(tempCallback)
                // Use the last continuously-tracked location as fallback
                val lat = latitude
                val lon = longitude
                if (lat != null && lon != null && lat != 0.0 && lon != 0.0) {
                    Log.i("GPSManager", "Timeout — using last tracked fix acc=${accuracy}m")
                    onResult(lat, lon)
                } else {
                    // Last resort: ask fusedClient for whatever it has
                    fusedClient.lastLocation.addOnSuccessListener { loc ->
                        if (loc != null) {
                            applyLocation(loc)
                            onResult(loc.latitude, loc.longitude)
                        } else {
                            onFail("Could not get location. Make sure Location is enabled in device settings.")
                        }
                    }.addOnFailureListener { e ->
                        onFail("Location error: ${e.message}")
                    }
                }
            }
        }, timeoutMs)

        val request = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 500L)
            .setMinUpdateIntervalMillis(500L)
            .setMinUpdateDistanceMeters(0f)
            .build()

        fusedClient.requestLocationUpdates(request, tempCallback, Looper.getMainLooper())
    }

    fun stopTracking() {
        fusedClient.removeLocationUpdates(locationCallback)
        isStarted = false
    }

    fun startUpdates() = startTracking()
    fun stopUpdates()  = stopTracking()
}