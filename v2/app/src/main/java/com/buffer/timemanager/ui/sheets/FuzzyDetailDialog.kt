package com.buffer.timemanager.ui.sheets

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.buffer.timemanager.data.ActivityLog
import com.buffer.timemanager.data.FuzzyEvent
import com.buffer.timemanager.data.Tag
import com.buffer.timemanager.domain.Urgency
import com.buffer.timemanager.domain.monthDay
import com.buffer.timemanager.domain.toLocalDateTime
import com.buffer.timemanager.domain.windowText
import com.buffer.timemanager.ui.components.InsetGroup
import com.buffer.timemanager.ui.components.InsetRow
import com.buffer.timemanager.ui.components.SectionHeader
import com.buffer.timemanager.ui.components.TapAnchor
import com.buffer.timemanager.ui.components.WaterLevelCard
import com.buffer.timemanager.ui.theme.Glass
import com.buffer.timemanager.ui.theme.Motion
import java.time.LocalDate

/**
 * 缓冲事项详情：先看清楚，再决定做什么。
 *
 * 自上而下：标题 + 编辑 → 大水位数 → 时间轴 → 做过的记录；底部固定「做完了 / 再等一周」。
 * 点「做完了」是先排水（水位涨满 + 卡片下沉淡出），再关弹窗去补记一条日志。
 */
@Composable
fun FuzzyDetailDialog(
    event: FuzzyEvent,
    urgency: Urgency,
    tag: Tag?,
    logs: List<ActivityLog>,
    onDismiss: () -> Unit,
    onComplete: () -> Unit,
    onPostpone: (days: Int) -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    anchor: TapAnchor? = null,
) {
    val progress = urgency.progress.coerceIn(0f, 1f)
    val earliest = event.earliestEpochDay
    val latest = event.latestEpochDay
    val expected = (earliest + latest) / 2
    val haptics = LocalHapticFeedback.current

    // 排水：主按钮只负责拉起信号，真正的动画和时间线都在 WaterLevelCard 里
    var draining by remember { mutableStateOf(false) }

    // 时间轴跟着水位平滑走
    val barProgress by animateFloatAsState(
        targetValue = if (draining) 1f else progress,
        animationSpec = spring(dampingRatio = 0.9f, stiffness = 120f),
        label = "timelineProgress",
    )
    // 进度点到达时回弹一次 1.15 倍
    val dotPop = remember { Animatable(1f) }
    LaunchedEffect(Unit) {
        dotPop.snapTo(1f)
        dotPop.animateTo(1.15f, tween(Motion.Quick, easing = Motion.standard))
        dotPop.animateTo(1f, tween(Motion.Base, easing = Motion.standard))
    }

    BufferDialog(
        onDismiss = onDismiss,
        anchor = anchor,
        title = event.title,
        subtitle = "${urgency.stage.hint} · ${windowText(earliest, latest)}",
        titleTrailing = {
            DialogTextButton(
                text = "编辑",
                color = MaterialTheme.colorScheme.primary,
                onClick = onEdit,
            )
        },
        actions = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.weight(1f)) {
                    DialogPrimaryButton(text = "做完了") {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        draining = true
                    }
                }
                Box(Modifier.weight(1f)) {
                    DialogSecondaryButton(text = "再等一周") {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        onPostpone(7)
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                DialogTextButton(
                    text = "删除",
                    color = MaterialTheme.colorScheme.error,
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        onDelete()
                    },
                )
                Spacer(Modifier.weight(1f))
                DialogTextButton(
                    text = "关闭",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    onClick = onDismiss,
                )
            }
        },
    ) {
        // 大号水位卡：点它进编辑，点右上角圆圈直接排水完成
        WaterLevelCard(
            event = event,
            urgency = urgency,
            tag = tag,
            modifier = Modifier.fillMaxWidth(),
            compact = false,
            height = 176.dp,
            onClick = onEdit,
            drainOnComplete = true,
            drainSignal = draining,
            onComplete = onComplete,
        )

        Spacer(Modifier.height(12.dp))

        // 时间轴：不透明内嵌块，不再叠第二层玻璃
        InsetGroup(modifier = Modifier.fillMaxWidth(), opaque = true) {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
                Row(Modifier.fillMaxWidth()) {
                    TimelineStop("最早", earliest, Modifier.weight(1f))
                    TimelineStop("期望", expected, Modifier.weight(1f))
                    TimelineStop("最晚", latest, Modifier.weight(1f), alignEnd = true)
                }
                Spacer(Modifier.height(12.dp))
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(10.dp)
                ) {
                    val barHeight = 6.dp.toPx()
                    val top = (size.height - barHeight) / 2f
                    val radius = barHeight / 2f
                    drawRoundRect(
                        brush = Brush.horizontalGradient(
                            listOf(Glass.mint, Glass.amber, Glass.coral)
                        ),
                        topLeft = Offset(0f, top),
                        size = Size(size.width, barHeight),
                        cornerRadius = CornerRadius(radius, radius)
                    )
                    // 已经过去的那一段盖一层白，视觉上「用掉了」
                    val elapsed = size.width * barProgress
                    if (elapsed > 0.5f) {
                        drawRoundRect(
                            color = Color.White.copy(alpha = 0.75f),
                            topLeft = Offset(0f, top),
                            size = Size(elapsed, barHeight),
                            cornerRadius = CornerRadius(radius, radius)
                        )
                    }
                    // 当前进度点：白底 + 深色描边，到达时回弹
                    val cx = elapsed.coerceIn(radius, size.width - radius)
                    val cy = size.height / 2f
                    val dotRadius = 7.dp.toPx() * dotPop.value
                    drawCircle(Color.White, radius = dotRadius, center = Offset(cx, cy))
                    drawCircle(
                        color = Color(0xFF1B1E1D).copy(alpha = 0.55f),
                        radius = dotRadius,
                        center = Offset(cx, cy),
                        style = Stroke(width = 1.5.dp.toPx())
                    )
                }
            }
        }

        Spacer(Modifier.height(16.dp))

        // 做过的记录
        SectionHeader(title = "做过 ${logs.size} 次")
        Spacer(Modifier.height(8.dp))
        if (logs.isEmpty()) {
            Text(
                text = "还没有做过记录",
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
            )
        } else {
            InsetGroup(modifier = Modifier.fillMaxWidth(), opaque = true) {
                logs.take(3).forEach { log ->
                    InsetRow(minHeight = 48.dp) {
                        Text(
                            text = log.occurredAt.toLocalDateTime().toLocalDate().monthDay(),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.width(52.dp),
                        )
                        Text(
                            text = log.content,
                            modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(4.dp))
    }
}

@Composable
private fun TimelineStop(
    label: String,
    epochDay: Long,
    modifier: Modifier = Modifier,
    alignEnd: Boolean = false,
) {
    Column(
        modifier = modifier,
        horizontalAlignment = if (alignEnd) Alignment.End else Alignment.Start,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = LocalDate.ofEpochDay(epochDay).monthDay(),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}
