package com.buffer.timemanager.ui.theme

import android.os.SystemClock
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.buffer.timemanager.io.CrashLog
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * 时段天空背景：12 个 keyframe（见 SkySpecs.kt），每两小时最后 15 分钟 smoothstep 交叉。
 *
 * 层序：底色渐变 → 晕染（≤4）→ 雾带（≤5，可 18° 倾斜）→ 流线暗部（≤2）→ 涟漪（≤8 圈）
 *      → 星点（≤26，按闪烁分 3 桶各一次 drawPoints）→ veil（并进底色，不额外画）。
 *
 * 美术数值一律没动。这一版只多做两件事：
 *  1. 把「画一帧」抽成 [paintBackdropFrame]，玻璃卡片可以在自己的局部坐标里重画一遍（真采样）；
 *  2. Brush / Path / Stroke 全部缓存进 [BackdropPaintCache]，重画的时候不再每帧 new。
 *
 * 整个画面仍画在 1.24 倍 overscan 内，边缘不会露白。
 */

/** 桌面点按产生的水纹：最多 4 个，1.2s 消失。 */
class WaterTaps {
    internal val points = mutableStateListOf<TapPoint>()

    fun add(position: Offset) {
        val now = SystemClock.uptimeMillis()
        points.removeAll { now - it.timeMs > 1_200L }
        if (points.size >= 4) points.removeAt(0)
        points.add(TapPoint(position.x, position.y, now))
    }
}

internal data class TapPoint(val x: Float, val y: Float, val timeMs: Long)

internal class Star(val x: Float, val y: Float, val periodMs: Float, val phase: Float)

private const val WASH_SLOTS = 4
private const val BAND_SLOTS = 5

/**
 * 玻璃采样源：把「根节点上那层背景」的参数攒成一个对象，通过 [LocalGlassBackdrop] 发下去。
 *
 * 玻璃节点拿到它以后，在 draw 里 translate 到卡片位置、原样重画一帧 —— 于是玻璃「背后」
 * 就是真背景，而不是一张半透明白纸。时钟/尺寸都是 State，读在 draw 里，只失效重绘不重组。
 */
internal class GlassBackdropSource(
    private val dark: Boolean,
    private val spec: PaintSpec,
    private val stars: List<Star>,
    private val bandYs: FloatArray,
    private val taps: List<TapPoint>,
    private val clock: State<Long>,
    private val rootSize: State<Size>,
) {
    private val cache = BackdropPaintCache()

    /** 在当前 DrawScope（已 translate 到卡片原点）里重画整张背景。 */
    fun drawFrame(scope: DrawScope) {
        val root = rootSize.value
        if (root.width <= 1f || root.height <= 1f) return
        with(scope) {
            paintBackdropFrame(
                spec = spec,
                dark = dark,
                t = clock.value.toFloat(),
                stars = stars,
                bandYs = bandYs,
                taps = taps,
                w = root.width,
                h = root.height,
                lite = true,
                cache = cache,
            )
        }
    }
}

/**
 * 背景源。null = 没有可采样的背景（教程覆盖层以外的地方、或测试里单独铺一块玻璃），
 * 这时 [_LiquidGlassSurface_] 退回老的「半透明 + 描边」配方。
 */
internal val LocalGlassBackdrop = compositionLocalOf<GlassBackdropSource?> { null }

/**
 * 一帧背景需要的所有 Draw 对象。
 *
 * 只在 spec / 尺寸 / 明暗变化时重建一次；之后每帧只是复用。星点分桶与流线 Path 也复用，
 * 所以「背景重画 N 遍」不会带来 N 倍的分配。
 */
internal class BackdropPaintCache {
    private var specRef: PaintSpec? = null
    private var cw = -1f
    private var ch = -1f
    private var cdark = false

    var base: Brush? = null
        private set
    val wash = arrayOfNulls<Brush>(WASH_SLOTS)
    val bands = arrayOfNulls<Brush>(BAND_SLOTS)
    val veins = arrayOfNulls<Path>(2)
    val starBuckets = Array(3) { ArrayList<Offset>() }
    private val strokes = HashMap<Int, Stroke>(8)
    var ringColor: Color = Color.White
        private set

    /** 描边池：宽度按 1/4 dp 取整，命中就不新建（涟漪每帧 8 条，别每帧 new）。 */
    fun strokeFor(width: Float): Stroke {
        val key = (width * 4f).toInt()
        val cached = strokes[key]
        if (cached != null) return cached
        val built = Stroke(width = key / 4f)
        strokes[key] = built
        return built
    }

    fun ensure(spec: PaintSpec, dark: Boolean, w: Float, h: Float) {
        if (specRef === spec && cw == w && ch == h && cdark == dark) return
        specRef = spec
        cw = w
        ch = h
        cdark = dark

        val ox = w * 0.12f
        val oy = h * 0.12f
        // 1) 底色
        base = Brush.verticalGradient(
            colors = listOf(veil(spec.top, dark), veil(spec.bottom, dark)),
            startY = -oy,
            endY = h + oy,
        )
        // 2) 晕染（≤4）
        for (index in 0 until WASH_SLOTS) {
            val alpha = spec.washAlpha[index]
            val radius = w * spec.washRadius[index]
            wash[index] = if (index < spec.washCount && alpha > 0.002f && radius > 0.5f) {
                val color = spec.washColor[index]
                Brush.radialGradient(
                    0.00f to color.copy(alpha = alpha),
                    0.85f to color.copy(alpha = alpha * 0.72f),
                    0.60f to color.copy(alpha = alpha * 0.38f),
                    0.30f to color.copy(alpha = alpha * 0.14f),
                    1.00f to Color.Transparent,
                    center = Offset(w * spec.washCenterX[index], h * spec.washCenterY[index]),
                    radius = radius,
                )
            } else {
                null
            }
        }
        // 3) 雾带（≤5）
        for (index in 0 until BAND_SLOTS) {
            val cy = h * bandYsAt(index)
            val half = h * spec.bandWidth * 0.5f
            bands[index] = if (index < spec.bandCount && spec.bandAlpha > 0.002f && half > 0.5f) {
                Brush.verticalGradient(
                    colors = listOf(
                        Color.Transparent,
                        Color.White.copy(alpha = spec.bandAlpha),
                        Color.Transparent,
                    ),
                    startY = cy - half,
                    endY = cy + half,
                )
            } else {
                null
            }
        }
        ringColor = rippleTint(spec, dark)
    }
}

/** 雾带五槽的纵向位置（和以前一样）。 */
private fun bandYsAt(index: Int): Float = when (index) {
    0 -> 0.22f
    1 -> 0.38f
    2 -> 0.54f
    3 -> 0.70f
    else -> 0.84f
}

/**
 * 画一帧背景（不含投影）。
 *
 * [lite] = true 时跳过星点与点击水纹：玻璃采样层背后还要 blur 3~16px 再压 55% 的白，
 * 1.4dp 的星点无论如何看不见，省下来的是每帧几十个装箱 Offset。
 */
internal fun DrawScope.paintBackdropFrame(
    spec: PaintSpec,
    dark: Boolean,
    t: Float,
    stars: List<Star>,
    bandYs: FloatArray,
    taps: List<TapPoint>,
    w: Float,
    h: Float,
    lite: Boolean,
    cache: BackdropPaintCache,
) {
    if (w <= 0f || h <= 0f) return
    val ox = w * 0.12f
    val oy = h * 0.12f
    cache.ensure(spec, dark, w, h)

    clipRect(-ox, -oy, w + ox, h + oy) {
        // 1) 底色：竖向渐变（veil 并进两端）。
        cache.base?.let { base ->
            drawRect(
                brush = base,
                topLeft = Offset(-ox, -oy),
                size = Size(w + ox * 2f, h + oy * 2f),
            )
        }

        // 2) 晕染：按槽位 id 取几何，5 段羽化，alpha 为 0 的槽位不画（跨时段的渐显）。
        for (index in 0 until spec.washCount.coerceAtMost(WASH_SLOTS)) {
            val brush = cache.wash[index] ?: continue
            val radius = w * spec.washRadius[index]
            drawCircle(
                brush = brush,
                radius = radius,
                center = Offset(w * spec.washCenterX[index], h * spec.washCenterY[index]),
            )
        }

        // 3) 雾带：柔边横条，午后 18° 倾斜。
        if (spec.bandCount > 0 && spec.bandAlpha > 0.002f) {
            for (index in 0 until spec.bandCount.coerceAtMost(BAND_SLOTS)) {
                val brush = cache.bands[index] ?: continue
                val cy = h * bandYs[index % bandYs.size]
                val half = h * spec.bandWidth * 0.5f
                rotate(spec.bandAngle, pivot = Offset(w / 2f, cy)) {
                    drawRect(
                        brush = brush,
                        topLeft = Offset(-ox, cy - half),
                        size = Size(w + ox * 2f, half * 2f),
                    )
                }
            }
        }

        // 4) 流线暗部：两条低频贝塞尔长曲线。
        if (spec.veinAlpha > 0.002f) {
            val veinColor = if (dark) {
                Color.White.copy(alpha = spec.veinAlpha * 0.5f)
            } else {
                Color.Black.copy(alpha = spec.veinAlpha * 0.6f)
            }
            val stroke = cache.strokeFor(2.0f * density)
            for (index in 0 until 2) {
                val drift = sin(t / (28_000f + index * 9_000f) * TWO_PI)
                val y0 = h * (0.30f + index * 0.28f)
                val path = cache.veins[index] ?: Path().also { cache.veins[index] = it }
                path.reset()
                path.moveTo(-ox, y0)
                path.cubicTo(
                    w * 0.28f, y0 + h * 0.05f * drift,
                    w * 0.62f, y0 - h * 0.05f * drift,
                    w + ox, y0 + h * 0.02f,
                )
                drawPath(path, color = veinColor, style = stroke)
            }
        }

        // 5) 涟漪：源、间隔、alpha 全部由 spec 驱动；每源两圈在飞。
        if (spec.rippleSources > 0 && spec.rippleAlpha > 0.002f) {
            val life = (spec.rippleInterval * 1_650f).coerceIn(4_000f, 12_000f)
            val interval = spec.rippleInterval * 1_000f
            val ringColor = cache.ringColor
            for (source in 0 until spec.rippleSources.coerceAtMost(RIPPLE_SOURCES.size)) {
                val anchor = RIPPLE_SOURCES[source]
                for (k in 0..1) {
                    val born = source * 1_700f + k * interval
                    val age = ((t - born) % life + life) % life
                    val p = age / life
                    if (p <= 0f || p >= 1f) continue
                    drawCircle(
                        color = ringColor.copy(alpha = spec.rippleAlpha * (1f - p)),
                        radius = w * 1.05f * p,
                        center = Offset(w * anchor.x, h * anchor.y),
                        style = cache.strokeFor((2.0f - 1.2f * p) * density),
                    )
                }
            }
        }

        // 6) 星点：位置固定、亮度按 4–9s 周期闪烁；按亮度分 3 桶，各一次 drawPoints。
        if (!lite && spec.starCount > 0 && spec.starAlpha > 0.002f) {
            val buckets = cache.starBuckets
            for (bucket in buckets) bucket.clear()
            for (index in 0 until spec.starCount.coerceAtMost(stars.size)) {
                val star = stars[index]
                val twinkle = (sin(t / star.periodMs * TWO_PI + star.phase) + 1f) * 0.5f
                buckets[(twinkle * 2.999f).toInt().coerceIn(0, 2)].add(
                    Offset(star.x * w, star.y * h),
                )
            }
            val pointWidth = 1.4f * density
            for (bucket in 0 until 3) {
                if (buckets[bucket].isEmpty()) continue
                drawPoints(
                    points = buckets[bucket],
                    pointMode = PointMode.Points,
                    color = Color.White.copy(alpha = spec.starAlpha * (0.5f + 0.25f * bucket)),
                    strokeWidth = pointWidth,
                    cap = StrokeCap.Round,
                )
            }
        }

        // 7) 点击水纹。
        if (!lite) {
            for (index in 0 until taps.size) {
                val tap = taps[index]
                val age = t - tap.timeMs
                if (age < 0f || age > 1_200f) continue
                val p = age / 1_200f
                drawCircle(
                    color = cache.ringColor.copy(alpha = 0.12f * (1f - p)),
                    radius = w * 0.6f * p,
                    center = Offset(tap.x, tap.y),
                    style = cache.strokeFor((2.4f - 1.5f * p) * density),
                )
            }
        }
    }
}

@Composable
fun PaintBackdrop(
    modifier: Modifier = Modifier,
    dark: Boolean = LocalIsDarkTheme.current,
    taps: WaterTaps? = null,
    /** 弹层打开时冻结时钟：只保留最后一帧，模糊只需算一次。 */
    paused: Boolean = false,
    content: @Composable BoxScope.() -> Unit = {},
) {
    val hour by produceState(initialValue = currentHourFloat()) {
        while (true) {
            value = currentHourFloat()
            delay(60_000L)
        }
    }
    val spec = remember(hour, dark) { specAt(hour, dark) }
    // 面包屑：真机上看一眼日志就知道当时用的是哪一档 spec、有没有真的重建。
    val context = LocalContext.current
    LaunchedEffect(spec) {
        val index = (((hour / 2f).toInt() % 12) + 12) % 12
        CrashLog.breadcrumb(context, "paint=spec#$index")
    }
    val clock = remember { mutableLongStateOf(0L) }
    LaunchedEffect(paused) {
        // paused 时直接退出：clock 保留最后一次的值，draw 仍会正常画这一帧。
        if (paused) return@LaunchedEffect
        var last = 0L
        while (true) {
            withFrameMillis { now ->
                if (now - last >= 33L) {
                    last = now
                    clock.longValue = now
                }
            }
        }
    }
    // 只在「刚进入暂停」时写一条面包屑，真机上能确认时钟真的停了。
    val pausedLogged = remember { mutableStateOf(false) }
    LaunchedEffect(paused) {
        if (paused && !pausedLogged.value) {
            pausedLogged.value = true
            CrashLog.breadcrumb(context, "paint=paused")
        } else if (!paused) {
            pausedLogged.value = false
        }
    }
    // 星点位置一次定死（80 个上限，按时段取前 starCount 个），闪烁相位各自不同。
    val stars = remember {
        val random = Random(20261201)
        List(80) {
            Star(
                x = random.nextFloat(),
                y = random.nextFloat() * 0.7f,
                periodMs = 4_000f + random.nextFloat() * 5_000f,
                phase = random.nextFloat() * 6.283f,
            )
        }
    }
    val tapList = taps?.points ?: EMPTY_TAPS
    val bandYs = remember { floatArrayOf(0.22f, 0.38f, 0.54f, 0.70f, 0.84f) }
    val cache = remember { BackdropPaintCache() }
    val rootSize = remember { mutableStateOf(Size.Zero) }
    // 源只在换 spec / 明暗时重建：时钟与尺寸都是 State，玻璃那边读在 draw 里
    val source = remember(spec, dark) {
        GlassBackdropSource(
            dark = dark,
            spec = spec,
            stars = stars,
            bandYs = bandYs,
            taps = tapList,
            clock = clock,
            rootSize = rootSize,
        )
    }

    Box(
        modifier = modifier.fillMaxSize()
            .onSizeChanged {
                val size = Size(it.width.toFloat(), it.height.toFloat())
                if (size != rootSize.value) rootSize.value = size
            }
            .drawBehind {
                paintBackdropFrame(
                    spec = spec,
                    dark = dark,
                    t = clock.longValue.toFloat(),
                    stars = stars,
                    bandYs = bandYs,
                    taps = tapList,
                    w = size.width,
                    h = size.height,
                    lite = false,
                    cache = cache,
                )
            }
    ) {
        CompositionLocalProvider(LocalGlassBackdrop provides source) {
            content()
        }
    }
}

private val EMPTY_TAPS: List<TapPoint> = emptyList()

private val RIPPLE_SOURCES = listOf(
    Offset(0.28f, 0.34f),
    Offset(0.74f, 0.58f),
    Offset(0.50f, 0.82f),
)

private fun rippleTint(spec: PaintSpec, dark: Boolean): Color {
    val seed = if (spec.washCount > 0) spec.washColor[0] else Color.White
    return if (dark) {
        androidx.compose.ui.graphics.lerp(seed, Color.White, 0.18f)
    } else {
        androidx.compose.ui.graphics.lerp(seed, Color.White, 0.35f)
    }
}

private fun veil(color: Color, dark: Boolean): Color =
    if (dark) androidx.compose.ui.graphics.lerp(color, Color.Black, 0.08f)
    else androidx.compose.ui.graphics.lerp(color, Color.White, 0.03f)

private const val TWO_PI = (2.0 * PI).toFloat()

private fun currentHourFloat(): Float {
    val now = java.util.Calendar.getInstance()
    return now.get(java.util.Calendar.HOUR_OF_DAY) + now.get(java.util.Calendar.MINUTE) / 60f
}
