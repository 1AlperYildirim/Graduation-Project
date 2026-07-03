package com.example.bletest.features.sos

import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.bletest.core.state.AppState
import com.example.bletest.sensors.communication.BLEManager
import com.example.bletest.theme.Theme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun SOSButtonView(appState: AppState, bleManager: BLEManager) {
    var isSending by remember { mutableStateOf(false) }
    var sent by remember { mutableStateOf(false) }

    var isHolding by remember { mutableStateOf(false) }
    var holdProgress by remember { mutableFloatStateOf(0f) }

    var canSwipe by remember { mutableStateOf(false) }
    var swipeProgress by remember { mutableFloatStateOf(0f) }
    var fingerX by remember { mutableFloatStateOf(0f) }

    val coroutineScope = rememberCoroutineScope()
    val view = LocalView.current

    val buttonColor = when {
        isSending -> Theme.amber
        sent && canSwipe -> Theme.emerald
        sent && isHolding -> Theme.redBright
        sent -> Theme.emerald
        else -> Theme.redBright
    }

    val scale by animateFloatAsState(targetValue = if (sent && canSwipe) 1.05f else if (isSending) 0.98f else 1.0f)

    // Center horizontally
    Box(
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(200.dp)
                    .scale(scale)
                    .shadow(
                        elevation = 24.dp,
                        shape = CircleShape,
                        spotColor = if (isSending) Theme.amber else Theme.redBright
                    )
                    .background(buttonColor, CircleShape)
                    .pointerInput(sent, canSwipe) {
                        detectTapGestures(
                            onPress = {
                                if (!sent && !isSending) {
                                    view.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS)
                                    isSending = true
                                    coroutineScope.launch {
                                        bleManager.triggerSOS()
                                        delay(1500)
                                        isSending = false
                                        sent = true
                                        appState.sosActive = true
                                    }
                                } else if (sent && !canSwipe) {
                                    isHolding = true
                                    holdProgress = 0f

                                    var lastMilestone = 0
                                    val job = coroutineScope.launch {
                                        val startTime = System.currentTimeMillis()
                                        while (holdProgress < 100f) {
                                            delay(16)
                                            val elapsed = System.currentTimeMillis() - startTime
                                            holdProgress = ((elapsed / 5000f) * 100f).coerceAtMost(100f)
                                            // Haptic feedback at 25/50/75/100% milestones
                                            val milestone = (holdProgress / 25f).toInt()
                                            if (milestone > lastMilestone) {
                                                lastMilestone = milestone
                                                view.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS)
                                            }
                                            if (holdProgress >= 100f) {
                                                canSwipe = true
                                                isHolding = false
                                            }
                                        }
                                    }

                                    tryAwaitRelease()
                                    job.cancel()
                                    isHolding = false
                                    if (holdProgress < 100f) {
                                        holdProgress = 0f
                                        canSwipe = false
                                    }
                                }
                            }
                        )
                    }
                    .pointerInput(canSwipe) {
                        if (sent && canSwipe) {
                            detectDragGestures(
                                onDrag = { change, dragAmount ->
                                    change.consume()
                                    fingerX += dragAmount.x
                                    swipeProgress = if (fingerX > 0) {
                                        ((fingerX / 150f) * 100f).coerceIn(0f, 100f)
                                    } else {
                                        0f
                                    }
                                },
                                onDragEnd = {
                                    if (swipeProgress > 50f) {
                                        bleManager.cancelSOS()
                                        sent = false
                                        canSwipe = false
                                        swipeProgress = 0f
                                        fingerX = 0f
                                        appState.sosActive = false
                                    } else {
                                        swipeProgress = 0f
                                        fingerX = 0f
                                    }
                                }
                            )
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                // Hold Gradient Overlay
                if (sent && isHolding) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(CircleShape)
                            .background(
                                Brush.linearGradient(
                                    0.0f to Theme.redBright,
                                    (holdProgress / 100f) to Theme.amber,
                                    1.0f to Theme.redBright
                                )
                            )
                    )
                }

                // Split Reveal Shape for Swipe
                if (sent && canSwipe && swipeProgress > 0f) {
                    val progressWidth = 0.5f + (swipeProgress / 100f) * 0.5f
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.CenterStart) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(progressWidth)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(topStartPercent = 50, bottomStartPercent = 50))
                                .background(Theme.redBright)
                        )
                    }
                }

                // Button label
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    val offsetTextX = if (sent && canSwipe && swipeProgress > 30f) fingerX * 0.3f else 0f
                    when {
                        sent && canSwipe -> Text(
                            text = if (swipeProgress > 30f) "Cancel" else "Swipe",
                            fontSize = 32.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            letterSpacing = 2.sp,
                            modifier = Modifier.offset(x = offsetTextX.dp)
                        )
                        !sent && !isSending -> Text(
                            text = "SOS",
                            fontSize = 36.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            letterSpacing = 3.sp
                        )
                        else -> {} // sending / sent states show no main label
                    }
                    if (isSending) {
                        Text("Sending...", fontSize = 12.sp, color = Color.White.copy(alpha = 0.9f))
                    } else if (sent && !canSwipe && !isHolding) {
                        Text("Location Sent", fontSize = 12.sp, color = Color.White.copy(alpha = 0.9f))
                    } else if (sent && isHolding) {
                        Text("${holdProgress.toInt()}%", fontSize = 12.sp, color = Color.White.copy(alpha = 0.9f))
                    }
                }
            }

            // Hint text — centered below button
            val hintText = when {
                !sent && !isSending -> "Tap to send location"
                sent && !isHolding && !canSwipe -> "Hold to cancel"
                sent && isHolding -> "Hold ${(5 - (holdProgress / 100f) * 5).toInt()}s..."
                sent && canSwipe -> if (swipeProgress > 0) "Swipe: ${swipeProgress.toInt()}%" else "Swipe left to right to cancel"
                else -> ""
            }

            if (hintText.isNotEmpty()) {
                Text(
                    text = hintText,
                    fontSize = 14.sp,
                    color = Theme.textSecondary
                )
            }
        }
    }
}
