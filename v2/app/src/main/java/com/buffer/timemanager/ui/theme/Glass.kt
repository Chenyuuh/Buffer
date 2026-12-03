package com.buffer.timemanager.ui.theme

import androidx.compose.runtime.remember
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import kotlin.math.cos
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.RenderEffect
import android.graphics.Shader
import android.os.Build
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.buffer.timemanager.domain.Clock
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.sin
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalContext
import com.buffer.timemanager.io.CrashLog
import java.util.concurrent.atomic.AtomicBoolean

private val blurBreadcrumbLogged = AtomicBoolean(false)

/**
 * 液态玻璃（liquid glass）基础件。
 *
 * 做法：整页铺一层慢速流动的彩色雾面背景（GlassBackdrop，颜色按一天 24 小时走），
 * 卡片用半透明渐变 + 1dp 高光描边 + 顶部内高光 + 彩色投影（LiquidGlassSurface）。
 * 弹窗打开时用 [Modifier.glassBlurBehind] 把背后页面糊掉，玻璃才像玻璃。
 * 不引入额外依赖，也不用 RenderEffect 去采样背景。
 */

object Glass {
    val mint = Color(0xFF7AD9B5)
    val amber = Color(0xFFFBC93F)
    val coral = Color(0xFFF88174)
    val lilac = Color(0xFF9FB6E8)

    fun edgeLight(dark: Boolean): Color =
        if (dark) Color.White.copy(alpha = 0.24f) else Color.White.copy(alpha = 0.72f)

    fun edgeDark(dark: Boolean): Color =
        if (dark) Color.Black.copy(alpha = 0.30f) else Color.White.copy(alpha = 0.10f)
}

// ---------------------------------------------------------------- time palette
/**
 * 一天的莫兰迪调色板：每 2 小时一个基准色，共 12 段，相邻两段线性插值。
 *
 * 0–4 点近墨蓝、6 点灰玫瑰、8–10 点米杏、12–14 点雾绿、16–18 点暖沙、
 * 20–22 点灰紫。夜里那段很深，所以浅色模式会在 [readableBase] 里按亮度提一档。
 */
object TimePalette {
    /** 每 2 小时一个基准色（base 底面, accent 光斑），12 段。 */
    private val stops: List<Pair<Long, Long>> = listOf(
        0L to 0xFF232A2EL,
        2L to 0xFF2B2A38L,
        4L to 0xFF3E3446L,
        6L to 0xFF7A5F63L,
        8L to 0xFFC9A88FL,
        10L to 0xFFD8D2A8L,
        12L to 0xFFCFE0C8L,
        14L to 0xFFC2DCD0L,
        16L to 0xFFE4D2B4L,
        18L to 0xFFD9A98FL,
        20L to 0xFF8C7A8FL,
        22L to 0xFF3B4450L,
    )

    private fun stamp(index: Int): Color = Color(stops[index % stops.size].second)

    /** 相邻两段线性插值；hour 取 0..24，越界自动环绕。 */
    fun base(hour: Float): Color {
        val h = ((hour % 24f) + 24f) % 24f
        val slot = (h / 2f).toInt().coerceIn(0, stops.size - 1)
        val f = ((h - slot * 2f) / 2f).coerceIn(0f, 1f)
        return lerp(stamp(slot), stamp(slot + 1), f)
    }

    /** 光斑色：同一段颜色的提亮版。 */
    fun accent(hour: Float): Color = lerp(base(hour), Color.White, 0.35f)
}

/**
 * 浅色模式的可读性兜底：19 点以后的底色很深，如果原样铺，
 * onSurface 的深色文字会糊在背景里。色相不动，只按亮度往白里提。
 */
private fun readableBase(base: Color): Color {
    val lum = base.luminance()
    if (lum >= 0.55f) return base
    return lerp(base, Color.White, ((0.55f - lum) * 1.15f).coerceIn(0f, 0.72f))
}

/** 2π：Float 版，省得到处写 PI.toFloat()。 */
private const val TAU = 6.2831855f

// ---------------------------------------------------------------- backdrop
@Composable
fun GlassBackdrop(
    modifier: Modifier = Modifier,
    dark: Boolean = isSystemInDarkTheme(),
    content: @Composable BoxScope.() -> Unit
) {
    // 漂移时钟：15fps 就够（背景不需要 60fps），每 66ms 才写一次状态，
    // 绘制从「每帧重算渐变」降到「每 66ms 贴一次缓存位图」。
    var drift by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        var last = 0L
        while (true) {
            withFrameMillis { frameMillis ->
                if (frameMillis - last >= 66L) {
                    last = frameMillis
                    val period = 26_000f
                    val cycle = (frameMillis % 52_000L).toFloat()
                    drift = if (cycle < period) cycle / period else (52_000f - cycle) / period
                }
            }
        }
    }

    // 每 60 秒重新取一次时刻：底色随一天慢慢挪，不用每帧算。
    val hour by produceState(initialValue = currentHour()) {
        while (true) {
            value = currentHour()
            delay(60_000)
        }
    }

    val primary = MaterialTheme.colorScheme.primary
    val complement = Color(1f - primary.red, 1f - primary.green, 1f - primary.blue)

    Box(
        modifier = modifier
            .fillMaxSize()
            .drawWithCache {
                // 整张背景只渲染一次：三团径向渐变 + 两条光带先栅格化进 ImageBitmap，
                // 之后每帧只做「贴图 + 平移/缩放」的 GPU 变换，不再重算任何渐变。
                // 只有尺寸 / 深浅色 / 时辰（60 秒才变）变化时才会重建这张图。
                val image = ImageBitmap(
                    size.width.toInt().coerceAtLeast(1),
                    size.height.toInt().coerceAtLeast(1),
                )
                CanvasDrawScope().draw(
                    density = this,
                    layoutDirection = layoutDirection,
                    canvas = Canvas(image),
                    size = size,
                ) {
                    drawBackdrop(0f, dark, hour, complement)
                }
                val parallax = 12.dp.toPx()
                onDrawBehind {
                    val wave = drift * TAU
                    withTransform(
                        transformBlock = {
                            scale(1.06f, 1.06f)
                            translate(
                                left = sin(wave) * parallax,
                                top = cos(wave) * parallax * 0.6f,
                            )
                        }
                    ) {
                        drawImage(image)
                    }
                }
            }
    ) {
        content()
    }
}

private fun currentHour(): Float {
    val now = Clock.nowDateTime()
    return now.hour + now.minute / 60f
}

private fun DrawScope.drawBackdrop(
    drift: Float,
    dark: Boolean,
    hour: Float,
    complement: Color
) {
    val w = size.width
    val h = size.height

    val raw = TimePalette.base(hour)
    val base = if (dark) lerp(raw, Color.Black, 0.55f) else readableBase(raw)
    val accent = TimePalette.accent(hour)

    // 底面：以当前时段的 base 为起点往下压一点，避免整屏一个平色
    drawRect(
        brush = Brush.verticalGradient(
            colors = listOf(
                base,
                lerp(base, if (dark) Color.Black else Color.White, 0.18f)
            ),
            startY = 0f,
            endY = h
        )
    )

    fun blob(color: Color, alpha: Float, cx: Float, cy: Float, radius: Float) {
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(color.copy(alpha = alpha), Color.Transparent),
                center = Offset(cx, cy),
                radius = radius
            ),
            radius = radius,
            center = Offset(cx, cy)
        )
    }

    fun sway(t: Float, phase: Float) = sin((t + phase) * 2f * PI.toFloat())

    // 深色模式整体压暗，光斑也跟着收一点
    val dim = if (dark) 0.55f else 1f

    // 主光斑＝当前时段的高光色，另外两团用白与 primary 的补色
    blob(
        accent,
        0.66f * dim,
        w * (0.10f + 0.07f * sway(drift, 0f)),
        h * (0.08f + 0.05f * sway(drift, 0.31f)),
        w * 0.95f
    )
    blob(
        Color.White,
        0.25f * dim,
        w * (0.96f + 0.06f * sway(drift, 0.55f)),
        h * (0.70f + 0.05f * sway(drift, 0.12f)),
        w * 1.05f
    )
    blob(
        complement,
        0.30f * dim,
        w * (0.78f + 0.05f * sway(drift, 0.78f)),
        h * (0.16f + 0.06f * sway(drift, 0.44f)),
        w * 0.85f
    )

    // 两条斜向光带：背景光被玻璃边缘「挤」出来的效果，动效跟 drift 同频。
    val bandAlpha = if (dark) 0.14f else 0.26f
    rotate(degrees = -18f, pivot = Offset(w * 0.62f, h * 0.45f)) {
        val bandSpecs = listOf(
            Triple(0.55f, 90f, 0f),
            Triple(0.72f, 140f, 0.35f)
        )
        for ((fx, widthDp, phase) in bandSpecs) {
            val bandW = widthDp.dp.toPx()
            val cx = w * fx + 6.dp.toPx() * sway(drift, phase)
            drawRect(
                brush = Brush.horizontalGradient(
                    colors = listOf(
                        Color.Transparent,
                        Color.White.copy(alpha = bandAlpha),
                        Color.Transparent
                    ),
                    startX = cx - bandW / 2f,
                    endX = cx + bandW / 2f
                ),
                topLeft = Offset(cx - bandW / 2f, -h * 0.25f),
                size = Size(bandW, h * 1.5f)
            )
        }
    }

    // 顶部一层很淡的白色，让玻璃上缘更有"光"
    drawRect(
        brush = Brush.verticalGradient(
            listOf(Color.White.copy(alpha = if (dark) 0.03f else 0.16f), Color.Transparent),
            startY = 0f,
            endY = h * 0.45f
        )
    )
}

// ---------------------------------------------------------------- blur
/**
 * 弹窗打开时把背后的页面虚化（Android 12+ 才有 RenderEffect，低版本原样放行）。
 * 半径用动画过渡，开关弹窗时不会"啪"地一下跳变。
 *
 * [radiusDp] 默认 30dp：够狠才像「真的一层玻璃」；[saturation] < 1 让背景略微失饱和（玻璃吸色）。
 */
fun Modifier.glassBlurBehind(
    active: Boolean,
    radiusDp: Float = 30f,
    saturation: Float = 0.92f,
): Modifier = composed {
    // 安全模式：完全不装 RenderEffect（二分验证 GPU 模糊是不是崩溃源）
    if (!Effects.glassBlurEnabled) return@composed this
    // 面包屑：第一次真正启用玻璃模糊时记一笔
    val context = LocalContext.current
    SideEffect {
        if (active && blurBreadcrumbLogged.compareAndSet(false, true)) {
            CrashLog.breadcrumb(context, "glass=blur")
        }
    }
    val radius by animateFloatAsState(
        targetValue = if (active) radiusDp else 0f,
        animationSpec = tween(Motion.Base),
        label = "blur"
    )
    if (Build.VERSION.SDK_INT >= 31) {
        this.then(
            Modifier.graphicsLayer {
                renderEffect = if (radius > 0.5f) {
                    val blur = RenderEffect
                        .createBlurEffect(radius, radius, Shader.TileMode.CLAMP)
                    val matrix = ColorMatrix().apply { setSaturation(saturation) }
                    RenderEffect
                        .createColorFilterEffect(ColorMatrixColorFilter(matrix), blur)
                        .asComposeRenderEffect()
                } else {
                    null
                }
            }
        )
    } else {
        this
    }
}

// ---------------------------------------------------------------- brushes
/** 双向环光：左上最亮、右下带一点色散，玻璃的「边」全靠它。 */
fun glassEdgeBrush(dark: Boolean): Brush = Brush.linearGradient(
    colors = listOf(
        Color.White.copy(alpha = 0.92f),
        Color.White.copy(alpha = 0.28f),
        Color.White.copy(alpha = 0.10f),
        if (dark) {
            Color(0xFFBFD7FF).copy(alpha = 0.38f)
        } else {
            Color(0xFFFFC4AE).copy(alpha = 0.42f)
        }
    ),
    start = Offset.Zero,
    end = Offset.Infinite
)

/** 牛奶感填充：上乳白、下透明，模拟曲面把光吃掉一部分。 */
fun glassFillBrush(alpha: Float, dark: Boolean, tint: Color = Color.White): Brush {
    val base = if (dark) Color(0xFF141A18) else tint
    return Brush.verticalGradient(
        listOf(
            base.copy(alpha = (alpha + 0.10f).coerceAtMost(0.98f)),
            base.copy(alpha = (alpha - 0.04f).coerceIn(0f, 0.98f))
        )
    )
}

// ---------------------------------------------------------------- 羽化边
/**
 * 羽化玻璃边：三层同心描边由外向内收（4dp / 2.4dp / 1.2dp，alpha 0.045 / 0.10 / 0.20），
 * 每层都是「左上亮 → 45% 处只剩三分之一 → 右下全透」的斜向渐变。
 *
 * 结果是边缘没有一条 1px 硬白线，只有一圈往右下化开的柔光 —— 这就是玻璃的「过渡感」。
 * [edgeAlpha] 是整体强度倍率：弹窗 1.15（要立起来）、卡片 0.85（不要抢内容）。
 */
@Composable
fun Modifier.glassEdge(
    shape: Shape = RoundedCornerShape(CardCorner),
    edgeAlpha: Float = 1f,
): Modifier = composed {
    drawWithCache {
        val w = size.width
        val h = size.height
        if (w <= 1f || h <= 1f) {
            onDrawBehind { }
        } else {
            // 三层环带只在尺寸/形状变化时构一次 Path，之后每帧只描边，不再重建 Path
            val layers = listOf(
                4.dp to 0.06f,
                2.4.dp to 0.10f,
                1.2.dp to 0.20f,
            )
            val bands = layers.mapNotNull { (widthDp, alpha) ->
                val strokePx = widthDp.toPx()
                val a = (alpha * edgeAlpha).coerceIn(0f, 1f)
                val innerW = w - strokePx
                val innerH = h - strokePx
                if (a <= 0f || innerW <= 0f || innerH <= 0f) {
                    null
                } else {
                    val brush = Brush.linearGradient(
                        colorStops = arrayOf(
                            0f to Color.White.copy(alpha = a),
                            0.45f to Color.White.copy(alpha = a * 0.35f),
                            1f to Color.Transparent,
                        ),
                        start = Offset.Zero,
                        end = Offset(w, h),
                    )
                    val outline = shape.createOutline(Size(innerW, innerH), layoutDirection, this)
                    EdgeBand(
                        path = Path().apply { addOutline(outline) },
                        brush = brush,
                        stroke = strokePx,
                        inset = strokePx / 2f,
                    )
                }
            }
            onDrawBehind {
                bands.forEach { band ->
                    translate(left = band.inset, top = band.inset) {
                        drawPath(path = band.path, brush = band.brush, style = Stroke(width = band.stroke))
                    }
                }
            }
        }
    }
}

/** 预构建的一层玻璃边缘：Path + 渐变只在缓存失效时重新生成。 */
private class EdgeBand(
    val path: Path,
    val brush: Brush,
    val stroke: Float,
    val inset: Float,
)

// ---------------------------------------------------------------- surface
@Composable
fun LiquidGlassSurface(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(26.dp),
    tint: Color = Color.White,
    tintAlpha: Float = 0.26f,
    /** > 0 时在 tintAlpha 上再叠一层不透明度：弹窗里用 0.34 左右，保证文字读得清。 */
    frost: Float = 0f,
    elevation: Dp = 22.dp,
    glow: Color? = Color(0xFF2C4A41),
    /** 边缘光强度倍率：弹窗 1.15（要立起来）、卡片 0.85（别抢内容）。 */
    edgeAlpha: Float = 1f,
    content: @Composable BoxScope.() -> Unit
) {
    val dark = isSystemInDarkTheme()
    val fillAlpha = (tintAlpha + frost).coerceIn(0f, 0.96f)

    // 牛奶感：上沿更乳白、下沿更透，模拟玻璃曲面对光的弯折。
    val topFill = (fillAlpha + 0.10f).coerceAtMost(0.98f)
    val bottomFill = (fillAlpha - 0.04f).coerceAtLeast(0f)
    val baseTint = if (dark) Color(0xFF141A18) else tint
    val fill = listOf(
        baseTint.copy(alpha = topFill),
        baseTint.copy(alpha = bottomFill)
    )

    Box(
        modifier = modifier
            // 外投影：只负责把玻璃「托」起来，alpha 极低，不参与边缘
            .shadow(
                elevation = elevation,
                shape = shape,
                clip = false,
                ambientColor = (glow ?: Color(0xFF2C4A41)).copy(alpha = 0.06f),
                spotColor = (glow ?: Color(0xFF2C4A41)).copy(alpha = 0.10f)
            )
            .clip(shape)
            .background(Brush.verticalGradient(fill))
            // 羽化边：三层由外向内收的描边，右下渐隐 —— 不再有 1.5dp 硬白线
            .glassEdge(shape = shape, edgeAlpha = edgeAlpha)
            .drawBehind {
                // 顶部内高光：纵向 0.42 的白，到 34% 高度消失；终点再往右下偏到 78% 宽，
                // 等于同时叠了一层横向渐隐 —— 一条渐变搞定「左上最亮」。
                drawRect(
                    brush = Brush.linearGradient(
                        colorStops = arrayOf(
                            0f to Color.White.copy(alpha = if (dark) 0.12f else 0.42f),
                            0.45f to Color.White.copy(alpha = if (dark) 0.03f else 0.10f),
                            1f to Color.Transparent,
                        ),
                        start = Offset.Zero,
                        end = Offset(size.width * 0.78f, size.height * 0.34f)
                    )
                )
                // 底内收口：1.5dp 的暗边，给玻璃一点厚度转折
                drawRect(
                    color = Color.Black.copy(alpha = if (dark) 0.18f else 0.05f),
                    topLeft = Offset(0f, size.height - 1.5.dp.toPx()),
                    size = Size(size.width, 1.5.dp.toPx())
                )
            }
    ) {
        content()
    }
}

/** 给任意容器加一层玻璃高光（画在内容下面）。 */
fun Modifier.glassSheen(dark: Boolean = false): Modifier = drawBehind {
    drawRect(
        brush = Brush.verticalGradient(
            listOf(Color.White.copy(alpha = if (dark) 0.05f else 0.18f), Color.Transparent),
            startY = 0f,
            endY = size.height * 0.5f
        )
    )
}
