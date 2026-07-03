package com.example.bletest.app

import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.dp
import com.example.bletest.features.settings.SettingsView
import com.example.bletest.ui.components.HelpNotificationView
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.example.bletest.core.state.AppState
import com.example.bletest.core.state.SpeechTranscriptionManager
import com.example.bletest.ui.components.BottomNavigationView
import com.example.bletest.ui.main.MainView
import com.example.bletest.features.connection.ConnectionBannerView
import com.example.bletest.features.connection.ConnectionAnimationView
import com.example.bletest.sensors.communication.BLEManager
import com.example.bletest.sensors.core.BarometerManager
import com.example.bletest.sensors.core.GPSManager
import com.example.bletest.sensors.core.LightSensorManager
import com.example.bletest.sensors.core.MotionManager
import com.example.bletest.sensors.orchestration.SensorCoordinator
import com.example.bletest.sensors.orchestration.SensorRecorder
import com.example.bletest.sensors.survivalmodes.EntombmentDetector
import com.example.bletest.sensors.survivalmodes.AcousticSonarManager
import com.example.bletest.sensors.survivalmodes.AudioTriangulationManager

@Composable
fun ContentView() {
    val context = LocalContext.current

    // State Objects
    val appState       = remember { AppState() }
    val assistantSpeech = remember { SpeechTranscriptionManager() }
    val bleManager     = remember { BLEManager(context) }

    // Sensors
    val motionManager      = remember { MotionManager(context) }
    val gpsManager         = remember { GPSManager(context) }
    val barometerManager   = remember { BarometerManager(context) }
    val lightSensorManager = remember { LightSensorManager(context) }

    val entombmentDetector = remember {
        EntombmentDetector(motionManager, gpsManager, barometerManager, lightSensorManager)
    }

    val acousticSonarManager      = remember { AcousticSonarManager(context) }
    val audioTriangulationManager = remember { AudioTriangulationManager(context) }
    val sensorRecorder            = remember { SensorRecorder(context) }

    val sensorCoordinator = remember {
        SensorCoordinator(
            motionManager, gpsManager, barometerManager,
            lightSensorManager, entombmentDetector, sensorRecorder
        )
    }

    // Wire BLE manager to phone sensors and auto-scan (mirrors iOS KensaiApp.onAppear)
    LaunchedEffect(Unit) {
        bleManager.gpsManager = gpsManager
        bleManager.motionManager = motionManager
        bleManager.barometerManager = barometerManager
        bleManager.start()
    }

    // Start sensor session
    LaunchedEffect(Unit) {
        if (!sensorCoordinator.isSessionRunning) {
            sensorCoordinator.startSession(label = "lab-default", recording = true)
        }
    }

    // Start GPS location updates
    LaunchedEffect(Unit) {
        gpsManager.startTracking()
    }

    Box(modifier = Modifier.fillMaxSize()) {

        MainView(
            appState           = appState,
            bleManager         = bleManager,
            gpsManager         = gpsManager,
            barometerManager   = barometerManager,
            entombmentDetector = entombmentDetector
        )

        if (appState.showHelpNotification) {
            Box(modifier = Modifier.align(Alignment.TopCenter).padding(top = 8.dp)) {
                HelpNotificationView(eta = appState.helpEta)
            }
        }

        if (appState.isConnecting) {
            ConnectionAnimationView(appState, bleManager)
        }

        Box(modifier = Modifier.align(Alignment.BottomCenter)) {
            BottomNavigationView(appState)
        }

        if (appState.showSettings) {
            SettingsView(appState, bleManager)
        }

        if (appState.showVoiceCommandHelp) {
            com.example.bletest.features.assistant.VoiceCommandHelpView(appState) {
                appState.showVoiceCommandHelp = false
            }
        }
    }
}