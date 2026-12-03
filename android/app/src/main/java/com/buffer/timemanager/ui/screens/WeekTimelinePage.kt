package com.buffer.timemanager.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.buffer.timemanager.data.ActivityLog
import com.buffer.timemanager.data.ExactEvent
import com.buffer.timemanager.data.FuzzyEvent
import com.buffer.timemanager.data.Tag
import com.buffer.timemanager.domain.Statistics
import com.buffer.timemanager.domain.durationTextOf
import com.buffer.timemanager.domain.monthDay
import com.buffer.timemanager.domain.weekday
import com.buffer.timemanager.ui.components.BufferCard
import com.buffer.timemanager.ui.components.BufferTextField
import com.buffer.timemanager.ui.components.PillButton
import com.buffer.timemanager.ui.sheets.BufferDialog
import com.buffer.timemanager.ui.sheets.CalendarDialog
import com.buffer.timemanager.ui.sheets.DialogSecondaryButton
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.ceil
import kotlin.math.min

/**
 * 周历：一屏一周，固定不滚。
 *
 * 上面一行箭头 + 日期区间（点区间自己挑日子跳周），下面七个日期数字；
 * 剩下的高度全给时间轴。点某一天弹出「左边时间轴、右边当天记录」的详情，
 * 记录可以当场补一句备注——备注只存在记录自己身上。
 */
@Composable
fun WeekTimelinePage(
    today: LocalDate,
    logs: List<ActivityLog>,
    tags: List<Tag>,
    exacts: List<ExactEvent>,
    fuzzies: List<FuzzyEvent>,
    onSaveNote: (ActivityLog, String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var weekOffset by rememberSaveable { mutableStateOf(0) }
    var pickerOpen by remember { mutableStateOf(false) }
    var detailDay by remember { mutableStateOf<LocalDate?>(null) }

    val thisMonday = mondayOf(today)
    val weekStart = thisMonday.plusWeeks(weekOffset.toLong())
    val days = remember(weekStart) { (0L..6L).map { weekStart.plusDays(it) } }
    val weekEnd = days.last()
    val weekLogs = remember(logs, weekStart) {
        val from = weekStart.atStartOfDay(zone()).toInstant().toEpochMilli()
        val to = weekStart.plusWeeks(1).atStartOfDay(zone()).toInstant().toEpochMilli()
        logs.filter { it.occurredAt >= from && it.occurredAt < to }.sortedBy { it.occurredAt }
    }
    val logsByDay = remember(weekLogs) {
        weekLogs.groupBy { Instant.ofEpochMilli(it.occurredAt).atZone(zone()).toLocalDate() }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp),
    ) {
        WeekNavRow(
            weekStart = weekStart,
            weekEnd = weekEnd,
            onPrev = { weekOffset -= 1 },
            onNext = { weekOffset += 1 },
            onPickRange = { pickerOpen = true },
        )
        Spacer(Modifier.height(2.dp))
        DayStrip(
            days = days,
            today = today,
            counts = days.map { logsByDay[it]?.size ?: 0 },
            onClick = { day -> detailDay = day },
        )
        Spacer(Modifier.height(8.dp))
        BufferCard(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            contentPadding = 10,
        ) {
            if (weekLogs.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = "这一周还没有记录",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                    )
                }
            } else {
                WeekTimeline(
                    weekStart = weekStart,
                    logsByDay = logsByDay,
                    tags = tags,
                    onLogClick = { log ->
                        detailDay = Instant.ofEpochMilli(log.occurredAt).atZone(zone()).toLocalDate()
                    },
                )
            }
        }
        Spacer(Modifier.height(10.dp))
    }

    if (pickerOpen) {
        CalendarDialog(
            today = weekStart,
            exacts = exacts,
            fuzzies = fuzzies,
            onDismiss = { pickerOpen = false },
            onPick = { picked ->
                weekOffset = (picked.minusDays((picked.dayOfWeek.value - 1).toLong()).toEpochDay() - thisMonday.toEpochDay())
                    .floorDiv(7L)
                    .toInt()
                pickerOpen = false
            },
        )
    }

    detailDay?.let { day ->
        DayDetailDialog(
            day = day,
            logs = logsByDay[day].orEmpty(),
            tags = tags,
            onSaveNote = onSaveNote,
            onDismiss = { detailDay = null },
        )
    }
}

private fun zone(): ZoneId = ZoneId.systemDefault()

private fun mondayOf(date: LocalDate): LocalDate =
    date.minusDays((date.dayOfWeek.value - 1).toLong())

private fun rangeText(start: LocalDate, end: LocalDate): String {
    return if (start.month == end.month) {
        "${start.monthValue}月${start.dayOfMonth}日 – ${end.dayOfMonth}日"
    } else {
        "${start.monthValue}月${start.dayOfMonth}日 – ${end.monthValue}月${end.dayOfMonth}日"
    }
}

/** 固定的导航条：左箭头、右箭头夹着居中的日期区间，高度写死 36dp。 */
@Composable
private fun WeekNavRow(
    weekStart: LocalDate,
    weekEnd: LocalDate,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onPickRange: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(36.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ArrowButton(Icons.Rounded.ChevronLeft, "上一周", onPrev)
        Row(
            modifier = Modifier
                .weight(1f)
                .height(30.dp)
                .clip(CircleShape)
                .background(
                    MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f),
                )
                .border(
                    width = 0.6.dp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f),
                    shape = CircleShape,
                )
                .clickable(onClick = onPickRange),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Text(
                text = rangeText(weekStart, weekEnd),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
                maxLines = 1,
            )
        }
        ArrowButton(Icons.Rounded.ChevronRight, "下一周", onNext)
    }
}

@Composable
private fun ArrowButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    description: String,
    onClick: () -> Unit,
) {
    IconButton(onClick = onClick, modifier = Modifier.size(36.dp)) {
        Icon(
            imageVector = icon,
            contentDescription = description,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** 七个日期数字；今天实心圆。下面没有星期几的小字，高度省给时间轴。 */
@Composable
private fun DayStrip(
    days: List<LocalDate>,
    today: LocalDate,
    counts: List<Int>,
    onClick: (LocalDate) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(44.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Spacer(Modifier.width(28.dp))
        days.forEachIndexed { index, day ->
            val isToday = day == today
            val hasLogs = counts.getOrElse(index) { 0 } > 0
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clickable { onClick(day) },
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .background(
                            if (isToday) {
                                MaterialTheme.colorScheme.onSurface.copy(alpha = 0.9f)
                            } else {
                                Color.Transparent
                            },
                            CircleShape,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = day.dayOfMonth.toString(),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = if (isToday) FontWeight.Bold else FontWeight.Medium,
                        color = if (isToday) {
                            MaterialTheme.colorScheme.surface
                        } else {
                            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.82f)
                        },
                    )
                }
                if (!isToday && hasLogs) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 1.dp)
                            .size(4.dp)
                            .background(MaterialTheme.colorScheme.tertiary.copy(alpha = 0.7f), CircleShape),
                    )
                }
            }
        }
    }
}

/** 一周时间轴：列 = 七天，点/竖线 = 记录，颜色取标签色。 */
@Composable
private fun WeekTimeline(
    weekStart: LocalDate,
    logsByDay: Map<LocalDate, List<ActivityLog>>,
    tags: List<Tag>,
    onLogClick: (ActivityLog) -> Unit,
) {
    val allLogs = logsByDay.values.flatten()
    val window = remember(allLogs) { hourWindow(allLogs) }
    val density = LocalDensity.current

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val gutter = 28.dp
        val colWidth = (maxWidth - gutter) / 7
        val spanMinutes = ((window.second - window.first) * 60f).coerceAtLeast(60f)

        fun yOf(minute: Int): Dp {
            val offset = ((minute - window.first * 60).toFloat() / spanMinutes).coerceIn(0f, 1f)
            return maxHeight * offset
        }

        Canvas(modifier = Modifier.fillMaxSize()) {
            val gutterPx = with(density) { gutter.toPx() }
            val colPx = with(density) { colWidth.toPx() }

            // 横向小时线
            var hour = window.first
            while (hour <= window.second) {
                val y = with(density) { yOf(hour * 60).toPx() }
                drawLine(
                    color = Color.Gray.copy(alpha = 0.10f),
                    start = Offset(gutterPx, y),
                    end = Offset(size.width, y),
                    strokeWidth = 1f,
                )
                hour += 1
            }
            // 每日竖线
            for (i in 0..7) {
                val x = gutterPx + colPx * i
                drawLine(
                    color = Color.Gray.copy(alpha = 0.08f),
                    start = Offset(x, 0f),
                    end = Offset(x, size.height),
                    strokeWidth = 1f,
                )
            }
            // 今天的列底色
            val todayIndex = (LocalDate.now().toEpochDay() - weekStart.toEpochDay()).toInt()
            if (todayIndex in 0..6) {
                drawRect(
                    color = Color.Gray.copy(alpha = 0.05f),
                    topLeft = Offset(gutterPx + colPx * todayIndex, 0f),
                    size = androidx.compose.ui.geometry.Size(colPx, size.height),
                )
            }
            // 左侧整点刻度（每 2 小时）
            hour = window.first
            while (hour <= window.second) {
                val y = with(density) { yOf(hour * 60).toPx() }
                drawLine(
                    color = Color.Gray.copy(alpha = 0.22f),
                    start = Offset(gutterPx - with(density) { 4.dp.toPx() }, y),
                    end = Offset(gutterPx, y),
                    strokeWidth = 1f,
                )
                hour += 2
            }
        }

        // 刻度文字
        var labelHour = window.first
        while (labelHour <= window.second) {
            Text(
                text = hm(labelHour * 60),
                modifier = Modifier.offset(y = yOf(labelHour * 60) - 6.dp),
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
            )
            labelHour += 2
        }

        // 事件
        logsByDay.forEach { (day, dayLogs) ->
            val index = (day.toEpochDay() - weekStart.toEpochDay()).toInt()
            if (index !in 0..6) return@forEach
            dayLogs.forEach { log ->
                val zoned = Instant.ofEpochMilli(log.occurredAt).atZone(zone())
                val minute = zoned.hour * 60 + zoned.minute
                val top = yOf(minute)
                val color = Color(Statistics.tagColorOf(tags, log.tagId))
                val durationPx = (log.durationMinutes / spanMinutes) * maxHeight.value
                val barHeight = (durationPx.dp).coerceIn(0.dp, maxHeight - top)

                if (log.durationMinutes >= 10) {
                    Box(
                        modifier = Modifier
                            .offset(x = gutter + colWidth * index + colWidth / 2 - 1.5.dp, y = top)
                            .width(3.dp)
                            .height(barHeight)
                            .background(color.copy(alpha = 0.38f), RoundedCornerShape(2.dp)),
                    )
                }
                Box(
                    modifier = Modifier
                        .offset(x = gutter + colWidth * index + colWidth / 2 - 14.dp, y = top - 14.dp)
                        .size(28.dp)
                        .clickable { onLogClick(log) },
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .size(11.dp)
                            .background(color, CircleShape)
                            .border(
                                1.5.dp,
                                MaterialTheme.colorScheme.surface.copy(alpha = 0.9f),
                                CircleShape,
                            ),
                    )
                }
            }
        }
    }
}

/** 当天详情：左时间轴、右记录列表；点记录展开备注输入。 */
@Composable
private fun DayDetailDialog(
    day: LocalDate,
    logs: List<ActivityLog>,
    tags: List<Tag>,
    onSaveNote: (ActivityLog, String) -> Unit,
    onDismiss: () -> Unit,
) {
    BufferDialog(
        onDismiss = onDismiss,
        title = "${day.monthDay()} ${day.weekday()}",
        subtitle = if (logs.isEmpty()) "这一天还没有记录" else "点一条记录，可以补一句备注",
        actions = {
            DialogSecondaryButton(text = "关闭", onClick = onDismiss)
        },
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(340.dp),
        ) {
            MiniTimeline(
                logs = logs,
                tags = tags,
                modifier = Modifier
                    .width(44.dp)
                    .fillMaxHeight(),
            )
            Spacer(Modifier.width(10.dp))
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                logs.forEach { log ->
                    DayLogItem(log = log, tags = tags, onSaveNote = onSaveNote)
                }
                Spacer(Modifier.height(6.dp))
            }
        }
    }
}

@Composable
private fun DayLogItem(
    log: ActivityLog,
    tags: List<Tag>,
    onSaveNote: (ActivityLog, String) -> Unit,
) {
    var editing by remember(log.id) { mutableStateOf(false) }
    var draft by remember(log.id, log.note) { mutableStateOf(log.note) }
    val color = Color(Statistics.tagColorOf(tags, log.tagId))
    val zoned = Instant.ofEpochMilli(log.occurredAt).atZone(zone())

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable { editing = !editing }
            .padding(horizontal = 8.dp, vertical = 7.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .background(color, CircleShape),
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = hm(zoned.hour * 60 + zoned.minute),
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = log.content,
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = durationTextOf(log.durationMinutes.toLong()),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
            )
        }
        if (log.note.isNotBlank()) {
            Text(
                text = log.note,
                modifier = Modifier.padding(start = 20.dp, top = 3.dp),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
            )
        }
        if (editing) {
            Spacer(Modifier.height(8.dp))
            BufferTextField(
                value = draft,
                onValueChange = { draft = it },
                placeholder = "备注（比如：和谁、做到哪一步）",
                singleLine = true,
                textStyle = MaterialTheme.typography.bodySmall,
            )
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PillButton(
                    text = "取消",
                    onClick = {
                        draft = log.note
                        editing = false
                    },
                    modifier = Modifier.weight(1f),
                )
                PillButton(
                    text = "保存",
                    onClick = {
                        onSaveNote(log, draft.trim())
                        editing = false
                    },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

/** 左侧迷你时间轴：一条竖线 + 每条记录一个点，位置按当天时间比例。 */
@Composable
private fun MiniTimeline(logs: List<ActivityLog>, tags: List<Tag>, modifier: Modifier = Modifier) {
    val window = remember(logs) { hourWindow(logs, minimumSpan = 8) }
    Canvas(modifier = modifier) {
        val centerX = size.width / 2f
        drawLine(
            color = Color.Gray.copy(alpha = 0.25f),
            start = Offset(centerX, 0f),
            end = Offset(centerX, size.height),
            strokeWidth = 1f,
            cap = StrokeCap.Round,
        )
        val span = ((window.second - window.first) * 60f).coerceAtLeast(60f)
        logs.forEach { log ->
            val zoned = Instant.ofEpochMilli(log.occurredAt).atZone(zone())
            val minute = zoned.hour * 60 + zoned.minute
            val fraction = ((minute - window.first * 60).toFloat() / span).coerceIn(0f, 1f)
            val y = size.height * fraction
            drawCircle(
                color = Color(Statistics.tagColorOf(tags, log.tagId)),
                radius = 4.dp.toPx(),
                center = Offset(centerX, y),
            )
            drawCircle(
                color = Color.White.copy(alpha = 0.8f),
                radius = 4.dp.toPx(),
                center = Offset(centerX, y),
                style = Stroke(width = 1.2f),
            )
        }
    }
}

/** 时间轴窗口：最少 8–22 点，有更早/更晚的记录就向外扩。 */
private fun hourWindow(logs: List<ActivityLog>, minimumSpan: Int = 6): Pair<Int, Int> {
    if (logs.isEmpty()) return 8 to 22
    var start = 8
    var end = 22
    logs.forEach { log ->
        val zoned = Instant.ofEpochMilli(log.occurredAt).atZone(zone())
        start = min(start, zoned.hour)
        val endMinute = zoned.hour * 60 + zoned.minute + log.durationMinutes
        end = maxOf(end, ceil(endMinute / 60f).toInt())
    }
    start = start.coerceIn(0, 23)
    end = end.coerceIn(1, 24)
    if (end - start < minimumSpan) {
        end = (start + minimumSpan).coerceAtMost(24)
        if (end - start < minimumSpan) start = (end - minimumSpan).coerceAtLeast(0)
    }
    return start to end
}

private fun hm(minute: Int): String {
    val h = (minute / 60) % 24
    val m = minute % 60
    return "%02d:%02d".format(h, m)
}
