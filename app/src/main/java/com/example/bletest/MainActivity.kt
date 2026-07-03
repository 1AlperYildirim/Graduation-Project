package com.example.bletest

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.example.bletest.app.ContentView
import com.example.bletest.core.permissions.PermissionManager

class MainActivity : ComponentActivity() {

    // ── Permission handling ────────────────────────────────────────────────
    private val permissionManager = PermissionManager(this)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // 1. Register the permission-result callback BEFORE setContent
        permissionManager.register()

        // 2. Set up the Compose UI — Theme is a plain color object, no wrapper needed
        setContent {
            ContentView()
        }

        // 3. Ask for every missing permission right after the UI is shown
        permissionManager.requestAll()
    }
}