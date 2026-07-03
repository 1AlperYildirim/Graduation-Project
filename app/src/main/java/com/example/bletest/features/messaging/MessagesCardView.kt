package com.example.bletest.features.messaging

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.bletest.core.models.ConnectionStatus
import com.example.bletest.sensors.communication.BLEManager
import com.example.bletest.sensors.communication.RescueMessage
import com.example.bletest.theme.Theme
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.*

@Composable
fun MessagesCardView(bleManager: BLEManager) {
    var isExpanded by remember { mutableStateOf(false) }
    var composeText by remember { mutableStateOf("") }
    val messageHistory = remember { mutableStateListOf<RescueMessage>() }
    val listState = rememberLazyListState()
    val coroutineScope = rememberCoroutineScope()
    val timeFormat = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }

    // Watch for incoming rescue messages
    LaunchedEffect(bleManager.lastRescueMessage) {
        val msg = bleManager.lastRescueMessage ?: return@LaunchedEffect
        messageHistory.add(msg)
        if (!isExpanded) isExpanded = true
        // Scroll to bottom
        if (messageHistory.isNotEmpty()) {
            coroutineScope.launch { listState.animateScrollToItem(messageHistory.size - 1) }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(elevation = 4.dp, shape = RoundedCornerShape(16.dp))
            .background(Theme.surface, shape = RoundedCornerShape(16.dp))
    ) {
        // ── Header — tap to expand/collapse ─────────────────────────────
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { isExpanded = !isExpanded }
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Default.Email,
                contentDescription = null,
                tint = Theme.gold,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                "Messages",
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                color = Theme.textPrimary
            )

            if (messageHistory.isNotEmpty()) {
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    "${messageHistory.size}",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    modifier = Modifier
                        .background(Theme.gold, shape = CircleShape)
                        .padding(horizontal = 7.dp, vertical = 2.dp)
                )
            }

            Spacer(modifier = Modifier.weight(1f))

            Icon(
                imageVector = if (isExpanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                contentDescription = null,
                tint = Theme.textSecondary,
                modifier = Modifier.size(16.dp)
            )
        }

        // ── Expanded content ────────────────────────────────────────────
        AnimatedVisibility(
            visible = isExpanded,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut()
        ) {
            Column {
                HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), color = Color(0xFFE8E5E0))

                // Message history
                if (messageHistory.isNotEmpty()) {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 200.dp)
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(messageHistory) { msg ->
                            MessageBubble(msg, timeFormat)
                        }
                    }
                } else {
                    Text(
                        "No messages yet",
                        fontSize = 13.sp,
                        color = Theme.textSecondary,
                        modifier = Modifier.padding(16.dp)
                    )
                }

                HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), color = Color(0xFFE8E5E0))

                // ── Compose field ────────────────────────────────────────
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    BasicTextField(
                        value = composeText,
                        onValueChange = { composeText = it },
                        textStyle = TextStyle(fontSize = 14.sp, color = Theme.textPrimary),
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .background(Color(0xFFF5F1EA), shape = RoundedCornerShape(10.dp))
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        decorationBox = { innerTextField ->
                            if (composeText.isEmpty()) {
                                Text("Send to rescuer...", fontSize = 14.sp, color = Theme.placeholder)
                            }
                            innerTextField()
                        }
                    )

                    val canSend = composeText.trim().isNotEmpty() &&
                            bleManager.connectionState == ConnectionStatus.Connected

                    Icon(
                        imageVector = Icons.Default.Send,
                        contentDescription = "Send",
                        tint = if (canSend) Theme.gold else Theme.textSecondary.copy(alpha = 0.4f),
                        modifier = Modifier
                            .size(28.dp)
                            .clickable(enabled = canSend) {
                                val text = composeText.trim()
                                if (text.isNotEmpty()) {
                                    bleManager.sendMessage(text)
                                    // Add to local history (from=-1 means outgoing)
                                    messageHistory.add(
                                        RescueMessage(from = -1, text = text)
                                    )
                                    composeText = ""
                                    coroutineScope.launch {
                                        listState.animateScrollToItem(messageHistory.size - 1)
                                    }
                                }
                            }
                    )
                }
            }
        }
    }
}

@Composable
private fun MessageBubble(msg: RescueMessage, timeFormat: SimpleDateFormat) {
    val isOutgoing = msg.from == -1
    val timeStr = timeFormat.format(Date(msg.receivedAt))

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                if (isOutgoing) Color(0xFFEEF4FF) else Color(0xFFFFF8F0),
                shape = RoundedCornerShape(10.dp)
            )
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (isOutgoing) {
            Spacer(modifier = Modifier.weight(1f))
        }

        // Incoming avatar
        if (!isOutgoing) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .background(Theme.gold.copy(alpha = 0.15f), shape = CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Wifi,
                    contentDescription = null,
                    tint = Theme.gold,
                    modifier = Modifier.size(13.dp)
                )
            }
        }

        Column(
            horizontalAlignment = if (isOutgoing) Alignment.End else Alignment.Start,
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            if (!isOutgoing) {
                Text(
                    "Node ${msg.from}",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Theme.gold
                )
            }
            Text(msg.text, fontSize = 14.sp, color = Theme.textPrimary)
            Text(timeStr, fontSize = 10.sp, color = Theme.textSecondary)
        }

        if (!isOutgoing) {
            Spacer(modifier = Modifier.weight(1f))
        }

        // Outgoing avatar
        if (isOutgoing) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .background(Theme.blue.copy(alpha = 0.15f), shape = CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Send,
                    contentDescription = null,
                    tint = Theme.blue,
                    modifier = Modifier.size(13.dp)
                )
            }
        }
    }
}

// ── Rescue Message Banner (incoming popup) ──────────────────────────────────

@Composable
fun RescueMessageBannerView(
    message: RescueMessage,
    onDismiss: () -> Unit
) {
    val timeFormat = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(elevation = 8.dp, shape = RoundedCornerShape(12.dp))
            .background(Color(0xFFFFF8F0), shape = RoundedCornerShape(12.dp))
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .background(Theme.gold.copy(alpha = 0.15f), shape = CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Default.Wifi,
                contentDescription = null,
                tint = Theme.gold,
                modifier = Modifier.size(18.dp)
            )
        }

        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                "Rescue Message from Node ${message.from}",
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = Theme.gold
            )
            Text(message.text, fontSize = 14.sp, color = Theme.textPrimary)
        }

        Text(
            "\u2715",
            fontSize = 20.sp,
            color = Theme.textSecondary,
            modifier = Modifier.clickable(onClick = onDismiss)
        )
    }
}
