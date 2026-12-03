package com.buffer.timemanager.ui.sheets

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.buffer.timemanager.data.Tag
import com.buffer.timemanager.ui.components.BufferTextField
import com.buffer.timemanager.ui.components.DurationSelector
import com.buffer.timemanager.ui.components.TagSelector
import com.buffer.timemanager.ui.components.TapAnchor

/**
 * 记一笔：做完之后补一条日志。
 *
 * 只有三个字段（做了什么 / 多久 / 标签），默认值全部预填，回车就能存。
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
        Text(
            text = "花了多久",
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(6.dp))
        DurationSelector(minutes = minutes, onChange = { minutes = it })
        Spacer(Modifier.height(14.dp))
        Text(
            text = "标签",
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(6.dp))
        TagSelector(tags = tags, selectedId = tagId, onSelect = { tagId = it })
    }
}
