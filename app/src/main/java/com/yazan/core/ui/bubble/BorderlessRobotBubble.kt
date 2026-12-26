package com.yazan.core.ui.bubble

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ai.assistance.operit.R
import com.yazan.core.state.YazanRuntimeState

/**
 * Pure borderless floating robot mascot matching approved yazan_ui_v2.html:
 * - Single tap: opens the clean 4-action quick popover
 * - Double tap: toggles voice listening immediately
 * - Long press (+ haptic): emergency stop for any active loop
 * - Always visible by default; hides ONLY on "اذهب" / "go away"
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun BorderlessRobotBubble(
    state: YazanRuntimeState,
    onToggleMenu: () -> Unit,
    onTalkNow: () -> Unit,
    onToggleSafeMode: () -> Unit,
    onEmergencyStop: () -> Unit,
    onHideGoAway: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (!state.bubbleVisible) return
    val haptic = LocalHapticFeedback.current

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.Start,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (state.bubbleExpanded) {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = Color(0xF0161A20),
                modifier = Modifier
                    .width(172.dp)
                    .shadow(16.dp, RoundedCornerShape(18.dp)),
            ) {
                Column(modifier = Modifier.padding(6.dp)) {
                    QuickMenuRow("تحدث الآن", Color(0xFFF3F4F6), onTalkNow)
                    QuickMenuRow(
                        if (state.safeModeEnabled) "إيقاف الوضع الآمن" else "الوضع الآمن",
                        if (state.safeModeEnabled) Color(0xFFF59E0B) else Color(0xFFF3F4F6),
                        onToggleSafeMode,
                    )
                    QuickMenuRow("توقف فوري", Color(0xFFF87171), onEmergencyStop, bold = true)
                    QuickMenuRow("اذهب (إخفاء)", Color(0xFF8B93A1), onHideGoAway)
                }
            }
        }

        // Pure borderless floating robot icon (no box, no outer ring, soft drop glow only)
        Icon(
            painter = painterResource(id = R.drawable.ic_yazan_robot),
            contentDescription = "يزن",
            tint = Color.Unspecified,
            modifier = Modifier
                .size(40.dp)
                .combinedClickable(
                    onClick = onToggleMenu,
                    onDoubleClick = onTalkNow,
                    onLongClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onEmergencyStop()
                    },
                ),
        )
    }
}

@Composable
private fun QuickMenuRow(
    label: String,
    color: Color,
    onClick: () -> Unit,
    bold: Boolean = false,
) {
    Text(
        text = label,
        color = color,
        fontSize = 13.sp,
        fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Normal,
        textAlign = TextAlign.Start,
        modifier = Modifier
            .fillMaxWidth()
            .background(Color.Transparent, RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 9.dp),
    )
}
