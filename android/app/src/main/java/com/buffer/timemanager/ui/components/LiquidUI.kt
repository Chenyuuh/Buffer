package com.buffer.timemanager.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.composed
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.buffer.timemanager.ui.theme.LocalIsDarkTheme
import kotlinx.coroutines.launch

/**
 * 液态按压：按下缩到 [scale]，松手用带过冲的弹簧弹回。
 *
 * 和 [tapScale] 的区别只在弹簧——这里 0.34 / 620，会比开关滑块多弹一下，
 * 用在「按钮」而不是「整行卡片」上，才不会让列表看起来在抖。
 */
@Composable
fun Modifier.liquidPress(
    interactionSource: MutableInteractionSource,
    scale: Float = 0.90f,
): Modifier {
    val pressed by interactionSource.collectIsPressedAsState()
    val factor = remember { Animatable(1f) }
    var hasPressed by remember { mutableStateOf(false) }
    LaunchedEffect(pressed) {
        if (pressed) {
            hasPressed = true
            factor.animateTo(scale, spring(dampingRatio = 0.58f, stiffness = 720f))
        } else if (hasPressed) {
            // 松手先冲过 1 一点再落回：这就是「过冲 → 放大 → 回弹」
            factor.animateTo(1.045f, tween(90))
            factor.animateTo(1f, spring(dampingRatio = 0.28f, stiffness = 420f))
            hasPressed = false
        }
    }
    return this.graphicsLayer {
        val s = factor.value
        scaleX = s
        scaleY = s
    }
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
    /** true＝整颗都用强调色填满（像首页绿加号）；false＝只铺一层很淡的色雾。 */
    filled: Boolean = false,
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
    // 填充方式参考首页那颗绿加号：整颗都是颜色，靠「里面的光」而不是「外面一圈线」立起来。
    // 以前那圈 0.8dp 的灰/accent 描边在 28–32dp 的小按钮上会显得像贴纸，已去掉。
    val wash by animateColorAsState(
        targetValue = when {
            !enabled -> tint.copy(alpha = 0.06f)
            filled -> tint.copy(alpha = if (pressed) 0.98f else 0.92f)
            pressed -> tint.copy(alpha = if (dark) 0.28f else 0.22f)
            else -> tint.copy(alpha = if (dark) 0.18f else 0.13f)
        },
        animationSpec = spring(dampingRatio = 0.7f, stiffness = 520f),
        label = "liquidButtonWash",
    )
    val shape = CircleShape
    val label = if (filled) MaterialTheme.colorScheme.onPrimary else tint

    Row(
        modifier = modifier
            .heightIn(min = height)
            .liquidPress(interaction)
            .clip(shape)
            .background(wash)
            .drawBehind {
                // 顶部内高光：一条从白到透明的窄弧，模拟玻璃边缘被光扫到，
                // 不画整圈描边，所以小按钮上也不会出现一条突兀的线。
                drawRect(
                    brush = Brush.verticalGradient(
                        listOf(
                            if (filled) Color.White.copy(alpha = 0.34f)
                            else Color.White.copy(alpha = if (dark) 0.10f else 0.30f),
                            Color.Transparent,
                        ),
                        endY = size.height * 0.62f,
                    ),
                )
            }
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
            Icon(icon, contentDescription = null, tint = label, modifier = Modifier.size(15.dp))
            Spacer(Modifier.width(6.dp))
        }
        Text(
            text = text,
            color = label,
            fontSize = fontSize,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
        )
    }
}

/**
 * 一排等宽动作按钮（1×2、1×3 都用它排）：同组同高、不随字数缩。
 * 用法：[LiquidActionRow] 里每个 [LiquidActionButton] 传 `Modifier.weight(1f)`。
 */
@Composable
fun LiquidActionRow(
    modifier: Modifier = Modifier,
    content: @Composable RowScope.() -> Unit,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

/** 动作区里「占满一格」的按钮；本身不设宽度，由外层 weight 决定。 */
@Composable
fun LiquidActionButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    accent: Color = MaterialTheme.colorScheme.primary,
    filled: Boolean = false,
    destructive: Boolean = false,
    enabled: Boolean = true,
    height: Dp = 48.dp,
) {
    LiquidTextButton(
        text = text,
        onClick = onClick,
        modifier = modifier.heightIn(min = height),
        accent = accent,
        enabled = enabled,
        destructive = destructive,
        filled = filled,
        height = height,
        fontSize = 14.sp,
        horizontalPadding = 8.dp,
    )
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
                width = 1.2.dp,
                color = if (selected) accent else accent.copy(alpha = 0.22f),
                shape = CircleShape,
            ),
    )
}


private data class TapWave(val at: Offset, val progress: Animatable<Float, androidx.compose.animation.core.AnimationVector1D>)

/**
 * 落在空白处的一圈水波。
 *
 * 走 Initial 阶段只「看」不「吃」：按钮自己的点击、拖拽一点都不受影响，
 * 所以可以挂在整页根节点上，当作全 App 的轻反馈。
 */
@Composable
fun Modifier.liquidTapRipple(accent: Color = MaterialTheme.colorScheme.primary): Modifier = composed {
    val scope = rememberCoroutineScope()
    val waves = remember { mutableStateListOf<TapWave>() }
    this
        .pointerInput(Unit) {
            awaitPointerEventScope {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    event.changes.firstOrNull { it.pressed && !it.previousPressed }?.let { change ->
                        val wave = TapWave(change.position, Animatable(0f))
                        waves.add(wave)
                        if (waves.size > 6) waves.removeAt(0)
                        scope.launch {
                            wave.progress.animateTo(1f, tween(560))
                            waves.remove(wave)
                        }
                    }
                }
            }
        }
        .drawWithContent {
            drawContent()
            waves.forEach { wave ->
                val p = wave.progress.value
                val r = 16.dp.toPx() + 74.dp.toPx() * p
                drawCircle(
                    color = accent.copy(alpha = 0.20f * (1f - p)),
                    radius = r,
                    center = wave.at,
                    style = Stroke(width = 2.dp.toPx()),
                )
                drawCircle(
                    color = accent.copy(alpha = 0.06f * (1f - p)),
                    radius = r * 0.62f,
                    center = wave.at,
                )
            }
        }
}
