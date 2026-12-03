package com.buffer.timemanager.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/**
 * iOS 26 语义化颜色系统
 *
 * v2.0.0 MVP版本 - 核心色彩定义
 * TODO: 完整实现所有系统色 (systemMint, systemTeal等)
 */
@Immutable
data class iOS26ColorScheme(
    // 标签颜色（文字）
    val label: Color,
    val secondaryLabel: Color,
    val tertiaryLabel: Color,
    val quaternaryLabel: Color,

    // 填充颜色（背景）
    val systemFill: Color,
    val secondarySystemFill: Color,
    val tertiarySystemFill: Color,

    // 分组背景
    val systemBackground: Color,
    val secondarySystemBackground: Color,
    val tertiarySystemBackground: Color,

    // 强调色
    val tintColor: Color,

    // 语义色（核心）
    val systemRed: Color,
    val systemOrange: Color,
    val systemYellow: Color,
    val systemGreen: Color,
    val systemBlue: Color,
    val systemPink: Color,

    // 分隔线
    val separator: Color
)

// 浅色模式
val LightColorScheme = iOS26ColorScheme(
    label = Color(0xFF000000),
    secondaryLabel = Color(0x99000000),
    tertiaryLabel = Color(0x4D000000),
    quaternaryLabel = Color(0x2E000000),

    systemFill = Color(0x33787880),
    secondarySystemFill = Color(0x29787880),
    tertiarySystemFill = Color(0x1F767680),

    systemBackground = Color(0xFFFFFFFF),
    secondarySystemBackground = Color(0xFFF2F2F7),
    tertiarySystemBackground = Color(0xFFFFFFFF),

    tintColor = Color(0xFF007AFF),

    systemRed = Color(0xFFFF3B30),
    systemOrange = Color(0xFFFF9500),
    systemYellow = Color(0xFFFFCC00),
    systemGreen = Color(0xFF34C759),
    systemBlue = Color(0xFF007AFF),
    systemPink = Color(0xFFFF2D55),

    separator = Color(0x4D3C3C43)
)

// 深色模式
val DarkColorScheme = iOS26ColorScheme(
    label = Color(0xFFFFFFFF),
    secondaryLabel = Color(0x99FFFFFF),
    tertiaryLabel = Color(0x4DFFFFFF),
    quaternaryLabel = Color(0x2EFFFFFF),

    systemFill = Color(0x33787880),
    secondarySystemFill = Color(0x29787880),
    tertiarySystemFill = Color(0x1F767680),

    systemBackground = Color(0xFF000000),
    secondarySystemBackground = Color(0xFF1C1C1E),
    tertiarySystemBackground = Color(0xFF2C2C2E),

    tintColor = Color(0xFF0A84FF),

    systemRed = Color(0xFFFF453A),
    systemOrange = Color(0xFFFF9F0A),
    systemYellow = Color(0xFFFFD60A),
    systemGreen = Color(0xFF32D74B),
    systemBlue = Color(0xFF0A84FF),
    systemPink = Color(0xFFFF375F),

    separator = Color(0x38545458)
)

// Buffer专属水位颜色（融合iOS 26风格）
object BufferWaterColors {
    val CALM = Color(0xFF34C759).copy(alpha = 0.85f)       // 薄荷绿
    val CONSIDER = Color(0xFFFFCC00).copy(alpha = 0.85f)  // 琥珀黄
    val SOON = Color(0xFFFF9500).copy(alpha = 0.85f)      // 橙色
    val URGENT = Color(0xFFFF2D55).copy(alpha = 0.85f)    // 珊瑚粉
    val OVERDUE = Color(0xFFA2845E).copy(alpha = 0.65f)   // 暗棕灰
}

// 全局提供
val LocaliOS26ColorScheme = staticCompositionLocalOf { LightColorScheme }
