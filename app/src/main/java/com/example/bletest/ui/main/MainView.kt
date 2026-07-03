package com.example.bletest.ui.main

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import com.example.bletest.R
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.bletest.core.state.AppState
import com.example.bletest.features.battery.BatteryStatusView
import com.example.bletest.features.connection.ConnectionStatusView
import com.example.bletest.features.connection.EarthquakeAlertBanner
import com.example.bletest.features.connection.HubSensorCardView
import com.example.bletest.features.education.StepByStepInstructionsView
import com.example.bletest.features.family.FamilyStatusView
import com.example.bletest.features.messaging.MessagesCardView
import com.example.bletest.features.navigation.RoutingSectionView
import com.example.bletest.features.navigation.SafeZonesView
import com.example.bletest.features.sos.SOSButtonView
import com.example.bletest.sensors.communication.BLEManager
import com.example.bletest.sensors.core.BarometerManager
import com.example.bletest.sensors.core.GPSManager
import com.example.bletest.sensors.survivalmodes.EntombmentDetector
import com.example.bletest.theme.Theme

@Composable
fun MainView(
    appState: AppState,
    bleManager: BLEManager,
    gpsManager: GPSManager,
    barometerManager: BarometerManager,
    entombmentDetector: EntombmentDetector
) {
    val scrollState = rememberScrollState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Theme.background)
            .verticalScroll(scrollState)
            .padding(horizontal = 16.dp)
            .padding(bottom = 100.dp)
    ) {
        HeaderView(appState.showHelpNotification)

        Spacer(modifier = Modifier.height(24.dp))

        // Earthquake alert banner — shows on ALL tabs when EQ mode active
        EarthquakeAlertBanner(bleManager)

        when (appState.selectedTab) {
            AppState.MainTab.SOS -> {
                PageTitleView(title = "SOS", icon = Icons.Default.Warning)
                Spacer(modifier = Modifier.height(16.dp))
                SOSButtonView(appState, bleManager)
                Spacer(modifier = Modifier.height(20.dp))
                if (appState.showBattery) {
                    BatteryStatusView(
                        batteryLevel = appState.batteryLevel,
                        isCharging = appState.isCharging,
                        bleManager = bleManager
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                }
                ConnectionStatusView(appState, bleManager)
                Spacer(modifier = Modifier.height(12.dp))
                HubSensorCardView(bleManager)
                Spacer(modifier = Modifier.height(12.dp))
                MessagesCardView(bleManager)
                Spacer(modifier = Modifier.height(20.dp))
                FamilyStatusView(appState)
            }
            AppState.MainTab.STATUS -> {
                PageTitleView(title = "Status", icon = Icons.Default.Notifications)
                Spacer(modifier = Modifier.height(16.dp))
                if (appState.showBattery) {
                    BatteryStatusView(
                        batteryLevel = appState.batteryLevel,
                        isCharging = appState.isCharging,
                        bleManager = bleManager
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                }
                ConnectionStatusView(appState, bleManager)
                Spacer(modifier = Modifier.height(12.dp))
                HubSensorCardView(bleManager)
                Spacer(modifier = Modifier.height(20.dp))
                FamilyStatusView(appState)
            }
            AppState.MainTab.ROUTES -> {
                PageTitleView(title = "Route", icon = Icons.Default.Place)
                Spacer(modifier = Modifier.height(16.dp))
                SafeZonesView(appState, gpsManager)
                Spacer(modifier = Modifier.height(12.dp))
                RoutingSectionView(appState, gpsManager, barometerManager, entombmentDetector, forceExpanded = true)
            }
        }
    }
}

@Composable
fun PageTitleView(title: String, icon: ImageVector) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(bottom = 4.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = title,
            tint = Theme.harvardCrimson,
            modifier = Modifier.size(26.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = title,
            fontSize = 26.sp,
            fontWeight = FontWeight.Bold,
            color = Theme.textPrimary
        )
    }
}

@Composable
fun HeaderView(showHelpNotification: Boolean) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = if (showHelpNotification) 88.dp else 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Image(
            painter = painterResource(id = R.drawable.kensai_logo),
            contentDescription = "Kensai",
            modifier = Modifier
                .height(50.dp)
                .wrapContentWidth(),
            contentScale = ContentScale.Fit
        )
    }
}