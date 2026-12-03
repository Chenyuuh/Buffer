import io, re

p = 'android/app/src/main/java/com/buffer/timemanager/ui/sheets/FuzzyEditorDialog.kt'
s = io.open(p, encoding='utf-8').read()

# ---------- 1. 打开：换成新外壳 + actions ----------
old_open = '''    BufferDialog(onDismiss = onDismiss) {
        DialogHeading(
            title = when {
                isNew -> "新建缓冲事项"
                else -> "编辑缓冲事项"
            },
            subtitle = "给一个时间窗口，窗口里哪天做都行",
        )
        Spacer(Modifier.height(12.dp))

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 430.dp)
                .verticalScroll(rememberScrollState()),
        ) {
'''
new_open = '''    BufferDialog(
        onDismiss = onDismiss,
        anchor = anchor,
        title = if (isNew) "新建缓冲事项" else "编辑缓冲事项",
        subtitle = "给一个时间窗口，窗口里哪天做都行",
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
                    if (onComplete != null && !done) {
                        DialogTextButton(
                            text = "完成了",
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
        Column(modifier = Modifier.fillMaxWidth()) {
'''
assert old_open in s, 'open'
s = s.replace(old_open, new_open)

# ---------- 2. 收尾：删掉旧的底部按钮块 ----------
old_tail = '''
        Spacer(Modifier.height(14.dp))
        DialogPrimaryButton(
            text = if (isNew) "放进缓冲池" else "保存修改",
            enabled = valid,
            onClick = {
                if (valid) {
                    onSubmit(title.trim(), note.trim(), earliest, latest, tagId)
                }
            },
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row {
                if (onDelete != null) {
                    SheetTextAction(
                        text = "删除",
                        color = MaterialTheme.colorScheme.error,
                        onClick = onDelete,
                    )
                }
                if (onComplete != null && !done) {
                    SheetTextAction(
                        text = "完成了",
                        color = MaterialTheme.colorScheme.primary,
                        onClick = onComplete,
                    )
                }
            }
            SheetTextAction(
                text = "取消",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                onClick = onDismiss,
            )
        }
    }
'''
new_tail = '''
    }
'''
assert old_tail in s, 'tail'
s = s.replace(old_tail, new_tail)

# ---------- 3. 删掉 SheetTextAction ----------
i = s.find('/** 弹窗底部的小号文字动作，胶囊底、无边框。 */')
assert i > 0, 'SheetTextAction doc'
s = s[:i].rstrip() + '\n'

io.open(p, 'w', encoding='utf-8').write(s)
print('fuzzy editor patched')
