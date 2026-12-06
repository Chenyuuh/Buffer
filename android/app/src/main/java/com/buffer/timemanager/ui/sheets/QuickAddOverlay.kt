package com.buffer.timemanager.ui.sheets

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.isFinite
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.buffer.timemanager.domain.QuickAddParser
import com.buffer.timemanager.ui.components.BufferTextField
import com.buffer.timemanager.ui.components.LiquidActionButton
import com.buffer.timemanager.ui.components.LiquidActionRow
import com.buffer.timemanager.ui.components.TapAnchor
import com.buffer.timemanager.ui.theme.Motion
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDate

/**
 * 「说一句，拆成几件事」。
 *
 * 和日历、新建选择器共用 [BufferDialog] 的融合转场：从点击处展开，页面收拢、壁纸固定，
 * 输入一句话，弹窗里实时列出拆出来的事，
 * 创建之前每一行都能看见，认错了直接改句子，不会悄悄写进库。
 */
@Composable
fun QuickAddOverlay(
    visible: Boolean,
    today: LocalDate,
    onDismiss: () -> Unit,
    onCreate: suspend (List<QuickAddParser.Draft>) -> List<Long>,
    landing: (Boolean, Long?) -> LayoutCoordinates?,
    anchor: TapAnchor? = null,
) {
    if (!visible) return

    var text by rememberSaveable { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    val scope = rememberCoroutineScope()
    val keyboard = LocalSoftwareKeyboardController.current
    var saving by remember { mutableStateOf(false) }
    var saveFailed by remember { mutableStateOf(false) }
    var flying by remember { mutableStateOf<List<Flight>>(emptyList()) }
    val highlight = remember { Animatable(0f) }
    val travel = remember { Animatable(0f) }
    val rows = remember(text, today) { mutableMapOf<Int, LayoutCoordinates>() }
    val drafts = remember(text, today) {
        if (text.isBlank()) emptyList() else QuickAddParser.parse(text, today)
    }

    LaunchedEffect(Unit) {
        delay(180)
        runCatching { focus.requestFocus() }
    }

    BufferDialog(
        onDismiss = onDismiss,
        anchor = anchor,
        title = "说一句，拆成几件事",
        userDismissEnabled = !saving,
        finishExit = {
            if (flying.isNotEmpty()) travel.animateTo(1f, tween(Motion.Slow, easing = FastOutSlowInEasing))
        },
        foreground = {
            if (flying.isNotEmpty()) {
                QuickAddFlights(flying, today, landing, { highlight.value }, { travel.value })
            }
        },
        actions = {
            // 在弹窗内部取，才能拿到 BufferDialog 提供的关闭入口
            val dismissDialog = LocalDialogDismiss.current
            LiquidActionRow {
                LiquidActionButton(
                    text = "取消",
                    onClick = { if (!saving) dismissDialog?.invoke() },
                    enabled = !saving,
                    modifier = Modifier.weight(1f),
                )
                LiquidActionButton(
                    text = when {
                        saving -> "正在创建…"
                        drafts.isEmpty() -> "等待输入"
                        else -> "创建 ${drafts.size} 件事"
                    },
                    enabled = drafts.isNotEmpty() && !saving,
                    filled = true,
                    onClick = {
                        if (!saving) {
                            saving = true
                            saveFailed = false
                            scope.launch {
                                val ids = try {
                                    onCreate(drafts)
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (_: Exception) {
                                    saving = false
                                    saveFailed = true
                                    return@launch
                                }
                                flying = drafts.mapIndexedNotNull { index, draft ->
                                    val row = rows[index]?.takeIf { it.isAttached } ?: return@mapIndexedNotNull null
                                    val bounds = row.boundsInWindow()
                                    if (bounds.height < row.size.height * 0.8f) return@mapIndexedNotNull null
                                    val origin = row.localToScreen(Offset.Zero)
                                    if (!origin.isFinite) return@mapIndexedNotNull null
                                    Flight(index, ids[index], draft, Rect(origin, Size(row.size.width.toFloat(), row.size.height.toFloat())))
                                }
                                keyboard?.hide()
                                if (flying.isNotEmpty()) highlight.animateTo(1f, tween(Motion.Quick))
                                dismissDialog?.invoke()
                            }
                        }
                    },
                    modifier = Modifier.weight(1.5f),
                )
            }
        },
    ) {
        BufferTextField(
            value = text,
            onValueChange = { if (!saving) text = it },
            placeholder = "明天早上 9 点开会，下午 3 点取快递…",
            modifier = Modifier.fillMaxWidth(),
            singleLine = false,
            focusRequester = focus,
        )

        if (saveFailed) {
            Text("创建失败，请重试", color = MaterialTheme.colorScheme.error)
        }
        if (drafts.isNotEmpty()) {
            Spacer(Modifier.height(14.dp))
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                drafts.forEachIndexed { index, draft ->
                    val inFlight = flying.any { it.index == index }
                    DraftRow(
                        draft, today,
                        modifier = Modifier.fillMaxWidth().onGloballyPositioned { rows[index] = it }
                            .graphicsLayer { alpha = if (inFlight) 0f else 1f },
                    )
                }
            }
        }
    }
}

private data class Flight(val index: Int, val id: Long, val draft: QuickAddParser.Draft, val source: Rect)

@Composable
private fun QuickAddFlights(
    flights: List<Flight>,
    today: LocalDate,
    landing: (Boolean, Long?) -> LayoutCoordinates?,
    highlight: () -> Float,
    travel: () -> Float,
) {
    var root by remember { mutableStateOf<LayoutCoordinates?>(null) }
    val density = LocalDensity.current
    Box(Modifier.fillMaxSize().onGloballyPositioned { root = it }.clearAndSetSemantics {}) {
        flights.forEach { flight ->
            val width = with(density) { flight.source.width.toDp() }
            val accent = if (flight.draft.isExact) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary
            DraftRow(
                flight.draft, today, lifted = true,
                modifier = Modifier.width(width).graphicsLayer {
                    val overlay = root?.takeIf { it.isAttached }
                    val card = landing(flight.draft.isExact, flight.id)?.takeIf {
                        it.isAttached && it.boundsInWindow().height >= it.size.height * 0.8f
                    }
                    val destination = card ?: landing(flight.draft.isExact, null)?.takeIf { it.isAttached }
                    if (overlay == null || destination == null) {
                        alpha = 0f
                    } else {
                        val source = overlay.screenToLocal(flight.source.center)
                        val targetPoint = destination.localToScreen(
                            Offset(destination.size.width / 2f, minOf(destination.size.height / 2f, 24.dp.toPx())),
                        )
                        val target = overlay.screenToLocal(targetPoint)
                        if (!source.isFinite || !target.isFinite) {
                            alpha = 0f
                        } else {
                            val t = travel()
                            val lift = highlight()
                            val arrivalScale = (destination.size.width / flight.source.width).coerceIn(0.4f, 0.95f)
                            val scale = (1f + lift * 0.045f) * (1f - t) + arrivalScale * t
                            translationX = source.x + (target.x - source.x) * t - size.width / 2f
                            translationY = source.y + (target.y - source.y) * t - size.height / 2f -
                                24.dp.toPx() * (lift * (1f - t) + t * (1f - t))
                            scaleX = scale
                            scaleY = scale
                            alpha = (1f - (t - 0.65f) / 0.35f).coerceIn(0f, 1f)
                            shape = RoundedCornerShape(14.dp)
                            shadowElevation = 8.dp.toPx() * lift * (1f - t)
                            ambientShadowColor = accent
                            spotShadowColor = accent
                        }
                    }
                },
            )
        }
    }
}

@Composable
private fun DraftRow(
    draft: QuickAddParser.Draft,
    today: LocalDate,
    modifier: Modifier = Modifier.fillMaxWidth(),
    lifted: Boolean = false,
) {
    val cs = MaterialTheme.colorScheme
    val accent = if (draft.isExact) cs.secondary else cs.primary
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(if (lifted) cs.surfaceContainerHigh else cs.onSurface.copy(alpha = 0.04f))
            .padding(horizontal = 10.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .clip(RoundedCornerShape(6.dp))
                .background(accent.copy(alpha = 0.14f))
                .padding(horizontal = 6.dp, vertical = 3.dp),
        ) {
            Text(
                text = if (draft.isExact) "精确" else "缓冲",
                fontSize = 10.sp,
                color = accent,
            )
        }
        Spacer(Modifier.width(9.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = draft.title,
                style = MaterialTheme.typography.bodyMedium,
                color = cs.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = timeLabel(draft, today),
                style = MaterialTheme.typography.labelSmall,
                color = cs.onSurfaceVariant.copy(alpha = 0.6f),
            )
        }
    }
}

private fun timeLabel(draft: QuickAddParser.Draft, today: LocalDate): String {
    fun label(date: LocalDate): String = when {
        date == today -> "今天"
        date == today.plusDays(1) -> "明天"
        date == today.plusDays(2) -> "后天"
        date.year != today.year -> "${date.year}年${date.monthValue}月${date.dayOfMonth}日"
        else -> "${date.monthValue}月${date.dayOfMonth}日"
    }
    val day = label(draft.date)
    val start = draft.startMinute ?: return if (draft.latestDate == draft.date) day else "$day – ${label(draft.latestDate)}"
    val end = draft.endMinute ?: (start + 60)
    return "$day ${clock(start)} – ${clock(end)}"
}

private fun clock(minute: Int): String {
    val h = (minute / 60) % 24
    val m = minute % 60
    return "%02d:%02d".format(h, m)
}
