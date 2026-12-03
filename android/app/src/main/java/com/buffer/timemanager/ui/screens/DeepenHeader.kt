package com.buffer.timemanager.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.buffer.timemanager.ui.components.PageHeader
import com.buffer.timemanager.ui.components.liquidPress
import com.buffer.timemanager.ui.theme.LocalIsDarkTheme
import com.buffer.timemanager.ui.tour.tourAnchor

/**
 * Deepen 页的页头：左边是名字，右边是「专注 / 习惯」的切换。
 *
 * 切换时那块底不做瞬切：跟着选中项滑过去，拉长一点再收圆——和设置里的开关同一种手感。
 */
@Composable
fun DeepenHeader(
    focus: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
    horizontalPadding: Dp = 0.dp,
) {
    val dark = LocalIsDarkTheme.current
    val accent = MaterialTheme.colorScheme.primary
    PageHeader(
        title = "Deepen",
        modifier = modifier,
        horizontalPadding = horizontalPadding,
        trailing = {
            BoxWithConstraints(
                modifier = Modifier
                    .width(126.dp)
                    .height(36.dp)
                    .clip(CircleShape)
                    .background(
                        MaterialTheme.colorScheme.onSurface.copy(alpha = if (dark) 0.12f else 0.06f),
                    )
                    .border(
                        width = 0.6.dp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f),
                        shape = CircleShape,
                    )
                    .padding(3.dp)
                    .tourAnchor("deepen.switch"),
            ) {
                val cell = (maxWidth - 0.dp) / 2
                val thumbX by animateDpAsState(
                    targetValue = if (focus) 0.dp else cell,
                    animationSpec = spring(dampingRatio = 0.52f, stiffness = 500f),
                    label = "deepenThumb",
                )
                val stretch = remember { Animatable(0f) }
                var primed by remember { mutableStateOf(false) }
                LaunchedEffect(focus) {
                    if (!primed) {
                        primed = true
                        return@LaunchedEffect
                    }
                    stretch.snapTo(0f)
                    stretch.animateTo(0.16f, tween(110, easing = FastOutSlowInEasing))
                    stretch.animateTo(0f, spring(dampingRatio = 0.44f, stiffness = 480f))
                }
                Box(
                    modifier = Modifier
                        .offset(x = thumbX)
                        .width(cell)
                        .fillMaxHeight()
                        .graphicsLayer {
                            scaleX = 1f + stretch.value
                            scaleY = 1f - stretch.value * 0.24f
                        }
                        .clip(RoundedCornerShape(50))
                        .background(accent.copy(alpha = 0.18f))
                        .border(0.8.dp, accent.copy(alpha = 0.30f), RoundedCornerShape(50)),
                )
                Row(modifier = Modifier.fillMaxHeight(), verticalAlignment = Alignment.CenterVertically) {
                    SegChip("专注", focus, Modifier.width(cell), accent, onToggle)
                    SegChip("习惯", !focus, Modifier.width(cell), accent, onToggle)
                }
            }
        },
    )
}

@Composable
private fun SegChip(
    text: String,
    selected: Boolean,
    modifier: Modifier,
    accent: androidx.compose.ui.graphics.Color,
    onClick: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier = modifier
            .fillMaxHeight()
            .liquidPress(interaction, scale = 0.94f)
            .clip(RoundedCornerShape(50))
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = !selected,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = if (selected) accent else cs.onSurfaceVariant.copy(alpha = 0.7f),
        )
    }
}
