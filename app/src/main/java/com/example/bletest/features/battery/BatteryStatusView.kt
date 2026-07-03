package com.example.bletest.features.battery

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.BatteryFull
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.bletest.core.models.ConnectionStatus
import com.example.bletest.sensors.communication.BLEManager
import com.example.bletest.theme.Theme

@Composable
fun BatteryStatusView(
    batteryLevel: Double,
    isCharging: Boolean,
    bleManager: BLEManager? = null
) {
    val isLow = batteryLevel <= 30
    val hubConnected = bleManager?.connectionState == ConnectionStatus.Connected

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(elevation = 8.dp, shape = RoundedCornerShape(16.dp))
            .background(Theme.surface, shape = RoundedCornerShape(16.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // ── Phone Battery ────────────────────────────────────────────
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = if (isCharging) Icons.Default.BatteryChargingFull else Icons.Default.BatteryFull,
                contentDescription = if (isCharging) "Charging" else "Battery",
                tint = if (isLow) Theme.orange else if (isCharging) Theme.green else Theme.gold,
                modifier = Modifier.size(22.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    "Phone: ${batteryLevel.toInt()}%",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Theme.textPrimary
                )
                Text(
                    if (isCharging) "Charging" else if (isLow) "Low Battery" else "Good",
                    fontSize = 12.sp,
                    color = Theme.textSecondary
                )
            }
        }

        // Phone battery bar
        BatteryBar(level = batteryLevel, isLow = isLow, isCharging = isCharging)

        // Warning
        if (isLow) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(top = 4.dp)
            ) {
                Icon(Icons.Default.Warning, "Warning", tint = Theme.orange, modifier = Modifier.size(14.dp))
                Text(
                    "Please charge your device soon. Minimum 6 hours operation required.",
                    fontSize = 12.sp,
                    color = Theme.textSecondary
                )
            }
        }

        // ── Hub Battery (from BLE) ───────────────────────────────────
        if (hubConnected && bleManager != null) {
            val hubBatt = bleManager.hubStatus.batteryPct
            val hubMv = bleManager.hubStatus.batteryMv
            val hubLow = hubBatt <= 30

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(Color(0xFFE8E2D9))
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Default.BatteryFull,
                    contentDescription = "Hub Battery",
                    tint = if (hubLow) Theme.orange else Theme.green,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        "Hub: $hubBatt%",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Theme.textPrimary
                    )
                    Text(
                        "${hubMv} mV",
                        fontSize = 12.sp,
                        fontFamily = FontFamily.Monospace,
                        color = Theme.textSecondary
                    )
                }
            }

            BatteryBar(level = hubBatt.toDouble(), isLow = hubLow, isCharging = false)

            if (hubLow) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.Warning, "Warning", tint = Theme.orange, modifier = Modifier.size(14.dp))
                    Text(
                        "Hub battery low. Consider switching to Low Power mode.",
                        fontSize = 12.sp,
                        color = Theme.textSecondary
                    )
                }
            }
        }
    }
}

@Composable
private fun BatteryBar(level: Double, isLow: Boolean, isCharging: Boolean) {
    val animatedWidth by animateFloatAsState(
        targetValue = (level / 100).toFloat(),
        animationSpec = tween(durationMillis = 500)
    )

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(8.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(Color(0xFFE8E2D9))
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(fraction = animatedWidth)
                .height(8.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(if (isLow) Color.Red else if (isCharging) Color.Green else Theme.gold)
        )
    }
}
