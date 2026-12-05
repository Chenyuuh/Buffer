package com.buffer.timemanager.ui.sheets

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.buffer.timemanager.data.FuzzyEvent
import com.buffer.timemanager.data.FuzzyStatus
import com.buffer.timemanager.data.Tag
import com.buffer.timemanager.domain.FuzzyParser
import com.buffer.timemanager.domain.monthDay
import com.buffer.timemanager.domain.urgencyOf
import com.buffer.timemanager.domain.weekday
import com.buffer.timemanager.domain.windowText
import com.buffer.timemanager.ui.components.BufferTextField
import com.buffer.timemanager.ui.components.LiquidActionButton
import com.buffer.timemanager.ui.components.ChipRow
import com.buffer.timemanager.ui.components.LiquidActionRow
import com.buffer.timemanager.ui.components.TapAnchor
import com.buffer.timemanager.ui.components.PillButton
import com.buffer.timemanager.ui.components.TagSelector
import com.buffer.timemanager.ui.components.WaterLevelCard
import java.time.LocalDate

/**
 * 模糊日程编辑器。
 *
 * 这是整个 App 最想说明白的一屏：你不需要决定「哪天做」，
 * 只需要说清「多久之内要弄完」，剩下的交给窗口和水位。
 */
@Composable
fun FuzzyEditorDialog(
    tags: List<Tag>,
    base: FuzzyEvent?,
    today: LocalDate,
    onDismiss: () -> Unit,
    onSubmit: (
        title: String,
        note: String,
        earliest: Long,
        latest: Long,
        tagId: Long?,
    ) -> Unit,
    onDelete: (() -> Unit)?,
    // 同 ExactEditorDialog：完成时把弹窗里选中的标签带出去
    onComplete: ((tagId: Long?) -> Unit)?,
    onPostpone: ((Int) -> Unit)?,
    anchor: TapAnchor? = null,
) {
    val haptics = LocalHapticFeedback.current
    val key = base?.id ?: -1L
    var title by remember(key) { mutableStateOf(base?.title ?: "") }
    var note by remember(key) { mutableStateOf(base?.note ?: "") }
    var tagId by remember(key) { mutableStateOf(base?.tagId) }
    // 默认窗口＝两周之内：最早今天，期望两周后，最晚再宽限一天。
    // 注意 centerDays 是「期望完成点」，不是窗口中点 —— 见 FuzzyParser 顶部说明。
    val defaultSpan = remember(today) { FuzzyParser.defaultSpan(today) }
    var earliest by remember(key) {
        mutableStateOf(base?.earliestEpochDay ?: today.plusDays(defaultSpan.earliestDays).toEpochDay())
    }
    var latest by remember(key) {
        mutableStateOf(base?.latestEpochDay ?: today.plusDays(defaultSpan.latestDays).toEpochDay())
    }
    var targetDay by remember(key) {
        mutableStateOf(base?.latestEpochDay ?: today.plusDays(defaultSpan.centerDays).toEpochDay())
    }
    var spanText by remember(key) { mutableStateOf("") }
    var showPicker by remember { mutableStateOf(false) }
    var pickEarliest by remember { mutableStateOf(true) }

    fun applySpan(span: com.buffer.timemanager.domain.Span) {
        val (from, to) = FuzzyParser.apply(span, today)
        earliest = from
        latest = to
        targetDay = FuzzyParser.targetDate(span, today).toEpochDay()
    }

    val startDate = LocalDate.ofEpochDay(earliest)
    val endDate = LocalDate.ofEpochDay(latest)
    val totalDays = (latest - earliest + 1).coerceAtLeast(1)
    val valid = title.isNotBlank() && latest >= earliest
    val isNew = base == null
    val done = base != null && base.status != FuzzyStatus.ACTIVE

    BufferDialog(
        onDismiss = onDismiss,
        anchor = anchor,
        title = if (isNew) "新建缓冲事项" else "编辑缓冲事项",
        titleTrailing = { DialogCloseButton(onDismiss) },
        actions = {
            DialogPrimaryButton(
                text = if (isNew) "放进缓冲池" else "保存修改",
                enabled = valid,
                onClick = {
                    if (valid) {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        onSubmit(title.trim(), note.trim(), earliest, latest, tagId)
                    }
                },
            )
            if (onDelete != null || (onComplete != null && !done)) {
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
                    if (onComplete != null && !done) {
                        LiquidActionButton(
                            text = "完成了",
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
        Column(modifier = Modifier.fillMaxWidth()) {
            BufferTextField(
                value = title,
                onValueChange = { title = it },
                placeholder = "事项标题",
                modifier = Modifier.fillMaxWidth(),
                textStyle = MaterialTheme.typography.titleSmall,
                prominent = true,
            )

            Spacer(Modifier.height(10.dp))
            DialogFieldLabel("预计用时")
            Spacer(Modifier.height(6.dp))
            BufferTextField(
                value = spanText,
                onValueChange = { input ->
                    spanText = input
                    FuzzyParser.parse(input, today)?.let { applySpan(it) }
                },
                placeholder = "1 个月 / 2 周 / 半年…",
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(6.dp))
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                FuzzyParser.presets.chunked(3).forEach { line ->
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        line.forEach { preset ->
                            PillButton(
                                text = preset.first,
                                selected = spanText == preset.first,
                                onClick = {
                                    spanText = preset.first
                                    FuzzyParser.presetSpan(preset.first, today)?.let { applySpan(it) }
                                },
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            // 窗口预览：一张迷你水位卡，随输入实时变
            val previewTag = tags.firstOrNull { it.id == tagId }
            val preview = remember(title, earliest, latest) {
                FuzzyEvent(
                    id = -1L,
                    title = title.ifBlank { "新事项" },
                    note = "",
                    earliestEpochDay = earliest,
                    latestEpochDay = latest,
                    tagId = null,
                    status = FuzzyStatus.ACTIVE,
                )
            }
            val previewUrgency = remember(preview, today) { urgencyOf(preview, today) }
            WaterLevelCard(
                event = preview,
                urgency = previewUrgency,
                tag = previewTag,
                modifier = Modifier.fillMaxWidth(),
                compact = true,
                height = 92.dp,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = if (targetDay > today.toEpochDay())
                    "预计${LocalDate.ofEpochDay(targetDay).monthDay()} · 共${totalDays}天"
                else "共${totalDays}天",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                DialogDateField(
                    label = "最早",
                    value = startDate.monthDay(),
                    suffix = startDate.weekday(),
                    modifier = Modifier.weight(1f),
                    onClick = {
                        pickEarliest = true
                        showPicker = true
                    },
                )
                Spacer(Modifier.width(8.dp))
                DialogDateField(
                    label = "最晚",
                    value = endDate.monthDay(),
                    suffix = endDate.weekday(),
                    modifier = Modifier.weight(1f),
                    onClick = {
                        pickEarliest = false
                        showPicker = true
                    },
                )
            }

            Spacer(Modifier.height(8.dp))
            DialogEditorOptions {
                DialogFieldLabel("标签")
                Spacer(Modifier.height(6.dp))
                TagSelector(tags = tags, selectedId = tagId, onSelect = { tagId = it })

                Spacer(Modifier.height(12.dp))
                BufferTextField(
                    value = note,
                    onValueChange = { note = it },
                    placeholder = "添加备注",
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = false,
                )

                if (base != null) {
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = "现在的情况：${urgencyOf(base, today).stage.hint}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (onPostpone != null && !done) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "实在做不完就整体往后挪，不算失败",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                        )
                        Spacer(Modifier.height(6.dp))
                        ChipRow {
                            listOf(7 to "推迟一周", 14 to "推迟两周", 30 to "推迟一月").forEach { (days, label) ->
                                PillButton(text = label, onClick = { onPostpone(days) })
                            }
                        }
                    }
                }
            }
        }

    }

    if (showPicker) {
        MonthPickerDialog(
            dimBackdrop = true,
            initial = if (pickEarliest) startDate else endDate,
            onPick = { picked ->
                val epoch = picked.toEpochDay()
                if (pickEarliest) {
                    earliest = epoch
                    if (latest < epoch) latest = epoch
                } else {
                    latest = if (epoch < earliest) earliest else epoch
                }
                targetDay = latest
                showPicker = false
            },
            onDismiss = { showPicker = false },
        )
    }
}
