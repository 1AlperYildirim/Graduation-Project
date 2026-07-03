package com.example.bletest.features.connection

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Icon
import com.example.bletest.core.models.ConnectionStatus
import com.example.bletest.core.state.AppState
import com.example.bletest.sensors.communication.BLEManager
import com.example.bletest.theme.Theme

@Composable
fun ConnectionStatusView(appState: AppState, bleManager: BLEManager) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(elevation = 8.dp, shape = RoundedCornerShape(16.dp))
            .background(Theme.surface, shape = RoundedCornerShape(16.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Header
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = Icons.Default.Wifi,
                contentDescription = "Connection",
                tint = Theme.gold,
                modifier = Modifier.size(22.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text("Connection Status", fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = Theme.textPrimary)
            Spacer(modifier = Modifier.weight(1f))

            if (bleManager.connectionState == ConnectionStatus.Connected) {
                Text("${bleManager.rssi} dBm", fontSize = 12.sp, fontFamily = FontFamily.Monospace, color = Theme.textSecondary)
            } else if (bleManager.isScanning) {
                StatusBadge("Scanning", Theme.orange)
            } else {
                StatusBadge("Disconnected", Theme.red)
            }
        }

        // Discovery prompt
        if (bleManager.connectionState == ConnectionStatus.Disconnected) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Theme.background, shape = RoundedCornerShape(12.dp))
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (bleManager.isScanning) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), color = Theme.gold, strokeWidth = 2.dp)
                    Spacer(modifier = Modifier.width(12.dp))
                    Text("Scanning for Kensai Hub...", fontSize = 14.sp, color = Theme.textSecondary)
                } else if (bleManager.discoveredPeripheralName != null) {
                    Text("${bleManager.discoveredPeripheralName} found", fontSize = 14.sp, color = Theme.textSecondary)
                    Spacer(modifier = Modifier.weight(1f))
                    ActionButton("Connect", Theme.gold) { bleManager.connect() }
                } else {
                    Text("No hub detected", fontSize = 14.sp, color = Theme.textSecondary)
                    Spacer(modifier = Modifier.weight(1f))
                    ActionButton("Scan", Theme.gold) { bleManager.startScanning() }
                }
            }
        }

        // Connection items
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            val btRange = if (bleManager.connectionState == ConnectionStatus.Connected)
                "Hub: ${if(bleManager.hubDeviceInfo.name.isEmpty()) "Kensai" else bleManager.hubDeviceInfo.name}"
            else "Device pairing"

            ConnectionItemView("Bluetooth", btRange, bleManager.connectionState)

            val loraStatus = if (bleManager.hubStatus.loraOk) ConnectionStatus.Connected
            else if (bleManager.connectionState == ConnectionStatus.Connected) ConnectionStatus.Connecting
            else ConnectionStatus.Disconnected

            ConnectionItemView("LoRa", if(bleManager.hubStatus.loraOk) "Radio OK" else "Awaiting hub", loraStatus)
        }

        // Quick actions
        if (bleManager.connectionState == ConnectionStatus.Connected) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                ExpandedButton("👍 I'm Safe", Theme.green) { bleManager.sendIAmSafe() }
                ExpandedButton("⚠️ Need Help", Theme.deepOrange) { bleManager.sendINeedHelp() }
            }
        }
    }
}

@Composable
private fun StatusBadge(text: String, color: Color) {
    Text(
        text = text,
        fontSize = 12.sp,
        fontWeight = FontWeight.SemiBold,
        color = color,
        modifier = Modifier
            .background(color.copy(alpha = 0.12f), shape = CircleShape)
            .padding(horizontal = 10.dp, vertical = 6.dp)
    )
}

@Composable
private fun ActionButton(text: String, color: Color, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(CircleShape)
            .background(color)
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 10.dp)
    ) {
        Text(text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
    }
}

@Composable
private fun RowScope.ExpandedButton(text: String, color: Color, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .weight(1f)
            .clip(CircleShape)
            .background(color)
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(text, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = Color.White)
    }
}

@Composable
fun ConnectionItemView(label: String, range: String, status: ConnectionStatus) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(label, fontSize = 16.sp, fontWeight = FontWeight.Medium, color = Theme.textPrimary)
            Text(range, fontSize = 12.sp, color = Theme.textSecondary)
        }
        Spacer(modifier = Modifier.weight(1f))

        if (status == ConnectionStatus.Connecting) {
            CircularProgressIndicator(modifier = Modifier.size(20.dp), color = status.color, strokeWidth = 2.dp)
        } else {
            val iconStr = if (status == ConnectionStatus.Connected) "✓" else "✕"
            Text(iconStr, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = status.color)
        }
    }
}