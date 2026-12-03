import io

p = 'android/app/src/main/java/com/buffer/timemanager/ui/sheets/CalendarDialog.kt'
s = io.open(p, encoding='utf-8').read()
n = 0

# ---- A. MonthPickerDialog ----
old_a = '''    BufferDialog(onDismiss = onDismiss) {
        DialogHeading("选日期", "${month.year} 年 ${month.monthValue} 月")
        Spacer(Modifier.height(10.dp))
        MonthSwitcher(
            month = month,
            onPrev = { month = month.minusMonths(1) },
            onNext = { month = month.plusMonths(1) },
        )
        Spacer(Modifier.height(6.dp))
        WeekLabelRow()
        MonthGrid(
            month = month,
            today = today,
            selected = initial,
            onPick = { onPick(it) },
        )
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            TextButton(onClick = { month = YearMonth.from(today) }) {
                Text("回到今天", style = MaterialTheme.typography.labelMedium)
            }
            TextButton(onClick = onDismiss) {
                Text("取消", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
'''
new_a = '''    BufferDialog(
        onDismiss = onDismiss,
        title = "选日期",
        subtitle = "${month.year} 年 ${month.monthValue} 月",
        actions = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                DialogTextButton(
                    text = "回到今天",
                    color = MaterialTheme.colorScheme.primary,
                    onClick = { month = YearMonth.from(today) },
                )
                DialogTextButton(
                    text = "取消",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    onClick = onDismiss,
                )
            }
        },
    ) {
        MonthSwitcher(
            month = month,
            onPrev = { month = month.minusMonths(1) },
            onNext = { month = month.plusMonths(1) },
        )
        Spacer(Modifier.height(6.dp))
        WeekLabelRow()
        MonthGrid(
            month = month,
            today = today,
            selected = initial,
            onPick = { onPick(it) },
        )
    }
'''
assert old_a in s
s = s.replace(old_a, new_a); n += 1

# ---- B. CalendarDialog ----
old_b = '''    BufferDialog(onDismiss = onDismiss) {
        DialogHeading("日历", "蓝点＝精确日程，绿点＝缓冲窗口覆盖到这一天")
        Spacer(Modifier.height(10.dp))
        MonthSwitcher(
            month = month,
            onPrev = { month = month.minusMonths(1) },
            onNext = { month = month.plusMonths(1) },
        )
        Spacer(Modifier.height(6.dp))
        WeekLabelRow()
        MonthGrid(
            month = month,
            today = today,
            selected = null,
            exactDates = exactDates,
            fuzzyDates = fuzzyDates,
            onPick = onPick,
        )
        Spacer(Modifier.height(8.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            TextButton(onClick = { month = YearMonth.from(today) }) {
                Text("回到今天", style = MaterialTheme.typography.labelMedium)
            }
            TextButton(onClick = onDismiss) {
                Text("关闭", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
'''
new_b = '''    BufferDialog(
        onDismiss = onDismiss,
        title = "日历",
        subtitle = "蓝点＝精确日程，绿点＝缓冲窗口覆盖到这一天",
        actions = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                DialogTextButton(
                    text = "回到今天",
                    color = MaterialTheme.colorScheme.primary,
                    onClick = { month = YearMonth.from(today) },
                )
                DialogTextButton(
                    text = "关闭",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    onClick = onDismiss,
                )
            }
        },
    ) {
        MonthSwitcher(
            month = month,
            onPrev = { month = month.minusMonths(1) },
            onNext = { month = month.plusMonths(1) },
        )
        Spacer(Modifier.height(6.dp))
        WeekLabelRow()
        MonthGrid(
            month = month,
            today = today,
            selected = null,
            exactDates = exactDates,
            fuzzyDates = fuzzyDates,
            onPick = onPick,
        )
    }
'''
assert old_b in s
s = s.replace(old_b, new_b); n += 1

# ---- C. DayScheduleDialog ----
old_c = '''    BufferDialog(onDismiss = onDismiss) {
        DialogHeading("${day.monthValue} 月 ${day.dayOfMonth} 日", day.weekday())
        Spacer(Modifier.height(10.dp))
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .height(320.dp)
                .verticalScroll(rememberScrollState()),
        ) {'''
new_c = '''    BufferDialog(
        onDismiss = onDismiss,
        title = "${day.monthValue} 月 ${day.dayOfMonth} 日",
        subtitle = day.weekday(),
        actions = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.weight(1f)) {
                    DialogSecondaryButton(text = "关闭", onClick = onDismiss)
                }
                Box(Modifier.weight(1f)) {
                    DialogPrimaryButton(text = "加一个日程", onClick = onAddExact)
                }
            }
        },
    ) {
        // 高度交给外壳的 weight(1f, fill = false) + 外层滚动，不再写死 320dp，
        // 否则横屏 / 三键导航下底部按钮会被切掉。
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
        ) {'''
assert old_c in s
s = s.replace(old_c, new_c); n += 1

# 精确日程行：ripple → 按压缩放
old_d = '''                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                            .clickable { onExactClick(event) },'''
new_d = '''                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                            .tapScale { onExactClick(event) },'''
assert old_d in s
s = s.replace(old_d, new_d); n += 1

# 底部按钮区已移入 actions，去掉原来的 Row(TextButton)
old_e = '''        }
        Spacer(Modifier.height(10.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(onClick = onDismiss, modifier = Modifier.weight(1f)) {
                Text("关闭", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            TextButton(onClick = onAddExact, modifier = Modifier.weight(1f)) {
                Text("加一个精确日程", style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}'''
new_e = '''        }
    }
}'''
assert old_e in s
s = s.replace(old_e, new_e); n += 1

# imports
s = s.replace('import androidx.compose.foundation.clickable\n', '')
s = s.replace('import androidx.compose.material3.TextButton\n', '')
s = s.replace('import com.buffer.timemanager.domain.weekday\n',
              'import com.buffer.timemanager.domain.weekday\nimport com.buffer.timemanager.ui.components.tapScale\n')

io.open(p, 'w', encoding='utf-8').write(s)
print('calendar edits:', n)
