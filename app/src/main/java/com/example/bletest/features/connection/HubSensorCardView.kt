package com.example.bletest.features.connection

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.bletest.core.models.ConnectionStatus
import com.example.bletest.sensors.communication.BLEManager
import com.example.bletest.theme.Theme

@Composable
fun HubSensorCardView(bleManager: BLEManager) {
    val isConnected = bleManager.connectionState == ConnectionStatus.Connected
    val tel = bleManager.hubTelemetry
    val status = bleManager.hubStatus

    val eqColor = when {
        tel.mmiIntensity >= 8 -> Theme.red
        tel.mmiIntensity >= 6 -> Theme.deepOrange
        tel.mmiIntensity >= 4 -> Theme.orange
        else -> Theme.green
    }

    val modeColor = when (status.mode) {
        0 -> Theme.green           // Charging
        1 -> Theme.textSecondary   // Sleep
        2 -> Theme.orange          // Earthquake
        3 -> Theme.red             // SOS
        else -> Theme.textSecondary
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(elevation = 8.dp, shape = RoundedCornerShape(16.dp))
            .background(Theme.surface, shape = RoundedCornerShape(16.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "Hub Sensors",
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold,
                color = Theme.textPrimary
            )
            Spacer(modifier = Modifier.weight(1f))
            Text(
                text = status.modeString,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = modeColor,
                modifier = Modifier
                    .background(modeColor.copy(alpha = 0.12f), shape = CircleShape)
                    .padding(horizontal = 10.dp, vertical = 6.dp)
            )
        }

        if (!isConnected) {
            Text(
                "Connect to hub to see sensor data",
                fontSize = 14.sp,
                color = Theme.textSecondary
            )
        } else {
            // Row 1: Temperature + Altitude
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SensorChip(
                    modifier = Modifier.weight(1f),
                    icon = Icons.Default.Favorite,
                    title = "Temperature",
                    value = String.format("%.1f\u00B0C", tel.temperature),
                    color = Theme.blue
                )
                SensorChip(
                    modifier = Modifier.weight(1f),
                    icon = Icons.Default.Place,
                    title = "Altitude",
                    value = String.format("%.0f m", tel.altBaro),
                    color = Theme.green
                )
            }

            // Row 2: Pressure + Seismic
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SensorChip(
                    modifier = Modifier.weight(1f),
                    icon = Icons.Default.Star,
                    title = "Pressure",
                    value = String.format("%.1f hPa", tel.pressure),
                    color = Theme.gold
                )
                SensorChip(
                    modifier = Modifier.weight(1f),
                    icon = Icons.Default.Warning,
                    title = "Seismic",
                    value = if (tel.seismicPGA > 0.01f) "MMI ${tel.mmiIntensity}" else "Quiet",
                    color = eqColor
                )
            }

            // Seismic detail when shaking
            if (tel.seismicPGA > 0.01f) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.Warning,
                        contentDescription = null,
                        tint = eqColor,
                        modifier = Modifier.size(12.dp)
                    )
                    Text(
                        text = "${tel.mmiLabel} | PGA: ${String.format("%.2fg", tel.seismicPGA)} | SI: ${String.format("%.2fg", tel.seismicSI)}",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = eqColor
                    )
                }
            }
        }
    }
}

@Composable
private fun SensorChip(
    modifier: Modifier = Modifier,
    icon: ImageVector,
    title: String,
    value: String,
    color: Color
) {
    Column(
        modifier = modifier
            .background(color.copy(alpha = 0.08f), shape = RoundedCornerShape(10.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(imageVector = icon, contentDescription = null, tint = Theme.textSecondary, modifier = Modifier.size(10.dp))
            Text(title, fontSize = 10.sp, fontWeight = FontWeight.Medium, color = Theme.textSecondary)
        }
        Text(value, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = color)
    }
}

// ── Earthquake Alert Banner ─────────────────────────────────────────────────

@Composable
fun EarthquakeAlertBanner(bleManager: BLEManager) {
    val isEarthquake = bleManager.hubStatus.mode == 2
    val mmi = bleManager.hubTelemetry.mmiIntensity
    val tel = bleManager.hubTelemetry

    if (!isEarthquake) return

    val gradientColors = if (mmi >= 7) listOf(Theme.red, Theme.deepOrange)
                         else listOf(Theme.orange, Theme.deepOrange)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(elevation = 8.dp, shape = RoundedCornerShape(16.dp), spotColor = Theme.red.copy(alpha = 0.3f))
            .background(Brush.horizontalGradient(gradientColors), shape = RoundedCornerShape(16.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Default.Warning,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Column {
                Text(
                    "EARTHQUAKE DETECTED",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
                Text(
                    "MMI $mmi: ${tel.mmiLabel}",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White
                )
            }
            Spacer(modifier = Modifier.weight(1f))
            Text(
                String.format("%.2fg", tel.seismicPGA),
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
                color = Color.White
            )
        }

        Text(
            "Press SOS button on hub or use SOS in app to confirm emergency",
            fontSize = 12.sp,
            color = Color.White.copy(alpha = 0.9f)
        )
    }
}
