package com.buffer.timemanager.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.buffer.timemanager.data.Tag

/**
 * 「记一笔」弹窗专用的胶囊选择件。
 *
 * 为什么单独一个文件、而不是改 [ChipRow]：ChipRow 是横向滚动版，被精确日程的提醒档位
 * （ExactEditorDialog）和模糊日程的预设（FuzzyEditorDialog）复用着；那两处数量固定、能滚，
 * 改成换行会把它们的布局一起改掉。这里只服务记一笔弹窗：数量可变、必须换行、绝不裁切。
 */

/** 自动换行的胶囊行：放不下就掉到下一行，任何时候都不出现横向滚动/裁切。 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WrapChipRow(
    modifier: Modifier = Modifier,
    horizontalSpacing: Dp = 8.dp,
    verticalSpacing: Dp = 8.dp,
    maxPerRow: Int = Int.MAX_VALUE,
    // 故意不暴露 FlowRowScope：它是 @ExperimentalLayoutApi，写进签名会把 opt-in
    // 传播到每个调用点（本文件就因为这点编译失败过）。胶囊不需要 scope 里的任何东西。
    content: @Composable () -> Unit,
) {
    FlowRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(horizontalSpacing),
        verticalArrangement = Arrangement.spacedBy(verticalSpacing),
        // 行内上限只是兜底：真正决定换行的是可用宽度（320dp 窄屏一行大约 3 颗）。
        // 默认不限；时长那排传 4，免得宽屏把 7 颗挤成一条很长很难点的行。
        maxItemsInEachRow = maxPerRow,
    ) {
        content()
    }
}

// ---------------------------------------------------------------------------
// 时长
// ---------------------------------------------------------------------------

/** 常用时长（分钟）。60 及以上按「小时」表述，见 [durationLabel]。 */
val DurationPresets: List<Int> = listOf(15, 30, 45, 60, 90, 120)

const val MinDurationMinutes = 1
const val MaxDurationMinutes = 1440

/** 15 → "15 分"，60 → "1 小时"，90 → "1.5 小时"，120 → "2 小时"。 */
fun durationLabel(minutes: Int): String = when {
    minutes < 60 -> "$minutes 分"
    minutes % 60 == 0 -> "${minutes / 60} 小时"
    else -> {
        val hours = minutes / 60
        val rest = minutes % 60
        if (rest == 30) "${hours}.5 小时" else "$hours 小时 $rest 分"
    }
}

/**
 * 时长胶囊：预设值 + 末尾「自定义」。点「自定义」在本行下方就地展开输入框
 * （不是新弹窗），输入 1…1440 分；合法时该值就是当前时长，并把预设全部取消选中。
 *
 * 编辑旧记录时若 [minutes] 不是预设值，首次进入就自动展开并回填 —— 否则用户会看到
 * 一排「没选中任何一项」的胶囊，也不知道原来的 25 分钟去哪了。
 */
@Composable
fun DurationPicker(
    minutes: Int,
    onChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val focus = LocalFocusManager.current
    val startsCustom = minutes > 0 && minutes !in DurationPresets
    var expanded by remember { mutableStateOf(startsCustom) }
    var text by remember { mutableStateOf(if (startsCustom) minutes.toString() else "") }

    val parsed = text.toIntOrNull()
    val typed = parsed?.takeIf { it in MinDurationMinutes..MaxDurationMinutes }
    // 正在输入且合法：这个值就是当前时长，自定义胶囊显示 "N 分" 并高亮。
    // 一律用「N 分」而不借用 durationLabel：90 分 和「1.5 小时」必须看起来是两回事。
    val customLabel = when {
        expanded && typed != null -> "$typed 分"
        !expanded && minutes > 0 && minutes !in DurationPresets -> "$minutes 分"
        else -> "自定义"
    }
    val customSelected = (expanded && typed != null) ||
        (!expanded && minutes > 0 && minutes !in DurationPresets)

    Column(modifier = modifier.fillMaxWidth()) {
        WrapChipRow(maxPerRow = 4) {
            DurationPresets.forEach { value ->
                PillButton(
                    text = durationLabel(value),
                    selected = !customSelected && minutes == value,
                    onClick = {
                        // 改成预设值时收起自定义输入：这时「当前时长」就是这颗预设胶囊
                        expanded = false
                        onChange(value)
                    },
                )
            }
            PillButton(
                text = customLabel,
                selected = customSelected,
                onClick = {
                    if (expanded) {
                        expanded = false
                    } else {
                        // 重新展开时以「已定下来的时长」为准，不带上一次没敲完的草稿
                        text = if (minutes > 0 && minutes !in DurationPresets) minutes.toString() else ""
                        expanded = true
                    }
                },
            )
        }

        if (expanded) {
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BufferTextField(
                    value = text,
                    onValueChange = { raw ->
                        // 只收数字，最多 4 位（1440），越界的值留在框里等用户改，不悄悄吞掉
                        val digits = raw.filter { it.isDigit() }.take(4)
                        text = digits
                        digits.toIntOrNull()
                            ?.takeIf { it in MinDurationMinutes..MaxDurationMinutes }
                            ?.let(onChange)
                    },
                    placeholder = "分钟",
                    modifier = Modifier.width(76.dp),
                    textAlign = TextAlign.End,
                    keyboardType = KeyboardType.Number,
                    isError = parsed != null && parsed !in MinDurationMinutes..MaxDurationMinutes,
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "分",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    softWrap = false,
                )
                Spacer(Modifier.weight(1f))
                PillButton(
                    text = "完成",
                    enabled = parsed != null,
                    onClick = {
                        val value = (parsed ?: minutes).coerceIn(MinDurationMinutes, MaxDurationMinutes)
                        text = value.toString()
                        onChange(value)
                        focus.clearFocus()
                        expanded = false
                    },
                )
            }
            Spacer(Modifier.height(4.dp))
            Text(
                text = "可填 1–1440 分",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

// ---------------------------------------------------------------------------
// 标签
// ---------------------------------------------------------------------------

private const val MaxTagNameLength = 12

/**
 * 标签胶囊：未分类 → 最近用过的 3 个 → 其余 → ＋新建。
 *
 * [recentTagIds] 由 BufferRoot 从 allLogs 里算好传进来（dialog 内不再订阅第二条数据流）。
 * [onCreateTag] 为空表示不允许新建（本弹窗永远给得到，留空是为了组件本身能单测/复用）。
 */
@Composable
fun LogTagPicker(
    tags: List<Tag>,
    selectedTagId: Long?,
    recentTagIds: List<Long>,
    onSelect: (Long?) -> Unit,
    onCreateTag: ((name: String, onCreated: (Long) -> Unit) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val focus = LocalFocusManager.current
    var creating by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }

    val tagById = remember(tags) { tags.associateBy { it.id } }
    val recentTags = remember(tags, recentTagIds) {
        recentTagIds.mapNotNull { tagById[it] }
    }
    val recentSet = remember(recentTags) { recentTags.map { it.id }.toSet() }
    val restTags = remember(tags, recentSet) { tags.filter { it.id !in recentSet } }
    val ordered = remember(recentTags, restTags) { recentTags + restTags }

    Column(modifier = modifier.fillMaxWidth()) {
        WrapChipRow {
            PillButton(
                text = "未分类",
                selected = selectedTagId == null,
                accent = MaterialTheme.colorScheme.outline,
                onClick = { onSelect(null) },
            )
            ordered.forEach { tag ->
                PillButton(
                    text = tag.name,
                    selected = selectedTagId == tag.id,
                    accent = tagColorOf(tag),
                    onClick = { onSelect(tag.id) },
                )
            }
            if (onCreateTag != null) {
                PillButton(
                    text = if (creating) "取消" else "＋ 新建",
                    selected = creating,
                    onClick = {
                        creating = !creating
                        if (!creating) name = ""
                    },
                )
            }
        }

        if (creating && onCreateTag != null) {
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BufferTextField(
                    value = name,
                    onValueChange = { name = it.take(MaxTagNameLength) },
                    placeholder = "新标签名称",
                    modifier = Modifier.weight(1f),
                    keyboardType = KeyboardType.Text,
                )
                Spacer(Modifier.width(8.dp))
                PillButton(
                    text = "确定",
                    enabled = name.isNotBlank(),
                    onClick = {
                        val trimmed = name.trim()
                        if (trimmed.isNotEmpty()) {
                            name = ""
                            creating = false
                            focus.clearFocus()
                            onCreateTag(trimmed) { id -> onSelect(id) }
                        }
                    },
                )
            }
            Spacer(Modifier.height(4.dp))
            Text(
                text = "最多 $MaxTagNameLength 个字",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}
