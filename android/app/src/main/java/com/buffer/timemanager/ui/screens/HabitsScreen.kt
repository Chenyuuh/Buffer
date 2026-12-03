package com.buffer.timemanager.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.buffer.timemanager.data.Habit
import com.buffer.timemanager.data.HabitCheckIn
import com.buffer.timemanager.data.TagPalette
import com.buffer.timemanager.ui.components.BufferCard
import com.buffer.timemanager.ui.components.BufferTextField
import com.buffer.timemanager.ui.components.ConfirmDialog
import com.buffer.timemanager.ui.components.InsetDivider
import com.buffer.timemanager.ui.components.InsetGroup
import com.buffer.timemanager.ui.components.InsetRow
import com.buffer.timemanager.ui.components.LiquidActionButton
import com.buffer.timemanager.ui.components.LiquidActionRow
import com.buffer.timemanager.ui.components.PillButton
import com.buffer.timemanager.ui.components.liquidPress
import com.buffer.timemanager.ui.tour.tourAnchor
import androidx.compose.foundation.combinedClickable
import com.buffer.timemanager.ui.sheets.BufferDialog
import com.buffer.timemanager.ui.sheets.DialogPrimaryButton
import com.buffer.timemanager.ui.sheets.DialogSecondaryButton
import com.buffer.timemanager.ui.sheets.DialogTextButton
import com.buffer.timemanager.ui.theme.LocalIsDarkTheme
import java.time.LocalDate
import java.time.YearMonth

private enum class HabitView(val label: String) {
    LIST("清单"),
    CARD("卡片"),
    CALENDAR("日历"),
    HEAT("热力"),
}

/**
 * Deepen 的另一半：习惯。
 *
 * 番茄钟管「这一小时我在不在」，习惯管「这件事我今天做没做」。
 * 两种记录落在不同的表里，互不影响。
 */
@Composable
fun HabitsScreen(
    today: LocalDate,
    habits: List<Habit>,
    checkIns: List<HabitCheckIn>,
    onToggle: (Habit, LocalDate, Int) -> Unit,
    onSaveHabit: (Habit) -> Unit,
    onDeleteHabit: (Habit) -> Unit,
    onOpenFocus: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var view by rememberSaveable { mutableStateOf(HabitView.LIST) }
    var adding by rememberSaveable { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<Habit?>(null) }

    val counts = remember(checkIns) {
        checkIns.associate { (it.habitId to it.epochDay) to it.count }
    }
    val totalToday = habits.count { (counts[it.id to today.toEpochDay()] ?: 0) >= it.dailyGoal }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 14.dp),
    ) {
        DeepenHeader(focus = false, onToggle = onOpenFocus)

        Spacer(Modifier.height(16.dp))
        Row(
            modifier = Modifier.tourAnchor("deepen.habit"),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                HabitView.entries.forEach { v ->
                    PillButton(
                        text = v.label,
                        onClick = { view = v },
                        selected = view == v,
                    )
                }
            }
            Spacer(Modifier.weight(1f))
            val addSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .liquidPress(addSource, scale = 0.90f)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f))
                    .clickable(
                        interactionSource = addSource,
                        indication = null,
                    ) { adding = true },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Rounded.Add,
                    contentDescription = "新建习惯",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                )
            }
        }

        Spacer(Modifier.height(14.dp))

        if (habits.isEmpty()) {
            BufferCard(Modifier.fillMaxWidth(), contentPadding = 22) {
                Text(
                    text = "还没有习惯",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "从一个每天都能做到的小事开始：读 10 页、喝够水、动一动。点右上角的 + 添加。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                )
                Spacer(Modifier.height(14.dp))
                DialogSecondaryButton(text = "添加第一个习惯", onClick = { adding = true })
            }
        } else {
            when (view) {
                HabitView.LIST -> HabitList(habits, counts, today, onToggle) { deleting = it }
                HabitView.CARD -> HabitCards(habits, counts, today, onToggle) { deleting = it }
                HabitView.CALENDAR -> HabitCalendars(habits, counts, today, onToggle)
                HabitView.HEAT -> HabitHeat(habits, counts, today)
            }
        }

        Spacer(Modifier.height(20.dp))
        Text(
            text = "长按一个习惯可以删除",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
            modifier = Modifier.fillMaxWidth(),
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(110.dp))
    }

    if (adding) {
        HabitEditorDialog(
            onDismiss = { adding = false },
            onSave = {
                adding = false
                onSaveHabit(it)
            },
        )
    }

    deleting?.let { habit ->
        ConfirmDialog(
            title = "删除「${habit.name}」？",
            text = "这个习惯的打卡记录会一起删掉，不能恢复。",
            confirmLabel = "删除",
            destructive = true,
            onConfirm = {
                deleting = null
                onDeleteHabit(habit)
            },
            onDismiss = { deleting = null },
        )
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
private fun Modifier.combinedClickableLongPress(onLongClick: () -> Unit): Modifier =
    this.combinedClickable(onClick = {}, onLongClick = onLongClick)

@Composable
private fun HabitList(
    habits: List<Habit>,
    counts: Map<Pair<Long, Long>, Int>,
    today: LocalDate,
    onToggle: (Habit, LocalDate, Int) -> Unit,
    onLongPress: (Habit) -> Unit,
) {
    InsetGroup(modifier = Modifier.fillMaxWidth()) {
        habits.forEachIndexed { index, habit ->
            if (index > 0) InsetDivider()
            val count = counts[habit.id to today.toEpochDay()] ?: 0
            HabitRow(habit, count, today, onToggle, onLongPress)
        }
    }
}

@Composable
private fun HabitRow(
    habit: Habit,
    count: Int,
    today: LocalDate,
    onToggle: (Habit, LocalDate, Int) -> Unit,
    onLongPress: (Habit) -> Unit,
) {
    val done = count >= habit.dailyGoal
    InsetRow(minHeight = 66.dp) {
        Box(Modifier.combinedClickableLongPress { onLongPress(habit) }) {
            HabitEmoji(habit, 38.dp)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = habit.name,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(3.dp))
            Text(
                text = "今日 $count / ${habit.dailyGoal} ${habit.unit}",
                style = MaterialTheme.typography.labelSmall,
                color = if (done) Color(habit.color) else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
            )
        }
        Spacer(Modifier.width(10.dp))
        CheckOrb(habit, count, done) { onToggle(habit, today, count) }
    }
}

@Composable
private fun HabitCards(
    habits: List<Habit>,
    counts: Map<Pair<Long, Long>, Int>,
    today: LocalDate,
    onToggle: (Habit, LocalDate, Int) -> Unit,
    onLongPress: (Habit) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        habits.chunked(2).forEach { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                pair.forEach { habit ->
                    val count = counts[habit.id to today.toEpochDay()] ?: 0
                    HabitCard(habit, count, today, onToggle, onLongPress, Modifier.weight(1f))
                }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun HabitCard(
    habit: Habit,
    count: Int,
    today: LocalDate,
    onToggle: (Habit, LocalDate, Int) -> Unit,
    onLongPress: (Habit) -> Unit,
    modifier: Modifier = Modifier,
) {
    val ratio = (count.toFloat() / habit.dailyGoal).coerceIn(0f, 1f)
    val done = count >= habit.dailyGoal
    BufferCard(modifier, contentPadding = 14) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.combinedClickableLongPress { onLongPress(habit) }) {
                HabitEmoji(habit, 34.dp)
            }
            Spacer(Modifier.width(9.dp))
            Text(
                text = habit.name,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
        }
        Spacer(Modifier.height(14.dp))
        Box(Modifier.fillMaxWidth().height(96.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val stroke = 7.dp.toPx()
                val radius = (minOf(size.width, size.height) - stroke) / 2f
                drawCircle(
                    color = Color(habit.color).copy(alpha = 0.16f),
                    radius = radius,
                    style = Stroke(width = stroke),
                )
                if (ratio > 0f) {
                    drawArc(
                        color = Color(habit.color),
                        startAngle = -90f,
                        sweepAngle = 360f * ratio,
                        useCenter = false,
                        style = Stroke(width = stroke, cap = StrokeCap.Round),
                    )
                }
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = if (done) "完成" else "${(ratio * 100).toInt()}%",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = "$count/${habit.dailyGoal}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            repeat(7) { offset ->
                val day = today.minusDays((6 - offset).toLong())
                val dayCount = 0 // 这里只画「今天」的进度，周视图在日历里
                Box(
                    Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(
                            if (day == today && count > 0) Color(habit.color)
                            else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f)
                        ),
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        CheckOrb(habit, count, done, Modifier.fillMaxWidth().height(36.dp)) {
            onToggle(habit, today, count)
        }
    }
}

@Composable
private fun HabitCalendars(
    habits: List<Habit>,
    counts: Map<Pair<Long, Long>, Int>,
    today: LocalDate,
    onToggle: (Habit, LocalDate, Int) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        habits.take(3).forEach { habit ->
            var month by remember(habit.id) { mutableStateOf(YearMonth.from(today)) }
            BufferCard(Modifier.fillMaxWidth(), contentPadding = 16) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    HabitEmoji(habit, 30.dp)
                    Spacer(Modifier.width(9.dp))
                    Text(
                        text = habit.name,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(Modifier.weight(1f))
                    Text(
                        text = "${month.year} / ${month.monthValue}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                    )
                    Spacer(Modifier.width(10.dp))
                    MonthArrow("‹") { month = month.minusMonths(1) }
                    Spacer(Modifier.width(10.dp))
                    MonthArrow("›") { month = month.plusMonths(1) }
                }
                Spacer(Modifier.height(12.dp))
                Row(Modifier.fillMaxWidth()) {
                    listOf("S", "M", "T", "W", "T", "F", "S").forEach { label ->
                        Text(
                            text = label,
                            modifier = Modifier.weight(1f),
                            textAlign = TextAlign.Center,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                MonthGrid(habit, month, counts, today, onToggle)
            }
        }
        if (habits.size > 3) {
            Text(
                text = "还有 ${habits.size - 3} 个习惯，切到「清单」看全部",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
                modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun MonthArrow(text: String, onClick: () -> Unit) {
    Box(
        Modifier
            .size(24.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun MonthGrid(
    habit: Habit,
    month: YearMonth,
    counts: Map<Pair<Long, Long>, Int>,
    today: LocalDate,
    onToggle: (Habit, LocalDate, Int) -> Unit,
) {
    val first = month.atDay(1)
    val offset = first.dayOfWeek.value % 7 // 周日 = 0
    val days = month.lengthOfMonth()
    val cells = offset + days
    val rows = (cells + 6) / 7

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        repeat(rows) { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                repeat(7) { col ->
                    val index = row * 7 + col
                    val dayOfMonth = index - offset + 1
                    Box(Modifier.weight(1f).aspectRatio(1f), contentAlignment = Alignment.Center) {
                        if (dayOfMonth in 1..days) {
                            val day = month.atDay(dayOfMonth)
                            val count = counts[habit.id to day.toEpochDay()] ?: 0
                            val done = count >= habit.dailyGoal
                            val future = day.isAfter(today)
                            Box(
                                modifier = Modifier
                                    .fillMaxSize(0.86f)
                                    .clip(CircleShape)
                                    .background(
                                        when {
                                            done -> Color(habit.color)
                                            day == today -> Color(habit.color).copy(alpha = 0.16f)
                                            else -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.04f)
                                        }
                                    )
                                    .clickable(enabled = !future && habit.id != 0L) { onToggle(habit, day, count) },
                                contentAlignment = Alignment.Center,
                            ) {
                                if (done) {
                                    Icon(
                                        Icons.Rounded.Check,
                                        contentDescription = null,
                                        tint = Color.White.copy(alpha = 0.95f),
                                        modifier = Modifier.size(13.dp),
                                    )
                                } else {
                                    Text(
                                        text = dayOfMonth.toString(),
                                        fontSize = 10.sp,
                                        color = if (day == today) MaterialTheme.colorScheme.onSurface
                                        else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = if (future) 0.3f else 0.75f),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HabitHeat(
    habits: List<Habit>,
    counts: Map<Pair<Long, Long>, Int>,
    today: LocalDate,
) {
    val weeks = 14
    val end = today
    val start = end.minusDays((end.dayOfWeek.value % 7).toLong() + (weeks - 1) * 7L)
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        habits.forEach { habit ->
            BufferCard(Modifier.fillMaxWidth(), contentPadding = 14) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    HabitEmoji(habit, 28.dp)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = habit.name,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(Modifier.weight(1f))
                    Icon(
                        Icons.Rounded.LocalFireDepartment,
                        contentDescription = null,
                        tint = Color(habit.color),
                        modifier = Modifier.size(15.dp),
                    )
                    Spacer(Modifier.width(3.dp))
                    Text(
                        text = "连续 ${streakOf(habit, counts, today)} 天",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                    )
                }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    repeat(weeks) { w ->
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            repeat(7) { d ->
                                val day = start.plusDays((w * 7 + d).toLong())
                                val count = counts[habit.id to day.toEpochDay()] ?: 0
                                val ratio = (count.toFloat() / habit.dailyGoal).coerceIn(0f, 1f)
                                Box(
                                    Modifier
                                        .size(9.dp)
                                        .clip(RoundedCornerShape(2.dp))
                                        .background(
                                            when {
                                                day.isAfter(today) -> Color.Transparent
                                                ratio > 0f -> Color(habit.color).copy(alpha = 0.25f + 0.7f * ratio)
                                                else -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f)
                                            }
                                        ),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CheckOrb(
    habit: Habit,
    count: Int,
    done: Boolean,
    modifier: Modifier = Modifier.size(34.dp),
    onToggle: () -> Unit,
) {
    Box(
        modifier = modifier
            .clip(CircleShape)
            .background(if (done) Color(habit.color) else Color(habit.color).copy(alpha = 0.10f))
            .border(
                width = if (done) 0.dp else 1.2.dp,
                color = if (done) Color.Transparent else Color(habit.color).copy(alpha = 0.45f),
                shape = CircleShape,
            )
            .clickable(onClick = onToggle),
        contentAlignment = Alignment.Center,
    ) {
        if (done) {
            Icon(
                Icons.Rounded.Check,
                contentDescription = "已完成",
                tint = Color.White,
                modifier = Modifier.size(18.dp),
            )
        } else {
            Text(
                text = if (habit.dailyGoal > 1) "$count/${habit.dailyGoal}" else "打卡",
                fontSize = 10.sp,
                color = Color(habit.color),
            )
        }
    }
}

@Composable
private fun HabitEmoji(habit: Habit, size: androidx.compose.ui.unit.Dp) {
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(Color(habit.color).copy(alpha = 0.14f)),
        contentAlignment = Alignment.Center,
    ) {
        Text(text = habit.emoji, fontSize = (size.value * 0.5f).sp)
    }
}

private fun streakOf(habit: Habit, counts: Map<Pair<Long, Long>, Int>, today: LocalDate): Int {
    var day = today
    var streak = 0
    // 今天还没打卡不算断：从昨天接着数
    if ((counts[habit.id to day.toEpochDay()] ?: 0) < habit.dailyGoal) {
        day = day.minusDays(1)
    }
    while (true) {
        val count = counts[habit.id to day.toEpochDay()] ?: 0
        if (count >= habit.dailyGoal) {
            streak++
            day = day.minusDays(1)
        } else {
            break
        }
        if (streak > 3650) break
    }
    return streak
}

/**
 * 新建习惯：名字、图标、每天目标次数、颜色。
 * 不做提醒——提醒属于日程，习惯只负责「今天有没有做」。
 */
@Composable
fun HabitEditorDialog(
    onDismiss: () -> Unit,
    onSave: (Habit) -> Unit,
) {
    var name by remember { mutableStateOf("") }
    var emoji by remember { mutableStateOf("🌱") }
    var goal by remember { mutableIntStateOf(1) }
    var customGoal by remember { mutableStateOf("") }
    var customMode by remember { mutableStateOf(false) }
    var color by remember { mutableStateOf(TagPalette.colorFor(1)) }
    val dark = LocalIsDarkTheme.current

    BufferDialog(
        onDismiss = onDismiss,
        title = "新建习惯",

        actions = {
            DialogPrimaryButton(text = "添加", enabled = name.isNotBlank()) {
                onSave(
                    Habit(
                        name = name.trim(),
                        emoji = emoji,
                        color = color,
                        dailyGoal = if (customMode) {
                            customGoal.toIntOrNull()?.coerceIn(1, 99) ?: 1
                        } else {
                            goal
                        },
                    )
                )
            }
            LiquidActionRow {
                LiquidActionButton(
                    text = "取消",
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f),
                )
                LiquidActionButton(
                    text = "添加",
                    enabled = name.isNotBlank(),
                    filled = true,
                    onClick = {
                        onSave(
                            Habit(
                                name = name.trim(),
                                emoji = emoji,
                                color = color,
                                dailyGoal = if (customMode) {
                                    customGoal.toIntOrNull()?.coerceIn(1, 99) ?: 1
                                } else {
                                    goal
                                },
                            )
                        )
                    },
                    modifier = Modifier.weight(1.2f),
                )
            }
        },
    ) {
        BufferTextField(
            value = name,
            onValueChange = { name = it },
            placeholder = "比如：读 10 页书",
        )
        Spacer(Modifier.height(16.dp))
        Text(
            text = "图标",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("🌱", "📖", "🏃", "💧", "🧘", "🎹", "🛏️", "🍎").forEach { e ->
                Box(
                    Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(if (e == emoji) Color(color).copy(alpha = if (dark) 0.30f else 0.18f) else Color.Transparent)
                        .clickable { emoji = e },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(e, fontSize = 17.sp)
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        Text(
            text = "每天的目标",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            (1..4).forEach { n ->
                PillButton(
                    text = "$n 次",
                    onClick = { goal = n; customMode = false },
                    selected = !customMode && goal == n,
                )
            }
            PillButton(
                text = "自定义",
                onClick = { customMode = true },
                selected = customMode,
            )
        }
        if (customMode) {
            Spacer(Modifier.height(10.dp))
            BufferTextField(
                value = customGoal,
                onValueChange = { input -> customGoal = input.filter { it.isDigit() }.take(2) },
                placeholder = "每天几次？",
                keyboardType = KeyboardType.Number,
            )
        }
        Spacer(Modifier.height(16.dp))
        Text(
            text = "颜色",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            TagPalette.colors.forEach { c ->
                Box(
                    Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(Color(c))
                        .border(
                            width = if (c == color) 2.dp else 0.dp,
                            color = MaterialTheme.colorScheme.onSurface,
                            shape = CircleShape,
                        )
                        .clickable { color = c },
                )
            }
        }
    }
}
