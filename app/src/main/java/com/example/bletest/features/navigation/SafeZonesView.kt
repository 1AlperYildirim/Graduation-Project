package com.example.bletest.features.navigation

import android.location.Location
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.bletest.core.state.AppState
import com.example.bletest.sensors.core.GPSManager
import com.example.bletest.theme.Theme

@Composable
fun SafeZonesView(appState: AppState, gpsManager: GPSManager) {
    var showZones by remember { mutableStateOf(false) }
    val assemblyPoints = AssemblyPointCatalog.ankara
    val nearestPoint = AssemblyPointCatalog.nearest(gpsManager.latitude, gpsManager.longitude)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(elevation = 8.dp, shape = RoundedCornerShape(16.dp))
            .background(Theme.surface, shape = RoundedCornerShape(16.dp))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { showZones = !showZones }
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Default.Home, contentDescription = "Home", tint = Theme.gold, modifier = Modifier.size(20.dp))
            Spacer(modifier = Modifier.width(12.dp))
            Text("Safe Zones & Assembly Points", fontSize = 16.sp, fontWeight = FontWeight.Medium, color = Theme.textPrimary)
            Spacer(modifier = Modifier.weight(1f))
            Icon(
                if (showZones) Icons.Default.KeyboardArrowDown else Icons.Default.KeyboardArrowRight,
                contentDescription = "Expand",
                tint = Theme.textSecondary,
                modifier = Modifier.size(20.dp)
            )
        }

        AnimatedVisibility(
            visible = showZones,
            enter = expandVertically(animationSpec = tween(300)) + fadeIn(animationSpec = tween(300)),
            exit = shrinkVertically(animationSpec = tween(300)) + fadeOut(animationSpec = tween(300))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Mesafeye göre sırala
                val sortedPoints = assemblyPoints.sortedBy {
                    calculateDistance(gpsManager.latitude, gpsManager.longitude, it.latitude, it.longitude)
                }

                sortedPoints.forEach { point ->
                    val distanceMeters = calculateDistance(gpsManager.latitude, gpsManager.longitude, point.latitude, point.longitude)
                    SafeZoneCard(
                        point = point,
                        distanceMeters = distanceMeters,
                        isSelected = point.id == appState.selectedAssemblyPointID,
                        isNearest = point.id == nearestPoint?.id
                    ) {
                        appState.selectedAssemblyPointID = point.id
                    }
                }
            }
        }
    }
}

@Composable
private fun SafeZoneCard(
    point: AssemblyPoint,
    distanceMeters: Float,
    isSelected: Boolean,
    isNearest: Boolean,
    onSelect: () -> Unit
) {
    val distanceText = if (distanceMeters > 0) {
        if (distanceMeters < 1000) "${distanceMeters.toInt()}m away"
        else String.format("%.1fkm away", distanceMeters / 1000)
    } else "Waiting for GPS"

    val etaMinutes = Math.max(1, (distanceMeters / 1.2 / 60).toInt())

    val bgColor = if (isSelected) Color(0xFFEAF2FF) else Theme.background
    val borderColor = if (isSelected) Theme.blue else Color.Transparent

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(bgColor, RoundedCornerShape(12.dp))
            .border(1.dp, borderColor, RoundedCornerShape(12.dp))
            .clickable(onClick = onSelect)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(verticalAlignment = Alignment.Top) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(point.name, fontSize = 16.sp, fontWeight = FontWeight.Medium, color = Theme.textPrimary)
                Text(point.areaNote, fontSize = 12.sp, color = Theme.textSecondary)
            }
            Spacer(modifier = Modifier.weight(1f))
            if (isNearest) {
                Text(
                    "Nearest",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Theme.green,
                    modifier = Modifier
                        .background(Theme.green.copy(alpha = 0.12f), RoundedCornerShape(8.dp))
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }
        Row {
            Text(distanceText, fontSize = 12.sp, color = Theme.textSecondary)
            Spacer(modifier = Modifier.weight(1f))
            Text(if (distanceMeters > 0) "ETA $etaMinutes min" else "ETA —", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Theme.blue)
        }
    }
}

fun calculateDistance(lat1: Double?, lon1: Double?, lat2: Double, lon2: Double): Float {
    if (lat1 == null || lon1 == null) return 0f
    val results = FloatArray(1)
    Location.distanceBetween(lat1, lon1, lat2, lon2, results)
    return results[0]
}