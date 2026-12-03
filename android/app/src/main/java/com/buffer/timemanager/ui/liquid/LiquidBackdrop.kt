package com.buffer.timemanager.ui.liquid

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.produceState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import com.buffer.timemanager.ui.theme.SkyTone
import com.buffer.timemanager.ui.theme.SkyToneHolder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.max
import kotlin.math.min
import androidx.compose.ui.unit.dp

/**
 * 把当前时辰背景按整屏比例画成一张小图，液态玻璃按「自己在屏幕里的位置」去采样它。
 *
 * 之前每块玻璃在自己局部重画一小张渐变，所以所有玻璃的折射方向都一样、也永远对不上
 * 身后的背景。这一版只画一张全屏图，玻璃按窗口坐标取像素，滑动时折射跟着背景走。
 */
class LiquidBackdropFrame(
    val image: ImageBitmap,
    val width: Int,
    val height: Int,
)

val LocalLiquidBackdrop = staticCompositionLocalOf<LiquidBackdropFrame?> { null }

@Composable
fun LiquidBackdropHost(content: @Composable () -> Unit) {
    val tone = SkyToneHolder.current
    val view = LocalView.current
    val configuration = LocalConfiguration.current
    val density = LocalDensity.current
    val widthPx = view.width.takeIf { it > 0 }
        ?: with(density) { configuration.screenWidthDp.dp.roundToPx() }
    val heightPx = view.height.takeIf { it > 0 }
        ?: with(density) { configuration.screenHeightDp.dp.roundToPx() }
    val size = androidx.compose.ui.unit.IntSize(widthPx, heightPx)
    val frameState = produceState<LiquidBackdropFrame?>(null, tone, size.width, size.height) {
        value = tone?.let { t ->
            withContext(Dispatchers.Default) { renderBackdrop(t, size.width, size.height) }
        }
    }
    CompositionLocalProvider(LocalLiquidBackdrop provides frameState.value) { content() }
}

private fun renderBackdrop(tone: SkyTone, screenW: Int, screenH: Int): LiquidBackdropFrame {
    val w = min(420, max(160, screenW / 3))
    val h = max(200, (w.toFloat() * screenH / max(1, screenW)).toInt())
    val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    paint.shader = LinearGradient(
        0f, 0f, 0f, h.toFloat(),
        tone.top.toArgbInt(), tone.bottom.toArgbInt(),
        Shader.TileMode.CLAMP,
    )
    canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), paint)

    val sx = w / max(1, screenW).toFloat()
    val sy = h / max(1, screenH).toFloat()
    tone.washes.forEach { wash ->
        val cx = wash.cx * sx
        val cy = wash.cy * sy
        val radius = max(24f, wash.radius * min(sx, sy))
        paint.shader = RadialGradient(
            cx, cy, radius,
            intArrayOf(wash.color.copy(alpha = wash.color.alpha).toArgbInt(), 0x00000000),
            floatArrayOf(0f, 1f),
            Shader.TileMode.CLAMP,
        )
        canvas.drawCircle(cx, cy, radius, paint)
    }
    paint.shader = null
    return LiquidBackdropFrame(bitmap.asImageBitmap(), w, h)
}

private fun androidx.compose.ui.graphics.Color.toArgbInt(): Int =
    android.graphics.Color.argb(
        (alpha * 255f).toInt(),
        (red * 255f).toInt(),
        (green * 255f).toInt(),
        (blue * 255f).toInt(),
    )
