package com.buffer.timemanager.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import com.buffer.timemanager.ui.liquid.LocalLiquidWallpaperForeground
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * 「缓冲」的视觉基线：iOS 26 式液态玻璃。
 *
 * - 背景由 MainActivity 根节点的 PaintBackdrop 铺一层随时段走的天空，页面本身透明（background = Transparent）。
 * - 所有卡片都是半透明玻璃片：没有硬描边，只有顶部内高光 + 柔和投影。
 * - 圆角统一放大：普通卡片 28dp，弹窗 34dp，按钮/输入框全胶囊。
 * - 字号只有七级：34 / 28 / 22 / 17 / 15 / 13（sp）。
 *
 * 落地约定：新页面不要用不透明底色盖住背景；卡片一律 BufferCard / LiquidGlassSurface，
 * 弹层一律 BufferDialog（底部 sheet）。
 */

// ---------------------------------------------------------------- brand
val BufferGreen = Color(0xFF3E7C6B)
val BufferGreenContainer = Color(0xFFD7EAE3)
val BufferBlue = Color(0xFF4C6B8A)
val BufferBlueContainer = Color(0xFFDDE7F2)
val BufferAmber = Color(0xFFB4763F)
val BufferPaper = Color(0xFFF7F6F2)
val BufferInk = Color(0xFF1B1E1D)
val BufferInkSoft = Color(0xFF5C625F)
val BufferLine = Color(0xFFC9C7BF)

// ---------------------------------------------------------------- geometry
/** 普通卡片圆角。 */
val CardCorner = 28.dp

/**
 * 动画喂给形状之前一律夹紧。
 *
 * 欠阻尼弹簧收敛到 0 附近会过冲成负数（真机崩溃：Corner size in Px can't be negative，
 * topStart = -0.2385），RoundedCornerShape 在 createOutline 阶段直接抛。
 * 圆角不是位移，不需要“回弹”手感，源头夹紧即可。
 */
internal fun Dp.safeCorner(): Dp = coerceAtLeast(0.dp)

/** 底部 sheet / 弹窗圆角（只滚上方两角）。 */
val SheetCorner = 34.dp

/** 胶囊圆角。 */
val PillCorner = 50

/** iOS inset grouped 分组内部的单行圆角（用于首/末行）。 */
val RowCorner = 22.dp

val CardShape = RoundedCornerShape(CardCorner)

/** 旧版底部 sheet 圆角（只滚上方两角），保留给还在用的调用点。 */
val SheetShape = RoundedCornerShape(topStart = SheetCorner, topEnd = SheetCorner)

/** 居中弹窗：四角都是 34dp 的整块玻璃。 */
val DialogShape = RoundedCornerShape(SheetCorner)

val PillShape = RoundedCornerShape(PillCorner)

/** 卡片投影用的墨色（iOS 那种几乎看不见的灰影）。 */
val ShadowInk = Color(0xFF17201C)

private val BufferTypography = Typography(
    // 34 —— 页面大标题（日期）
    displaySmall = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 34.sp,
        lineHeight = 38.sp,
        letterSpacing = (-0.5).sp
    ),
    // 28 —— 分区大标题
    headlineMedium = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 28.sp,
        lineHeight = 31.sp,
        letterSpacing = (-0.4).sp
    ),
    // 22 —— 弹窗标题
    headlineSmall = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 22.sp,
        lineHeight = 26.sp,
        letterSpacing = (-0.2).sp
    ),
    titleLarge = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 22.sp,
        lineHeight = 26.sp,
        letterSpacing = (-0.2).sp
    ),
    // 17 —— 列表主文字
    titleMedium = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 17.sp,
        lineHeight = 22.sp
    ),
    titleSmall = TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = 15.sp,
        lineHeight = 20.sp
    ),
    // 15 —— 正文
    bodyLarge = TextStyle(fontSize = 15.sp, lineHeight = 21.sp),
    bodyMedium = TextStyle(fontSize = 15.sp, lineHeight = 21.sp),
    // 13 —— 辅助
    bodySmall = TextStyle(fontSize = 13.sp, lineHeight = 18.sp),
    labelLarge = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 15.sp, lineHeight = 20.sp),
    labelMedium = TextStyle(fontWeight = FontWeight.Medium, fontSize = 13.sp, lineHeight = 18.sp),
    labelSmall = TextStyle(fontWeight = FontWeight.Medium, fontSize = 13.sp, lineHeight = 18.sp)
)

private val BufferShapes = Shapes(
    extraSmall = RoundedCornerShape(12.dp),
    small = RoundedCornerShape(18.dp),
    medium = RoundedCornerShape(24.dp),
    large = RoundedCornerShape(CardCorner),
    extraLarge = RoundedCornerShape(SheetCorner)
)

private val LightScheme = lightColorScheme(
    primary = BufferGreen,
    onPrimary = Color.White,
    primaryContainer = BufferGreenContainer,
    onPrimaryContainer = Color(0xFF0E3A34),
    secondary = BufferBlue,
    onSecondary = Color.White,
    secondaryContainer = BufferBlueContainer,
    onSecondaryContainer = Color(0xFF16283A),
    tertiary = BufferAmber,
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFF3E2D0),
    onTertiaryContainer = Color(0xFF3B2412),
    background = Color.Transparent,
    onBackground = BufferInk,
    // 更通透：0.30 / 0.18
    surface = Color.White.copy(alpha = 0.30f),
    onSurface = BufferInk,
    surfaceVariant = Color.White.copy(alpha = 0.18f),
    onSurfaceVariant = BufferInkSoft,
    outline = Color(0x22778A82),
    outlineVariant = Color(0x14778A82),
    error = Color(0xFFB3462F),
    onError = Color.White,
    errorContainer = Color(0xFFF7D8D0),
    onErrorContainer = Color(0xFF3B120A)
)

private val DarkScheme = darkColorScheme(
    primary = Color(0xFF8FC9B6),
    onPrimary = Color(0xFF0E2A23),
    primaryContainer = Color(0xFF22463C),
    onPrimaryContainer = Color(0xFFD7EAE3),
    secondary = Color(0xFFA8C0DA),
    onSecondary = Color(0xFF132030),
    secondaryContainer = Color(0xFF27384A),
    onSecondaryContainer = Color(0xFFDDE7F2),
    tertiary = Color(0xFFE0B183),
    onTertiary = Color(0xFF331D0B),
    tertiaryContainer = Color(0xFF4A3521),
    onTertiaryContainer = Color(0xFFF3E2D0),
    background = Color.Transparent,
    onBackground = Color(0xFFE6E8E5),
    surface = Color(0xFF101614).copy(alpha = 0.38f),
    onSurface = Color(0xFFE6E8E5),
    surfaceVariant = Color(0xFF161C19).copy(alpha = 0.22f),
    onSurfaceVariant = Color(0xFFA9B0AC),
    outline = Color(0x33C6D2CB),
    outlineVariant = Color(0x14383F3B),
    error = Color(0xFFF0A091),
    onError = Color(0xFF3B120A),
    errorContainer = Color(0xFF5C2418),
    onErrorContainer = Color(0xFFFFDAD2)
)

// ---------------------------------------------------------------- urgency
private val UrgencyStops = listOf(
    0.00f to Color(0xFF4FAE7E),
    0.35f to Color(0xFF8FBF5A),
    0.60f to Color(0xFFE3B44C),
    0.80f to Color(0xFFE08A47),
    1.00f to Color(0xFFCF5B4C)
)

/** 连续色标：0 绿 → 0.35 黄绿 → 0.6 琥珀 → 0.8 橙 → 1 珊瑚。 */
fun urgencyColor(progress: Float): Color {
    val p = progress.coerceIn(0f, 1f)
    var start = UrgencyStops.first()
    var end = UrgencyStops.last()
    for (i in 0 until UrgencyStops.size - 1) {
        if (p >= UrgencyStops[i].first && p <= UrgencyStops[i + 1].first) {
            start = UrgencyStops[i]
            end = UrgencyStops[i + 1]
            break
        }
    }
    val span = (end.first - start.first).takeIf { it > 0.0001f } ?: 1f
    val f = ((p - start.first) / span).coerceIn(0f, 1f)
    return Color(
        red = start.second.red + (end.second.red - start.second.red) * f,
        green = start.second.green + (end.second.green - start.second.green) * f,
        blue = start.second.blue + (end.second.blue - start.second.blue) * f,
        alpha = 1f
    )
}

fun overdueColor(isDark: Boolean): Color =
    if (isDark) Color(0xFF86A79B) else Color(0xFF9AA09D)

object Spacing {
    val xs = 4.dp
    val s = 8.dp
    val m = 12.dp
    val l = 16.dp
    val xl = 20.dp
    val xxl = 24.dp
}

/**
 * 「当前是不是深色」的唯一来源。
 *
 * 以前组件里各自调 isSystemInDarkTheme()，于是主题设置只改颜色、不改玻璃，
 * 选「深色」时底栏/卡片仍是浅色玻璃。现在由 BufferTheme 注入，所有 ui 组件读这里。
 */
val LocalIsDarkTheme = staticCompositionLocalOf { false }

@Composable
fun BufferTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val palette = if (darkTheme) DarkScheme else LightScheme
    val foreground = LocalLiquidWallpaperForeground.current
    val scheme = if (foreground == null) palette else {
        val tint = foreground.tint
        fun accessible(color: Color): Color {
            val backdrop = foreground.backdropLuminance + 0.05f
            val text = color.luminance() + 0.05f
            val contrast = if (darkTheme) text / backdrop else backdrop / text
            return if (contrast >= 4.5f) color else if (darkTheme) Color.White else Color(0xFF080D14)
        }
        // 前景与壁纸取同色相，主次文字分别校准实际背景上的亮度。
        val ink = accessible(lerp(if (darkTheme) Color.White else Color(0xFF0C1420), tint, 0.13f))
        val supporting = accessible(lerp(if (darkTheme) Color(0xFFE7F0F5) else Color(0xFF293943), tint, 0.24f))
        val accent = accessible(lerp(if (darkTheme) Color(0xFFEDF7FF) else Color(0xFF102536), tint, 0.39f))
        palette.copy(
            onBackground = ink,
            onSurface = ink,
            onSurfaceVariant = supporting,
            primary = accent,
            onPrimary = if (darkTheme) Color(0xFF0C1420) else Color.White,
        )
    }
    CompositionLocalProvider(LocalIsDarkTheme provides darkTheme) {
        MaterialTheme(
            colorScheme = scheme,
            typography = BufferTypography,
            shapes = BufferShapes
        ) {
            content()
        }
    }
}
