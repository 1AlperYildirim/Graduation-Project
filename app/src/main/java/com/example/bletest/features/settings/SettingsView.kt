package com.example.bletest.features.settings

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.bletest.core.models.ConnectionStatus
import com.example.bletest.core.state.AppState
import com.example.bletest.features.education.EducationalVideoView
import com.example.bletest.sensors.communication.BLEManager
import com.example.bletest.theme.Theme
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@Composable
fun SettingsView(appState: AppState, bleManager: BLEManager) {
    val context = LocalContext.current
    var showVideo by remember { mutableStateOf(false) }
    var showHubStatus by remember { mutableStateOf(false) }

    val prefs = remember { android.preference.PreferenceManager.getDefaultSharedPreferences(context) }
    var userName by remember { mutableStateOf(prefs.getString("kensai_user_name", "") ?: "") }

    val isConnected = bleManager.connectionState == ConnectionStatus.Connected

    // Drag-to-dismiss
    val offsetY = remember { Animatable(0f) }
    var sheetHeightPx by remember { mutableIntStateOf(1) }
    val coroutineScope = rememberCoroutineScope()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.3f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) { appState.showSettings = false }
    ) {
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .offset { IntOffset(0, offsetY.value.roundToInt().coerceAtLeast(0)) }
                .onGloballyPositioned { coords -> sheetHeightPx = coords.size.height }
                .clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
                .background(Color.White)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) { /* block tap-through */ }
        ) {
            // ── Drag handle ─────────────────────────────────────────────
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp, bottom = 8.dp)
                    .pointerInput(Unit) {
                        detectVerticalDragGestures(
                            onVerticalDrag = { change, dragAmount ->
                                change.consume()
                                val newOffset = (offsetY.value + dragAmount).coerceAtLeast(0f)
                                coroutineScope.launch { offsetY.snapTo(newOffset) }
                            },
                            onDragEnd = {
                                val dismissThreshold = sheetHeightPx * 0.35f
                                if (offsetY.value > dismissThreshold) {
                                    coroutineScope.launch {
                                        offsetY.animateTo(sheetHeightPx.toFloat(), spring(stiffness = 200f))
                                        appState.showSettings = false
                                        offsetY.snapTo(0f)
                                    }
                                } else {
                                    coroutineScope.launch {
                                        offsetY.animateTo(0f, spring(stiffness = 300f, dampingRatio = 0.75f))
                                    }
                                }
                            }
                        )
                    },
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .width(40.dp)
                        .height(5.dp)
                        .clip(RoundedCornerShape(2.5.dp))
                        .background(Theme.gold)
                )
            }

            // ── Header ──────────────────────────────────────────────────
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Settings, "Settings", tint = Theme.harvardCrimson, modifier = Modifier.size(26.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Settings", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = Theme.textPrimary)
                }
                Text(
                    "\u2715", fontSize = 28.sp,
                    color = Theme.textSecondary.copy(alpha = 0.5f),
                    modifier = Modifier.clickable { appState.showSettings = false }
                )
            }

            // ── Content ─────────────────────────────────────────────────
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 100.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(24.dp)
            ) {
                // ── Profile: editable name ──────────────────────────────
                SettingsSection("Profile") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(Theme.background)
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.Person, null, tint = Theme.gold, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        BasicTextField(
                            value = userName,
                            onValueChange = { userName = it },
                            textStyle = TextStyle(fontSize = 16.sp, color = Theme.textPrimary),
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                            decorationBox = { innerTextField ->
                                if (userName.isEmpty()) {
                                    Text("Your Name", fontSize = 16.sp, color = Theme.placeholder)
                                }
                                innerTextField()
                            }
                        )
                        if (userName.isNotEmpty()) {
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                "Save",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White,
                                modifier = Modifier
                                    .background(Theme.gold, shape = CircleShape)
                                    .clickable {
                                        val trimmed = userName.trim()
                                        if (trimmed.isNotEmpty()) {
                                            prefs.edit().putString("kensai_user_name", trimmed).apply()
                                            bleManager.sendName(trimmed)
                                        }
                                    }
                                    .padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                    }

                    // Confirmation when connected
                    if (isConnected) {
                        Row(
                            modifier = Modifier.padding(start = 4.dp, end = 4.dp, top = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Default.CheckCircle, null, tint = Theme.green, modifier = Modifier.size(12.dp))
                            val displayName = bleManager.hubDeviceInfo.name.ifEmpty { userName }
                            Text(
                                "Hub shows: Hello, $displayName!",
                                fontSize = 12.sp,
                                color = Theme.textSecondary
                            )
                        }
                    }
                }

                // ── Device: live from BLE ───────────────────────────────
                SettingsSection("Device") {
                    if (isConnected) {
                        SettingsRow("Device ID", "Node ${bleManager.hubDeviceInfo.nodeId}")
                        SettingsRow(
                            "Firmware",
                            bleManager.hubDeviceInfo.firmware.ifEmpty { "v1.0.0" }
                        )
                        SettingsRow(
                            "Hardware",
                            bleManager.hubDeviceInfo.hardware.ifEmpty { "Heltec V3" }
                        )
                        SettingsRow("BLE Signal", "${bleManager.rssi} dBm")
                    } else {
                        SettingsRow("Device ID", "Not connected")
                        SettingsRow("Firmware", "Not connected")
                    }
                }

                // ── Hub Status: expandable sensor data ──────────────────
                if (isConnected) {
                    SettingsSection("Hub Status") {
                        // Toggle button
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(Theme.background)
                                .clickable {
                                    showHubStatus = !showHubStatus
                                    if (showHubStatus) bleManager.requestStatus()
                                }
                                .padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.Info, null, tint = Theme.gold, modifier = Modifier.size(20.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Sensor & System Status", fontSize = 16.sp, color = Theme.textPrimary)
                                Text(
                                    "Mode: ${bleManager.hubStatus.modeString}",
                                    fontSize = 12.sp,
                                    color = Theme.textSecondary
                                )
                            }
                            Icon(
                                imageVector = if (showHubStatus) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                                contentDescription = null,
                                tint = Theme.textSecondary,
                                modifier = Modifier.size(16.dp)
                            )
                        }

                        // Expandable detail
                        AnimatedVisibility(
                            visible = showHubStatus,
                            enter = expandVertically() + fadeIn(),
                            exit = shrinkVertically() + fadeOut()
                        ) {
                            HubStatusDetailView(
                                telemetry = bleManager.hubTelemetry,
                                status = bleManager.hubStatus,
                                bleManager = bleManager
                            )
                        }
                    }
                }

                // ── Communication ───────────────────────────────────────
                SettingsSection("Communication") {
                    SettingsRow(
                        "LoRa Radio",
                        if (isConnected) (if (bleManager.hubStatus.loraOk) "OK" else "Offline")
                        else "Awaiting hub"
                    )
                    SettingsRow(
                        "BLE Link",
                        if (isConnected) "Connected" else "Disconnected"
                    )
                }

                // ── Training ────────────────────────────────────────────
                SettingsSection("Training") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(Theme.background)
                            .clickable { showVideo = true }
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("\u25B6", fontSize = 20.sp, color = Theme.gold)
                        Spacer(modifier = Modifier.width(12.dp))
                        Text("Watch Tutorial Video", fontSize = 16.sp, color = Theme.textPrimary)
                        Spacer(modifier = Modifier.weight(1f))
                        Text(">", fontSize = 16.sp, color = Theme.textSecondary)
                    }
                }

                // ── About ───────────────────────────────────────────────
                SettingsSection("About") {
                    SettingsRow("Kensai", "Emergency Communication System")
                }
            }
        }

        // Video popup
        if (showVideo) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { }
            ) {
                EducationalVideoView(onDismiss = { showVideo = false })
            }
        }
    }
}

@Composable
fun SettingsSection(title: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(title, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = Theme.textPrimary)
        content()
    }
}

@Composable
fun SettingsRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(Theme.background)
            .padding(16.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, fontSize = 14.sp, color = Theme.textSecondary)
        Text(value, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = Theme.textPrimary)
    }
}
