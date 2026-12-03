package com.buffer.timemanager.ui.theme

import androidx.compose.runtime.compositionLocalOf

/**
 * 一套 UI 皮肤。改动只影响绘制，不碰数据。
 *
 * 切换写在设置里，落盘后需要重启才能完全生效——背景、底部栏、弹窗、卡片
 * 在启动时就决定了走哪套绘制，热切换会有半秒的「两套皮同时在」的错位。
 */
enum class UIStyle(val key: String, val label: String) {
    CLASSIC("classic", "经典"),
    LIQUID("liquid", "液态玻璃"),
}

val LocalUIStyle = compositionLocalOf { UIStyle.CLASSIC }

fun uiStyleOf(key: String?): UIStyle =
    UIStyle.entries.firstOrNull { it.key == key } ?: UIStyle.CLASSIC
