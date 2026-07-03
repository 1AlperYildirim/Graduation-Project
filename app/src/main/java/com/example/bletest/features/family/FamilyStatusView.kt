package com.example.bletest.features.family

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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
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
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.Normalizer

@Composable
fun FamilyStatusView(appState: AppState) {
    var isExpanded by remember { mutableStateOf(false) }
    var highlightedMemberID by remember { mutableStateOf<Int?>(null) }
    var memberPopupText by remember { mutableStateOf<String?>(null) }
    val coroutineScope = rememberCoroutineScope()

    val mockFamily = listOf(
        FamilyMember(1, "Ayşe", FamilyStatus.Safe, "Safe Zone A", "2 min ago"),
        FamilyMember(2, "Banu", FamilyStatus.Safe, "Assembly Point 2", "5 min ago"),
        FamilyMember(3, "Can", FamilyStatus.Safe, "Safe Zone B", "1 min ago"),
        FamilyMember(4, "Deniz", FamilyStatus.Unknown, "Last seen: Home", "15 min ago"),
        FamilyMember(5, "Efe", FamilyStatus.Unknown, "Last seen: Work", "20 min ago")
    )

    val safeCount = mockFamily.count { it.status == FamilyStatus.Safe }

    // Swift'teki applyRequestedFamilyFocusIfNeeded karşılığı (Sesli asistan vb. için)
    LaunchedEffect(appState.requestedFamilyExpand, appState.familyExpandRequestToken) {
        if (appState.requestedFamilyExpand || appState.requestedFamilyMemberQuery != null) {
            isExpanded = true
            appState.requestedFamilyExpand = false

            val query = appState.requestedFamilyMemberQuery
            appState.requestedFamilyMemberQuery = null

            if (query != null) {
                // 'it' yerine 'familyMember' ismi veriyoruz ki derleyici şaşırmasın
                val member = mockFamily.find { familyMember ->
                    val normMemberName = normalizeName(familyMember.name)
                    val normQuery = normalizeName(query)
                    normMemberName == normQuery || normMemberName.contains(normQuery) || normQuery.contains(normMemberName)
                }

                if (member != null) {
                    highlightedMemberID = member.id
                    val statusText = if (member.status == FamilyStatus.Safe) "Safe" else "Unknown"
                    memberPopupText = "${member.name}: $statusText • ${member.location}"

                    coroutineScope.launch {
                        delay(3200)
                        highlightedMemberID = null
                    }
                } else {
                    // String manipülasyonundaki hatayı engellemek için
                    val displayQuery = query.replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }
                    memberPopupText = "No family member matched $displayQuery"
                    highlightedMemberID = null
                }

                coroutineScope.launch {
                    delay(2600)
                    memberPopupText = null
                }
            }
        }
    }

    Box {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .shadow(elevation = 8.dp, shape = RoundedCornerShape(16.dp))
                .background(Theme.surface, shape = RoundedCornerShape(16.dp))
        ) {
            // Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { isExpanded = !isExpanded }
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Default.Group,
                    contentDescription = "Family",
                    tint = Theme.gold,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "$safeCount/${mockFamily.size}",
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                    color = Theme.textPrimary
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Family Members Safe",
                    fontSize = 14.sp,
                    color = Theme.textSecondary
                )
                Spacer(modifier = Modifier.weight(1f))
                Icon(
                    imageVector = if (isExpanded) Icons.Default.KeyboardArrowDown else Icons.Default.KeyboardArrowRight,
                    contentDescription = "Expand",
                    tint = Theme.textSecondary,
                    modifier = Modifier.size(20.dp)
                )
            }

            // Details
            AnimatedVisibility(
                visible = isExpanded,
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
                    mockFamily.forEach { member ->
                        FamilyMemberRow(
                            member = member,
                            isHighlighted = highlightedMemberID == member.id
                        )
                    }
                }
            }
        }

        // Popup Overlay
        if (memberPopupText != null) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp),
                contentAlignment = Alignment.TopCenter
            ) {
                Text(
                    text = memberPopupText!!,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Theme.textPrimary,
                    modifier = Modifier
                        .background(Theme.highlight, shape = CircleShape)
                        .border(1.dp, Theme.amber.copy(alpha = 0.35f), CircleShape)
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                )
            }
        }
    }
}

@Composable
fun FamilyMemberRow(member: FamilyMember, isHighlighted: Boolean) {
    val bgColor = if (isHighlighted) Theme.highlight else Color.Transparent
    val borderColor = if (isHighlighted) Theme.amber else Color.Transparent

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(bgColor, RoundedCornerShape(10.dp))
            .border(1.4.dp, borderColor, RoundedCornerShape(10.dp))
            .padding(vertical = 8.dp, horizontal = 10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = if (member.status == FamilyStatus.Safe) Icons.Default.CheckCircle else Icons.Default.Info,
                contentDescription = "Status",
                tint = if (member.status == FamilyStatus.Safe) Theme.green else Theme.orange,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = member.name,
                fontSize = 16.sp,
                fontWeight = FontWeight.Medium,
                color = Theme.textPrimary
            )
        }
        Text(text = member.location, fontSize = 12.sp, color = Theme.textSecondary)
        Text(text = member.lastSeen, fontSize = 11.sp, color = Theme.textSecondary)
    }
}

// Swift'in locale ve diacritic temizleme fonksiyonunun karşılığı
private fun normalizeName(raw: String): String {
    val normalized = Normalizer.normalize(raw, Normalizer.Form.NFD)
    val noDiacritics = normalized.replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
    return noDiacritics.uppercase()
        .replace(Regex("[^A-Z0-9 ]+"), " ")
        .replace(Regex("\\s+"), " ")
        .trim()
}