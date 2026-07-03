package com.example.bletest.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.bletest.core.state.AppState
import com.example.bletest.theme.Theme

@Composable
fun BottomNavigationView(appState: AppState) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(elevation = 10.dp, shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
            .background(Color.White)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        NavItem(
            label = "SOS",
            icon = Icons.Default.Warning,
            isActive = appState.selectedTab == AppState.MainTab.SOS && !appState.showSettings,
            onClick = { appState.showSettings = false; appState.selectTab(AppState.MainTab.SOS) }
        )
        NavItem(
            label = "Status",
            icon = Icons.Default.Notifications,
            isActive = appState.selectedTab == AppState.MainTab.STATUS && !appState.showSettings,
            onClick = { appState.showSettings = false; appState.selectTab(AppState.MainTab.STATUS) }
        )
        NavItem(
            label = "Routes",
            icon = Icons.Default.Place,
            isActive = appState.selectedTab == AppState.MainTab.ROUTES && !appState.showSettings,
            onClick = { appState.showSettings = false; appState.selectTab(AppState.MainTab.ROUTES) }
        )
        NavItem(
            label = "Settings",
            icon = Icons.Default.Settings,
            isActive = appState.showSettings,
            onClick = { appState.showSettings = true }
        )
    }
}

@Composable
fun RowScope.NavItem(label: String, icon: ImageVector, isActive: Boolean, onClick: () -> Unit) {
    val color = if (isActive) Theme.gold else Theme.textSecondary
    val bgColor = if (isActive) Theme.gold.copy(alpha = 0.18f) else Color.Transparent

    Column(
        modifier = Modifier
            .weight(1f)
            .clip(RoundedCornerShape(50))
            .background(bgColor)
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = color,
            modifier = Modifier.size(22.dp)
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = label,
            fontSize = 11.sp,
            fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
            color = color
        )
    }
}
