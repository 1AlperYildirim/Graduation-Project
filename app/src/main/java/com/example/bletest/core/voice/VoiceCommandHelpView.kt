package com.example.bletest.features.assistant

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.bletest.core.state.AppState
import com.example.bletest.core.voice.DefaultVoiceCommand
import com.example.bletest.theme.Theme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VoiceCommandHelpView(appState: AppState, onDismiss: () -> Unit) {
    var query by remember { mutableStateOf("") }

    val defaultCommands = listOf(
        DefaultVoiceCommand("wake-transmit", "Transmit Morse Message", listOf("KENSAI TRANSMIT HELP", "TRANSMIT HELP"), "Opens Morse composer"),
        DefaultVoiceCommand("wake-family", "Open Family Status", listOf("HOW IS MY FAMILY", "OPEN FAMILY"), "Navigates to Family card"),
        DefaultVoiceCommand("wake-sos-on", "Trigger SOS", listOf("KENSAI SOS", "TRIGGER SOS"), "Opens SOS tab and activates SOS"),
        DefaultVoiceCommand("wake-routes", "Open Routes", listOf("OPEN ROUTES", "START NAVIGATION"), "Navigates to routes")
    )

    val filteredDefaults = if (query.isBlank()) defaultCommands else defaultCommands.filter {
        it.title.contains(query, ignoreCase = true) || it.phrases.any { p -> p.contains(query, ignoreCase = true) }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Voice Commands", color = Color.White) },
                actions = {
                    Text(
                        "Done",
                        color = Theme.blueSky,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.clickable(onClick = onDismiss).padding(16.dp)
                    )
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color(0xFF0A0E1A))
            )
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.linearGradient(
                        colors = listOf(Color(0xFF0A0E1A), Color(0xFF11233B), Color(0xFF0B182B))
                    )
                )
                .padding(padding)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Header Card
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color.White.copy(alpha = 0.12f), RoundedCornerShape(16.dp))
                        .border(1.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(16.dp))
                        .padding(16.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Say \"Kensai\" once, then chain commands.", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Color.White)
                        Text("For long Morse text: say \"transmit ...\" and keep dictating. It sends after pause.", fontSize = 13.sp, color = Color.White.copy(alpha = 0.82f))
                    }
                }

                // Search Field
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Filter commands...", color = Color.White.copy(alpha = 0.5f)) },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = "Search", tint = Color.White.copy(alpha = 0.5f)) },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = Color.White.copy(alpha = 0.12f),
                        unfocusedContainerColor = Color.White.copy(alpha = 0.12f),
                        focusedBorderColor = Color.White.copy(alpha = 0.3f),
                        unfocusedBorderColor = Color.White.copy(alpha = 0.2f),
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White
                    )
                )

                // Built-in Commands
                Text("Built-in Commands", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Color.White)
                filteredDefaults.forEach { command ->
                    CommandCard(
                        title = command.title,
                        detail = command.detail,
                        phrases = command.phrases.joinToString("  •  ") { "\"$it\"" },
                        badge = "Always On",
                        badgeColor = Theme.green
                    )
                }
            }
        }
    }
}

@Composable
private fun CommandCard(title: String, detail: String, phrases: String, badge: String, badgeColor: Color) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color.White.copy(alpha = 0.1f), RoundedCornerShape(14.dp))
            .border(1.dp, Color.White.copy(alpha = 0.18f), RoundedCornerShape(14.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
            Text(title, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
            Text(
                text = badge,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                color = badgeColor,
                modifier = Modifier
                    .background(badgeColor.copy(alpha = 0.2f), CircleShape)
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            )
        }
        Text(detail, fontSize = 12.sp, color = Color.White.copy(alpha = 0.78f))
        Text(phrases, fontSize = 11.sp, fontWeight = FontWeight.Medium, color = Theme.blueSky)
    }
}