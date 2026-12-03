package com.buffer.timemanager.ui.theme

import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RenderEffect as ComposeRenderEffect
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import kotlin.math.min

/**
 * 真·液态玻璃（Android 13+ 走 AGSL 位移折射，低版本退回磨砂 + 高光）。
 *
 * 做法和 hq 分支同一套思路：玻璃节点里重画一块「背景的近似」——竖向渐变 + 两团晕染，
 * 按卡片在屏幕上的位置取色 —— 先模糊，再用 shader 沿圆角矩形的法线把边缘往里弯，
 * R/G/B 弯的幅度差一点，边缘就有极细的彩边。文字和图标画在这一层上面，不参与折射。
 *
 * 背景是程序化天空，不是截图：所以不需要读屏权限，也不会把页面内容折进玻璃里。
 */
private const val GLASS_SHADER = """
uniform shader backdrop;
uniform float2 size;
uniform float radius;
uniform float band;
uniform float reach;
uniform float dark;
uniform float3 veilColor;
uniform float veilAlpha;
uniform float rimStrength;

float sdRound(float2 p, float2 b, float r) {
    float2 q = abs(p) - b + r;
    return length(max(q, float2(0.0))) + min(max(q.x, q.y), 0.0) - r;
}

half4 main(float2 c) {
    float2 hs = size * 0.5;
    float2 p = c - hs;
    float d = sdRound(p, hs, radius);

    float x = clamp(-d / band, 0.0, 1.0);
    // 边缘那一圈不是完美圆弧：加一点随位置起伏的「融化」感
    float wob = 1.0 + 0.10 * sin(c.y * 0.035 + c.x * 0.018)
                    + 0.06 * sin(c.x * 0.061 - c.y * 0.027);
    float pull = reach * (1.0 - sqrt(max((2.0 - x) * x, 0.0))) * wob;

    float e = 0.8;
    float dx = sdRound(p + float2(e, 0.0), hs, radius) - sdRound(p - float2(e, 0.0), hs, radius);
    float dy = sdRound(p + float2(0.0, e), hs, radius) - sdRound(p - float2(0.0, e), hs, radius);
    float2 n = normalize(float2(dx, dy) + float2(1e-5, 1e-5));

    half3 refr;
    refr.r = backdrop.eval(c + n * pull * 1.16).r;
    refr.g = backdrop.eval(c + n * pull * 1.08).g;
    refr.b = backdrop.eval(c + n * pull).b;

    half3 col = mix(refr, half3(veilColor), half(veilAlpha));

    // 内缘压暗：玻璃的厚度
    float inner = smoothstep(0.0, 14.0, -d);
    col *= half(0.80 + 0.20 * inner);

    // 顶部斜向高光
    float gloss = smoothstep(size.y * 0.62, 0.0, c.y);
    col += half3(0.055 * gloss * (1.0 - dark));

    // 镜面高光：边缘一圈亮线，朝左上的那侧最亮
    float rim = smoothstep(2.4, 0.15, abs(d + 1.1));
    float3 L = normalize(float3(-0.55, -0.95, 0.8));
    float facing = clamp(dot(float3(n, 0.35), L), 0.0, 1.0);
    col += half3(rim * (0.32 + 0.68 * pow(facing, 1.6)) * rimStrength);

    return half4(col, 1.0);
}
"""

private const val MAX_REFRACTION_AREA_DP2 = 420_000f

private class LiquidFx {
    var effect by mutableStateOf<ComposeRenderEffect?>(null)
    var drawable by mutableStateOf(false)
    private var builtW = -1f
    private var builtH = -1f
    private var builtDark = false

    @androidx.annotation.RequiresApi(33)
    fun build(w: Float, h: Float, radius: Float, blurPx: Float, dark: Boolean): ComposeRenderEffect? {
        if (w <= 1f || h <= 1f) return null
        if (effect != null && w == builtW && h == builtH && dark == builtDark) return effect
        return try {
            val shader = RuntimeShader(GLASS_SHADER).apply {
                setFloatUniform("size", w, h)
                setFloatUniform("radius", radius)
                setFloatUniform("band", min(min(w, h) * 0.30f, 54f))
                setFloatUniform("reach", min(min(w, h) * 0.16f, 30f))
                setFloatUniform("dark", if (dark) 1f else 0f)
                setFloatUniform("veilColor", 1f, 1f, 1f)
                setFloatUniform("veilAlpha", if (dark) 0.20f else 0.34f)
                setFloatUniform("rimStrength", if (dark) 0.55f else 0.85f)
            }
            val refraction = RenderEffect.createRuntimeShaderEffect(shader, "backdrop")
            val blur = RenderEffect.createBlurEffect(blurPx, blurPx, Shader.TileMode.CLAMP)
            RenderEffect.createChainEffect(refraction, blur).asComposeRenderEffect().also {
                effect = it
                builtW = w
                builtH = h
                builtDark = dark
                drawable = true
            }
        } catch (t: Throwable) {
            effect = null
            drawable = false
            null
        }
    }
}

private class PressFx {
    val scale = Animatable(1f)
    var pressed = false

    fun down(scope: kotlinx.coroutines.CoroutineScope, target: Float) {
        pressed = true
        scope.launch { scale.animateTo(target, spring(dampingRatio = 0.60f, stiffness = 700f)) }
    }

    fun up(scope: kotlinx.coroutines.CoroutineScope, overshoot: Float) {
        if (!pressed) return
        pressed = false
        scope.launch {
            // 先冲过 1 一点点，再落回 1：这就是「Q 弹」的来源
            scale.animateTo(overshoot, tween(90))
            scale.animateTo(1f, spring(dampingRatio = 0.30f, stiffness = 420f))
        }
    }
}

/**
 * 一块液态玻璃。经典风格不调用它，由 [LiquidGlassSurface] 按 [LocalUIStyle] 分流。
 */
@Composable
fun LiquidGlassPane(
    modifier: Modifier = Modifier,
    shape: Shape = androidx.compose.foundation.shape.RoundedCornerShape(26.dp),
    tintAlpha: Float = 0.26f,
    elevation: Dp = 22.dp,
    edgeAlpha: Float = 1f,
    /** 卡片用 0.985 的轻压；按钮那种很小的控件传 0.94。 */
    pressScale: Float = 0.985f,
    press: Boolean = true,
    content: @Composable BoxScope.() -> Unit,
) {
    val dark = LocalIsDarkTheme.current
    val tone = SkyToneHolder.current
    val density = LocalDensity.current
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()

    val fx = remember { LiquidFx() }
    val pressFx = remember { PressFx() }
    var sizePx by remember { mutableStateOf(IntSize.Zero) }

    val canShader = Build.VERSION.SDK_INT >= 33

    Box(
        modifier = modifier
            .graphicsLayer {
                val s = pressFx.scale.value
                scaleX = s
                scaleY = s * 0.995f + 0.005f
            }
            .shadow(
                elevation = elevation.coerceIn(1.dp, 14.dp),
                shape = shape,
                clip = false,
                ambientColor = Color(0xFF14141A).copy(alpha = 0.10f),
                spotColor = Color(0xFF14141A).copy(alpha = 0.16f),
            )
            .then(
                if (press) {
                    Modifier.pointerInput(press, pressScale) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                            pressFx.down(scope, pressScale)
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                if (!change.pressed) break
                            }
                            pressFx.up(scope, 1.035f)
                        }
                    }
                } else Modifier
            )
            .clip(shape)
    ) {
        // ① 采样层：背景近似 → blur → 边缘折射。
        Box(
            Modifier
                .matchParentSize()
                .onSizeChanged { size ->
                    sizePx = size
                    val w = size.width.toFloat()
                    val h = size.height.toFloat()
                    val area = (w / density.density) * (h / density.density)
                    if (canShader && area <= MAX_REFRACTION_AREA_DP2) {
                        val corner = with(density) {
                            if (shape is androidx.compose.foundation.shape.RoundedCornerShape) {
                                shape.topStart.toPx(Size(w, h), density).coerceIn(0f, min(w, h) * 0.5f)
                            } else {
                                min(w, h) * 0.5f
                            }
                        }
                        fx.build(w, h, corner, with(density) { 4.dp.toPx() }, dark)
                    }
                }
                .graphicsLayer {
                    renderEffect = fx.effect
                    clip = true
                }
                .drawBehind {
                    val t = tone
                    if (t != null) {
                        drawRect(
                            brush = Brush.verticalGradient(
                                listOf(t.top, t.bottom),
                                startY = 0f,
                                endY = size.height,
                            )
                        )
                        t.washes.forEach { w ->
                            drawCircle(
                                color = w.color.copy(alpha = 0.55f),
                                radius = (w.radius * min(size.width, size.height) * 1.6f)
                                    .coerceAtLeast(24.dp.toPx()),
                                center = Offset(w.cx * size.width, w.cy * size.height),
                            )
                        }
                    } else {
                        drawRect(Color.White.copy(alpha = 0.25f))
                    }
                }
        )

        // ② 染色层：保证字放上去还看得清，再补一圈边缘光。
        Box(
            Modifier
                .matchParentSize()
                .drawBehind {
                    val veil = if (dark) Color(0xFF171A1C) else Color.White
                    drawRect(veil.copy(alpha = (tintAlpha * 0.70f).coerceIn(0f, 0.5f)))
                }
                .then(if (edgeAlpha > 0f) Modifier.glassEdge(shape = shape, edgeAlpha = edgeAlpha) else Modifier)
        )

        content()
    }
}
