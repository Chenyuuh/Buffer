package com.buffer.timemanager.ui.tour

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.buffer.timemanager.ui.components.PillButton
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
 * 聚光式新手引导：整屏压暗，把当前控件的位置挖空、描一圈，再用一条箭头把气泡指过去。
 * 每一步只讲一个控件，不写整页图文。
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

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onGloballyPositioned { rootOrigin = it.positionInRoot() },
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val density = androidx.compose.ui.platform.LocalDensity.current
            val screenW = constraints.maxWidth.toFloat()
            val screenH = constraints.maxHeight.toFloat()
            val margin = with(density) { 18.dp.toPx() }
            val gap = with(density) { 22.dp.toPx() }
            val bubbleW = min(with(density) { 312.dp.toPx() }, screenW - margin * 2)
            val bubbleH = if (bubbleSize.height > 0) bubbleSize.height.toFloat()
            else with(density) { 198.dp.toPx() }
            val corner = if (hole == null) 0f
            else min(hole.height / 2f, with(density) { 30.dp.toPx() })

            // 压暗 + 挖洞。必须 Offscreen 合成，否则 Clear 会把底下整层一起擦掉。
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen },
            ) {
                drawRect(Color.Black.copy(alpha = 0.66f))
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

            // 高亮圈：一圈细白线 + 一圈很淡的外扩，像镜头对焦
            Canvas(modifier = Modifier.fillMaxSize()) {
                val h = hole ?: return@Canvas
                drawRoundRect(
                    color = Color.White.copy(alpha = 0.20f),
                    topLeft = Offset(h.left - 6.dp.toPx(), h.top - 6.dp.toPx()),
                    size = Size(h.width + 12.dp.toPx(), h.height + 12.dp.toPx()),
                    cornerRadius = CornerRadius(corner + 6.dp.toPx()),
                    style = Stroke(width = 7.dp.toPx()),
                )
                drawRoundRect(
                    color = Color.White.copy(alpha = 0.92f),
                    topLeft = Offset(h.left, h.top),
                    size = Size(h.width, h.height),
                    cornerRadius = CornerRadius(corner),
                    style = Stroke(width = 1.6.dp.toPx()),
                )
            }

            // 气泡：默认放在高亮块下面；下面放不下就翻到上面
            var below = true
            var bx = (screenW - bubbleW) / 2f
            var by = (screenH - bubbleH) / 2f
            val h = hole
            if (h != null) {
                below = h.center.y < screenH * 0.56f
                by = if (below) h.bottom + gap else h.top - gap - bubbleH
                if (by + bubbleH > screenH - margin) {
                    below = false
                    by = h.top - gap - bubbleH
                }
                if (by < margin) {
                    below = true
                    by = h.bottom + gap
                }
                bx = (h.center.x - bubbleW / 2f).coerceIn(margin, screenW - bubbleW - margin)
            }

            // 箭头：从气泡朝向高亮块的那条边出发，指到高亮块的边上
            Canvas(modifier = Modifier.fillMaxSize()) {
                val h = hole ?: return@Canvas
                val start = Offset(bx + bubbleW / 2f, if (below) by else by + bubbleH)
                val target = Offset(
                    x = h.center.x.coerceIn(h.left + 12.dp.toPx(), h.right - 12.dp.toPx()),
                    y = if (below) h.top else h.bottom,
                )
                drawLine(
                    color = Color.White.copy(alpha = 0.5f),
                    start = start,
                    end = target,
                    strokeWidth = 1.6.dp.toPx(),
                )
                val dir = Offset(target.x - start.x, target.y - start.y)
                val len = sqrt(dir.x * dir.x + dir.y * dir.y).coerceAtLeast(1f)
                val ux = dir.x / len
                val uy = dir.y / len
                val head = 10.dp.toPx()
                val wing = 5.5.dp.toPx()
                val path = Path().apply {
                    moveTo(target.x, target.y)
                    lineTo(target.x - ux * head - uy * wing, target.y - uy * head + ux * wing)
                    lineTo(target.x - ux * head + uy * wing, target.y - uy * head - ux * wing)
                    close()
                }
                drawPath(path, Color.White.copy(alpha = 0.92f))
            }

            Column(
                modifier = Modifier
                    .offset { IntOffset(bx.roundToInt(), by.roundToInt()) }
                    .width(312.dp)
                    .onGloballyPositioned { bubbleSize = it.size }
                    .clip(RoundedCornerShape(26.dp))
                    .background(
                        if (dark) Color(0xFF232B2F).copy(alpha = 0.98f)
                        else Color.White.copy(alpha = 0.98f),
                    )
                    .border(
                        width = 1.dp,
                        color = onSurface.copy(alpha = 0.10f),
                        shape = RoundedCornerShape(26.dp),
                    )
                    .padding(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 14.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "${index + 1} / ${steps.size}",
                        fontSize = 12.sp,
                        letterSpacing = 1.2.sp,
                        color = primary,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick = onSkip, modifier = Modifier.height(32.dp)) {
                        Text("跳过", fontSize = 13.sp, color = onSurface.copy(alpha = 0.55f))
                    }
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    text = step.title,
                    fontSize = 20.sp,
                    lineHeight = 26.sp,
                    fontWeight = FontWeight.Bold,
                    color = onSurface,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = step.body,
                    fontSize = 14.sp,
                    lineHeight = 21.sp,
                    color = onSurface.copy(alpha = 0.72f),
                )
                Spacer(Modifier.height(12.dp))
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

            // 底部小字：让人知道这不是死界面
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 22.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.28f))
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            ) {
                Text(
                    text = "点空白处不会跳步",
                    fontSize = 11.sp,
                    color = Color.White.copy(alpha = 0.62f),
                )
            }
        }
    }
}
