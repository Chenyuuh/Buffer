package com.buffer.timemanager.ui.sheets

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.buffer.timemanager.data.Todo
import com.buffer.timemanager.ui.components.BufferTextField
import com.buffer.timemanager.ui.components.LiquidActionButton
import com.buffer.timemanager.ui.components.LiquidActionRow
import kotlinx.coroutines.delay

/**
 * 随手记弹窗：和「说一句」同一套 BufferDialog，展开/收拢跟随点击位置。
 */
@Composable
fun TodoComposerDialog(
    visible: Boolean,
    todos: List<Todo>,
    onDismiss: () -> Unit,
    onAdd: (String) -> Unit,
    onToggle: (Todo) -> Unit,
    onDelete: (Todo) -> Unit,
) {
    if (!visible) return
    val focus = remember { FocusRequester() }
    var draft by remember { mutableStateOf("") }

    LaunchedEffect(Unit) {
        delay(180)
        runCatching { focus.requestFocus() }
    }

    BufferDialog(
        onDismiss = onDismiss,
        title = "随手记",
        scrollContent = false,
        actions = {
            val dismissDialog = LocalDialogDismiss.current
            LiquidActionRow {
                LiquidActionButton(
                    text = "关闭",
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f),
                )
                LiquidActionButton(
                    text = "记下来",
                    onClick = {
                        val text = draft.trim()
                        if (text.isNotEmpty()) {
                            onAdd(text)
                            draft = ""
                            dismissDialog?.invoke()
                        }
                    },
                    modifier = Modifier.weight(1.4f),
                    filled = draft.isNotBlank(),
                    enabled = draft.isNotBlank(),
                )
            }
        },
    ) {
        BufferTextField(
            value = draft,
            onValueChange = { draft = it },
            placeholder = "随手记一句",
            modifier = Modifier.fillMaxWidth(),
            focusRequester = focus,
            singleLine = true,
        )
        if (todos.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .heightIn(max = 220.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                todos.forEach { todo ->
                    TodoRow(todo = todo, onToggle = { onToggle(todo) }, onDelete = { onDelete(todo) })
                }
            }
        }
    }
}

@Composable
private fun TodoRow(todo: Todo, onToggle: () -> Unit, onDelete: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 38.dp)
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(26.dp)
                .clickable(onClick = onToggle),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .size(19.dp)
                    .background(
                        if (todo.done) MaterialTheme.colorScheme.primary else Color.Transparent,
                        CircleShape,
                    )
                    .border(
                        1.5.dp,
                        if (todo.done) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
                        CircleShape,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                if (todo.done) {
                    Icon(
                        Icons.Rounded.Check,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(12.dp),
                    )
                }
            }
        }
        Spacer(Modifier.width(8.dp))
        Text(
            text = todo.content,
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodyMedium,
            color = if (todo.done) {
                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
            } else {
                MaterialTheme.colorScheme.onSurface
            },
            textDecoration = if (todo.done) TextDecoration.LineThrough else null,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Box(
            modifier = Modifier
                .size(28.dp)
                .clickable(onClick = onDelete),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "×",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
            )
        }
    }
}
