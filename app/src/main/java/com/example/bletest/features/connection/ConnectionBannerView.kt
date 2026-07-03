package com.example.bletest.features.connection

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.bletest.core.state.AppState
import com.example.bletest.theme.Theme

@Composable
fun ConnectionBannerView(appState: AppState) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .shadow(elevation = 8.dp, shape = RoundedCornerShape(12.dp))
            .background(Color.White, shape = RoundedCornerShape(12.dp))
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("📡", fontSize = 20.sp)

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text("Kensai hub detected", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = Theme.textPrimary)
            Text("Tap to connect", fontSize = 12.sp, color = Theme.textSecondary)
        }

        Box(
            modifier = Modifier
                .clip(CircleShape)
                .background(Theme.gold)
                .clickable {
                    // Bağlantı simülasyonunu başlat
                    appState.showConnectionBanner = false
                    appState.isConnecting = true
                }
                .padding(horizontal = 20.dp, vertical = 10.dp)
        ) {
            Text("Connect", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
        }

        Text(
            text = "✕",
            fontSize = 16.sp,
            color = Theme.textSecondary,
            modifier = Modifier
                .clickable { appState.showConnectionBanner = false }
                .padding(4.dp)
        )
    }
}