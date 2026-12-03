package com.buffer.timemanager.ui.liquid

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import com.buffer.timemanager.ui.theme.LocalIsDarkTheme

/** 浮在页面之上的玻璃底栏。与经典版不同：没有整条底板压边，只有一颗会滑动的「透镜」。 */
@Composable
fun LiquidDock(
    icons: List<ImageVector>,
    labels: List<String>,
    current: Int,
    onChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val dark = LocalIsDarkTheme.current
    val haptic = LocalHapticFeedback.current
    val inset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(bottom = inset + 10.dp)
            .padding(horizontal = 18.dp),
        contentAlignment = Alignment.BottomCenter,
    ) {
        LiquidGlass(
            modifier = Modifier.fillMaxWidth().height(66.dp),
            shape = RoundedCornerShape(33.dp),
            cornerRadius = 33.dp,
            tintAlpha = 0.12f,
            elevation = 24.dp,
        ) {
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val count = icons.size.coerceAtLeast(1)
                val itemW = maxWidth / count
                val target = itemW * current
                val lensX by animateDpAsState(
                    targetValue = target,
                    animationSpec = spring(dampingRatio = 0.42f, stiffness = 420f),
                    label = "lens",
                )
                // 滑动透镜：跟着选中项走的一小颗玻璃
                Box(
                    Modifier
                        .padding(top = 8.dp)
                        .size(50.dp)
                        .offset(x = lensX + itemW / 2 - 25.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = if (dark) 0.10f else 0.30f)),
                )
                Row(Modifier.fillMaxWidth().height(66.dp), verticalAlignment = Alignment.CenterVertically) {
                    icons.forEachIndexed { index, icon ->
                        val selected = index == current
                        Box(
                            Modifier
                                .width(itemW)
                                .height(66.dp)
                                .clickable(
                                    interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                                    indication = null,
                                ) {
                                    if (index != current) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onChange(index)
                                    }
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = icon,
                                contentDescription = labels.getOrNull(index),
                                modifier = Modifier.size(24.dp).graphicsLayer {
                                    val s = if (selected) 1.12f else 0.94f
                                    scaleX = s
                                    scaleY = s
                                    alpha = if (selected) 1f else 0.48f
                                },
                                tint = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }
            }
        }
    }
}

/** 页面切换：只做「轻缩放 + 淡入」，不复用整页透明度遮罩，避免闪屏。 */
@Composable
fun LiquidPage(index: Int, content: @Composable () -> Unit) {
    val enter = remember(index) { Animatable(0f) }
    LaunchedEffect(index) {
        enter.snapTo(0.97f)
        enter.animateTo(1f, spring(dampingRatio = 0.42f, stiffness = 460f))
    }
    Box(
        Modifier.fillMaxWidth().graphicsLayer {
            scaleX = enter.value
            scaleY = enter.value
            alpha = ((enter.value - 0.97f) / 0.03f).coerceIn(0f, 1f)
        },
    ) { content() }
}
