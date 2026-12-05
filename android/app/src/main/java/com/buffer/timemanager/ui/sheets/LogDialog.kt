package com.buffer.timemanager.ui.sheets

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.buffer.timemanager.data.Tag
import com.buffer.timemanager.domain.Clock
import com.buffer.timemanager.domain.atClock
import com.buffer.timemanager.domain.monthDay
import com.buffer.timemanager.domain.toLocalDateTime
import com.buffer.timemanager.domain.weekday
import com.buffer.timemanager.ui.components.BufferTextField
import com.buffer.timemanager.ui.components.LiquidActionButton
import com.buffer.timemanager.ui.components.LiquidActionRow
import com.buffer.timemanager.ui.components.LogTagPicker
import com.buffer.timemanager.ui.components.TapAnchor
import com.buffer.timemanager.ui.components.formatTime
import com.buffer.timemanager.ui.components.parseTime
import java.time.LocalDate

/**
 * 记一笔 / 改一条记录。
 *
 * 时间不再只是一个「多少分钟」的滑块：起止都能点到具体某天的某分钟，
 * 改完时长自动跟着算——记录页和日程卡上看到的都是同一段起止时间。
 */
@Composable
fun LogDialog(
    tags: List<Tag>,
    initialTitle: String,
    initialStartAt: Long,
    initialEndAt: Long,
    initialTagId: Long?,
    initialNote: String = "",
    onSave: (content: String, startAt: Long, endAt: Long, tagId: Long?, note: String) -> Unit,
    onDismiss: () -> Unit,
    onDelete: (() -> Unit)? = null,
    anchor: TapAnchor? = null,
    recentTagIds: List<Long> = emptyList(),
    onCreateTag: ((name: String, onCreated: (Long) -> Unit) -> Unit)? = null,
) {
    val initialStart = initialStartAt.toLocalDateTime()
    val initialEnd = initialEndAt.toLocalDateTime()

    var content by remember { mutableStateOf(initialTitle) }
    var tagId by remember { mutableStateOf(initialTagId) }
    var note by remember { mutableStateOf(initialNote) }
    var startDay by remember { mutableStateOf(initialStart.toLocalDate()) }
    var endDay by remember { mutableStateOf(initialEnd.toLocalDate()) }
    var startText by remember { mutableStateOf(formatTime(initialStart.toLocalTime())) }
    var endText by remember { mutableStateOf(formatTime(initialEnd.toLocalTime())) }
    var pickTarget by remember { mutableStateOf(-1) }
    var showPicker by remember { mutableStateOf(false) }

    val startTime = parseTime(startText)
    val endTime = parseTime(endText)
    val startMillis = startTime?.let { startDay.atClock(it.hour, it.minute) }
    val endMillis = endTime?.let { endDay.atClock(it.hour, it.minute) }
    val invalid = startMillis == null || endMillis == null || endMillis <= startMillis
    val compact = LocalConfiguration.current.screenHeightDp < 640

    BufferDialog(
        onDismiss = onDismiss,
        anchor = anchor,
        title = if (onDelete != null) "改这条记录" else "记一笔",
        titleTrailing = { DialogCloseButton(onDismiss) },
        actions = {
            DialogPrimaryButton(
                text = if (onDelete != null) "保存修改" else "记下来",
                enabled = content.isNotBlank() && !invalid,
                onClick = {
                    if (content.isNotBlank() && startMillis != null && endMillis != null) {
                        onSave(content.trim(), startMillis, endMillis, tagId, note.trim())
                    }
                },
            )
            Spacer(Modifier.height(8.dp))
            LiquidActionRow {
                if (onDelete != null) {
                    LiquidActionButton(
                        text = "删除",
                        onClick = onDelete,
                        modifier = Modifier.weight(1f),
                        destructive = true,
                    )
                }
                LiquidActionButton(
                    text = "取消",
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f),
                )
            }
        },
    ) {
        BufferTextField(
            value = content,
            onValueChange = { content = it },
            placeholder = "做了什么？",
            modifier = Modifier.fillMaxWidth(),
            textStyle = MaterialTheme.typography.titleSmall,
            prominent = true,
        )
        Spacer(Modifier.height(12.dp))
        DialogFieldLabel("起止时间")
        Spacer(Modifier.height(6.dp))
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
                    onValueChange = { startText = it },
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
        if (invalid) {
            Spacer(Modifier.height(4.dp))
            Text(
                text = "结束时间要晚于开始时间",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.error,
            )
        }
        Spacer(Modifier.height(12.dp))
        DialogFieldLabel("标签")
        Spacer(Modifier.height(6.dp))
        LogTagPicker(
            tags = tags,
            selectedTagId = tagId,
            recentTagIds = recentTagIds,
            onSelect = { tagId = it },
            onCreateTag = onCreateTag,
        )
        if (!compact) {
            Spacer(Modifier.height(12.dp))
            DialogFieldLabel("备注")
            Spacer(Modifier.height(6.dp))
            BufferTextField(
                value = note,
                onValueChange = { note = it },
                placeholder = "一句话就够",
                modifier = Modifier.fillMaxWidth(),
                singleLine = false,
            )
        }
    }

    if (showPicker) {
        MonthPickerDialog(
            dimBackdrop = true,
            initial = if (pickTarget == 1) endDay else startDay,
            onPick = { day ->
                if (pickTarget == 1) {
                    endDay = day
                } else {
                    // 改开始日期时把结束日期一起平移，避免「只改了前半段」变成跨好几天
                    val shift = day.toEpochDay() - startDay.toEpochDay()
                    startDay = day
                    endDay = endDay.plusDays(shift)
                }
                showPicker = false
            },
            onDismiss = { showPicker = false },
        )
    }
}
