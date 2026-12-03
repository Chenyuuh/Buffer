package com.buffer.timemanager.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.buffer.timemanager.ui.theme.LocalIsDarkTheme
import com.buffer.timemanager.ui.components.PageHeader
import com.buffer.timemanager.ui.tour.tourAnchor

/**
 * Deepen 页的页头：左边是名字，右边是「专注 / 习惯」的切换。
 *
 * 两个页面共用同一个页头，切换时位置不会跳——这也是 v4.0.8 修过的老毛病。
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
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(
                        MaterialTheme.colorScheme.onSurface.copy(
                            alpha = if (LocalIsDarkTheme.current) 0.10f else 0.06f,
                        )
                    )
                    .padding(3.dp)
                    .tourAnchor("deepen.switch"),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                SegChip("专注", focus, onToggle)
                SegChip("习惯", !focus, onToggle)
            }
        },
    )
}

@Composable
private fun SegChip(text: String, selected: Boolean, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Box(
        modifier = Modifier
            .height(30.dp)
            .clip(RoundedCornerShape(50))
            .background(if (selected) cs.primary.copy(alpha = 0.16f) else cs.surface.copy(alpha = 0f))
            .clickable(enabled = !selected, onClick = onClick)
            .padding(horizontal = 13.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
            color = if (selected) cs.primary else cs.onSurfaceVariant.copy(alpha = 0.7f),
        )
    }
}
