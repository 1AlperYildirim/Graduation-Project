package com.example.bletest.features.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.bletest.sensors.communication.BLEManager
import com.example.bletest.sensors.communication.HubPowerMode
import com.example.bletest.sensors.communication.HubStatus
import com.example.bletest.sensors.communication.HubTelemetry
import com.example.bletest.theme.Theme

@Composable
fun HubStatusDetailView(
    telemetry: HubTelemetry,
    status: HubStatus,
    bleManager: BLEManager
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0xFFF5F3EF), shape = RoundedCornerShape(12.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        // ── GPS ──────────────────────────────────────────────────────────────
        SensorGroupHeader("GPS", Icons.Default.Place)
        if (telemetry.gpsFix > 0) {
            if (telemetry.gpsFix == 1) {
                SensorRow("Fix", "Cached (last known)")
            } else {
                SensorRow("Fix", "${telemetry.gpsFix}D Fix")
            }
            SensorRow("Satellites", "${telemetry.satellites}")
            SensorRow("Latitude", String.format("%.6f", telemetry.lat))
            SensorRow("Longitude", String.format("%.6f", telemetry.lon))
            SensorRow("GPS Altitude", String.format("%.1f m", telemetry.altGps))
        } else {
            SensorRow("Fix", "No Fix")
            SensorRow("Satellites", "${telemetry.satellites}")
            if (status.gpsDataReceived) {
                SensorRow("Status", "Searching...")
            } else {
                SensorRow("Status", "No NMEA data")
            }
        }

        // ── Barometer (DPS310) ───────────────────────────────────────────────
        SensorGroupHeader("Barometer", Icons.Default.Speed)
        if (status.dps310Connected) {
            SensorRow("Pressure", String.format("%.2f hPa", telemetry.pressure))
            SensorRow("Baro Altitude", String.format("%.1f m", telemetry.altBaro))
            SensorRow("Temperature", String.format("%.1f\u00B0C", telemetry.temperature))
        } else {
            SensorRow("Status", "Not connected")
        }

        // ── Seismic (D7S / ADXL335) ─────────────────────────────────────────
        SensorGroupHeader("Seismic", Icons.Default.Warning)
        if (status.d7sConnected) {
            SensorRow("SI", String.format("%.2f kine", telemetry.seismicSI))
            SensorRow("PGA", String.format("%.2f gal", telemetry.seismicPGA))
        } else {
            SensorRow("Status", "Not connected")
        }

        // ── IMU — Accelerometer (BMI088) ─────────────────────────────────────
        SensorGroupHeader("IMU \u2014 Accelerometer", Icons.Default.Refresh)
        if (status.bmi088AccelConnected) {
            if (bleManager.currentPowerMode == HubPowerMode.LowPower) {
                SensorRow("Mode", "Duty-cycled (cached)")
            } else if (bleManager.currentPowerMode == HubPowerMode.Sleep) {
                SensorRow("Mode", "Suspended")
            }
            SensorRow("Accel X", String.format("%+.2f m/s\u00B2", telemetry.accelX))
            SensorRow("Accel Y", String.format("%+.2f m/s\u00B2", telemetry.accelY))
            SensorRow("Accel Z", String.format("%+.2f m/s\u00B2", telemetry.accelZ))
        } else {
            SensorRow("Status", "Not connected")
        }

        // ── IMU — Gyroscope (BMI088) ─────────────────────────────────────────
        SensorGroupHeader("IMU \u2014 Gyroscope", Icons.Default.Refresh)
        if (status.bmi088GyroConnected) {
            if (bleManager.currentPowerMode != HubPowerMode.Normal) {
                SensorRow("Mode", if (bleManager.currentPowerMode == HubPowerMode.Sleep) "Deep suspended" else "Suspended (cached)")
            }
            SensorRow("Gyro X", String.format("%+.1f \u00B0/s", telemetry.gyroX))
            SensorRow("Gyro Y", String.format("%+.1f \u00B0/s", telemetry.gyroY))
            SensorRow("Gyro Z", String.format("%+.1f \u00B0/s", telemetry.gyroZ))
        } else {
            SensorRow("Status", "Not connected")
        }

        // ── Hub Power Mode ───────────────────────────────────────────────────
        SensorGroupHeader("Hub Power", Icons.Default.Build)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            PowerModeButton(
                modifier = Modifier.weight(1f),
                title = "Sleep",
                icon = Icons.Default.Star,
                isActive = bleManager.currentPowerMode == HubPowerMode.Sleep,
                color = Color(0xFF5C6BC0) // indigo
            ) { bleManager.setHubPowerMode(HubPowerMode.Sleep) }

            PowerModeButton(
                modifier = Modifier.weight(1f),
                title = "Normal",
                icon = Icons.Default.Favorite,
                isActive = bleManager.currentPowerMode == HubPowerMode.Normal,
                color = Theme.green
            ) { bleManager.setHubPowerMode(HubPowerMode.Normal) }

            PowerModeButton(
                modifier = Modifier.weight(1f),
                title = "Low Power",
                icon = Icons.Default.Settings,
                isActive = bleManager.currentPowerMode == HubPowerMode.LowPower,
                color = Theme.orange
            ) { bleManager.setHubPowerMode(HubPowerMode.LowPower) }
        }

        // ── System ───────────────────────────────────────────────────────────
        SensorGroupHeader("System", Icons.Default.Info)
        SensorRow("Mode", status.modeString)
        SensorRow("Battery", "${status.batteryPct}% (${status.batteryMv} mV)")
        SensorRow("SOS", if (telemetry.sosState == 0) "Idle" else "ACTIVE")
        SensorRow("BLE", if (status.bleConnected) "Connected" else "Disconnected")
        SensorRow("LoRa", if (status.loraOk) "OK" else "Offline")
        SensorRow("I2C Bus", if (status.i2cOk) "OK" else "No sensors")
    }
}

@Composable
private fun SensorGroupHeader(title: String, icon: ImageVector) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = Theme.gold,
            modifier = Modifier.size(14.dp)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            title,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            color = Theme.textPrimary
        )
        Spacer(modifier = Modifier.width(8.dp))
        Box(
            modifier = Modifier
                .weight(1f)
                .height(1.dp)
                .background(Color(0xFFE0DDD7))
        )
    }
}

@Composable
private fun SensorRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, fontSize = 13.sp, color = Theme.textSecondary)
        Text(
            value,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            fontFamily = FontFamily.Monospace,
            color = Theme.textPrimary
        )
    }
}

@Composable
private fun PowerModeButton(
    modifier: Modifier = Modifier,
    title: String,
    icon: ImageVector,
    isActive: Boolean,
    color: Color,
    onClick: () -> Unit
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (isActive) color.copy(alpha = 0.15f) else Color(0xFFE8E5E0))
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = title,
            tint = if (isActive) color else Theme.textSecondary,
            modifier = Modifier.size(18.dp)
        )
        Text(
            title,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            color = if (isActive) color else Theme.textSecondary
        )
    }
}

