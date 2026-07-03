package com.example.bletest.features.education

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowForward
import androidx.compose.material.icons.filled.DirectionsWalk
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.bletest.theme.Theme

/**
 * Collapsible card that shows turn-by-turn navigation steps received from
 * the server after AI analysis.  While no steps are available yet, a concise
 * set of built-in emergency guidelines is displayed instead.
 *
 * @param steps  List of instruction strings returned by the server.
 *               Empty list = show default emergency guidelines.
 */
@Composable
fun StepByStepInstructionsView(steps: List<String> = emptyList()) {
    var isExpanded by remember { mutableStateOf(false) }

    // Auto-expand when new steps arrive from the server
    LaunchedEffect(steps) {
        if (steps.isNotEmpty()) isExpanded = true
    }

    val hasServerSteps = steps.isNotEmpty()

    // Default offline guidelines shown before the server responds
    val defaultSteps = listOf(
        "Stay calm and assess your surroundings.",
        "Press the SOS button to broadcast your location.",
        "Follow the AI Safe Route map to the nearest assembly point.",
        "Check Family Status for updates on your contacts.",
        "Keep your device charged and BLE hub connected."
    )

    val displaySteps = if (hasServerSteps) steps else defaultSteps

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(elevation = 8.dp, shape = RoundedCornerShape(16.dp))
            .background(Theme.surface, shape = RoundedCornerShape(16.dp))
    ) {
        // ── Header ──────────────────────────────────────────────────────────
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { isExpanded = !isExpanded }
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Default.List,
                contentDescription = "Steps",
                tint = Theme.gold,
                modifier = Modifier.size(22.dp)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (hasServerSteps) "Navigation Steps" else "Emergency Guidelines",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Medium,
                    color = Theme.textPrimary
                )
                if (hasServerSteps) {
                    Text(
                        text = "${displaySteps.size} steps from AI analysis",
                        fontSize = 11.sp,
                        color = Theme.textSecondary
                    )
                }
            }
            Icon(
                imageVector = if (isExpanded) Icons.Default.KeyboardArrowDown
                              else Icons.Default.KeyboardArrowRight,
                contentDescription = "Toggle",
                tint = Theme.textSecondary,
                modifier = Modifier.size(20.dp)
            )
        }

        // ── Steps list ──────────────────────────────────────────────────────
        AnimatedVisibility(
            visible = isExpanded,
            enter = expandVertically(animationSpec = tween(300)) + fadeIn(animationSpec = tween(300)),
            exit  = shrinkVertically(animationSpec = tween(300)) + fadeOut(animationSpec = tween(300))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                displaySteps.forEachIndexed { index, step ->
                    StepRow(
                        index      = index,
                        text       = step,
                        isServer   = hasServerSteps,
                        totalSteps = displaySteps.size
                    )
                }
            }
        }
    }
}

@Composable
private fun StepRow(index: Int, text: String, isServer: Boolean, totalSteps: Int) {
    // Pick an icon based on the step content when server steps are available
    val icon: ImageVector = when {
        !isServer -> Icons.Default.List
        index == 0 -> Icons.Default.Refresh          // "Leave the building"
        index == totalSteps - 1 -> Icons.Default.Place // "Arrived"
        text.contains("walk", ignoreCase = true) && text.contains("turn", ignoreCase = true)
            -> Icons.Default.ArrowForward
        text.contains("walk", ignoreCase = true) -> Icons.Default.DirectionsWalk
        else -> Icons.Default.ArrowForward
    }

    val accentColor = when {
        !isServer -> Theme.gold
        index == 0 -> Theme.orange
        index == totalSteps - 1 -> Theme.green
        else -> Theme.blue
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(accentColor.copy(alpha = 0.07f))
            .padding(12.dp),
        verticalAlignment = Alignment.Top
    ) {
        // Step number badge
        Box(
            modifier = Modifier
                .size(26.dp)
                .clip(CircleShape)
                .background(accentColor),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "${index + 1}",
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White
            )
        }
        Spacer(modifier = Modifier.width(10.dp))
        // Icon beside number
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = accentColor,
            modifier = Modifier
                .size(20.dp)
                .padding(top = 3.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = text,
            fontSize = 14.sp,
            color = Theme.textPrimary,
            modifier = Modifier.weight(1f)
        )
    }
}
