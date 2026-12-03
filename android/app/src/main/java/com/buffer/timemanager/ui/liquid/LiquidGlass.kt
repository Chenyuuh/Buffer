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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.buffer.timemanager.ui.theme.LocalIsDarkTheme
import com.buffer.timemanager.ui.theme.glassEdge
import com.buffer.timemanager.ui.theme.glassFillBrush
import kotlinx.coroutines.launch

/**
 * 液态玻璃：按自己在窗口里的位置，去采样 [LiquidBackdropHost] 画的那张整屏背景。
 *
 * 关键差别（相比 5.0.6）：折射不是每块玻璃自己重画一小张渐变，而是所有人共用一张
 * 全屏贴图、按窗口坐标取样，所以拖动、滚动、页面切换时玻璃里的背景是「对得上」的。
 */
@Composable
fun LiquidGlass(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(28.dp),
    cornerRadius: Dp = 28.dp,
    tintAlpha: Float = 0.16f,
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

    val shader = remember(frame, size, cornerRadius) {
        if (frame == null || size == IntSize.Zero || Build.VERSION.SDK_INT < 33) null
        else runCatching {
            buildGlassShader(
                frame = frame,
                width = size.width.toFloat(),
                height = size.height.toFloat(),
                radiusPx = with(density) { cornerRadius.toPx() },
                bandPx = with(density) { 26.dp.toPx() },
                dark = dark,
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
            .background(glassFillBrush(0.22f, dark))
            .onSizeChanged { size = it }
            .onGloballyPositioned { origin = it.positionInWindow() }
            .drawBehind {
                val s = shader ?: return@drawBehind
                s.setFloatUniform("origin", origin.x, origin.y)
                drawRect(brush = ShaderBrush(s))
            }
            .glassEdge(shape, 1f)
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
        // 顶部薄高光：海报里那块玻璃的「上沿发亮」
        Box(
            Modifier
                .matchParentSize()
                .drawBehind {
                    drawRect(
                        Brush.verticalGradient(
                            0f to Color.White.copy(alpha = if (dark) 0.10f else 0.34f),
                            0.16f to Color.White.copy(alpha = 0f),
                            1f to Color.Transparent,
                        ),
                    )
                },
        )
        content()
    }
}

@RequiresApi(33)
private fun buildGlassShader(
    frame: LiquidBackdropFrame,
    width: Float,
    height: Float,
    radiusPx: Float,
    bandPx: Float,
    dark: Boolean,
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
    shader.setFloatUniform("rimStrength", if (dark) 0.16f else 0.42f)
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

float sdRound(float2 p, float2 b, float r) {
    float2 q = abs(p) - b + float2(r);
    return length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - r;
}

half4 main(float2 coord) {
    float2 sz = max(size, float2(1.0));
    float2 halfSz = sz * 0.5;
    float2 p = coord - halfSz;
    float d = sdRound(p, halfSz, radius);
    float inside = clamp(0.5 - d, 0.0, 1.0);

    // 0 = 深处，1 = 正贴边
    float edge = clamp(1.0 + d / band, 0.0, 1.0);
    float peel = pow(edge, 1.7);

    float e = 1.5;
    float dx = sdRound(p + float2(e, 0.0), halfSz, radius) - sdRound(p - float2(e, 0.0), halfSz, radius);
    float dy = sdRound(p + float2(0.0, e), halfSz, radius) - sdRound(p - float2(0.0, e), halfSz, radius);
    float2 n = normalize(float2(dx, dy) + float2(0.0001, 0.0001));

    float pull = 30.0 * peel + 4.0 * smoothstep(0.94, 1.0, edge);
    float2 dir = -n * pull;

    float2 uvScale = bitmapSize / max(screenSize, float2(1.0));
    float2 disp = dir * uvScale;
    float2 uv = (origin + coord) * uvScale;

    float3 refr;
    refr.r = backdrop.eval(uv + disp * 1.07).r;
    refr.g = backdrop.eval(uv + disp * 1.00).g;
    refr.b = backdrop.eval(uv + disp * 0.93).b;

    // 边缘稍微压暗、深处保持透亮，玻璃才有厚度
    refr *= mix(1.03, 0.90, peel);

    float3 veil = mix(float3(0.99, 0.98, 0.96), float3(0.10, 0.12, 0.13), dark);
    float veilA = mix(0.05, 0.26, 1.0 - edge);
    refr = mix(refr, veil, veilA);

    // 内缘阴影
    float inner = smoothstep(band, 0.0, -d - 1.0);
    refr *= 1.0 - 0.12 * inner;

    // 上沿镜面
    float gloss = smoothstep(0.5, 1.0, 1.0 - coord.y / sz.y) * 0.12;
    refr += gloss;

    // 一圈细高光，朝左上更亮
    float rimBand = smoothstep(2.4, 0.0, abs(d + 1.2));
    float light = clamp(dot(n, normalize(float2(-0.55, -0.85))) * 0.5 + 0.5, 0.0, 1.0);
    refr += rimBand * rimStrength * (0.30 + 0.70 * light);

    return half4(refr * inside, inside);
}
"""
