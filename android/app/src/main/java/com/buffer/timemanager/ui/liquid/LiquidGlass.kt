package com.buffer.timemanager.ui.liquid

import android.graphics.BitmapShader
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.buffer.timemanager.ui.theme.LocalIsDarkTheme
import com.buffer.timemanager.ui.theme.glassEdge
import kotlin.math.min
import kotlinx.coroutines.launch

/**
 * 玻璃的浓淡。设置里的滑块写它，弹窗、卡片、底栏一起跟着变。
 * 1 = 最厚，0 = 几乎全透。
 */
val LocalGlassOpacity = compositionLocalOf { 0.82f }

/**
 * 液态玻璃：按自己在窗口里的位置，去采样 [LiquidBackdropHost] 画的那张整屏背景。
 *
 * 5.1.0 的改动：
 * - 圆角半径按实测尺寸夹住，短胶囊不会再被 SDF 画成梭形；
 * - 折射更强，边缘带一点放大，RGB 分离做色散；
 * - 模糊用 13 个采样点（两层 3×3 + 四个远点），接近 iOS 的厚磨砂；
 * - 底色不再是一整块实心填充，只有很薄的一层「雾」，浓淡由 [LocalGlassOpacity] 控制。
 */
@Composable
fun LiquidGlass(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(28.dp),
    cornerRadius: Dp = 28.dp,
    tintAlpha: Float = 0.16f,
    /** 0 = 完全透明锐利，1 = 厚磨砂。iOS 那种「毛玻璃」取 0.8–1。 */
    frost: Float = 0.9f,
    elevation: Dp = 16.dp,
    pressable: Boolean = false,
    onClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val dark = LocalIsDarkTheme.current
    val frame = LocalLiquidBackdrop.current
    val density = LocalDensity.current
    val view = LocalView.current
    val configuration = LocalConfiguration.current
    val densityScale = LocalContext.current.resources.displayMetrics.density
    val glassOpacity = LocalGlassOpacity.current
    val screenWidth = view.width.takeIf { it > 0 }
        ?: (configuration.screenWidthDp * densityScale).toInt()
    val screenHeight = view.height.takeIf { it > 0 }
        ?: (configuration.screenHeightDp * densityScale).toInt()
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()

    var size by remember { mutableStateOf(IntSize.Zero) }
    var origin by remember { mutableStateOf(Offset.Zero) }

    val scale = remember { Animatable(1f) }
    LaunchedEffect(pressed) {
        if (pressed) {
            scale.animateTo(0.945f, spring(dampingRatio = 0.55f, stiffness = 780f))
        } else {
            scale.animateTo(1.035f, tween(90))
            scale.animateTo(1f, spring(dampingRatio = 0.26f, stiffness = 380f))
        }
    }

    val shader = remember(frame, size, cornerRadius, dark, frost, glassOpacity) {
        if (frame == null || size == IntSize.Zero || Build.VERSION.SDK_INT < 33) null
        else runCatching {
            // 短胶囊的圆角不能超过短边的一半，否则 SDF 会把四角吃掉、变成梭形。
            val requested = with(density) { cornerRadius.toPx() }
            val clamped = min(requested, min(size.width, size.height) * 0.5f)
            buildGlassShader(
                frame = frame,
                width = size.width.toFloat(),
                height = size.height.toFloat(),
                radiusPx = clamped,
                bandPx = with(density) { 26.dp.toPx() },
                dark = dark,
                frost = frost,
                opacity = glassOpacity,
                screenW = screenWidth.toFloat(),
                screenH = screenHeight.toFloat(),
            )
        }.getOrNull()
    }

    Box(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale.value
                scaleY = scale.value
            }
            .shadow(elevation, shape, clip = false)
            .clip(shape)
            .onSizeChanged { size = it }
            .onGloballyPositioned { origin = it.positionInWindow() }
            .drawBehind {
                val s = shader
                if (s != null) {
                    s.setFloatUniform("origin", origin.x, origin.y)
                    drawRect(brush = ShaderBrush(s))
                } else {
                    // 没有着色器（低版本 / 背景还没准备好）时只留一层很薄的雾，
                    // 不要退回实心白块，否则又变成「透不出背景」。
                    drawRect(
                        Brush.verticalGradient(
                            listOf(
                                Color.White.copy(alpha = if (dark) 0.04f else 0.10f),
                                Color.White.copy(alpha = if (dark) 0.02f else 0.04f),
                            )
                        )
                    )
                }
            }
            .glassEdge(shape, 0.9f)
            .then(
                if (pressable || onClick != null) {
                    Modifier.clickable(
                        interactionSource = source,
                        indication = null,
                        onClick = { onClick?.invoke() },
                    )
                } else {
                    Modifier
                },
            ),
    ) {
        // 上沿那一道光：只在顶部 12% 内，且随透明度一起收。
        Box(
            Modifier
                .matchParentSize()
                .drawBehind {
                    val top = (if (dark) 0.08f else 0.20f) * glassOpacity
                    drawRect(
                        Brush.verticalGradient(
                            0f to Color.White.copy(alpha = top),
                            0.12f to Color.White.copy(alpha = top * 0.25f),
                            0.2f to Color.Transparent,
                        ),
                    )
                },
        )
        content()
    }
}

/**
 * 面：iOS 那种半透明磨砂玻璃。用它替换实心卡片，不动里面任何排版。
 */
@Composable
fun FrostedPanel(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(24.dp),
    cornerRadius: Dp = 24.dp,
    tintAlpha: Float = 0.16f,
    frost: Float = 0.92f,
    elevation: Dp = 14.dp,
    onClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    LiquidGlass(
        modifier = modifier,
        shape = shape,
        cornerRadius = cornerRadius,
        tintAlpha = tintAlpha,
        frost = frost,
        elevation = elevation,
        pressable = onClick != null,
        onClick = onClick,
        content = content,
    )
}

@RequiresApi(33)
private fun buildGlassShader(
    frame: LiquidBackdropFrame,
    width: Float,
    height: Float,
    radiusPx: Float,
    bandPx: Float,
    dark: Boolean,
    frost: Float,
    opacity: Float,
    screenW: Float,
    screenH: Float,
): RuntimeShader {
    val shader = RuntimeShader(GLASS_AGSL)
    shader.setFloatUniform("size", width, height)
    shader.setFloatUniform("bitmapSize", frame.width.toFloat(), frame.height.toFloat())
    shader.setFloatUniform("screenSize", screenW, screenH)
    shader.setFloatUniform("radius", radiusPx)
    shader.setFloatUniform("band", bandPx.coerceAtLeast(1f))
    shader.setFloatUniform("dark", if (dark) 1f else 0f)
    shader.setFloatUniform("rimStrength", if (dark) 0.12f else 0.22f)
    shader.setFloatUniform("frost", frost.coerceIn(0f, 1f))
    shader.setFloatUniform("veil", (if (dark) 0.30f else 0.18f) * opacity.coerceIn(0f, 1f))
    shader.setFloatUniform("saturation", 1.40f)
    shader.setFloatUniform("opacity", opacity.coerceIn(0f, 1f))
    val bitmap = frame.image.asAndroidBitmap()
    shader.setInputShader("backdrop", BitmapShader(bitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP))
    return shader
}

private const val GLASS_AGSL = """
uniform shader backdrop;
uniform float2 size;
uniform float2 origin;
uniform float2 bitmapSize;
uniform float2 screenSize;
uniform float radius;
uniform float band;
uniform float dark;
uniform float rimStrength;
uniform float frost;
uniform float veil;
uniform float saturation;
uniform float opacity;

float sdRound(float2 p, float2 b, float r) {
    float2 q = abs(p) - b + float2(r);
    return length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - r;
}

float hash(float2 p) {
    return fract(sin(dot(p, float2(127.1, 311.7))) * 43758.5453);
}

half4 main(float2 coord) {
    float2 sz = max(size, float2(1.0));
    float2 halfSz = sz * 0.5;
    float2 p = coord - halfSz;
    float d = sdRound(p, halfSz, radius);
    float inside = clamp(0.5 - d, 0.0, 1.0);

    // 0 = 深处，1 = 正贴边
    float edge = clamp(1.0 + d / max(band, 1.0), 0.0, 1.0);
    float peel = pow(edge, 1.45);

    float e = 1.6;
    float dx = sdRound(p + float2(e, 0.0), halfSz, radius) - sdRound(p - float2(e, 0.0), halfSz, radius);
    float dy = sdRound(p + float2(0.0, e), halfSz, radius) - sdRound(p - float2(0.0, e), halfSz, radius);
    float2 n = normalize(float2(dx, dy) + float2(0.0001, 0.0001));

    float2 uvScale = bitmapSize / max(screenSize, float2(1.0));
    float2 uv = (origin + coord) * uvScale;
    float2 centerUv = (origin + halfSz) * uvScale;

    // 边缘把背后的画面「吸」进来一点，并轻微放大；这是液态玻璃最像水的地方。
    float pull = 24.0 * peel + 3.0 * smoothstep(0.96, 1.0, edge);
    uv += (-n * pull) * uvScale;
    uv += (uv - centerUv) * (0.030 * peel);

    // 13 tap：两层 3×3（外层间距更大）+ 四个远点，合成一块很厚的磨砂。
    float3 sum = float3(0.0);
    float wsum = 0.0;
    float innerStep = mix(0.8, 1.9, frost);
    float outerStep = mix(2.0, 4.2, frost);
    for (int i = -1; i <= 1; i++) {
        for (int j = -1; j <= 1; j++) {
            float w = (i == 0 && j == 0) ? 3.0 : 1.0;
            sum += backdrop.eval(uv + float2(float(i), float(j)) * innerStep).rgb * w;
            wsum += w;
        }
    }
    float2 far4[4] = float2[4](
        float2(1.0, 1.0), float2(-1.0, 1.0),
        float2(1.0, -1.0), float2(-1.0, -1.0)
    );
    for (int k = 0; k < 4; k++) {
        sum += backdrop.eval(uv + far4[k] * outerStep).rgb * 0.9;
        wsum += 0.9;
    }
    float3 refr = sum / wsum;

    // 饱和度：玻璃后面的颜色应该更浓，而不是糊成灰。
    float luma = dot(refr, float3(0.299, 0.587, 0.114));
    refr = mix(float3(luma), refr, saturation);

    // 环境色：取玻璃中心背后的颜色，往雾里混一点，玻璃会「吃」周围的色。
    float3 env = backdrop.eval(centerUv).rgb;
    env = mix(float3(luma), env, 1.25);

    float3 veilColor = mix(float3(0.99, 0.98, 0.96), float3(0.10, 0.13, 0.14), dark);
    veilColor = mix(veilColor, env, 0.22);
    float veilA = veil * mix(1.0, 0.42, peel);
    refr = mix(refr, veilColor, clamp(veilA, 0.0, 0.85));

    // 内缘：一圈很轻的暗，让玻璃有厚度
    float inner = smoothstep(0.0, band * 0.9, -d);
    refr *= 1.0 - 0.10 * inner * (1.0 - peel);

    // 上沿的镜面高光，稍微斜一点，别像一条直尺
    float streak = smoothstep(0.55, 1.0, 1.0 - length((coord - float2(sz.x * 0.30, sz.y * 0.06)) / float2(sz.x * 0.62, sz.y * 0.30)));
    refr += streak * (0.10 + 0.10 * opacity);

    // 朝左上的光：rim 一圈，亮部集中在上左
    float light = clamp(dot(n, normalize(float2(-0.55, -0.85))) * 0.5 + 0.5, 0.0, 1.0);
    float rimBand = smoothstep(2.2, 0.0, abs(d + 1.1));
    refr += rimBand * rimStrength * (0.30 + 0.70 * light);

    // 极细的噪点，压住渐变色带
    refr += (hash(coord) - 0.5) * 0.010;

    return half4(refr * inside, inside);
}
"""
