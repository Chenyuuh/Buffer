package com.buffer.timemanager.ui.sheets

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.buffer.timemanager.domain.QuickAddParser
import com.buffer.timemanager.ui.components.BufferTextField
import com.buffer.timemanager.ui.components.LiquidActionButton
import com.buffer.timemanager.ui.components.LiquidActionRow
import com.buffer.timemanager.ui.components.TapAnchor
import kotlinx.coroutines.delay
import java.time.LocalDate

/**
 * 「说一句，拆成几件事」。
 *
 * 和日历、新建选择器共用 [BufferDialog] 的融合转场：从点击处展开，页面收拢、壁纸固定，
 * 返回键 / 点窗外走同一套 280ms 退场。输入一句话，弹窗里实时列出拆出来的事，
 * 创建之前每一行都能看见，认错了直接改句子，不会悄悄写进库。
 */
@Composable
fun QuickAddOverlay(
    visible: Boolean,
    today: LocalDate,
    onDismiss: () -> Unit,
    onCreate: (List<QuickAddParser.Draft>) -> Unit,
    anchor: TapAnchor? = null,
) {
    if (!visible) return

    var text by rememberSaveable { mutableStateOf("") }
    val focus = remember { FocusRequester() }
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
        actions = {
            // 在弹窗内部取，才能拿到 BufferDialog 提供的关闭入口
            val dismissDialog = LocalDialogDismiss.current
            LiquidActionRow {
                LiquidActionButton(
                    text = "取消",
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f),
                )
                LiquidActionButton(
                    text = if (drafts.isEmpty()) "等待输入" else "创建 ${drafts.size} 件事",
                    enabled = drafts.isNotEmpty(),
                    filled = true,
                    onClick = {
                        onCreate(drafts)
                        // 走弹窗自己的 280ms 退场，不要直接抽走
                        dismissDialog?.invoke()
                    },
                    modifier = Modifier.weight(1.5f),
                )
            }
        },
    ) {
        BufferTextField(
            value = text,
            onValueChange = { text = it },
            placeholder = "明天早上 9 点开会，下午 3 点取快递…",
            modifier = Modifier.fillMaxWidth(),
            singleLine = false,
            focusRequester = focus,
        )

        if (drafts.isNotEmpty()) {
            Spacer(Modifier.height(14.dp))
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                drafts.forEach { draft -> DraftRow(draft, today) }
            }
        }
    }
}

@Composable
private fun DraftRow(draft: QuickAddParser.Draft, today: LocalDate) {
    val cs = MaterialTheme.colorScheme
    val accent = if (draft.isExact) cs.secondary else cs.primary
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(cs.onSurface.copy(alpha = 0.04f))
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
    val day = when {
        draft.date == today -> "今天"
        draft.date == today.plusDays(1) -> "明天"
        draft.date == today.plusDays(2) -> "后天"
        else -> "${draft.date.monthValue} 月 ${draft.date.dayOfMonth} 日"
    }
    val start = draft.startMinute ?: return day
    val end = draft.endMinute ?: (start + 60)
    return "$day ${clock(start)} – ${clock(end)}"
}

private fun clock(minute: Int): String {
    val h = (minute / 60) % 24
    val m = minute % 60
    return "%02d:%02d".format(h, m)
}
