package com.buffer.timemanager.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue

/**
 * 全局「静止态」。
 *
 * 弹层打开时整页会被高斯模糊，模糊层下面是看不清的 —— 这时候再让波纹、呼吸、
 * 背景时钟继续每帧重绘就是纯浪费。所以这里用一个全局开关把这些「一直在动」的东西
 * 停掉：模糊只在开场算一次，之后每一帧都是同一张图。
 *
 * - [setBusy] 由 BufferRoot 写入：它自己管理的弹层（编辑、日历、随手记浮层等）。
 * - [hold] / [release] 给页面内自己开的弹窗用（DialogShell 统一持有），关掉后再松开。
 */
object Stillness {

    private var base by mutableStateOf(false)
    private var holds by mutableIntStateOf(0)

    /** 读它就会跟着变：动画、Effect 的 key 都用这个值。 */
    val active: Boolean
        get() = base || holds > 0

    fun setBusy(busy: Boolean) {
        base = busy
    }

    fun hold() {
        holds++
    }

    fun release() {
        if (holds > 0) holds--
    }
}

/**
 * 页面内弹窗用它占住静止态，销毁时自动松开。
 * 抽成一个小函数是为了每个弹窗都只写一行，且不会忘记 onDispose。
 */
@Composable
fun HoldStillness(active: Boolean = true) {
    DisposableEffect(active) {
        if (active) Stillness.hold()
        onDispose {
            if (active) Stillness.release()
        }
    }
}
