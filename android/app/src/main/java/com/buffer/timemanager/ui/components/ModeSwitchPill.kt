package com.buffer.timemanager.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import com.buffer.timemanager.ui.theme.LocalIsDarkTheme
import kotlinx.coroutines.launch

/**
 * 页头右侧的「换一屏」胶囊：统计的 统计/生活小票/周历、Deepen 的 专注/习惯 共用。
 *
 * 只显示「下一个」的名字，点一下就走过去；高光从左边掠到右边，
 * 页面本身用 [ModeEntrance] 上推淡入，两边的手感因此一致。
 */
@Composable
fun ModeSwitchPill(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val dark = LocalIsDarkTheme.current
    val haptics = LocalHapticFeedback.current
    val interaction = remember { MutableInteractionSource() }
    val scope = rememberCoroutineScope()
    val sweep = remember { Animatable(0f) }
    val accented = MaterialTheme.colorScheme.primary
    Box(
        modifier = modifier
            .width(108.dp)
            .height(34.dp)
            .liquidPress(interaction)
            .clip(CircleShape)
            .background(
                Brush.verticalGradient(
                    listOf(
                        accented.copy(alpha = if (dark) 0.24f else 0.14f),
                        Color.White.copy(alpha = if (dark) 0.06f else 0.16f),
                    ),
                ),
            )
            .drawBehind {
                val progress = sweep.value
                if (progress in 0.001f..0.999f) {
                    val band = size.width * 0.55f
                    val left = (size.width + band) * progress - band
                    drawRect(
                        brush = Brush.horizontalGradient(
                            0f to Color.Transparent,
                            0.45f to Color.White.copy(alpha = if (dark) 0.20f else 0.55f),
                            1f to Color.Transparent,
                            startX = left,
                            endX = left + band,
                        ),
                    )
                }
            }
            .clickable(interactionSource = interaction, indication = null) {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                scope.launch {
                    sweep.snapTo(0f)
                    sweep.animateTo(1f, tween(durationMillis = 320, easing = FastOutSlowInEasing))
                    sweep.snapTo(0f)
                }
                onClick()
            },
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(14.dp),
                tint = accented,
            )
            Spacer(Modifier.width(5.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
            )
        }
    }
}

/** 换页时的入场：轻轻上推 + 淡入，弹簧收尾。统计三态与 Deepen 两态共用。 */
@Composable
fun ModeEntrance(key: Any?, content: @Composable () -> Unit) {
    val progress = remember { Animatable(0f) }
    LaunchedEffect(key) {
        progress.snapTo(0f)
        progress.animateTo(1f, spring(dampingRatio = 0.78f, stiffness = 460f))
    }
    Box(
        modifier = Modifier
            .graphicsLayer {
                val p = progress.value
                alpha = (p * 1.8f).coerceAtMost(1f)
                translationY = (1f - p) * 12.dp.toPx()
                scaleX = 0.99f + 0.01f * p
                scaleY = 0.99f + 0.01f * p
            },
    ) {
        content()
    }
}
