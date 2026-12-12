package com.buffer.timemanager.ui.liquid

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.BlurMaskFilter
import android.graphics.ColorMatrixColorFilter
import android.graphics.LinearGradient
import android.graphics.Path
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
    /** 同一张壁纸的模糊版：玻璃从这里取色，才是真的「把背景透上来」。 */
    val blurred: ImageBitmap,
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
    val next = (index + 1) % 12
    val blend = smoothstep(0.875f, 1f, (hour % 2f) / 2f)
    val palette = Wallpapers[index].blend(Wallpapers[next], blend)
    val (screen, setScreen) = remember { mutableStateOf(IntSize.Zero) }
    val wallpaper by produceState<LiquidBackdropFrame?>(null, palette, index, dark, screen) {
        if (screen.width > 0 && screen.height > 0) {
            value = withContext(Dispatchers.Default) { renderWallpaper(palette, dark, screen, index, next, blend) }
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

private fun renderWallpaper(
    palette: Wallpaper,
    dark: Boolean,
    screen: IntSize,
    index: Int,
    next: Int,
    blend: Float,
): LiquidBackdropFrame {
    val scale = 700f / maxOf(screen.width, screen.height)
    val width = (screen.width * scale).toInt().coerceAtLeast(1)
    val height = (screen.height * scale).toInt().coerceAtLeast(1)
    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG)
    val w = width.toFloat()
    val h = height.toFloat()
    val top = if (dark) lerp(Color(0xFF091021), palette.accent, 0.30f) else palette.top
    val bottom = if (dark) lerp(Color(0xFF08121B), palette.bottom, 0.12f) else palette.bottom
    paint.shader = LinearGradient(0f, 0f, w * 0.28f, h, top.toArgb(), bottom.toArgb(), Shader.TileMode.CLAMP)
    canvas.drawPaint(paint)

    drawScene(canvas, paint, w, h, palette, dark, index, 1f)
    if (blend > 0.002f) drawScene(canvas, paint, w, h, palette, dark, next, blend)

    // 从实际绘制的壁纸取较不利的亮度，避免只按主色推断文字对比度。
    var backdropLuminance = if (dark) 0f else 1f
    for (row in 0..10) for (column in 0..6) {
        val sample = Color(bitmap.getPixel(column * (width - 1) / 6, row * (height - 1) / 10)).luminance()
        backdropLuminance = if (dark) maxOf(backdropLuminance, sample) else minOf(backdropLuminance, sample)
    }
    val blurred = buildBlurred(bitmap)
    return LiquidBackdropFrame(
        bitmap.asImageBitmap(), blurred.asImageBitmap(), screen, dark,
        WallpaperForeground(palette.accent, backdropLuminance),
    )
}

private fun drawScene(canvas: Canvas, paint: Paint, w: Float, h: Float, palette: Wallpaper, dark: Boolean, motif: Int, alpha: Float) {
    if (alpha < 0.999f) canvas.saveLayerAlpha(0f, 0f, w, h, (alpha * 255f).toInt())
    val accent = if (dark) palette.accent else palette.accent
    val light = palette.light
    val tone = if (dark) 0.55f else 1f

    fun glow(x: Float, y: Float, r: Float, tint: Color, a: Float) {
        paint.shader = RadialGradient(
            w * x, h * y, maxOf(w, h) * r,
            intArrayOf(tint.copy(alpha = a).toArgb(), tint.copy(alpha = a * 0.42f).toArgb(), tint.copy(alpha = 0f).toArgb()),
            floatArrayOf(0f, 0.48f, 1f), Shader.TileMode.CLAMP,
        )
        canvas.drawPaint(paint)
    }
    fun disc(x: Float, y: Float, r: Float, tint: Color, a: Float) {
        paint.shader = null
        paint.color = tint.toArgb()
        paint.alpha = (a * 255f * tone).toInt().coerceIn(0, 255)
        // 大块面要软边：硬圆看起来像 UI 里的卡片
        paint.maskFilter = if (r >= 0.05f) BlurMaskFilter(w * 0.05f, BlurMaskFilter.Blur.NORMAL) else null
        canvas.drawCircle(w * x, h * y, w * r, paint)
        paint.maskFilter = null
    }
    fun slab(l: Float, t: Float, r: Float, b: Float, radius: Float, tint: Color, a: Float) {
        paint.shader = null
        paint.color = tint.toArgb()
        paint.alpha = (a * 255f * tone).toInt().coerceIn(0, 255)
        paint.maskFilter = BlurMaskFilter(w * 0.045f, BlurMaskFilter.Blur.NORMAL)
        canvas.drawRoundRect(w * l, h * t, w * r, h * b, w * radius, w * radius, paint)
        paint.maskFilter = null
    }
    fun stars(count: Int, a: Float) {
        paint.shader = null
        paint.color = Color.White.toArgb()
        val rnd = java.util.Random((count * 7919 + 17).toLong())
        for (i in 0 until count) {
            paint.alpha = (a * (0.35f + rnd.nextFloat() * 0.65f) * 255f).toInt()
            val r = w * (0.0012f + rnd.nextFloat() * 0.0022f)
            canvas.drawCircle(rnd.nextFloat() * w, rnd.nextFloat() * h * 0.72f, r, paint)
        }
    }

    when (motif) {
        0 -> { // 午夜靛海：星野 + 一弯月牙，几乎没有块面
            glow(0.72f, 0.22f, 0.62f, accent, 0.22f * tone)
            disc(0.74f, 0.20f, 0.085f, light, 0.30f)
            disc(0.775f, 0.176f, 0.078f, palette.top, 0.92f)
            stars(58, 0.16f * tone)
            slab(0f, 0.86f, 1f, 1f, 0.10f, palette.top, 0.20f)
        }
        1 -> { // 月下青湾：两层圆润山脊 + 满月
            glow(0.18f, 0.14f, 0.58f, light, 0.26f * tone)
            disc(0.18f, 0.14f, 0.10f, light, 0.34f)
            val ridge = Path()
            ridge.moveTo(0f, h * 0.74f)
            ridge.cubicTo(w * 0.24f, h * 0.64f, w * 0.44f, h * 0.80f, w * 0.66f, h * 0.72f)
            ridge.cubicTo(w * 0.82f, h * 0.66f, w * 0.94f, h * 0.70f, w, h * 0.68f)
            ridge.lineTo(w, h); ridge.lineTo(0f, h); ridge.close()
            paint.shader = null; paint.color = accent.toArgb(); paint.alpha = (0.17f * 255f * tone).toInt()
            canvas.drawPath(ridge, paint)
            val near = Path()
            near.moveTo(0f, h * 0.86f)
            near.cubicTo(w * 0.30f, h * 0.78f, w * 0.52f, h * 0.92f, w * 0.78f, h * 0.84f)
            near.cubicTo(w * 0.90f, h * 0.80f, w * 0.96f, h * 0.82f, w, h * 0.80f)
            near.lineTo(w, h); near.lineTo(0f, h); near.close()
            paint.color = accent.toArgb(); paint.alpha = (0.24f * 255f * tone).toInt()
            canvas.drawPath(near, paint)
        }
        2 -> { // 破晓紫雾：三条横向雾带 + 晨星
            slab(-0.10f, 0.30f, 1.05f, 0.40f, 0.06f, light, 0.22f)
            slab(0.12f, 0.47f, 1.10f, 0.56f, 0.06f, light, 0.16f)
            slab(-0.14f, 0.64f, 1.02f, 0.72f, 0.06f, accent, 0.10f)
            disc(0.80f, 0.16f, 0.006f, Color.White, 0.75f)
            glow(0.80f, 0.16f, 0.20f, light, 0.18f)
            glow(0.12f, 0.86f, 0.50f, accent, 0.14f * tone)
        }
        3 -> { // 朝霞：地平线上一轮半日 + 云带
            glow(0.52f, 0.66f, 0.62f, light, 0.34f * tone)
            disc(0.52f, 0.66f, 0.19f, light, 0.55f)
            slab(0f, 0.66f, 1f, 1f, 0.02f, palette.bottom, 0.55f)
            slab(-0.06f, 0.40f, 0.62f, 0.445f, 0.03f, Color.White, 0.20f)
            slab(0.58f, 0.50f, 1.06f, 0.545f, 0.03f, Color.White, 0.16f)
            slab(0.20f, 0.58f, 0.86f, 0.615f, 0.03f, accent, 0.10f)
        }
        4 -> { // 晴空：一大块斜切光面
            canvas.save()
            canvas.rotate(-16f, w * 0.72f, h * 0.32f)
            slab(0.46f, -0.10f, 1.20f, 0.52f, 0.10f, Color.White, 0.22f)
            canvas.restore()
            glow(0.20f, 0.30f, 0.55f, light, 0.24f)
            disc(0.18f, 0.20f, 0.055f, Color.White, 0.30f)
            slab(0.60f, 0.70f, 1.16f, 0.80f, 0.05f, Color.White, 0.20f)
        }
        5 -> { // 浅海：三道粗圆弧浪
            glow(0.30f, 0.18f, 0.55f, light, 0.22f)
            paint.shader = null
            paint.style = Paint.Style.STROKE
            for ((i, r) in listOf(0.52f, 0.72f, 0.94f).withIndex()) {
                paint.strokeWidth = w * 0.10f
                paint.color = if (i == 1) light.toArgb() else Color.White.toArgb()
                paint.alpha = ((0.14f - i * 0.02f) * 255f * tone).toInt()
                canvas.drawCircle(w * 0.52f, h * 1.06f, w * r, paint)
            }
            paint.style = Paint.Style.FILL
        }
        6 -> { // 盛夏：高日 + 放射光
            glow(0.78f, 0.46f, 0.52f, light, 0.34f * tone)
            disc(0.78f, 0.46f, 0.085f, Color.White, 0.55f)
            canvas.save()
            canvas.rotate(-6f, w * 0.78f, h * 0.46f)
            for (i in 0 until 6) {
                canvas.save()
                canvas.rotate(i * 60f, w * 0.78f, h * 0.46f)
                slab(0.773f, 0.24f, 0.787f, 0.74f, 0.02f, Color.White, 0.055f)
                canvas.restore()
            }
            canvas.restore()
            slab(0f, 0.80f, 1f, 1f, 0.04f, accent, 0.09f)
        }
        7 -> { // 青柠：几何拼贴
            slab(0.56f, 0.06f, 1.16f, 0.30f, 0.06f, accent, 0.10f)
            slab(-0.12f, 0.34f, 0.46f, 0.62f, 0.06f, Color.White, 0.17f)
            slab(0.30f, 0.58f, 0.94f, 0.86f, 0.06f, accent, 0.08f)
            val tri = Path()
            tri.moveTo(w * 0.62f, h * 0.52f); tri.lineTo(w * 1.04f, h * 0.62f); tri.lineTo(w * 0.70f, h * 0.78f)
            tri.close()
            paint.shader = null; paint.color = light.toArgb(); paint.alpha = (0.20f * 255f * tone).toInt()
            canvas.drawPath(tri, paint)
        }
        8 -> { // 蜜桃：两个大圆交叠
            glow(0.34f, 0.42f, 0.66f, light, 0.30f * tone)
            disc(0.34f, 0.42f, 0.26f, light, 0.30f)
            disc(0.66f, 0.56f, 0.30f, accent, 0.12f)
            slab(0f, 0.84f, 1f, 1f, 0.05f, accent, 0.08f)
        }
        9 -> { // 晚霞：落日压在地平线
            glow(0.50f, 0.70f, 0.72f, light, 0.34f * tone)
            disc(0.50f, 0.72f, 0.24f, light, 0.46f)
            slab(0f, 0.72f, 1f, 1f, 0.02f, palette.accent, 0.20f)
            slab(0.06f, 0.50f, 0.70f, 0.545f, 0.03f, Color.White, 0.16f)
            slab(0.54f, 0.60f, 1.04f, 0.645f, 0.03f, Color.White, 0.12f)
        }
        10 -> { // 鸢尾：极光竖带
            canvas.save()
            canvas.rotate(-9f, w * 0.5f, h * 0.4f)
            slab(0.16f, -0.20f, 0.28f, 1.10f, 0.06f, light, 0.16f)
            slab(0.36f, -0.16f, 0.46f, 1.06f, 0.05f, Color.White, 0.12f)
            slab(0.58f, -0.22f, 0.70f, 1.14f, 0.06f, accent, 0.12f)
            slab(0.80f, -0.18f, 0.88f, 1.08f, 0.04f, light, 0.10f)
            canvas.restore()
            glow(0.5f, 0.30f, 0.60f, light, 0.16f)
            stars(22, 0.10f * tone)
        }
        11 -> { // 夜航：山脊 + 星 + 小月亮
            glow(0.64f, 0.18f, 0.55f, accent, 0.20f * tone)
            disc(0.64f, 0.18f, 0.07f, light, 0.30f)
            disc(0.672f, 0.164f, 0.064f, palette.top, 0.90f)
            stars(48, 0.14f * tone)
            val ridge = Path()
            ridge.moveTo(0f, h * 0.80f)
            ridge.lineTo(w * 0.22f, h * 0.68f)
            ridge.lineTo(w * 0.40f, h * 0.78f)
            ridge.lineTo(w * 0.58f, h * 0.62f)
            ridge.lineTo(w * 0.74f, h * 0.76f)
            ridge.lineTo(w, h * 0.66f)
            ridge.lineTo(w, h); ridge.lineTo(0f, h); ridge.close()
            paint.shader = null; paint.color = palette.top.toArgb(); paint.alpha = (0.55f * 255f * tone).toInt()
            canvas.drawPath(ridge, paint)
        }
    }
    if (alpha < 0.999f) canvas.restore()
}

/** 预计算一张模糊+提饱和的壁纸：玻璃只从这里取色，避免每帧做全屏模糊。 */
private fun buildBlurred(src: Bitmap): Bitmap {
    val smallW = (src.width / 7).coerceAtLeast(8)
    val smallH = (src.height / 7).coerceAtLeast(8)
    val small = Bitmap.createScaledBitmap(src, smallW, smallH, true)
    val out = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(out)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG)
    val s = 1.22f
    val lm = 0.213f; val gm = 0.715f; val bm = 0.072f
    val inv = 1f - s
    paint.colorFilter = ColorMatrixColorFilter(
        floatArrayOf(
            lm * inv + s, gm * inv, bm * inv, 0f, 0f,
            lm * inv, gm * inv + s, bm * inv, 0f, 0f,
            lm * inv, gm * inv, bm * inv + s, 0f, 0f,
            0f, 0f, 0f, 1f, 0f,
        )
    )
    canvas.drawBitmap(small, null, android.graphics.Rect(0, 0, src.width, src.height), paint)
    small.recycle()
    return out
}

private fun currentHour(): Float = Calendar.getInstance().run {
    get(Calendar.HOUR_OF_DAY) + get(Calendar.MINUTE) / 60f
}
