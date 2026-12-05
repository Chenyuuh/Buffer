package com.buffer.timemanager.ui.screens

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.buffer.timemanager.ui.components.ModeSwitchPill
import com.buffer.timemanager.ui.components.PageHeader
import com.buffer.timemanager.ui.tour.tourAnchor

/**
 * Deepen 页的页头：左边是名字，右边是「专注 / 习惯」的切换。
 *
 * 和统计页的「统计 / 生活小票 / 周历」用同一颗 [ModeSwitchPill]：
 * 只显示下一个视图的名字，点一下走过去，手感与统计页完全一致。
 */
@Composable
fun DeepenHeader(
    focus: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
    horizontalPadding: Dp = 0.dp,
) {
    PageHeader(
        title = "Deepen",
        modifier = modifier,
        horizontalPadding = horizontalPadding,
        trailing = {
            ModeSwitchPill(
                label = if (focus) "习惯" else "专注",
                icon = if (focus) Icons.Rounded.CheckCircle else Icons.Rounded.Timer,
                onClick = onToggle,
                modifier = Modifier.tourAnchor("deepen.switch"),
            )
        },
    )
}
