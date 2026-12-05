package com.buffer.timemanager.ui.liquid

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import com.buffer.timemanager.ui.theme.smoothstep
import java.util.Calendar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

class LiquidBackdropFrame(
    val image: ImageBitmap,
    val screenSize: IntSize,
    val dark: Boolean,
    val foreground: WallpaperForeground,
)

data class WallpaperForeground(val tint: Color, val backdropLuminance: Float)

val LocalLiquidBackdrop = staticCompositionLocalOf<LiquidBackdropFrame?> { null }
val LocalLiquidWallpaperForeground = staticCompositionLocalOf<WallpaperForeground?> { null }

@Composable
fun LiquidBackdropHost(
    enabled: Boolean,
    dark: Boolean,
    paused: Boolean,
    content: @Composable () -> Unit,
) {
    if (!enabled) {
        Box(Modifier.fillMaxSize()) { content() }
        return
    }
    val hour by produceState(currentHour(), paused) {
        while (!paused) {
            value = currentHour()
            delay(60_000L)
        }
    }
    val index = hour.toInt() / 2
    val blend = smoothstep(0.875f, 1f, (hour % 2f) / 2f)
    val palette = Wallpapers[index].blend(Wallpapers[(index + 1) % Wallpapers.size], blend)
    val (screen, setScreen) = remember { mutableStateOf(IntSize.Zero) }
    val wallpaper by produceState<LiquidBackdropFrame?>(null, palette, dark, screen) {
        if (screen.width > 0 && screen.height > 0) {
            value = withContext(Dispatchers.Default) { renderWallpaper(palette, dark, screen) }
        }
    }
    val frame = wallpaper?.takeIf { it.dark == dark }
    Box(Modifier.fillMaxSize().onSizeChanged(setScreen)) {
        val base = if (dark) Color(0xFF101A29) else palette.top
        Box(Modifier.fillMaxSize().background(base)) {
            if (frame != null) {
                Image(bitmap = frame.image, contentDescription = null,
                    modifier = Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds)
            }
        }
        CompositionLocalProvider(
            LocalLiquidBackdrop provides frame,
            LocalLiquidWallpaperForeground provides (frame?.foreground ?: WallpaperForeground(palette.accent, base.luminance())),
        ) { content() }
    }
}

private data class Wallpaper(val top: Color, val bottom: Color, val accent: Color, val light: Color) {
    fun blend(other: Wallpaper, amount: Float) = if (amount == 0f) this else Wallpaper(
        lerp(top, other.top, amount), lerp(bottom, other.bottom, amount),
        lerp(accent, other.accent, amount), lerp(light, other.light, amount),
    )
}

// 午夜靛海、月下青湾、破晓紫雾、朝霞、晴空、浅海、盛夏、青柠、蜜桃、晚霞、鸢尾、夜航。
private val Wallpapers = listOf(
    Wallpaper(Color(0xFFA8BFF4), Color(0xFFC9BAED), Color(0xFF574CCA), Color(0xFF6CE1EA)),
    Wallpaper(Color(0xFF9BDBD8), Color(0xFFB4C7F3), Color(0xFF107C98), Color(0xFF70E9BF)),
    Wallpaper(Color(0xFFB8B8EC), Color(0xFFF4C2D6), Color(0xFF7750B4), Color(0xFFFFB382)),
    Wallpaper(Color(0xFFFFC4B3), Color(0xFFF9E0A6), Color(0xFFBD5A6D), Color(0xFFFFDB77)),
    Wallpaper(Color(0xFFA4D2FA), Color(0xFFD8CCFC), Color(0xFF2868BF), Color(0xFF75E2DF)),
    Wallpaper(Color(0xFFA4DCDA), Color(0xFFC6E7F5), Color(0xFF177F8A), Color(0xFF84ECA6)),
    Wallpaper(Color(0xFFB3E3BA), Color(0xFFFFE6A3), Color(0xFF428451), Color(0xFFF2F479)),
    Wallpaper(Color(0xFFCBE6A2), Color(0xFFFCE1AB), Color(0xFF718334), Color(0xFFA2F4DB)),
    Wallpaper(Color(0xFFFFDBA3), Color(0xFFF8BBC5), Color(0xFFAF6744), Color(0xFFFFAB7D)),
    Wallpaper(Color(0xFFF7B8C6), Color(0xFFCEC4F4), Color(0xFFA74E83), Color(0xFFFFB480)),
    Wallpaper(Color(0xFFC3B5F1), Color(0xFFEACAF1), Color(0xFF664DB0), Color(0xFF9DBFFB)),
    Wallpaper(Color(0xFFACBFF1), Color(0xFFC4DAED), Color(0xFF36539D), Color(0xFF7CDDD4)),
)

private fun renderWallpaper(palette: Wallpaper, dark: Boolean, screen: IntSize): LiquidBackdropFrame {
    val scale = 700f / maxOf(screen.width, screen.height)
    val width = (screen.width * scale).toInt().coerceAtLeast(1)
    val height = (screen.height * scale).toInt().coerceAtLeast(1)
    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG)
    val w = width.toFloat()
    val h = height.toFloat()
    val top = if (dark) lerp(Color(0xFF091021), palette.accent, 0.34f) else palette.top
    val bottom = if (dark) lerp(Color(0xFF08121B), palette.bottom, 0.15f) else palette.bottom
    paint.shader = LinearGradient(0f, 0f, w * 0.42f, h, top.toArgb(), bottom.toArgb(), Shader.TileMode.CLAMP)
    canvas.drawPaint(paint)

    fun glow(x: Float, y: Float, radius: Float, tint: Color, alpha: Float) {
        paint.shader = RadialGradient(
            w * x, h * y, maxOf(w, h) * radius,
            intArrayOf(tint.copy(alpha = alpha).toArgb(), tint.copy(alpha = alpha * 0.46f).toArgb(), tint.copy(alpha = 0f).toArgb()),
            floatArrayOf(0f, 0.46f, 1f), Shader.TileMode.CLAMP,
        )
        canvas.drawPaint(paint)
    }
    glow(1.0f, 0.32f, 0.54f, palette.accent, if (dark) 0.57f else 0.28f)
    glow(-0.06f, 0.72f, 0.54f, palette.light, if (dark) 0.20f else 0.68f)
    glow(0.78f, 0.05f, 0.34f, if (dark) palette.light else Color.White, if (dark) 0.11f else 0.68f)

    paint.shader = LinearGradient(
        w * 0.60f, 0f, w, h * 0.42f,
        palette.accent.copy(alpha = if (dark) 0.46f else 0.34f).toArgb(),
        palette.accent.copy(alpha = if (dark) 0.16f else 0.10f).toArgb(),
        Shader.TileMode.CLAMP,
    )
    canvas.save()
    canvas.rotate(-12f, w * 0.82f, h * 0.2f)
    canvas.drawRoundRect(w * 0.56f, -h * 0.06f, w * 1.22f, h * 0.40f, w * 0.18f, w * 0.18f, paint)
    canvas.restore()

    paint.shader = LinearGradient(
        0f, h * 0.72f, w * 0.8f, h,
        palette.light.copy(alpha = if (dark) 0.20f else 0.55f).toArgb(),
        palette.light.copy(alpha = if (dark) 0.06f else 0.16f).toArgb(),
        Shader.TileMode.CLAMP,
    )
    canvas.save()
    canvas.rotate(14f, w * 0.24f, h * 0.82f)
    canvas.drawRoundRect(-w * 0.30f, h * 0.66f, w * 0.70f, h * 1.06f, w * 0.14f, w * 0.14f, paint)
    canvas.restore()

    // 从实际绘制的壁纸取较不利的亮度，避免只按主色推断文字对比度。
    var backdropLuminance = if (dark) 0f else 1f
    for (row in 0..10) for (column in 0..6) {
        val sample = Color(bitmap.getPixel(column * (width - 1) / 6, row * (height - 1) / 10)).luminance()
        backdropLuminance = if (dark) maxOf(backdropLuminance, sample) else minOf(backdropLuminance, sample)
    }
    return LiquidBackdropFrame(bitmap.asImageBitmap(), screen, dark, WallpaperForeground(palette.accent, backdropLuminance))
}

private fun currentHour(): Float = Calendar.getInstance().run {
    get(Calendar.HOUR_OF_DAY) + get(Calendar.MINUTE) / 60f
}
