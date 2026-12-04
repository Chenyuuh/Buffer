package com.buffer.timemanager.ui.theme

import android.os.SystemClock
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.dp
import com.buffer.timemanager.ui.theme.LocalUIStyle
import com.buffer.timemanager.ui.theme.UIStyle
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
 * 所有数值每帧从当前 spec 读取，不做任何尺寸相关的缓存；整个画面画在 1.24 倍 overscan 内，
 * 边缘不会露白（3.9.7「右侧一刀切」的防线）。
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

private class Star(val x: Float, val y: Float, val periodMs: Float, val phase: Float)

/** 当前背景的一档近似：给液态玻璃做折射采样用（只取渐变 + 晕染，不重画星点/涟漪）。 */
class SkyWash(val color: Color, val cx: Float, val cy: Float, val radius: Float)

class SkyTone(
    val top: Color,
    val bottom: Color,
    val washes: List<SkyWash>,
    val dark: Boolean,
)

val LocalSkyTone = compositionLocalOf<SkyTone?> { null }

/**
 * 当前背景色板。PaintBackdrop 与页面内容是兄弟节点，CompositionLocal 传不过去，
 * 所以用进程内的一份快照状态：玻璃节点读它来重画一块近似的背景做折射。
 */
object SkyToneHolder {
    var current by androidx.compose.runtime.mutableStateOf<SkyTone?>(null)
}

@Composable
fun PaintBackdrop(
    modifier: Modifier = Modifier,
    dark: Boolean = LocalIsDarkTheme.current,
    taps: WaterTaps? = null,
    /** 弹层打开时冻结时钟：只保留最后一帧，模糊只需算一次。 */
    paused: Boolean = false,
) {
    val hour by produceState(initialValue = currentHourFloat()) {
        while (true) {
            value = currentHourFloat()
            delay(60_000L)
        }
    }
    val spec = remember(hour, dark) { specAt(hour, dark) }
    // 液态玻璃要把背景颜色透出来，所以这一模式下统一提饱和度。
    val liquid = LocalUIStyle.current == UIStyle.LIQUID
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
    val tapList = taps?.points
    val bandYs = remember { floatArrayOf(0.22f, 0.38f, 0.54f, 0.70f, 0.84f) }
    val sky = remember(spec, dark, liquid) {
        fun tint(color: Color) = if (liquid) vivid(color) else color
        SkyTone(
            top = veil(tint(spec.top), dark),
            bottom = veil(tint(spec.bottom), dark),
            washes = List(spec.washCount) { i ->
                SkyWash(tint(spec.washColor[i]), spec.washCenterX[i], spec.washCenterY[i], spec.washRadius[i])
            },
            dark = dark,
        )
    }
    androidx.compose.runtime.SideEffect { SkyToneHolder.current = sky }

    Box(modifier.fillMaxSize().drawBehind {
        val t = clock.longValue.toFloat()
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@drawBehind
        val ox = w * 0.12f
        val oy = h * 0.12f

        clipRect(-ox, -oy, w + ox, h + oy) {
            // 1) 底色：竖向渐变（veil 并进两端）。液态模式用提饱和后的色，玻璃后面才透得出颜色。
            val drawTop = if (liquid) vivid(spec.top) else spec.top
            val drawBottom = if (liquid) vivid(spec.bottom) else spec.bottom
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(veil(drawTop, dark), veil(drawBottom, dark)),
                    startY = -oy,
                    endY = h + oy,
                ),
                topLeft = Offset(-ox, -oy),
                size = Size(w + ox * 2f, h + oy * 2f),
            )

            // 2) 晕染：按槽位 id 取几何，5 段羽化，alpha 为 0 的槽位不画（跨时段的渐显）。
            for (index in 0 until spec.washCount) {
                val alpha = spec.washAlpha[index]
                if (alpha <= 0.002f) continue
                val color = if (liquid) vivid(spec.washColor[index]) else spec.washColor[index]
                val cx = w * spec.washCenterX[index]
                val cy = h * spec.washCenterY[index]
                val radius = w * spec.washRadius[index]
                drawCircle(
                    brush = Brush.radialGradient(
                        0.00f to color.copy(alpha = alpha),
                        0.85f to color.copy(alpha = alpha * 0.72f),
                        0.60f to color.copy(alpha = alpha * 0.38f),
                        0.30f to color.copy(alpha = alpha * 0.14f),
                        1.00f to Color.Transparent,
                        center = Offset(cx, cy),
                        radius = radius,
                    ),
                    radius = radius,
                    center = Offset(cx, cy),
                )
            }

            // 3) 雾带：柔边横条，午后 18° 倾斜。
            if (spec.bandCount > 0 && spec.bandAlpha > 0.002f) {
                for (index in 0 until spec.bandCount.coerceAtMost(bandYs.size)) {
                    val cy = h * bandYs[index]
                    val half = h * spec.bandWidth * 0.5f
                    rotate(spec.bandAngle, pivot = Offset(w / 2f, cy)) {
                        drawRect(
                            brush = Brush.verticalGradient(
                                colors = listOf(
                                    Color.Transparent,
                                    Color.White.copy(alpha = spec.bandAlpha),
                                    Color.Transparent,
                                ),
                                startY = cy - half,
                                endY = cy + half,
                            ),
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
                for (index in 0 until 2) {
                    val drift = sin(t / (28_000f + index * 9_000f) * TWO_PI)
                    val y0 = h * (0.30f + index * 0.28f)
                    val path = Path().apply {
                        moveTo(-ox, y0)
                        cubicTo(
                            w * 0.28f, y0 + h * 0.05f * drift,
                            w * 0.62f, y0 - h * 0.05f * drift,
                            w + ox, y0 + h * 0.02f,
                        )
                    }
                    drawPath(path, color = veinColor, style = Stroke(width = 2.dp.toPx()))
                }
            }

            // 5) 涟漪：源、间隔、alpha 全部由 spec 驱动；每源两圈在飞。
            if (spec.rippleSources > 0 && spec.rippleAlpha > 0.002f) {
                val life = (spec.rippleInterval * 1_650f).coerceIn(4_000f, 12_000f)
                val interval = spec.rippleInterval * 1_000f
                val ringColor = rippleTint(spec, dark)
                for (source in 0 until spec.rippleSources.coerceAtMost(RippleSources.size)) {
                    val anchor = RippleSources[source]
                    for (k in 0..1) {
                        val born = source * 1_700f + k * interval
                        val age = ((t - born) % life + life) % life
                        val p = age / life
                        if (p <= 0f || p >= 1f) continue
                        drawCircle(
                            color = ringColor.copy(alpha = spec.rippleAlpha * (1f - p)),
                            radius = w * 1.05f * p,
                            center = Offset(w * anchor.x, h * anchor.y),
                            style = Stroke(width = lerpStroke(2.0f.dp.toPx(), 0.8f.dp.toPx(), p)),
                        )
                    }
                }
            }

            // 6) 星点：位置固定、亮度按 4–9s 周期闪烁；按亮度分 3 桶，各一次 drawPoints。
            if (spec.starCount > 0 && spec.starAlpha > 0.002f) {
                val buckets = Array(3) { ArrayList<Offset>() }
                for (index in 0 until spec.starCount.coerceAtMost(stars.size)) {
                    val star = stars[index]
                    val twinkle = (sin(t / star.periodMs * TWO_PI + star.phase) + 1f) * 0.5f
                    buckets[(twinkle * 2.999f).toInt().coerceIn(0, 2)].add(
                        Offset(star.x * w, star.y * h),
                    )
                }
                for (bucket in 0 until 3) {
                    if (buckets[bucket].isEmpty()) continue
                    drawPoints(
                        points = buckets[bucket],
                        pointMode = PointMode.Points,
                        color = Color.White.copy(
                            alpha = spec.starAlpha * (0.5f + 0.25f * bucket),
                        ),
                        strokeWidth = 1.4.dp.toPx(),
                        cap = StrokeCap.Round,
                    )
                }
            }

            // 7) 点击水纹。
            tapList?.forEach { tap ->
                val age = t - tap.timeMs
                if (age < 0f || age > 1_200f) return@forEach
                val p = age / 1_200f
                drawCircle(
                    color = rippleTint(spec, dark).copy(alpha = 0.12f * (1f - p)),
                    radius = w * 0.6f * p,
                    center = Offset(tap.x, tap.y),
                    style = Stroke(width = lerpStroke(2.4f.dp.toPx(), 0.9f.dp.toPx(), p)),
                )
            }
        }
    })
}

private val RippleSources = listOf(
    Offset(0.28f, 0.34f),
    Offset(0.74f, 0.58f),
    Offset(0.50f, 0.82f),
)

private fun rippleTint(spec: PaintSpec, dark: Boolean): Color =
    if (dark) {
        lerp(spec.washColor[0].takeIf { spec.washCount > 0 } ?: Color.White, Color.White, 0.18f)
    } else {
        lerp(spec.washColor[0].takeIf { spec.washCount > 0 } ?: Color.White, Color.White, 0.35f)
    }

/**
 * 液态玻璃模式下的背景提鲜：只动饱和度，色相与明度基本保持，避免变成荧光色。
 */
private fun vivid(color: Color): Color {
    val hsv = FloatArray(3)
    android.graphics.Color.colorToHSV(color.toArgb(), hsv)
    // 液态模式的壁纸要「透得出来」：饱和度拉满，再把亮度提一点，
    // 否则玻璃后面是一层灰，怎么调玻璃都显脏。
    hsv[1] = (hsv[1] * 2.05f).coerceAtMost(1f)
    hsv[2] = (hsv[2] * 1.12f).coerceAtMost(1f)
    return Color(android.graphics.Color.HSVToColor(hsv))
}

private fun veil(color: Color, dark: Boolean): Color =
    if (dark) lerp(color, Color.Black, 0.08f) else lerp(color, Color.White, 0.03f)

private fun lerpStroke(a: Float, b: Float, p: Float): Float = a + (b - a) * p

private const val TWO_PI = (2.0 * PI).toFloat()

private fun currentHourFloat(): Float {
    val now = java.util.Calendar.getInstance()
    return now.get(java.util.Calendar.HOUR_OF_DAY) + now.get(java.util.Calendar.MINUTE) / 60f
}
