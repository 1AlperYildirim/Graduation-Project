package com.example.bletest.features.connection

import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.bletest.core.models.ConnectionStatus
import com.example.bletest.core.state.AppState
import com.example.bletest.sensors.communication.BLEManager
import com.example.bletest.theme.Theme
import kotlinx.coroutines.delay

@Composable
fun ConnectionAnimationView(appState: AppState, bleManager: BLEManager) {
    // 0=Connecting, 1=Success, 2=Timeout
    var state by remember { mutableIntStateOf(0) }

    // Observe real BLE connection state
    LaunchedEffect(bleManager.connectionState) {
        if (bleManager.connectionState == ConnectionStatus.Connected) {
            state = 1
            delay(2000)
            appState.isConnecting = false
            appState.isConnected = true
            appState.showConnectionBanner = false
            appState.deviceDetected = false
            appState.showBattery = true
        }
    }

    // Timeout after 30 seconds
    LaunchedEffect(Unit) {
        delay(30_000)
        if (state == 0) {
            state = 2
            delay(2000)
            appState.isConnecting = false
        }
    }

    // Trigger BLE scan+connect when animation starts
    LaunchedEffect(Unit) {
        if (bleManager.connectionState != ConnectionStatus.Connected) {
            bleManager.startScanning()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.5f)),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(300.dp)
                .background(Color.Black.copy(alpha = 0.8f), RoundedCornerShape(16.dp))
                .border(1.dp, Theme.gold.copy(alpha = 0.3f), RoundedCornerShape(16.dp))
                .padding(40.dp),
            contentAlignment = Alignment.Center
        ) {
            when (state) {
                0 -> ConnectingAnimationView()
                1 -> SuccessAnimationView(
                    hubName = bleManager.discoveredPeripheralName ?: "Kensai Hub"
                )
                2 -> TimeoutView()
            }
        }
    }
}

@Composable
fun ConnectingAnimationView() {
    val infiniteTransition = rememberInfiniteTransition()
    val scale by infiniteTransition.animateFloat(
        initialValue = 0.8f,
        targetValue = 1.2f,
        animationSpec = infiniteRepeatable(animation = tween(1500), repeatMode = RepeatMode.Reverse)
    )

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        Text("Connecting...", fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = Color.White)

        Box(contentAlignment = Alignment.Center, modifier = Modifier.size(100.dp)) {
            Box(
                modifier = Modifier
                    .size(100.dp)
                    .scale(scale)
                    .clip(RoundedCornerShape(30.dp))
                    .border(2.dp, Theme.gold.copy(alpha = 0.4f), RoundedCornerShape(30.dp))
                    .background(Theme.gold.copy(alpha = 0.1f))
            )
            Box(
                modifier = Modifier
                    .size(50.dp)
                    .clip(CircleShape)
                    .background(Brush.linearGradient(listOf(Theme.gold, Color(0xFFAF915F))))
            )
        }
    }
}

@Composable
fun SuccessAnimationView(hubName: String) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(15.dp)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(75.dp)
                .clip(CircleShape)
                .background(Theme.emerald)
        ) {
            Text("\u2713", fontSize = 38.sp, fontWeight = FontWeight.Bold, color = Color.White)
        }
        Text("Connected", fontSize = 20.sp, fontWeight = FontWeight.SemiBold, color = Theme.emerald)
        Text(hubName, fontSize = 14.sp, color = Color.White.copy(alpha = 0.8f))
    }
}

@Composable
fun TimeoutView() {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(15.dp)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(75.dp)
                .clip(CircleShape)
                .background(Theme.redBright)
        ) {
            Text("\u2715", fontSize = 38.sp, fontWeight = FontWeight.Bold, color = Color.White)
        }
        Text("Connection Failed", fontSize = 20.sp, fontWeight = FontWeight.SemiBold, color = Theme.redBright)
        Text("Hub not found", fontSize = 14.sp, color = Color.White.copy(alpha = 0.8f))
    }
}
