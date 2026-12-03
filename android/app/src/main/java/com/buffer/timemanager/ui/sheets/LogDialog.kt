package com.buffer.timemanager.ui.sheets

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import com.buffer.timemanager.data.Tag
import com.buffer.timemanager.ui.components.BufferTextField
import com.buffer.timemanager.ui.components.DurationPicker
import com.buffer.timemanager.ui.components.LogTagPicker
import com.buffer.timemanager.ui.components.TapAnchor

/**
 * 记一笔：做完之后补一条日志。
 *
 * 只有三个字段（做了什么 / 多久 / 标签），默认值全部预填，回车就能存。
 *
 * 时长和标签都用「换行胶囊 + 就地展开输入框」：[DurationPicker] / [LogTagPicker]。
 * 弹窗仍然是 DialogShell 的三段式（固定标题 / 可滚内容 / 固定按钮），所以标签多到换三四行
 * 时，「记下来」和「先不记」也不会被顶出屏幕 —— 内容是滚的，按钮是钉住的。
 *
 * @param recentTagIds BufferRoot 从 allLogs 里算好的「最近用过的标签」（最多 3 个，新的在前）。
 *   不在这里再订阅一条数据流：弹窗不该为了一份排序去重新收集全表日志。
 * @param onCreateTag 新建标签。签名里的回调把新行 id 交回来，用于建完立刻选中；
 *   为空表示禁止新建（正常入口永远给得到）。
 */
@Composable
fun LogDialog(
    tags: List<Tag>,
    initialTitle: String,
    initialMinutes: Int,
    initialTagId: Long?,
    onSave: (content: String, minutes: Int, tagId: Long?) -> Unit,
    onDismiss: () -> Unit,
    anchor: TapAnchor? = null,
    recentTagIds: List<Long> = emptyList(),
    onCreateTag: ((name: String, onCreated: (Long) -> Unit) -> Unit)? = null,
) {
    var content by remember { mutableStateOf(initialTitle) }
    var minutes by remember { mutableStateOf(initialMinutes) }
    var tagId by remember { mutableStateOf(initialTagId) }
    val haptics = LocalHapticFeedback.current

    BufferDialog(
        onDismiss = onDismiss,
        anchor = anchor,
        title = "记一笔",
        subtitle = "做完了什么、大概花了多久",
        actions = {
            DialogPrimaryButton(
                text = "记下来",
                enabled = content.isNotBlank(),
                onClick = {
                    if (content.isNotBlank()) {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        onSave(content.trim(), minutes, tagId)
                    }
                },
            )
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                DialogTextButton(
                    text = "先不记",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    onClick = onDismiss,
                )
            }
        },
    ) {
        BufferTextField(
            value = content,
            onValueChange = { content = it },
            placeholder = "做了什么？例如：把周报写完",
            modifier = Modifier.fillMaxWidth(),
            textStyle = MaterialTheme.typography.titleSmall,
        )
        Spacer(Modifier.height(14.dp))
        DialogFieldLabel("花了多久")
        Spacer(Modifier.height(6.dp))
        DurationPicker(minutes = minutes, onChange = { minutes = it })
        Spacer(Modifier.height(14.dp))
        DialogFieldLabel("标签")
        Spacer(Modifier.height(6.dp))
        LogTagPicker(
            tags = tags,
            selectedTagId = tagId,
            recentTagIds = recentTagIds,
            onSelect = { tagId = it },
            onCreateTag = onCreateTag,
        )
    }
}
