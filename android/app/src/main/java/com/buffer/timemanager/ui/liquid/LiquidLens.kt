package com.buffer.timemanager.ui.liquid

import android.graphics.BitmapShader
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import android.util.Log
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.dp
import com.buffer.timemanager.ui.theme.Effects
import kotlin.math.min

/**
 * 真·透镜折射：拿整屏壁纸做底，按圆角矩形的 SDF 在边缘把采样点往外推，
 * 再叠一点色散、内缘压暗和朝向光。参考 Kyant0/AndroidLiquidGlass（Apache-2.0）
 * 的 RoundedRectRefractionWithDispersion 思路，按我们的壁纸纹理简化成单张位图。
 */
internal class LiquidLens(
    val shader: RuntimeShader,
    val brush: ShaderBrush,
)

@Composable
internal fun rememberLiquidLens(): LiquidLens? {
    val frame = LocalLiquidBackdrop.current
    return remember(frame) {
        if (frame == null || Build.VERSION.SDK_INT < 33 || !Effects.glassBlurEnabled) {
            null
        } else {
            runCatching {
                val shader = RuntimeShader(LENS_AGSL)
                shader.setInputShader(
                    "backdrop",
                    BitmapShader(frame.image.asAndroidBitmap(), Shader.TileMode.CLAMP, Shader.TileMode.CLAMP),
                )
                shader.setFloatUniform(
                    "sampleScale",
                    frame.image.width.toFloat() / frame.screenSize.width,
                    frame.image.height.toFloat() / frame.screenSize.height,
                )
                LiquidLens(shader, ShaderBrush(shader))
            }.onFailure { Log.w("BufferGlass", "Lens unavailable", it) }.getOrNull()
        }
    }
}

internal fun DrawScope.drawLiquidLens(
    lens: LiquidLens,
    origin: Offset,
    shape: Shape,
    tint: Color,
    tintAlpha: Float,
    edgeLight: Float,
    dark: Boolean,
) {
    val w = size.width
    val h = size.height
    if (w < 2f || h < 2f) return
    val radii = shape.radiiPx(size, this) ?: return
    val short = min(w, h)
    val refraction = min(26.dp.toPx(), short * 0.42f)
    val shader = lens.shader

    shader.setFloatUniform("origin", origin.x, origin.y)
    shader.setFloatUniform("size", w, h)
    shader.setFloatUniform("radii", radii[0], radii[1], radii[2], radii[3])
    shader.setFloatUniform("refractionHeight", refraction)
    shader.setFloatUniform("refractionAmount", refraction * 0.62f)
    shader.setFloatUniform("dispersion", if (short > 90.dp.toPx()) 0.75f else 0.45f)
    shader.setFloatUniform("tint", tint.red, tint.green, tint.blue)
    shader.setFloatUniform("tintAlpha", tintAlpha)
    shader.setFloatUniform("edgeLight", edgeLight * if (dark) 0.62f else 0.92f)
    shader.setFloatUniform("dark", if (dark) 1f else 0f)
    drawRect(lens.brush)
}

/** 圆角半径（px，TL/TR/BR/BL）；不认识的 Shape 返回 null，走旧材质。 */
private fun Shape.radiiPx(size: Size, density: androidx.compose.ui.unit.Density): FloatArray? {
    val maxRadius = size.minDimension / 2f
    return when (this) {
        CircleShape -> FloatArray(4) { maxRadius }
        is RoundedCornerShape -> {
            val s = this
            floatArrayOf(
                s.topStart.toPx(size, density).coerceIn(0f, maxRadius),
                s.topEnd.toPx(size, density).coerceIn(0f, maxRadius),
                s.bottomEnd.toPx(size, density).coerceIn(0f, maxRadius),
                s.bottomStart.toPx(size, density).coerceIn(0f, maxRadius),
            )
        }
        else -> null
    }
}

private const val LENS_AGSL = """
uniform shader backdrop;
uniform float2 origin;
uniform float2 sampleScale;
uniform float2 size;
uniform float4 radii;
uniform float refractionHeight;
uniform float refractionAmount;
uniform float dispersion;
uniform half3 tint;
uniform float tintAlpha;
uniform float edgeLight;
uniform float dark;

float radiusAt(float2 p, float4 r) {
    if (p.x >= 0.0) {
        if (p.y <= 0.0) return r.y;
        return r.z;
    }
    if (p.y <= 0.0) return r.x;
    return r.w;
}

float sdRoundRect(float2 p, float2 halfSize, float radius) {
    float2 q = abs(p) - (halfSize - float2(radius));
    return length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - radius;
}

float2 gradRoundRect(float2 p, float2 halfSize, float radius) {
    float2 q = abs(p) - (halfSize - float2(radius));
    if (q.x >= 0.0 || q.y >= 0.0) return sign(p) * normalize(max(q, float2(0.0001)));
    float gx = step(q.y, q.x);
    return sign(p) * float2(gx, 1.0 - gx);
}

float circleMap(float x) { return 1.0 - sqrt(max(0.0, 1.0 - x * x)); }

half4 main(float2 coord) {
    float2 halfSize = size * 0.5;
    float2 p = coord - halfSize;
    float radius = radiusAt(p, radii);
    float sd = sdRoundRect(p, halfSize, radius);
    float inside = smoothstep(-0.9, 0.9, -sd);
    if (inside <= 0.001) return half4(0.0);

    float depth = max(-sd, 0.0);
    float2 grad = gradRoundRect(p, halfSize, min(radius * 1.4, min(halfSize.x, halfSize.y)));
    grad = grad / max(length(grad), 0.0001);

    // 越靠边，往外推得越多：像一块有厚度的圆角玻璃压住壁纸。
    float t = clamp(1.0 - depth / max(refractionHeight, 0.001), 0.0, 1.0);
    float push = circleMap(t) * refractionAmount;
    float2 sampleAt = origin + coord - grad * push;

    half3 color = backdrop.eval(sampleAt * sampleScale).rgb;

    // 只在边缘一圈分红/蓝抽样，做出很轻的色散。
    if (dispersion > 0.001 && depth < refractionHeight * 1.15) {
        float k = dispersion * (1.0 - depth / max(refractionHeight, 0.001));
        half3 red = backdrop.eval((sampleAt + grad * push * 0.45) * sampleScale).rgb;
        half3 blue = backdrop.eval((sampleAt - grad * push * 0.45) * sampleScale).rgb;
        color = half3(mix(color.r, red.r, k), color.g, mix(color.b, blue.b, k));
    }

    // 朝向光：左上为光来的方向，边缘越薄越亮；底部再压一点内阴影。
    float rim = 1.0 - smoothstep(0.0, max(refractionHeight * 0.55, 2.0), depth);
    float facing = clamp(dot(grad, float2(-0.55, -0.83)), 0.0, 1.0);
    float gleam = rim * (0.12 + 0.62 * facing) * edgeLight;
    color = mix(color, half3(0.98, 1.0, 1.0), clamp(gleam, 0.0, 0.72));
    float floorShade = rim * clamp(-grad.y, 0.0, 1.0) * (0.10 + 0.10 * dark);
    color = color * (1.0 - floorShade);

    half3 veiled = mix(color, tint, clamp(tintAlpha, 0.0, 0.92));
    return half4(veiled, inside);
}
"""
