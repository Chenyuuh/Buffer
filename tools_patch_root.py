import io

p = 'android/app/src/main/java/com/buffer/timemanager/ui/BufferRoot.kt'
s = io.open(p, encoding='utf-8').read()

# ---------- imports ----------
s = s.replace('import androidx.compose.animation.core.tween\n',
              'import androidx.compose.animation.core.animateDpAsState\nimport androidx.compose.animation.core.tween\n')
s = s.replace('import androidx.compose.animation.slideInVertically\n',
              'import androidx.compose.animation.slideInHorizontally\nimport androidx.compose.animation.slideOutHorizontally\n')
s = s.replace('import androidx.compose.foundation.layout.fillMaxWidth\n',
              'import androidx.compose.foundation.layout.fillMaxHeight\nimport androidx.compose.foundation.layout.fillMaxWidth\n')
s = s.replace('import com.buffer.timemanager.ui.components.InsetDivider\n',
              'import com.buffer.timemanager.ui.components.InsetDivider\nimport com.buffer.timemanager.ui.components.TapAnchor\nimport com.buffer.timemanager.ui.components.captureTapAnchor\n')
s = s.replace('import com.buffer.timemanager.ui.theme.BufferTheme\n',
              'import com.buffer.timemanager.ui.theme.BufferTheme\nimport com.buffer.timemanager.ui.theme.Motion\n')
if 'import com.buffer.timemanager.ui.theme.Motion' not in s:
    s = s.replace('import com.buffer.timemanager.ui.sheets.LogDialog\n',
                  'import com.buffer.timemanager.ui.sheets.LogDialog\nimport com.buffer.timemanager.ui.theme.Motion\n')
if 'import com.buffer.timemanager.ui.components.TapAnchor' not in s:
    s = s.replace('import com.buffer.timemanager.ui.components.SectionHeader\n',
                  'import com.buffer.timemanager.ui.components.SectionHeader\nimport com.buffer.timemanager.ui.components.TapAnchor\nimport com.buffer.timemanager.ui.components.captureTapAnchor\n')

# ---------- anchor 状态 ----------
s = s.replace('''    var logForm by remember { mutableStateOf<LogForm?>(null) }''',
              '''    var logForm by remember { mutableStateOf<LogForm?>(null) }

    // 弹窗缩放起点：记录最近一次点击元素的窗口中心
    val anchor = remember { TapAnchor() }''')

# ---------- FAB：今天页不再显示 ----------
s = s.replace('''            if (Tab.entries[tabIndex] == Tab.TODAY || Tab.entries[tabIndex] == Tab.RECORDS) {''',
              '''            if (Tab.entries[tabIndex] != Tab.TODAY) {''')

# ---------- Tab 切换：水平 shared-axis ----------
s = s.replace('''                transitionSpec = {
                    (fadeIn(tween(320)) + slideInVertically(tween(320)) { rise }) togetherWith
                        fadeOut(tween(180))
                },''',
              '''                transitionSpec = {
                    // 向前切页：新页从右侧滑入、旧页往左退出；向后反之。
                    val dir = if (targetState.ordinal >= initialState.ordinal) 1 else -1
                    (slideInHorizontally(
                        animationSpec = tween(Motion.Base, easing = Motion.emphasized),
                    ) { width -> dir * width / 5 } + fadeIn(tween(Motion.Base))) togetherWith
                        (slideOutHorizontally(
                            animationSpec = tween(Motion.Quick, easing = Motion.standard),
                        ) { width -> -dir * width / 5 } + fadeOut(tween(Motion.Quick)))
                },''')

# ---------- 页面传 anchor ----------
s = s.replace('''                        onOpenDayLog = { event ->
                            logForm = LogForm("完成了：${event.title}", 30, event.tagId, event.id, null)
                        },
                    )''', '''                        onOpenDayLog = { event ->
                            logForm = LogForm("完成了：${event.title}", 30, event.tagId, event.id, null)
                        },
                        anchor = anchor,
                    )''')
s = s.replace('''                        onDeleteLog = { log -> scope.launch { repo.deleteLog(log) } },
                    )''', '''                        onDeleteLog = { log -> scope.launch { repo.deleteLog(log) } },
                        anchor = anchor,
                    )''')
s = s.replace('''                    Tab.SETTINGS -> SettingsScreen(
                        container = container,
                        settings = settings,
                    )''', '''                    Tab.SETTINGS -> SettingsScreen(
                        container = container,
                        settings = settings,
                        anchor = anchor,
                    )''')

# ---------- 「记点什么」弹窗：套新外壳 ----------
s = s.replace('''        BufferDialog(onDismiss = { showAddChooser = false }) {
            DialogHeading("记点什么？", "精确、模糊，或者只是记一笔")
            Spacer(Modifier.height(16.dp))
            InsetGroup(modifier = Modifier.fillMaxWidth()) {''',
              '''        BufferDialog(
            onDismiss = { showAddChooser = false },
            anchor = anchor,
            title = "记点什么？",
            subtitle = "精确、模糊，或者只是记一笔",
            actions = {
                DialogSecondaryButton(text = "取消") { showAddChooser = false }
            },
        ) {
            Spacer(Modifier.height(4.dp))
            InsetGroup(modifier = Modifier.fillMaxWidth()) {''')
s = s.replace('''            }
            Spacer(Modifier.height(8.dp))
            DialogSecondaryButton(text = "取消") { showAddChooser = false }
        }
    }''', '''            }
        }
    }''')

# ---------- 其它弹层传 anchor ----------
s = s.replace('''        FuzzyDetailDialog(
            event = event,''', '''        FuzzyDetailDialog(
            anchor = anchor,
            event = event,''')
s = s.replace('''        ExactEditorDialog(
            tags = tags,''', '''        ExactEditorDialog(
            anchor = anchor,
            tags = tags,''')
s = s.replace('''        FuzzyEditorDialog(
            tags = tags,''', '''        FuzzyEditorDialog(
            anchor = anchor,
            tags = tags,''')
s = s.replace('''        LogDialog(
            tags = tags,''', '''        LogDialog(
            anchor = anchor,
            tags = tags,''')
s = s.replace('''        CalendarDialog(
            today = today,''', '''        CalendarDialog(
            anchor = anchor,
            today = today,''')
s = s.replace('''        DayScheduleDialog(
            day = day,''', '''        DayScheduleDialog(
            anchor = anchor,
            day = day,''')

io.open(p, 'w', encoding='utf-8').write(s)
print('bufferroot part1 ok')
