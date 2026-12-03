package com.buffer.timemanager.ui.tour

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.buffer.timemanager.ui.components.PillButton
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * 一步引导：anchor 是控件在 [TourAnchors] 里登记的名字。
 * tab 不为空时，走到这一步会先切到对应页面，等界面停稳再画高亮。
 */
data class TourStep(
    val anchor: String,
    val title: String,
    val body: String,
    val tab: String? = null,
)

/**
 * 高亮位置登记表。挂 [tourAnchor] 的控件在布局完成后把自己的 root 坐标写进来，
 * 遮罩层只认坐标，不关心控件长什么样。
 */
object TourAnchors {
    val bounds = mutableStateMapOf<String, Rect>()

    fun update(id: String, rect: Rect) {
        if (rect.width > 1f && rect.height > 1f) bounds[id] = rect
    }
}

fun Modifier.tourAnchor(id: String): Modifier = onGloballyPositioned { coordinates ->
    TourAnchors.update(id, coordinates.boundsInRoot())
}

/**
 * 聚光式新手引导：整屏压暗，把当前控件的位置挖空、描一圈，再把气泡挂到它旁边。
 *
 * 几条刻意的取舍：
 *  - 压暗层自己吃掉所有触摸，避免用户在看引导时误触到下面的按钮；
 *  - 气泡不是永远居中：目标在屏幕哪一侧，气泡就靠哪一侧，箭头因此是斜的，不呆板；
 *  - 箭头从气泡边缘的「最近点」连到高亮块的「最近点」，走一段很浅的弧线，末端才画箭头；
 *  - 入场用弹簧，高亮圈呼吸，但都克制在 200ms 级别，不抢内容。
 */
@Composable
fun TourOverlay(
    visible: Boolean,
    steps: List<TourStep>,
    index: Int,
    onNext: () -> Unit,
    onSkip: () -> Unit,
) {
    if (!visible) return
    val step = steps.getOrNull(index) ?: return

    val anchor = TourAnchors.bounds[step.anchor]
    var rootOrigin by remember { mutableStateOf(Offset.Zero) }
    var bubbleSize by remember { mutableStateOf(IntSize.Zero) }

    val dark = isSystemInDarkTheme()
    val onSurface = MaterialTheme.colorScheme.onSurface
    val primary = MaterialTheme.colorScheme.primary

    // 登记的是窗口坐标，画布起点可能不是 (0,0)，减一次偏移
    val hole = anchor?.translate(-rootOrigin.x, -rootOrigin.y)

    // 每步重新入场：弹簧从 0.92 倍弹到 1，位置用同一个进度做淡入
    val appear = remember(index) { Animatable(0f) }
    LaunchedEffect(index) {
        appear.snapTo(0f)
        appear.animateTo(1f, spring(dampingRatio = 0.74f, stiffness = 460f))
    }

    // 高亮圈缓慢呼吸，像对焦，不像闪烁
    val breathe by rememberInfiniteTransition(label = "tourBreathe").animateFloat(
        initialValue = 0.10f,
        targetValue = 0.24f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1500),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "tourBreatheAlpha",
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onGloballyPositioned { rootOrigin = it.positionInRoot() },
    ) {
        // 挡住下面所有点击；气泡在它之后绘制，仍然能点
        TouchBlocker()

        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val density = androidx.compose.ui.platform.LocalDensity.current
            val screenW = constraints.maxWidth.toFloat()
            val screenH = constraints.maxHeight.toFloat()
            val margin = with(density) { 18.dp.toPx() }
            val gap = with(density) { 20.dp.toPx() }
            val bubbleW = min(with(density) { 316.dp.toPx() }, screenW - margin * 2)
            val bubbleH = if (bubbleSize.height > 0) bubbleSize.height.toFloat()
            else with(density) { 196.dp.toPx() }
            val corner = if (hole == null) 0f
            else min(hole.height / 2f, with(density) { 28.dp.toPx() })

            // 压暗 + 挖洞。必须 Offscreen 合成，否则 Clear 会把底下整层一起擦掉。
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen },
            ) {
                drawRect(Color.Black.copy(alpha = 0.68f))
                val h = hole
                if (h != null) {
                    drawRoundRect(
                        color = Color.Black,
                        topLeft = Offset(h.left, h.top),
                        size = Size(h.width, h.height),
                        cornerRadius = CornerRadius(corner),
                        blendMode = BlendMode.Clear,
                    )
                }
            }

            // 高亮圈：一圈呼吸的白线 + 一圈更淡的外晕，像镜头对焦
            Canvas(modifier = Modifier.fillMaxSize()) {
                val h = hole ?: return@Canvas
                drawRoundRect(
                    color = Color.White.copy(alpha = breathe),
                    topLeft = Offset(h.left - 7.dp.toPx(), h.top - 7.dp.toPx()),
                    size = Size(h.width + 14.dp.toPx(), h.height + 14.dp.toPx()),
                    cornerRadius = CornerRadius(corner + 7.dp.toPx()),
                    style = Stroke(width = 6.dp.toPx()),
                )
                drawRoundRect(
                    color = Color.White.copy(alpha = 0.9f),
                    topLeft = Offset(h.left, h.top),
                    size = Size(h.width, h.height),
                    cornerRadius = CornerRadius(corner),
                    style = Stroke(width = 1.4.dp.toPx()),
                )
            }

            // 气泡位置：先决定上下，再决定左右。目标偏屏幕哪一侧，气泡就靠哪一侧，
            // 这样箭头是斜的，接近人手指过去的样子，而不是永远戳在正上方。
            var below = true
            var bx = (screenW - bubbleW) / 2f
            var by = (screenH - bubbleH) / 2f
            val h = hole
            if (h != null) {
                below = h.center.y < screenH * 0.54f
                by = if (below) h.bottom + gap else h.top - gap - bubbleH
                if (by + bubbleH > screenH - margin) {
                    below = false
                    by = h.top - gap - bubbleH
                }
                if (by < margin) {
                    below = true
                    by = h.bottom + gap
                }
                bx = when {
                    h.center.x < screenW * 0.32f -> margin
                    h.center.x > screenW * 0.68f -> screenW - bubbleW - margin
                    else -> (h.center.x - bubbleW / 2f)
                        .coerceIn(margin, screenW - bubbleW - margin)
                }
            }

            // 箭头：气泡边缘最近点 → 高亮块边缘最近点，走一段很浅的弧线
            val inset = with(density) { 14.dp.toPx() }
            val insetSmall = with(density) { 10.dp.toPx() }
            val start = Offset(
                x = (bx + bubbleW / 2f).let { x ->
                    if (h == null) x
                    else x.coerceIn(h.left + inset, h.right - inset)
                },
                y = if (below) by else by + bubbleH,
            )
            val end = if (h == null) null else Offset(
                x = start.x.coerceIn(h.left + insetSmall, h.right - insetSmall),
                y = if (below) h.top else h.bottom,
            )

            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = appear.value },
            ) {
                val target = end ?: return@Canvas
                val tail = 6.dp.toPx()
                val dirY = if (below) -1f else 1f
                val from = Offset(start.x, start.y + dirY * -tail * 0f)
                val to = Offset(target.x, target.y + dirY * tail)
                val dx = to.x - from.x
                val dy = to.y - from.y
                val len = sqrt(dx * dx + dy * dy).coerceAtLeast(1f)
                // 弧线往旁边拱一点：垂直平分线方向挑一边，幅度随长度变化
                val bow = (len * 0.12f).coerceIn(6.dp.toPx(), 22.dp.toPx())
                val nx = -dy / len
                val ny = dx / len
                val control = Offset(
                    from.x + dx / 2f + nx * bow,
                    from.y + dy / 2f + ny * bow,
                )
                val path = Path().apply {
                    moveTo(from.x, from.y)
                    quadraticTo(control.x, control.y, to.x, to.y)
                }
                drawPath(
                    path = path,
                    color = Color.White.copy(alpha = 0.46f),
                    style = Stroke(width = 1.5.dp.toPx()),
                )
                // 起点留一颗小点，像句号，视觉上不至于突兀地断在气泡边上
                drawCircle(
                    color = Color.White.copy(alpha = 0.55f),
                    radius = 2.2.dp.toPx(),
                    center = from,
                )
                // 箭头朝向弧线末端切线
                val tx = to.x - control.x
                val ty = to.y - control.y
                val tlen = sqrt(tx * tx + ty * ty).coerceAtLeast(1f)
                val ux = tx / tlen
                val uy = ty / tlen
                val head = 10.dp.toPx()
                val wing = 5.dp.toPx()
                val headPath = Path().apply {
                    moveTo(to.x, to.y)
                    lineTo(to.x - ux * head - uy * wing, to.y - uy * head + ux * wing)
                    lineTo(to.x - ux * head + uy * wing, to.y - uy * head - ux * wing)
                    close()
                }
                drawPath(headPath, Color.White.copy(alpha = 0.92f))
            }

            Column(
                modifier = Modifier
                    .offset { IntOffset(bx.roundToInt(), by.roundToInt()) }
                    .width(316.dp)
                    .onGloballyPositioned { bubbleSize = it.size }
                    .graphicsLayer {
                        val t = appear.value
                        alpha = t
                        scaleX = 0.94f + 0.06f * t
                        scaleY = 0.94f + 0.06f * t
                        transformOrigin = TransformOrigin(0.5f, if (below) 0f else 1f)
                    }
                    .shadow(
                        elevation = 20.dp,
                        shape = RoundedCornerShape(24.dp),
                        ambientColor = Color.Black.copy(alpha = 0.22f),
                        spotColor = Color.Black.copy(alpha = 0.22f),
                    )
                    .clip(RoundedCornerShape(24.dp))
                    .background(
                        if (dark) {
                            Brush.verticalGradient(
                                listOf(Color(0xFF2B3339), Color(0xFF20272B)),
                            )
                        } else {
                            Brush.verticalGradient(
                                listOf(Color(0xFFFFFDFA), Color(0xFFF5F1EA)),
                            )
                        },
                    )
                    .border(
                        width = 1.dp,
                        color = onSurface.copy(alpha = 0.09f),
                        shape = RoundedCornerShape(24.dp),
                    )
                    .padding(start = 20.dp, end = 14.dp, top = 12.dp, bottom = 14.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    // 步骤圆点：当前这一步是一段小横条，其余是点，比「1 / 7」更像进度
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        repeat(steps.size) { i ->
                            Box(
                                modifier = Modifier
                                    .height(4.dp)
                                    .width(if (i == index) 16.dp else 4.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (i == index) primary
                                        else onSurface.copy(alpha = 0.16f),
                                    ),
                            )
                        }
                    }
                    Spacer(Modifier.weight(1f))
                    com.buffer.timemanager.ui.components.LiquidTextButton(
                        text = "跳过",
                        onClick = onSkip,
                        accent = onSurface.copy(alpha = 0.62f),
                        height = 30.dp,
                        fontSize = 12.sp,
                        horizontalPadding = 12.dp,
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = step.title,
                    fontSize = 21.sp,
                    lineHeight = 27.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.2.sp,
                    color = onSurface,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = step.body,
                    fontSize = 14.sp,
                    lineHeight = 21.sp,
                    color = onSurface.copy(alpha = 0.7f),
                )
                Spacer(Modifier.height(14.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    PillButton(
                        text = if (index == steps.size - 1) "开始使用" else "下一步",
                        onClick = onNext,
                        accent = primary,
                    )
                }
            }

            // 右下角的进度小字：给「还要看几步」一个预期
            Text(
                text = "${index + 1} / ${steps.size}",
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 20.dp, bottom = 22.dp)
                    .graphicsLayer { alpha = appear.value * 0.7f },
                fontSize = 11.sp,
                letterSpacing = 1.4.sp,
                color = Color.White.copy(alpha = 0.75f),
            )
        }
    }
}

/**
 * 压在整屏上的透明拦截层：down/up/move 全吃掉，
 * 但自己不画东西，下面的高亮与气泡照常显示。
 */
@Composable
private fun TouchBlocker() {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        event.changes.forEach { change -> change.consume() }
                    }
                }
            },
    )
}
