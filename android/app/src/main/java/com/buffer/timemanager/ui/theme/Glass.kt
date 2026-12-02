package com.buffer.timemanager.ui.theme

import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.buffer.timemanager.io.CrashLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.max
import kotlin.math.min

private val refractionBreadcrumbLogged = AtomicBoolean(false)

/**
 * 液态玻璃（liquid glass）基础件。
 *
 * 这一版按 glisse（MIT）的规格重做：**真的采样背后的像素**，而不是半透明白 + 白描边。
 *
 * 一层玻璃 = 五件事，顺序不能乱：
 *  1. 折射：把「卡片在窗口里的那块背景」在自己局部坐标里重画一遍，套上 RenderEffect
 *     （blur → 饱和度/增益 → AGSL 位移）。只对 ≤80000dp² 的节点开，大面板降级成磨砂。
 *  2. 色调 veil：亮色 white 55% / 暗色 #282828 60%，**平涂**；没有采样能力时退回老的
 *     「tintAlpha + frost」（约 0.26），保证弹窗文字还读得清。
 *  3. 极轻压暗（lens）：亮 black 3% / 暗 white 5.5%。
 *  4. rim：1.22dp 亮线（剖面 (1-(d/1.22)^1.5)，用 4 条同心线近似）+ 0.5dp 暗边。
 *  5. 外投影：单层 0 12dp 40dp rgb(25,25,35)/12%（小控件 6%）。
 *
 * 没有大面积顶部白色渐变、没有粉/蓝辅色、没有 ambient/spot 两套投影 —— 那三样正是以前
 * 「奶、假」的来源。
 */

object Glass {
    val mint = Color(0xFF7AD9B5)
    val amber = Color(0xFFFBC93F)
    val coral = Color(0xFFF88174)
    val lilac = Color(0xFF9FB6E8)

    /** 玻璃色调：亮色不是纯白，是带一点冷的白；暗色 #282828 而不是 #141A18（太绿）。 */
    fun veil(dark: Boolean): Color =
        if (dark) Color(0xFF282828) else Color.White

    /** 亮线强度（glisse 的 rim shine）：亮色 0.30，暗色 0.13 —— 暗色里玻璃不能发光。 */
    fun rimShine(dark: Boolean): Float = if (dark) 0.13f else 0.30f

    /** rim 下方那 0.5dp 的暗边：亮色压黑 8%，暗色反而压白 8%（暗背景下要靠亮边分离）。 */
    fun rimEdge(dark: Boolean): Color =
        if (dark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.08f)

    /** 极轻压暗：亮色 3% / 暗色 5.5%。 */
    fun lens(dark: Boolean): Color =
        if (dark) Color.White.copy(alpha = 0.055f) else Color.Black.copy(alpha = 0.03f)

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
internal fun readableBase(base: Color): Color {
    val lum = base.luminance()
    if (lum >= 0.55f) return base
    return lerp(base, Color.White, ((0.55f - lum) * 1.15f).coerceIn(0f, 0.72f))
}

// ---------------------------------------------------------------- backdrop
/**
 * 独立使用的一层天空背景（教程覆盖层这类整屏页面用）。
 * 主界面不走这里：背景已提到 MainActivity 的根节点，见 PaintBackdrop。
 */
@Composable
fun GlassBackdrop(
    modifier: Modifier = Modifier,
    dark: Boolean = LocalIsDarkTheme.current,
    content: @Composable BoxScope.() -> Unit
) {
    Box(modifier = modifier.fillMaxSize()) {
        PaintBackdrop(Modifier.fillMaxSize(), dark = dark) {
            content()
        }
    }
}

// ---------------------------------------------------------------- blur
/**
 * 弹窗打开时把背后的页面虚化（Android 12+ 才有 RenderEffect，低版本原样放行）。
 * 半径用动画过渡，开关弹窗时不会「啪」地一下跳变。
 *
 * [radiusDp] 默认 16dp（glisse 的大面板档；小控件用 3dp 那档在 LiquidGlassSurface 里）；
 * [saturation] **1.5** —— 玻璃是把背后颜色「抽」出来提纯，不是洗淡。暗色再补 1.1 的增益，
 * 否则磨砂会把夜色磨成灰。
 */
fun Modifier.glassBlurBehind(
    active: Boolean,
    radiusDp: Float = 16f,
    saturation: Float = 1.5f,
): Modifier = composed {
    // 安全模式：完全不装 RenderEffect（二分验证 GPU 模糊是不是崩溃源）
    if (!Effects.glassBlurEnabled) return@composed this
    // 面包屑：第一次真正启用玻璃模糊时记一笔
    val context = LocalContext.current
    SideEffect {
        if (active && refractionBreadcrumbLogged.compareAndSet(false, true)) {
            CrashLog.breadcrumb(context, "glass=blur")
        }
    }
    val dark = LocalIsDarkTheme.current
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
                    if (dark) {
                        // 暗色补 1.1 增益：磨砂之后夜色会发灰，提回来
                        val gain = ColorMatrix().apply { setScale(1.1f, 1.1f, 1.1f, 1f) }
                        matrix.postConcat(gain)
                    }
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
/**
 * 玻璃填充：**平涂**，不再上乳下透。
 *
 * 顶部白色渐变会把背景色洗掉 —— 那是 glisse 明确列的反模式，也是「奶」的主因。
 * 这里只保留给少数还在用「手搓玻璃」的容器（BufferCard/底部栏这些已经切到 LiquidGlassSurface）。
 */
fun glassFillBrush(alpha: Float, dark: Boolean, tint: Color = Color.White): Brush {
    val base = if (dark) Glass.veil(true) else tint
    return SolidColor(base.copy(alpha = alpha.coerceIn(0f, 0.96f)))
}

// ---------------------------------------------------------------- 边缘：rim + 暗边
/**
 * 玻璃边：**0.5dp 暗边 + 1.22dp 亮线**，不是以前那三条 4/2.4/1.2dp 的粗白线。
 *
 * glisse 的 rim 剖面是 `(1-(d/1.22)^1.5)`：最外缘满亮、往里 1.22px 归零。这里用四条同心
 * 描边近似这条曲线（1.22 / 0.9 / 0.6 / 0.3dp，alpha 0.30×{1, .55, .24, .06}），
 * 角向用一圈左上亮、右下暗的斜向渐变表示 `facing^1.5`。
 *
 * [edgeAlpha] 是整体强度倍率：弹窗 1.15（要立起来）、卡片 0.85（不要抢内容）。
 */
@Composable
fun Modifier.glassEdge(
    shape: Shape = RoundedCornerShape(CardCorner),
    edgeAlpha: Float = 1f,
): Modifier = composed {
    val dark = LocalIsDarkTheme.current
    drawWithCache {
        val w = size.width
        val h = size.height
        if (w <= 1f || h <= 1f) {
            onDrawBehind { }
        } else {
            val shine = Glass.rimShine(dark)
            // 剖面：由外向内四条，越深越淡（近似 (1-(d/1.22)^1.5)）
            val profile = floatArrayOf(1f, 0.55f, 0.24f, 0.06f)
            val widths = floatArrayOf(1.22f, 0.9f, 0.6f, 0.3f)
            val rings = ArrayList<EdgeBand>(4)
            for (i in 0 until widths.size) {
                val strokePx = widths[i].dp.toPx()
                val a = (shine * profile[i] * edgeAlpha).coerceIn(0f, 1f)
                val innerW = w - strokePx
                val innerH = h - strokePx
                if (a <= 0.002f || innerW <= 0f || innerH <= 0f) continue
                val brush = Brush.linearGradient(
                    colorStops = arrayOf(
                        0f to Color.White.copy(alpha = a),
                        0.45f to Color.White.copy(alpha = a * 0.55f),
                        0.78f to Color.White.copy(alpha = a * 0.20f),
                        1f to Color.White.copy(alpha = a * 0.10f),
                    ),
                    start = Offset.Zero,
                    end = Offset(w, h),
                )
                val outline = shape.createOutline(Size(innerW, innerH), layoutDirection, this)
                rings.add(
                    EdgeBand(
                        path = Path().apply { addOutline(outline) },
                        brush = brush,
                        stroke = strokePx,
                        inset = strokePx / 2f,
                    )
                )
            }
            // 0.5dp 暗边：画在最外圈，给亮线一个「反面」，玻璃才有厚度
            val edgeStroke = 0.55.dp.toPx()
            val edgeInnerW = w - edgeStroke
            val edgeInnerH = h - edgeStroke
            val darkEdge = if (edgeInnerW > 0f && edgeInnerH > 0f) {
                val outline = shape.createOutline(Size(edgeInnerW, edgeInnerH), layoutDirection, this)
                EdgeBand(
                    path = Path().apply { addOutline(outline) },
                    brush = SolidColor(Glass.rimEdge(dark).copy(alpha = 0.08f * edgeAlpha)),
                    stroke = edgeStroke,
                    inset = edgeStroke / 2f,
                )
            } else {
                null
            }
            onDrawBehind {
                darkEdge?.let { band ->
                    translate(left = band.inset, top = band.inset) {
                        drawPath(path = band.path, brush = band.brush, style = Stroke(width = band.stroke))
                    }
                }
                for (i in 0 until rings.size) {
                    val band = rings[i]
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

// ---------------------------------------------------------------- 折射
/**
 * 折射 shader（AGSL / Android 13+）。
 *
 * 输入是「已经 blur + 饱和」的整张卡片图层（= 卡片背后那块背景重画的结果），
 * 这里按到圆角矩形边缘的距离算一个位移量：
 *
 *     x    = clamp(-d / band, 0, 1)              // 0 在边缘，1 在 band 深处
 *     pull = reach * (1 - sqrt((2-x)*x))          // 最外缘 = reach，深处归零
 *
 * 然后沿法线取三个点：R 1.12×、G 1.06×、B 1.0× —— 这就是色散，边缘会看到极细的彩边。
 * 内部（d < -band）pull = 0，等于原样输出，不浪费采样。
 *
 * 注意：**没有**在这里画 rim / 暗边，那是 glassEdge 的事 —— 位移发生在斑上，线必须在斑之后。
 */
private const val GLASS_AGSL = """
uniform shader backdrop;
uniform float2 cardSize;
uniform float band;
uniform float reach;
uniform float radius;
uniform float saturation;
uniform float gain;

float sdRoundBox(float2 p, float2 b, float r) {
    float2 q = abs(p) - b + r;
    return length(max(q, float2(0.0))) + min(max(q.x, q.y), 0.0) - r;
}

half3 tone(half3 c, float s, float g) {
    half l = dot(c, half3(0.2126, 0.7152, 0.0722));
    return mix(half3(l), c, half(s)) * half(g);
}

half4 main(float2 c) {
    float2 halfSize = cardSize * 0.5;
    float2 p = c - halfSize;
    float d = sdRoundBox(p, halfSize, radius);
    float x = clamp(-d / band, 0.0, 1.0);
    float pull = reach * (1.0 - sqrt(max((2.0 - x) * x, 0.0)));

    // 法线用 SDF 的中心差分，圆角/直边统一处理，不用分支
    float e = 0.75;
    float dx = sdRoundBox(p + float2(e, 0.0), halfSize, radius)
             - sdRoundBox(p - float2(e, 0.0), halfSize, radius);
    float dy = sdRoundBox(p + float2(0.0, e), halfSize, radius)
             - sdRoundBox(p - float2(0.0, e), halfSize, radius);
    float2 n = normalize(float2(dx, dy) + float2(1e-5, 1e-5));

    float rr = tone(backdrop.eval(c + n * (pull * 1.12)).rgb, saturation, gain).r;
    float gg = tone(backdrop.eval(c + n * (pull * 1.06)).rgb, saturation, gain).g;
    float bb = tone(backdrop.eval(c + n * pull).rgb, saturation, gain).b;
    return half4(half3(rr, gg, bb), 1.0);
}
"""

/**
 * 折射只给 ≤ 这个面积的节点开（dp²）。更大的面板只做磨砂 —— 边缘弯折看不出来，白烧 GPU。
 *
 * 阈值从 80_000 提到 400_000：弹窗最大 420×640dp ≈ 268k dp²，80k 那档会把**最需要玻璃感的
 * 弹窗**直接踢进「面积降级」，等于弹窗永远没有折射。400k 覆盖弹窗并留了余量，
 * 但整屏级面板（> 600k，比如 400×900dp 的整页卡）仍然走磨砂。
 */
private const val MAX_REFRACTION_AREA_DP2 = 400_000f

/**
 * 单个玻璃节点的采样层状态。
 *
 * 尺寸/圆角/面积/RenderEffect 全部只在 onSizeChanged 里算一次，draw 与 layer 里只读 —— 每帧零 new。
 */
private class GlassFx {
    /** 这个节点够不够小、能不能开折射（读它是 draw 期依赖，不在 composition 里）。 */
    var drawable by mutableStateOf(false)

    /** 已经包好的 Compose RenderEffect；layer 块里直接赋给 renderEffect。 */
    var effect by mutableStateOf<androidx.compose.ui.graphics.RenderEffect?>(null)

    /** 采样层要画的窗口偏移（卡片左上角在窗口里的位置）。 */
    var origin by mutableStateOf(Offset.Zero)

    private var builtW = -1f
    private var builtH = -1f
    private var builtBlur = -1f
    private var builtDark = false

    @RequiresApi(33)
    fun build(
        w: Float,
        h: Float,
        cornerPx: Float,
        blurPx: Float,
        bandPx: Float,
        dark: Boolean,
        saturation: Float,
    ): androidx.compose.ui.graphics.RenderEffect? {
        if (w <= 1f || h <= 1f) return null
        if (effect != null && w == builtW && h == builtH && blurPx == builtBlur && dark == builtDark) {
            return effect
        }
        return try {
            val shader = RuntimeShader(GLASS_AGSL).apply {
                setFloatUniform("cardSize", w, h)
                setFloatUniform("band", bandPx)
                setFloatUniform("reach", bandPx * 2f)
                setFloatUniform("radius", cornerPx)
                setFloatUniform("saturation", saturation)
                setFloatUniform("gain", if (dark) 1.1f else 1f)
            }
            val refraction = RenderEffect.createRuntimeShaderEffect(shader, "backdrop")
            val blur = RenderEffect.createBlurEffect(blurPx, blurPx, Shader.TileMode.CLAMP)
            // createChainEffect(outer, inner)：inner 先作用 —— 先模糊，再位移
            val chain = RenderEffect.createChainEffect(refraction, blur)
            chain.asComposeRenderEffect().also {
                effect = it
                builtW = w
                builtH = h
                builtBlur = blurPx
                builtDark = dark
            }
        } catch (t: Throwable) {
            // AGSL 在个别驱动上编译不过：这一下落成磨砂，不要连累整页
            effect = null
            null
        }
    }
}

/** 圆角半径（px）。胶囊/圆形都能算对，不用调用点再传一份。 */
private fun Shape.cornerPx(w: Float, h: Float, density: androidx.compose.ui.unit.Density): Float {
    if (this is RoundedCornerShape) {
        return topStart.toPx(Size(w, h), density).coerceIn(0f, min(w, h) * 0.5f)
    }
    return min(w, h) * 0.5f
}

// ---------------------------------------------------------------- 按压
/**
 * 按压态：glisse 的 scale = 1 + 15/max(w,h) clamp 1.06，下压 spring(515, ζ0.60)、
 * 回弹 spring(250, ζ0.37)；同时一团 180dp 的白色径向光（0.20 → 0.07@55% → 0），
 * 按下瞬间满格，松手 220ms 淡出。
 */
private class GlassPress {
    val scale = Animatable(1f)
    val glow = Animatable(0f)
    var center by mutableStateOf(Offset.Zero)
    private var pressed = false

    private var cached: Brush? = null
    private var cachedCenter = Offset.Unspecified
    private var cachedRadius = -1f

    fun brush(radius: Float): Brush {
        val current = cached
        if (current != null && cachedRadius == radius && cachedCenter == center) return current
        val built = Brush.radialGradient(
            colorStops = arrayOf(
                0f to Color.White.copy(alpha = 0.20f),
                0.55f to Color.White.copy(alpha = 0.07f),
                1f to Color.Transparent,
            ),
            center = center,
            radius = radius,
        )
        cached = built
        cachedCenter = center
        cachedRadius = radius
        return built
    }

    fun down(wDp: Float, hDp: Float, scope: CoroutineScope) {
        pressed = true
        // glisse: scale = 1 + 15/max(w,h)，单位是 dp（390dp 的面板 ≈ 1.038）
        val target = (1f + 15f / max(max(wDp, hDp), 1f)).coerceAtMost(1.06f)
        scope.launch {
            scale.animateTo(target, spring(dampingRatio = 0.60f, stiffness = 515f))
        }
        scope.launch { glow.snapTo(1f) }
    }

    fun up(scope: CoroutineScope) {
        if (!pressed) return
        pressed = false
        scope.launch {
            scale.animateTo(1f, spring(dampingRatio = 0.37f, stiffness = 250f))
        }
        scope.launch { glow.animateTo(0f, tween(220)) }
    }
}

// ---------------------------------------------------------------- surface
/**
 * 一块玻璃。所有「真玻璃」的活都在这里。
 *
 * 布局：外层 Box 被 shape 裁切 → 里面三个 matchParentSize 层
 *   ① 采样层（只有它有 RenderEffect，所以只有背景被折射，文字/图标不动）
 *   ② 色调层（veil + 压暗 + 按压高光 + rim）
 *   ③ content
 */
@Composable
fun LiquidGlassSurface(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(26.dp),
    tint: Color = Color.White,
    tintAlpha: Float = 0.26f,
    /** > 0 时在 tintAlpha 上再叠一层不透明度（弹窗用）。有真实采样时会被 0.55~0.60 的平涂取代。 */
    frost: Float = 0f,
    elevation: Dp = 22.dp,
    /** 旧参数：现在投影固定是 rgb(25,25,35)/12%，不再吃品牌色。保留是为了不改调用点。 */
    glow: Color? = Color(0xFF2C4A41),
    /** 边缘光强度倍率：弹窗 1.15（要立起来）、卡片 0.85（别抢内容）。 */
    edgeAlpha: Float = 1f,
    /** 按压态（scale + 径向高光）。外侧已经有按压缩放的地方传 false，免得两次叠加。 */
    press: Boolean = true,
    /**
     * 色调层上再叠一层**平涂**（画在 veil 之后、rim 之前），用来补偿「采样层采不到的东西」：
     *  - 底栏选中胶囊：真采样后每一层玻璃的 veil 都是同一档 0.55~0.58，母玻璃与子玻璃会糊成一块，
     *    用一点白把它重新「点亮」；
     *  - 专注层玻璃：背景被 FocusVeil 压暗过，但采样层只重画 PaintBackdrop，采不到那层压暗，
     *    用一点黑把玻璃压回去，别让它浮在压暗的背景上。
     */
    tone: Color = Color.Transparent,
    content: @Composable BoxScope.() -> Unit
) {
    val dark = LocalIsDarkTheme.current
    val density = LocalDensity.current
    val context = LocalContext.current
    val source = LocalGlassBackdrop.current

    // 有背景源 + 能装 RenderEffect，才谈得上「真玻璃」
    val live = Effects.glassBlurEnabled && Build.VERSION.SDK_INT >= 31 && source != null
    val blurDp = if (frost > 0f) 16f else 3f

    val fx = remember { GlassFx() }
    val pressState = remember { GlassPress() }
    val scope = rememberCoroutineScope()

    val veilColor = if (dark) Glass.veil(true) else tint
    val sampling = live && fx.drawable
    val veilAlpha = if (sampling) {
        // 有真实背景时：平涂，0.55 起（亮色略高于暗色，暗色已经很沉）
        max(tintAlpha, if (dark) 0.55f else 0.58f)
    } else {
        // 没有采样（低版本 / 超大面板 / 安全模式）：退回老配方，弹窗文字还读得清
        (tintAlpha + frost).coerceIn(0f, 0.96f)
    }
    val lensColor = Glass.lens(dark)

    val shadowAlpha = if (elevation <= 8.dp) 0.06f else 0.12f
    val shadowColor = Color(0xFF19191F).copy(alpha = shadowAlpha)
    val shadowElevation = elevation.coerceIn(1.dp, 12.dp)

    val pressEnabled = press && frost <= 0f

    if (live && Build.VERSION.SDK_INT >= 33) {
        SideEffect {
            if (refractionBreadcrumbLogged.compareAndSet(false, true)) {
                CrashLog.breadcrumb(context, "glass=agsl")
            }
        }
    }

    Box(
        modifier = modifier
            .then(
                if (pressEnabled) {
                    Modifier.pointerInput(pressEnabled) {
                        // 用 dp 算缩放（PointerInputScope 本身是 Density）
                        val wDp = size.width.toFloat() / this.density
                        val hDp = size.height.toFloat() / this.density
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                            pressState.center = down.position
                            pressState.down(wDp, hDp, scope)
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                if (!change.pressed) break
                                if ((change.position - pressState.center).getDistance() > 2f) {
                                    pressState.center = change.position
                                }
                            }
                            pressState.up(scope)
                        }
                    }
                } else {
                    Modifier
                }
            )
            .graphicsLayer {
                val s = pressState.scale.value
                scaleX = s
                scaleY = s
            }
            // 单层外投影：0 12 40 rgb(25,25,35) 12%（小控件 6%）
            .shadow(
                elevation = shadowElevation,
                shape = shape,
                clip = false,
                ambientColor = shadowColor,
                spotColor = shadowColor,
            )
            .clip(shape)
    ) {
        if (live) {
            // ① 采样层：背着重画一遍 → blur → 饱和度/增益 → 边缘位移。
            // 只有这一层被 RenderEffect 处理，所以文字永远不跟着弯。
            Box(
                Modifier
                    .matchParentSize()
                    .onGloballyPositioned { coords ->
                        // 卡片左上角在窗口里的位置：采样层靠它把背景「平移」到自己的局部坐标
                        val p = coords.positionInWindow()
                        if (p != fx.origin) fx.origin = p
                    }
                    .onSizeChanged { sz ->
                        val w = sz.width.toFloat()
                        val h = sz.height.toFloat()
                        if (w <= 1f || h <= 1f) return@onSizeChanged
                        val areaDp = (w / density.density) * (h / density.density)
                        val ok = Build.VERSION.SDK_INT >= 33 &&
                            areaDp <= MAX_REFRACTION_AREA_DP2 &&
                            fx.build(
                                w = w,
                                h = h,
                                cornerPx = shape.cornerPx(w, h, density),
                                blurPx = with(density) { blurDp.dp.toPx() },
                                bandPx = min(
                                    min(w, h) * 0.3f,
                                    with(density) { 36.dp.toPx() },
                                ),
                                dark = dark,
                                saturation = 1.5f,
                            ) != null
                        fx.drawable = ok
                    }
                    .graphicsLayer {
                        renderEffect = fx.effect
                        clip = true
                    }
                    .drawBehind {
                        if (!fx.drawable) return@drawBehind
                        val src = source ?: return@drawBehind
                        val o = fx.origin
                        translate(left = -o.x, top = -o.y) {
                            src.drawFrame(this)
                        }
                    }
            )
        }

        // ② 色调层：veil + lens + 按压高光 + rim
        Box(
            Modifier
                .matchParentSize()
                .drawBehind {
                    if (veilAlpha > 0.002f) {
                        drawRect(color = veilColor.copy(alpha = veilAlpha))
                    }
                    drawRect(color = lensColor)
                    // 补偿层：采样层采不到的东西（母玻璃的 veil、FocusVeil 的压暗）用平涂找回来
                    if (tone.alpha > 0.002f) {
                        drawRect(color = tone)
                    }
                    val g = pressState.glow.value
                    if (g > 0.01f) {
                        val radius = min(max(size.width * 0.62f, 120.dp.toPx()), 220.dp.toPx())
                        drawCircle(
                            brush = pressState.brush(radius),
                            radius = radius,
                            center = pressState.center,
                            alpha = g,
                        )
                    }
                }
                .glassEdge(shape = shape, edgeAlpha = edgeAlpha)
        )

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
