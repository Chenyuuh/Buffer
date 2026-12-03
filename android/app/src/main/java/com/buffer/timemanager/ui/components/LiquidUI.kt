package com.buffer.timemanager.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.buffer.timemanager.ui.theme.LocalIsDarkTheme

/**
 * 液态按压：按下缩到 [scale]，松手用带过冲的弹簧弹回。
 *
 * 和 [tapScale] 的区别只在弹簧——这里 0.34 / 620，会比开关滑块多弹一下，
 * 用在「按钮」而不是「整行卡片」上，才不会让列表看起来在抖。
 */
@Composable
fun Modifier.liquidPress(
    interactionSource: MutableInteractionSource,
    scale: Float = 0.93f,
): Modifier {
    val pressed by interactionSource.collectIsPressedAsState()
    val factor by animateFloatAsState(
        targetValue = if (pressed) scale else 1f,
        animationSpec = spring(dampingRatio = 0.34f, stiffness = 620f),
        label = "liquidPress",
    )
    return this.scale(factor)
}

/**
 * 统一样式的「文字按钮」：胶囊底 + 顶部高光 + 同页强调色描边，按下有回弹。
 *
 * 之前页面上大量交互文字是裸 [Text] + clickable，用户反馈「分不清哪些能点」，
 * 这里统一成看得见的按钮；强调色由调用方传页面自己的颜色（首页薄荷绿、统计琥珀等）。
 */
@Composable
fun LiquidTextButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    accent: Color = MaterialTheme.colorScheme.primary,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    destructive: Boolean = false,
    height: Dp = 36.dp,
    fontSize: TextUnit = 13.5.sp,
    horizontalPadding: Dp = 14.dp,
) {
    val dark = LocalIsDarkTheme.current
    val haptics = LocalHapticFeedback.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()

    val tint = when {
        !enabled -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
        destructive -> MaterialTheme.colorScheme.error
        else -> accent
    }
    val fillAlpha by animateColorAsState(
        targetValue = tint.copy(alpha = if (pressed) 0.26f else if (dark) 0.16f else 0.13f),
        animationSpec = spring(dampingRatio = 0.7f, stiffness = 520f),
        label = "liquidButtonFill",
    )
    val shape = CircleShape

    Row(
        modifier = modifier
            .heightIn(min = 44.dp)
            .liquidPress(interaction)
            .clip(shape)
            .background(
                Brush.verticalGradient(
                    listOf(
                        Color.White.copy(alpha = if (dark) 0.10f else 0.34f),
                        Color.Transparent,
                    ),
                ),
            )
            .background(fillAlpha)
            .drawBehind {
                // 顶部一道很窄的高光，让它像有厚度的软胶囊，而不是纯色标签
                drawRect(
                    brush = Brush.verticalGradient(
                        listOf(Color.White.copy(alpha = if (dark) 0.12f else 0.42f), Color.Transparent),
                        endY = size.height * 0.55f,
                    ),
                )
            }
            .border(
                width = 0.8.dp,
                color = tint.copy(alpha = if (enabled) 0.34f else 0.18f),
                shape = shape,
            )
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
            ) {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            }
            .padding(horizontal = horizontalPadding),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(15.dp))
            Spacer(Modifier.width(6.dp))
        }
        Text(
            text = text,
            color = tint,
            fontSize = fontSize,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
        )
    }
}

/**
 * 复选框式的小圆：给「清单 / 选项」用，选中时中心有勾、外圈轻微回弹。
 * 目前主要给设置页与记录页的筛选胶囊兜底，保持和液态按钮同一种手感。
 */
@Composable
fun LiquidDot(
    selected: Boolean,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    val scale by animateFloatAsState(
        targetValue = if (selected) 1f else 0.72f,
        animationSpec = spring(dampingRatio = 0.42f, stiffness = 520f),
        label = "liquidDot",
    )
    Box(
        modifier = modifier
            .size(18.dp)
            .scale(scale)
            .clip(CircleShape)
            .background(if (selected) accent else Color.Transparent)
            .border(
                width = 1.4.dp,
                color = if (selected) accent else accent.copy(alpha = 0.35f),
                shape = CircleShape,
            ),
    )
}
