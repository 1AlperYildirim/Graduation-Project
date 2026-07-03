package com.example.bletest.core.permissions

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.ComponentActivity
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat

/**
 * Centralised runtime-permission handler.
 *
 * Usage in MainActivity (see MainActivity.kt patch):
 *   val permissionManager = PermissionManager(this)
 *   permissionManager.requestAll()
 */
class PermissionManager(private val activity: ComponentActivity) {

    // Every dangerous permission your app needs
    private val requiredPermissions: Array<String> = buildList {
        // Location — always needed
        add(Manifest.permission.ACCESS_FINE_LOCATION)
        add(Manifest.permission.ACCESS_COARSE_LOCATION)

        // Bluetooth — split into old (≤S) and new (S+) APIs
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            add(Manifest.permission.BLUETOOTH_SCAN)
            add(Manifest.permission.BLUETOOTH_CONNECT)
        } else {
            @Suppress("DEPRECATION")
            add(Manifest.permission.BLUETOOTH)
            @Suppress("DEPRECATION")
            add(Manifest.permission.BLUETOOTH_ADMIN)
        }

        // Microphone
        add(Manifest.permission.RECORD_AUDIO)
    }.toTypedArray()

    private lateinit var launcher: ActivityResultLauncher<Array<String>>

    /**
     * Call this ONCE inside Activity.onCreate(), BEFORE setContent {}.
     * It registers the permission result callback.
     */
    fun register() {
        launcher = activity.registerForActivityResult(
            ActivityResultContracts.RequestMultiplePermissions()
        ) { results ->
            val denied = results.filterValues { !it }.keys
            if (denied.isNotEmpty()) {
                // Permissions were denied. The app degrades gracefully:
                // GPS will return null, BLE won't scan, etc.
                // You can show a Snackbar/Dialog here if you want.
                android.util.Log.w(
                    "PermissionManager",
                    "Denied: ${denied.joinToString()}"
                )
            } else {
                android.util.Log.i("PermissionManager", "All permissions granted.")
            }
        }
    }

    /**
     * Call this after register() — requests every permission that is not
     * already granted. Safe to call multiple times; already-granted ones
     * are skipped automatically by the OS.
     */
    fun requestAll() {
        val missing = requiredPermissions.filter { perm ->
            ContextCompat.checkSelfPermission(activity, perm) != PackageManager.PERMISSION_GRANTED
        }
        if (missing.isNotEmpty()) {
            launcher.launch(missing.toTypedArray())
        }
    }

    /** Quick check — use this anywhere you need to guard a feature. */
    fun hasLocationPermission(context: Context): Boolean {
        return ContextCompat.checkSelfPermission(
            context, Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
    }
}