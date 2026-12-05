package com.buffer.timemanager.ui.tour

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import com.buffer.timemanager.ui.components.PillButton
import com.buffer.timemanager.ui.theme.Motion
import kotlin.math.roundToInt

/** 一步引导及其目标控件。切页由 BufferRoot 处理。 */
data class TourStep(
    val anchor: String,
    val title: String,
    val body: String,
    val tab: String? = null,
)

private data class TourTarget(val owner: Any, val bounds: Rect)
private val tourTargets = mutableStateMapOf<String, TourTarget>()

fun Modifier.tourAnchor(id: String): Modifier = composed {
    val owner = remember(id) { Any() }
    DisposableEffect(id, owner) {
        onDispose {
            // 首页切换时可能短暂同时有两枚日历按钮，旧节点不能清掉新节点的坐标。
            if (tourTargets[id]?.owner === owner) tourTargets.remove(id)
        }
    }
    onGloballyPositioned { coordinates ->
        tourTargets[id] = TourTarget(owner, coordinates.boundsInRoot())
    }
}

@Composable
fun TourOverlay(
    steps: List<TourStep>,
    index: Int,
    ready: Boolean,
    onNext: () -> Unit,
    onSkip: () -> Unit,
) {
    val step = steps.getOrNull(index) ?: return
    BackHandler(onBack = onSkip)
    var rootOrigin by remember { mutableStateOf(Offset.Zero) }
    val hole = if (ready) {
        tourTargets[step.anchor]?.bounds
            ?.takeIf { it.width > 1f && it.height > 1f }
            ?.translate(-rootOrigin.x, -rootOrigin.y)
    } else null
    val safeDrawing = WindowInsets.safeDrawing

    Box(
        Modifier.fillMaxSize()
            .onGloballyPositioned { rootOrigin = it.positionInRoot() },
    ) {
        Canvas(
            Modifier.fillMaxSize().pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) awaitPointerEvent().changes.forEach { it.consume() }
                }
            },
        ) {
            val shade = Color.Black.copy(alpha = 0.66f)
            if (hole == null) {
                drawRect(shade)
            } else {
                val radius = minOf(hole.width / 2f, hole.height / 2f, 24.dp.toPx())
                val cutout = Path().apply { addRoundRect(RoundRect(hole, CornerRadius(radius))) }
                clipPath(cutout, ClipOp.Difference) { drawRect(shade) }
            }
        }

        if (ready) key(index) {
            val appear = remember { Animatable(0f) }
            LaunchedEffect(Unit) {
                appear.animateTo(1f, tween(Motion.Base, easing = Motion.standard))
            }
            Layout(
                modifier = Modifier.fillMaxSize(),
                content = {
                    val colors = MaterialTheme.colorScheme
                    val shape = RoundedCornerShape(24.dp)
                    Column(
                        Modifier.graphicsLayer { alpha = appear.value }
                            .shadow(12.dp, shape)
                            .clip(shape)
                            .background(colors.surface.copy(alpha = 1f))
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                    ) {
                        Column(
                            Modifier.weight(1f, fill = false)
                                .verticalScroll(rememberScrollState())
                                .padding(top = 8.dp, bottom = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text("第${index + 1}步，共${steps.size}步", style = MaterialTheme.typography.labelMedium,
                                color = colors.onSurfaceVariant)
                            Text(step.title, style = MaterialTheme.typography.titleLarge, color = colors.onSurface)
                            Text(step.body, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
                        }
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            TextButton(onClick = onSkip) { Text("跳过") }
                            PillButton(
                                text = if (index == steps.lastIndex) "开始使用" else "下一步",
                                onClick = onNext,
                                accent = colors.primary,
                            )
                        }
                    }
                },
            ) { measurables, constraints ->
                val margin = 12.dp.roundToPx()
                val left = safeDrawing.getLeft(this, layoutDirection) + margin
                val right = (constraints.maxWidth - safeDrawing.getRight(this, layoutDirection) - margin).coerceAtLeast(left)
                val top = safeDrawing.getTop(this) + margin
                val bottom = (constraints.maxHeight - safeDrawing.getBottom(this) - margin).coerceAtLeast(top)
                val width = minOf(316.dp.roundToPx(), right - left)
                val gap = 12.dp.roundToPx()
                val aboveEnd = hole?.top?.roundToInt()?.minus(gap)?.coerceIn(top, bottom) ?: top
                val belowStart = hole?.bottom?.roundToInt()?.plus(gap)?.coerceIn(top, bottom) ?: bottom
                val aboveSpace = aboveEnd - top
                val belowSpace = bottom - belowStart
                val sideSpace = maxOf(aboveSpace, belowSpace)
                val card = measurables.single().measure(
                    Constraints(minWidth = width, maxWidth = width,
                        maxHeight = if (sideSpace >= 176.dp.roundToPx()) sideSpace else bottom - top),
                )
                val x = (hole?.center?.x?.roundToInt()?.minus(width / 2) ?: ((left + right - width) / 2))
                    .coerceIn(left, right - width)
                val y = when {
                    belowSpace >= card.height && belowSpace >= aboveSpace -> belowStart
                    aboveSpace >= card.height -> aboveEnd - card.height
                    belowSpace >= card.height -> belowStart
                    hole != null && aboveSpace >= belowSpace -> top
                    hole != null -> bottom - card.height
                    else -> (top + bottom - card.height) / 2
                }
                layout(constraints.maxWidth, constraints.maxHeight) { card.place(x, y) }
            }
        }
    }
}
