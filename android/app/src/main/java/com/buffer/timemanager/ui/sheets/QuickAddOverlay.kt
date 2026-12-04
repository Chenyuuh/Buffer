package com.buffer.timemanager.ui.sheets

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.buffer.timemanager.ui.theme.LocalUIStyle
import com.buffer.timemanager.ui.theme.UIStyle
import androidx.compose.ui.unit.sp
import com.buffer.timemanager.domain.QuickAddParser
import com.buffer.timemanager.ui.components.BufferTextField
import com.buffer.timemanager.ui.components.LiquidActionButton
import com.buffer.timemanager.ui.components.LiquidActionRow
import com.buffer.timemanager.ui.theme.LocalIsDarkTheme
import kotlinx.coroutines.delay
import java.time.LocalDate

/**
 * 「说一句，拆成几件事」。
 *
 * 输入一句中文，下面实时列出解析结果：有钟点的进精确日程，只有日期的进缓冲池。
 * 创建之前每一行都能看见，认错了可以直接改句话再来，不会悄悄写进库。
 */
@Composable
fun QuickAddOverlay(
    visible: Boolean,
    today: LocalDate,
    onDismiss: () -> Unit,
    onCreate: (List<QuickAddParser.Draft>) -> Unit,
) {
    if (!visible) return

    val dark = LocalIsDarkTheme.current
    val cs = MaterialTheme.colorScheme
    var text by rememberSaveable { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    val drafts = remember(text, today) {
        if (text.isBlank()) emptyList() else QuickAddParser.parse(text, today)
    }

    BackHandler { onDismiss() }
    LaunchedEffect(Unit) {
        delay(90)
        runCatching { focus.requestFocus() }
    }

    // 液态模式：半透明磨砂面（身后整页已经糊过），经典模式保持实心可读。
    val liquid = LocalUIStyle.current == UIStyle.LIQUID
    val cardColor = if (dark) Color(0xFF20262A) else Color(0xFFFFFCF7)
    val cardAlpha = if (liquid) 0.62f else 1f

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.34f))
            .clickable(onClick = onDismiss),
    ) {
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.ime)
                .navigationBarsPadding()
                .padding(horizontal = 12.dp, vertical = 10.dp)
                .clickable { },
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .shadow(26.dp, RoundedCornerShape(28.dp))
                    .clip(RoundedCornerShape(28.dp))
                    .background(cardColor.copy(alpha = cardAlpha))
                    .padding(16.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = "说一句，拆成几件事",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = cs.onSurface,
                        )
                    }
                    Box(
                        Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(cs.onSurface.copy(alpha = 0.06f))
                            .clickable(onClick = onDismiss),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Rounded.Close,
                            contentDescription = "关闭",
                            tint = cs.onSurfaceVariant,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }

                Spacer(Modifier.height(12.dp))
                BufferTextField(
                    value = text,
                    onValueChange = { text = it },
                    placeholder = "明天早上 9 点开会，下午 3 点取快递…",
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = false,
                    focusRequester = focus,
                )

                Spacer(Modifier.height(12.dp))

                if (drafts.isEmpty() && text.isNotBlank()) {
                    Text(
                        text = "还没认出时间，会先建成一条缓冲事项",
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant.copy(alpha = 0.55f),
                    )
                } else if (drafts.isNotEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 260.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        drafts.forEach { draft -> DraftRow(draft, today) }
                    }
                }

                Spacer(Modifier.height(14.dp))
                // 主次按钮同排等宽：不再让「取消」缩成只包住两个字的胶囊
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
                        onClick = { onCreate(drafts) },
                        modifier = Modifier.weight(1.5f),
                    )
                }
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
    val start = draft.startMinute ?: return "$day 起，三天内"
    val end = draft.endMinute ?: (start + 60)
    return "$day ${clock(start)} – ${clock(end)}"
}

private fun clock(minute: Int): String {
    val h = (minute / 60) % 24
    val m = minute % 60
    return "%02d:%02d".format(h, m)
}
