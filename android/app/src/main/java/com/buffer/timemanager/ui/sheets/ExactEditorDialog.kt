package com.buffer.timemanager.ui.sheets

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
import androidx.compose.ui.unit.sp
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
import com.buffer.timemanager.ui.components.LiquidActionButton
import com.buffer.timemanager.ui.components.LiquidActionRow
import com.buffer.timemanager.ui.components.PillButton
import com.buffer.timemanager.ui.components.ReminderSelector
import com.buffer.timemanager.ui.components.TagSelector
import com.buffer.timemanager.ui.components.TapAnchor
import com.buffer.timemanager.ui.components.formatTime
import com.buffer.timemanager.ui.components.parseTime
import java.time.LocalDate
import java.time.LocalTime
import java.time.temporal.ChronoUnit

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
    // 从「重复日程」进来时，重复先替用户选好，少点一次
    initialRepeat: String = RepeatRule.NONE,
    // 只有从「重复日程」或编辑已有重复项时，才展开重复设置；
    // 普通精确日程的「更多选项」里不再出现“重复”。
    allowRepeat: Boolean = false,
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
    // 带上弹窗里当前选中的标签：用户常常「选好分类，直接点标记完成」，
    // 不给这个值就会拿打开弹窗时的旧快照去写日志，记录里就变成未分类。
    onComplete: ((tagId: Long?) -> Unit)?,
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
    var repeat by remember(key) { mutableStateOf(base?.repeatRule ?: initialRepeat) }
    val repeatMode = when {
        repeat == RepeatRule.DAILY -> RepeatRule.DAILY
        repeat == RepeatRule.WEEKDAYS -> RepeatRule.WEEKDAYS
        repeat == RepeatRule.MONTHLY -> RepeatRule.MONTHLY
        repeat == RepeatRule.WEEKLY || RepeatRule.isWeeklyDays(repeat) -> RepeatRule.WEEKLY
        else -> RepeatRule.NONE
    }
    var repeatDays by remember(key) {
        mutableStateOf(
            RepeatRule.daysOf(base?.repeatRule ?: initialRepeat)
                .ifEmpty { listOf(startDay.dayOfWeek.value) }
                .toSet(),
        )
    }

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
        title = when {
            base != null && base.repeats -> "编辑重复日程"
            base != null -> "编辑精确日程"
            initialRepeat != RepeatRule.NONE -> "新建重复日程"
            else -> "新建精确日程"
        },
        titleTrailing = { DialogCloseButton(onDismiss) },
        actions = {
            DialogPrimaryButton(
                text = if (base == null) "保存" else "保存修改",
                enabled = valid,
                onClick = {
                    if (valid && startAt != null && endAt != null) {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        val effectiveRepeat = if (!allowRepeat) {
                            base?.repeatRule ?: RepeatRule.NONE
                        } else {
                            repeat
                        }
                        onSubmit(title.trim(), note.trim(), startAt, endAt, tagId, reminder, effectiveRepeat)
                    }
                },
            )
            if (onDelete != null || (onComplete != null && base?.done == false)) {
                Spacer(Modifier.height(10.dp))
                LiquidActionRow {
                    if (onDelete != null) {
                        LiquidActionButton(
                            text = "删除",
                            destructive = true,
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                onDelete()
                            },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    if (onComplete != null && base?.done == false) {
                        LiquidActionButton(
                            text = "标记完成",
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onComplete(tagId)
                            },
                            modifier = Modifier.weight(1f),
                        )
                    }

                }
            }
        },
    ) {
        BufferTextField(
            value = title,
            onValueChange = { title = it },
            placeholder = "日程标题",
            modifier = Modifier.fillMaxWidth(),
            textStyle = MaterialTheme.typography.titleSmall,
            prominent = true,
        )
        Spacer(Modifier.height(10.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                DialogDateField(
                    label = "开始",
                    value = startDay.monthDay(),
                    suffix = startDay.weekday(),
                    modifier = Modifier.fillMaxWidth(),
                    onClick = {
                        pickTarget = 0
                        showPicker = true
                    },
                )
                BufferTextField(
                    value = startText,
                    onValueChange = { raw ->
                        startText = raw
                        // 改开始时间 → 结束时间自动 = 开始 + 1 小时；只在这个方向联动，
                        // 改结束时间不会回头动开始时间。输入还没成完整时间（"9:3"）时先不动，
                        // 免得用户每敲一个字符结束框就跳一次。
                        val parsed = parseTime(raw)
                        if (parsed != null) {
                            val next = parsed.plusHours(1)
                            endText = formatTime(next)
                            // plusHours 会自然跨天（23:30 → 00:30），此时小时数变小，
                            // 结束日期跟着挪到次日，保持「结束 = 开始 + 1 天」的语义
                            endDay = if (next.hour < parsed.hour) startDay.plusDays(1) else startDay
                        }
                    },
                    placeholder = "09:30",
                    modifier = Modifier.fillMaxWidth(),
                    isError = startTime == null,
                    keyboardType = KeyboardType.Number,
                )
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                DialogDateField(
                    label = "结束",
                    value = endDay.monthDay(),
                    suffix = endDay.weekday(),
                    modifier = Modifier.fillMaxWidth(),
                    onClick = {
                        pickTarget = 1
                        showPicker = true
                    },
                )
                BufferTextField(
                    value = endText,
                    onValueChange = { endText = it },
                    placeholder = "10:30",
                    modifier = Modifier.fillMaxWidth(),
                    isError = endTime == null,
                    keyboardType = KeyboardType.Number,
                )
            }
        }

        if (startTime == null || endTime == null) {
            Spacer(Modifier.height(4.dp))
            Text(
                text = "请输入有效时间，例如09:30",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.error,
            )
        } else if (startAt != null && endAt != null && endAt <= startAt) {
            Spacer(Modifier.height(4.dp))
            Text(
                text = "结束时间要晚于开始时间",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.error,
            )
        }

        Spacer(Modifier.height(10.dp))
        DialogEditorOptions {
            DialogFieldLabel("提前提醒")
            Spacer(Modifier.height(6.dp))
            ReminderSelector(value = reminder, onChange = { reminder = it })

            if (allowRepeat) {
                Spacer(Modifier.height(12.dp))
                DialogFieldLabel("重复")
                Spacer(Modifier.height(6.dp))
                ChipRow {
                    listOf(
                        RepeatRule.DAILY,
                        RepeatRule.WEEKDAYS,
                        RepeatRule.WEEKLY,
                        RepeatRule.MONTHLY,
                    ).forEach { mode ->
                        PillButton(
                            text = RepeatRule.label(mode),
                            selected = repeatMode == mode,
                            onClick = {
                                repeat = when (mode) {
                                    RepeatRule.DAILY -> RepeatRule.DAILY
                                    RepeatRule.WEEKDAYS -> RepeatRule.WEEKDAYS
                                    RepeatRule.WEEKLY -> RepeatRule.weekly(repeatDays)
                                    else -> RepeatRule.MONTHLY
                                }
                            },
                        )
                    }
                }
                if (repeatMode == RepeatRule.WEEKLY) {
                    Spacer(Modifier.height(8.dp))
                    ChipRow {
                        (1..7).forEach { day ->
                            PillButton(
                                text = "周" + "一二三四五六日"[day - 1],
                                selected = day in repeatDays,
                                onClick = {
                                    val next = if (day in repeatDays) repeatDays - day else repeatDays + day
                                    if (next.isNotEmpty()) {
                                        repeatDays = next
                                        repeat = RepeatRule.weekly(next)
                                    }
                                },
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
            DialogFieldLabel("标签")
            Spacer(Modifier.height(6.dp))
            TagSelector(tags = tags, selectedId = tagId, onSelect = { tagId = it })

            Spacer(Modifier.height(12.dp))
            DialogFieldLabel("备注")
            Spacer(Modifier.height(6.dp))
            BufferTextField(
                value = note,
                onValueChange = { note = it },
                placeholder = "添加备注",
                modifier = Modifier.fillMaxWidth(),
                singleLine = false,
            )
        }
    }

    if (showPicker) {
        MonthPickerDialog(
            dimBackdrop = true,
            initial = if (pickTarget == 0) startDay else endDay,
            onPick = { picked ->
                if (pickTarget == 0) {
                    // 开始日期整体平移时，结束日期跟着平移同样的天数：
                    // 这样「开始 23:30 / 结束次日 00:30」的跨天关系不会被打回同一天
                    val deltaDays = ChronoUnit.DAYS.between(startDay, picked)
                    startDay = picked
                    if (deltaDays != 0L) endDay = endDay.plusDays(deltaDays)
                } else {
                    endDay = if (picked < startDay) startDay else picked
                }
                showPicker = false
            },
            onDismiss = { showPicker = false },
        )
    }
}
