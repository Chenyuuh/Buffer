package com.buffer.timemanager.ui.theme

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer

/**
 * 全 App 唯一的动效基线。
 *
 * 时长只有三档，曲线只有两条 —— 任何新动效都从这里取，不要再手写 220/300/450。
 * - [Quick]  140ms：按压回弹、退场、颜色微调这类「贴手」的动作。
 * - [Base]   240ms：默认值，列表入场、弹窗淡出、Tab 切换。
 * - [Slow]   320ms：数字滚动、水位这类需要被看见的过渡。
 *
 * 曲线：[standard] 是 Material 的 FastOutSlowIn，[emphasized] 更「快进慢出」，
 * 用于 Tab 这种需要方向感的位移。
 *
 * 弹簧三档：手感从「弹」到「稳」，别再各自写 damping/stiffness。
 * - [Bouncy] 0.55 / 520：有明显回弹，只给位移和缩放用（文字不要用）。
 * - [Soft]   0.78 / 380：轻微过冲，列表、卡片入场。
 * - [Gentle] 0.90 / 240：几乎不过冲，大块内容的尺寸/透明度。
 */
object Motion {
    const val Quick = 140
    const val Base = 240
    const val Slow = 320

    /** 回弹专用全长（去 110 + 回 110）：Chip 选中时的 1.0 → 1.06 → 1.0。 */
    const val Bounce = 220

    val standard: Easing = FastOutSlowInEasing

    /** 起步猛、收尾长：位移过渡用它才有「被甩出去又稳住」的手感。 */
    val emphasized: Easing = CubicBezierEasing(0.2f, 0f, 0f, 1f)

    /** 明显回弹：卡片下沉、Tab 位移、开关滑块这类「有质量」的东西。 */
    val Bouncy: SpringSpec<Float> = spring(dampingRatio = 0.55f, stiffness = 520f)

    /** 轻微过冲：列表入场、弹窗缩放，比 [Bouncy] 稳一档。 */
    val Soft: SpringSpec<Float> = spring(dampingRatio = 0.78f, stiffness = 380f)

    /** 几乎不过冲：大块内容、颜色与高度过渡。 */
    val Gentle: SpringSpec<Float> = spring(dampingRatio = 0.9f, stiffness = 240f)
}

/**
 * 任意类型的弹簧：默认 0.7 / 420 —— 比 [Motion.Bouncy] 稳、比 [Motion.Gentle] 快。
 * 需要给 Dp / IntSize / Offset 上弹簧时用它，避免每处手写参数。
 */
fun <T> springOf(damping: Float = 0.7f, stiffness: Float = 420f): SpringSpec<T> =
    spring(dampingRatio = damping, stiffness = stiffness)

/**
 * 按下缩到 [scale]、松手弹回 1，弹簧 0.42 / 700 —— 比 [Motion.Bouncy] 更急，
 * 手感是「按下去被吸住、松手弹回来」。
 *
 * [interactionSource] 传自己的 source（和 `clickable` 共用一个），
 * 不传就退化成纯视觉修饰（永远不会被按下）。
 */
@Composable
fun Modifier.springPress(
    scale: Float = 0.97f,
    interactionSource: MutableInteractionSource? = null,
): Modifier {
    val source = interactionSource ?: remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val factor = remember { Animatable(1f) }
    var hasPressed by remember { mutableStateOf(false) }
    LaunchedEffect(pressed) {
        if (pressed) {
            hasPressed = true
            factor.animateTo(scale, spring(dampingRatio = 0.55f, stiffness = 720f))
        } else if (hasPressed) {
            // 松手先过冲到 1.03 再落回：整页的点按都有一下「弹」
            factor.animateTo(1.03f, tween(90))
            factor.animateTo(1f, spring(dampingRatio = 0.30f, stiffness = 420f))
            hasPressed = false
        }
    }
    return graphicsLayer {
        val s = factor.value
        scaleX = s
        scaleY = s
    }
}
