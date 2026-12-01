package com.buffer.timemanager.ui.sheets

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.buffer.timemanager.data.ExactEvent
import com.buffer.timemanager.data.ReminderOffset
import com.buffer.timemanager.data.RepeatRule
import com.buffer.timemanager.data.Tag
import com.buffer.timemanager.domain.atClock
import com.buffer.timemanager.domain.durationTextOf
import com.buffer.timemanager.domain.monthDay
import com.buffer.timemanager.domain.toLocalDate
import com.buffer.timemanager.domain.toLocalDateTime
import com.buffer.timemanager.domain.weekday
import com.buffer.timemanager.ui.components.BufferTextField
import com.buffer.timemanager.ui.components.ChipRow
import com.buffer.timemanager.ui.components.PillButton
import com.buffer.timemanager.ui.components.ReminderSelector
import com.buffer.timemanager.ui.components.TagSelector
import com.buffer.timemanager.ui.components.TapAnchor
import com.buffer.timemanager.ui.components.formatTime
import com.buffer.timemanager.ui.components.glassHighlight
import com.buffer.timemanager.ui.components.parseTime
import com.buffer.timemanager.ui.components.tapScale
import com.buffer.timemanager.ui.theme.PillShape
import java.time.LocalDate
import java.time.LocalTime

/**
 * 精确日程编辑器。
 *
 * 用户的抱怨通常是「填表太麻烦」，所以这里默认值全部预填好：
 * 日期＝今天，时间＝9:00–10:00，提醒＝15 分钟前，重复＝不重复。
 * 只想记一句「周三 3 点开会」的人，敲标题再点保存就完事。
 */
@Composable
fun ExactEditorDialog(
    tags: List<Tag>,
    base: ExactEvent?,
    initialDay: LocalDate,
    initialStart: LocalTime,
    initialEnd: LocalTime,
    onDismiss: () -> Unit,
    onSubmit: (
        title: String,
        note: String,
        startAt: Long,
        endAt: Long,
        tagId: Long?,
        reminder: Int,
        repeat: String,
    ) -> Unit,
    onDelete: (() -> Unit)?,
    onComplete: (() -> Unit)?,
    anchor: TapAnchor? = null,
) {
    val key = base?.id ?: -1L
    val baseStart = base?.let { it.startAt.toLocalDateTime() }
    val baseEnd = base?.let { it.endAt.toLocalDateTime() }

    var title by remember(key) { mutableStateOf(base?.title ?: "") }
    var note by remember(key) { mutableStateOf(base?.note ?: "") }
    var startDay by remember(key) { mutableStateOf(baseStart?.toLocalDate() ?: initialDay) }
    var endDay by remember(key) { mutableStateOf(baseEnd?.toLocalDate() ?: initialDay) }
    var startText by remember(key) { mutableStateOf(formatTime(baseStart?.toLocalTime() ?: initialStart)) }
    var endText by remember(key) { mutableStateOf(formatTime(baseEnd?.toLocalTime() ?: initialEnd)) }
    var tagId by remember(key) { mutableStateOf(base?.tagId) }
    var reminder by remember(key) { mutableStateOf(base?.reminderOffsetMinutes ?: ReminderOffset.FIFTEEN) }
    var repeat by remember(key) { mutableStateOf(base?.repeatRule ?: RepeatRule.NONE) }

    var pickTarget by remember { mutableStateOf(0) } // 0=开始日期 1=结束日期
    var showPicker by remember { mutableStateOf(false) }

    val haptics = LocalHapticFeedback.current

    val startTime = parseTime(startText)
    val endTime = parseTime(endText)
    val startAt = if (startTime != null) startDay.atClock(startTime.hour, startTime.minute) else null
    val endAt = if (endTime != null) endDay.atClock(endTime.hour, endTime.minute) else null
    val valid = title.isNotBlank() && startAt != null && endAt != null && endAt > startAt

    BufferDialog(
        onDismiss = onDismiss,
        anchor = anchor,
        title = if (base == null) "新建精确日程" else "编辑精确日程",
        subtitle = "有明确起止时间的事，到点提醒你一次",
        actions = {
            DialogPrimaryButton(
                text = if (base == null) "保存" else "保存修改",
                enabled = valid,
                onClick = {
                    if (valid && startAt != null && endAt != null) {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        onSubmit(title.trim(), note.trim(), startAt, endAt, tagId, reminder, repeat)
                    }
                },
            )
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (onDelete != null) {
                        DialogTextButton(
                            text = "删除",
                            color = MaterialTheme.colorScheme.error,
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                onDelete()
                            },
                        )
                    }
                    if (onComplete != null && base?.done == false) {
                        DialogTextButton(
                            text = "标记完成",
                            color = MaterialTheme.colorScheme.primary,
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onComplete()
                            },
                        )
                    }
                }
                DialogTextButton(
                    text = "取消",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    onClick = onDismiss,
                )
            }
        },
    ) {
        BufferTextField(
            value = title,
            onValueChange = { title = it },
            placeholder = "要做什么？例如：周三 3 点和产品对需求",
            modifier = Modifier.fillMaxWidth(),
            textStyle = MaterialTheme.typography.titleSmall,
        )
        Spacer(Modifier.height(10.dp))

        // 日期
        Row(verticalAlignment = Alignment.CenterVertically) {
            DateField(
                label = "开始",
                date = startDay,
                modifier = Modifier.weight(1f),
                onClick = {
                    pickTarget = 0
                    showPicker = true
                },
            )
            Spacer(Modifier.width(8.dp))
            DateField(
                label = "结束",
                date = endDay,
                modifier = Modifier.weight(1f),
                onClick = {
                    pickTarget = 1
                    showPicker = true
                },
            )
        }

        Spacer(Modifier.height(8.dp))

        // 时间：两个输入框各拿一半宽度，中间只放一个短横，永不被裁
        Row(verticalAlignment = Alignment.CenterVertically) {
            BufferTextField(
                value = startText,
                onValueChange = { startText = it },
                placeholder = "09:30",
                modifier = Modifier.weight(1f),
                isError = startTime == null,
                keyboardType = KeyboardType.Number,
            )
            Text(
                text = "–",
                modifier = Modifier.padding(horizontal = 6.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            BufferTextField(
                value = endText,
                onValueChange = { endText = it },
                placeholder = "10:30",
                modifier = Modifier.weight(1f),
                isError = endTime == null,
                keyboardType = KeyboardType.Number,
            )
        }

        if (startAt != null && endAt != null && endAt > startAt) {
            Spacer(Modifier.height(4.dp))
            Text(
                text = "共 ${durationTextOf((endAt - startAt) / 60_000L)}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else if (startTime == null || endTime == null) {
            Spacer(Modifier.height(4.dp))
            Text(
                text = "时间写成 9:30 或 0930 都可以",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.error,
            )
        } else {
            Spacer(Modifier.height(4.dp))
            Text(
                text = "结束时间要晚于开始时间",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.error,
            )
        }

        Spacer(Modifier.height(14.dp))
        FieldLabel("提前提醒")
        Spacer(Modifier.height(6.dp))
        ReminderSelector(value = reminder, onChange = { reminder = it })

        Spacer(Modifier.height(12.dp))
        FieldLabel("重复")
        Spacer(Modifier.height(6.dp))
        ChipRow {
            RepeatRule.all.forEach { rule ->
                PillButton(
                    text = RepeatRule.label(rule),
                    selected = repeat == rule,
                    onClick = { repeat = rule },
                )
            }
        }

        Spacer(Modifier.height(12.dp))
        FieldLabel("标签")
        Spacer(Modifier.height(6.dp))
        TagSelector(tags = tags, selectedId = tagId, onSelect = { tagId = it })

        Spacer(Modifier.height(12.dp))
        FieldLabel("备注")
        Spacer(Modifier.height(6.dp))
        BufferTextField(
            value = note,
            onValueChange = { note = it },
            placeholder = "地点、要带的东西、想说的话…",
            modifier = Modifier.fillMaxWidth(),
            singleLine = false,
        )
    }

    if (showPicker) {
        MonthPickerDialog(
            initial = if (pickTarget == 0) startDay else endDay,
            onPick = { picked ->
                if (pickTarget == 0) {
                    startDay = picked
                    if (endDay < picked) endDay = picked
                } else {
                    endDay = if (picked < startDay) startDay else picked
                }
                showPicker = false
            },
            onDismiss = { showPicker = false },
        )
    }
}

@Composable
private fun DateField(
    label: String,
    date: LocalDate,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Row(
        modifier = modifier
            .height(52.dp)
            .clip(PillShape)
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.44f))
            .glassHighlight(PillShape, strength = 0.5f)
            .tapScale(onClick = onClick)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            Icons.Rounded.CalendarMonth,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(16.dp),
        )
        Spacer(Modifier.width(8.dp))
        Column {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
            )
            Text(
                text = "${date.monthDay()} ${date.weekday()}",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun FieldLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}
