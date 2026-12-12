package com.buffer.timemanager.ui.liquid

import android.graphics.BitmapShader
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import android.util.Log
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.ui.draw.clip
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.unit.dp
import com.buffer.timemanager.ui.theme.Effects
import com.buffer.timemanager.ui.theme.LocalIsDarkTheme
import com.buffer.timemanager.ui.theme.glassEdge
import com.buffer.timemanager.ui.theme.springOf
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

val LocalGlassOpacity = compositionLocalOf { 0.82f }

/** 两端错峰运动，轮廓中段收窄成液桥。图标和触区由底栏单独绘制。 */
@Composable
fun Modifier.liquidTabIndicator(index: Int, count: Int): Modifier {
    val dark = LocalIsDarkTheme.current
    val frame = LocalLiquidBackdrop.current
    val opacity = LocalGlassOpacity.current.coerceIn(0f, 1f)
    val leading = remember { Animatable(index.toFloat()) }
    val trailing = remember { Animatable(index.toFloat()) }
    val windup = remember { Animatable(0f) }
    var origin by remember { mutableStateOf(Offset.Zero) }

    LaunchedEffect(index) {
        val target = index.toFloat()
        if (leading.value == target && trailing.value == target) return@LaunchedEffect
        windup.animateTo(1f, tween(45))
        coroutineScope {
            launch { windup.animateTo(0f, springOf(damping = 0.43f, stiffness = 520f)) }
            launch { leading.animateTo(target, springOf(damping = 0.58f, stiffness = 390f)) }
            launch {
                delay(44L)
                trailing.animateTo(target, springOf(damping = 0.66f, stiffness = 370f))
            }
        }
    }

    val shader = remember(frame) {
        if (frame == null || Build.VERSION.SDK_INT < 33 || !Effects.glassBlurEnabled) null
        else runCatching {
            RuntimeShader(GLASS_AGSL).apply {
                setFloatUniform("sampleScale", frame.image.width.toFloat() / frame.screenSize.width, frame.image.height.toFloat() / frame.screenSize.height)
                setInputShader("backdrop", BitmapShader(frame.image.asAndroidBitmap(), Shader.TileMode.CLAMP, Shader.TileMode.CLAMP))
            }
        }.onFailure { Log.w("BufferGlass", "Using transparent tab indicator", it) }.getOrNull()
    }
    val brush = remember(shader) { shader?.let { ShaderBrush(it) } }
    return onGloballyPositioned { origin = it.positionInWindow() }.drawBehind {
        val cell = size.width / count
        val head = leading.value.coerceIn(-0.15f, count - 0.85f)
        val delta = (trailing.value - head).coerceIn(-1.28f, 1.28f)
        val halfWidth = cell * (0.41f - 0.052f * windup.value)
        val left = max(3.dp.toPx(), (head + min(delta, 0f) + 0.5f) * cell - halfWidth)
        val right = min(size.width - 3.dp.toPx(), (head + max(delta, 0f) + 0.5f) * cell + halfWidth)
        val height = size.height * (0.38f + 0.041f * windup.value)
        val neck = (abs(delta) * 0.39f).coerceAtMost(0.52f)
        if (shader != null && brush != null) {
            shader.setFloatUniform("origin", origin.x, origin.y)
            shader.setFloatUniform("geometry", left, right, center.y, height)
            shader.setFloatUniform("neck", neck)
            shader.setFloatUniform("density", density)
            shader.setFloatUniform("style", opacity, if (dark) 1f else 0f, -delta)
            drawRect(brush)
        } else {
            val radius = CornerRadius(min((right - left) * 0.5f, height))
            val topLeft = Offset(left, center.y - height)
            val bounds = Size(right - left, height * 2f)
            drawRoundRect(Color.White.copy(alpha = 0.05f + opacity * 0.10f), topLeft, bounds, radius)
            drawRoundRect(Color.White.copy(alpha = 0.32f), topLeft, bounds, radius, style = Stroke(1.dp.toPx()))
        }
    }
}

/** 轻薄染色和柔和边缘光。透明图层直接合成，避免原生高程阴影露出矩形暗区。 */
@Composable
fun Modifier.liquidMaterial(
    shape: androidx.compose.ui.graphics.Shape,
    opacity: Float,
    edgeAlpha: Float = 1f,
): Modifier {
    val dark = LocalIsDarkTheme.current
    val preference = LocalGlassOpacity.current.coerceIn(0f, 1f)
    val fill = (opacity * (0.32f + 0.68f * preference)).coerceIn(0f, 1f)
    val base = if (dark) Color(0xFF131B22) else Color(0xFFF9FBFF)
    val frame = LocalLiquidBackdrop.current
    val blurred = frame?.blurred
    if (blurred != null) {
        // 真投射：卡片是一块「窗」，把身后那张预模糊的壁纸按自身位置裁出来，
        // 只在最上面盖一层很薄的中性 veil 保证文字对比，不再用白色底拉成奶黄/奶绿。
        val position = remember { mutableStateOf(Offset.Zero) }
        val screen = frame.screenSize
        val veil = if (dark) Color(0xFF0B1116) else Color(0xFFFDFEFF)
        return clip(shape)
            .onGloballyPositioned { position.value = it.positionInWindow() }
            .drawBehind {
                val p = position.value
                drawImage(
                    image = blurred,
                    srcOffset = androidx.compose.ui.unit.IntOffset.Zero,
                    srcSize = androidx.compose.ui.unit.IntSize(blurred.width, blurred.height),
                    dstOffset = androidx.compose.ui.unit.IntOffset(
                        (-p.x).roundToInt(),
                        (-p.y).roundToInt(),
                    ),
                    dstSize = androidx.compose.ui.unit.IntSize(screen.width, screen.height),
                    filterQuality = androidx.compose.ui.graphics.FilterQuality.Low,
                )
                drawRect(veil.copy(alpha = (0.12f + 0.20f * fill).coerceIn(0f, 0.30f)))
            }
            .glassEdge(shape, edgeAlpha * (0.92f + 0.30f * preference))
    }
    return clip(shape).background(base.copy(alpha = fill))
        .glassEdge(shape, edgeAlpha * (0.62f + 0.38f * preference))
}

private const val GLASS_AGSL = """
uniform shader backdrop;
uniform float2 origin;
uniform float2 sampleScale;
uniform float4 geometry;
uniform float3 style;
uniform float neck;
uniform float density;

float distanceToGlass(float2 coord) {
    float width = geometry.y - geometry.x;
    float radius = min(width * 0.5, geometry.w);
    float x = coord.x - (geometry.x + geometry.y) * 0.5;
    float y = coord.y - geometry.z;
    float lobe = clamp((coord.x - geometry.x) / width, 0.0, 1.0);
    float waist = sin(3.14159 * lobe);
    float pinch = 1.0 - neck * waist * waist * waist * waist;
    return length(float2(max(abs(x) - (width * 0.5 - radius), 0.0), y / pinch)) - radius;
}

half4 main(float2 coord) {
    float depth = -distanceToGlass(coord);
    if (depth < -0.75) return half4(0.0);
    float coverage = smoothstep(-0.75, 0.75, depth);
    float baseAlpha = (0.065 + 0.10 * style.x) * coverage;
    half3 base = mix(half3(1.0), half3(0.72, 0.87, 0.98), style.y);
    float band = density * 8.0;
    if (depth >= band) return half4(base * baseAlpha, baseAlpha);
    float dx = distanceToGlass(coord + float2(0.7, 0.0)) + depth;
    float dy = distanceToGlass(coord + float2(0.0, 0.7)) + depth;
    float2 slope = float2(dx, dy);
    float2 normal = slope / max(length(slope), 0.0001);
    float bevel = 1.0 - smoothstep(0.0, band, depth);
    float lead = clamp(normal.x * style.z, 0.0, 1.0);
    float2 sampleAt = (origin + coord - normal * density * bevel * bevel * (9.0 + lead * 8.0)) * sampleScale;
    half3 color = backdrop.eval(sampleAt).rgb;
    float rim = (1.0 - smoothstep(0.0, density * 1.45, depth));
    float facing = max(0.0, dot(normal, float2(-0.55, -0.83)));
    float gleam = rim * clamp(0.35 + facing * 0.52 + lead * 0.25, 0.0, 1.0);
    color = mix(color, half3(0.98, 1.0, 1.0), gleam);
    float edgeAlpha = coverage * bevel * (0.26 + 0.35 * style.x + gleam * 0.20);
    float centerAlpha = baseAlpha * (1.0 - edgeAlpha);
    return half4(color * edgeAlpha + base * centerAlpha, edgeAlpha + centerAlpha);
}
"""
