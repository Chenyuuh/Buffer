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
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.buffer.timemanager.data.ActivityLog
import com.buffer.timemanager.data.Tag
import com.buffer.timemanager.domain.Statistics
import com.buffer.timemanager.domain.durationTextOf
import com.buffer.timemanager.ui.components.BufferCard
import com.buffer.timemanager.ui.components.EmptyMark
import com.buffer.timemanager.ui.components.PillButton
import com.buffer.timemanager.ui.sheets.BufferDialog
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

private val TimelineHeight = 420.dp
private val GutterWidth = 34.dp

/**
 * 周历：把本周记录过的事按「周一到周日 × 一天里的时刻」摆到时间轴上。
 *
 * 只画本人记下的东西，不猜、不补空档——留白本身就是一种信息。
 */
@Composable
fun WeekTimelinePage(
    today: LocalDate,
    logs: List<ActivityLog>,
    tags: List<Tag>,
    modifier: Modifier = Modifier,
) {
    val zone = remember { ZoneId.systemDefault() }
    val weekStart = remember(today) { today.minusDays((today.dayOfWeek.value - 1).toLong()) }
    val days = remember(weekStart) { (0..6).map { weekStart.plusDays(it.toLong()) } }
    val weekLogs = remember(logs, weekStart, zone) {
        val from = weekStart.atStartOfDay(zone).toInstant().toEpochMilli()
        val to = weekStart.plusDays(7).atStartOfDay(zone).toInstant().toEpochMilli()
        logs.filter { it.occurredAt >= from && it.occurredAt < to }
    }
    var selected by remember { mutableStateOf<ActivityLog?>(null) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 14.dp),
    ) {
        Spacer(Modifier.height(2.dp))
        WeekSummaryCard(weekLogs, zone)
        Spacer(Modifier.height(12.dp))
        if (weekLogs.isEmpty()) {
            EmptyWeekCard()
        } else {
            BufferCard(modifier = Modifier.fillMaxWidth(), contentPadding = 14) {
                DayHeader(days = days, today = today)
                Spacer(Modifier.height(8.dp))
                Timeline(
                    days = days,
                    logs = weekLogs,
                    tags = tags,
                    today = today,
                    zone = zone,
                    onSelect = { selected = it },
                )
                val usedTags = weekLogs
                    .mapNotNull { log -> tags.firstOrNull { it.id == log.tagId } }
                    .distinctBy { it.id }
                if (usedTags.isNotEmpty()) {
                    Spacer(Modifier.height(10.dp))
                    TagLegend(usedTags.take(4))
                }
            }
        }
        Spacer(Modifier.height(96.dp))
    }

    selected?.let { log ->
        LogDetailDialog(
            log = log,
            tags = tags,
            zone = zone,
            onDismiss = { selected = null },
        )
    }
}

@Composable
private fun WeekSummaryCard(logs: List<ActivityLog>, zone: ZoneId) {
    val totalMinutes = logs.sumOf { it.durationMinutes.toLong() }
    val busiest = remember(logs, zone) {
        logs.groupBy { Instant.ofEpochMilli(it.occurredAt).atZone(zone).toLocalDate() }
            .maxByOrNull { entry -> entry.value.sumOf { it.durationMinutes } }
    }
    BufferCard(modifier = Modifier.fillMaxWidth(), contentPadding = 18) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = "本周记录",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    text = "${logs.size} 笔 · ${durationTextOf(totalMinutes)}",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            if (busiest != null) {
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = "最忙的一天",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = "${weekdayShort(busiest.key)} · ${durationTextOf(busiest.value.sumOf { it.durationMinutes }.toLong())}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }
    }
}

@Composable
private fun EmptyWeekCard() {
    BufferCard(modifier = Modifier.fillMaxWidth(), contentPadding = 18) {
        EmptyMark(Icons.Rounded.CalendarMonth, widthFraction = 0.55f)
        Text(
            text = "本周还没有记录",
            modifier = Modifier.fillMaxWidth(),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = "在记录页点「记一笔」，或完成一条日程，这里就会长出来。",
            modifier = Modifier.fillMaxWidth(),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun DayHeader(days: List<LocalDate>, today: LocalDate) {
    Row(modifier = Modifier.fillMaxWidth()) {
        Spacer(Modifier.width(GutterWidth))
        days.forEach { day ->
            val isToday = day == today
            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = weekdayShort(day),
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                )
                Spacer(Modifier.height(3.dp))
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .clip(CircleShape)
                        .then(
                            if (isToday) {
                                Modifier.background(MaterialTheme.colorScheme.onSurface)
                            } else {
                                Modifier
                            },
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "${day.dayOfMonth}",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isToday) {
                            MaterialTheme.colorScheme.surface
                        } else {
                            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f)
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun Timeline(
    days: List<LocalDate>,
    logs: List<ActivityLog>,
    tags: List<Tag>,
    today: LocalDate,
    zone: ZoneId,
    onSelect: (ActivityLog) -> Unit,
) {
    val window = remember(logs, zone) { hourWindow(logs, zone) }
    val startHour = window.first
    val endHour = window.second
    val spanMinutes = ((endHour - startHour) * 60).coerceAtLeast(1)
    val gridColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.16f)
    val todayTint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.035f)

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .height(TimelineHeight),
    ) {
        val columnWidth = (maxWidth - GutterWidth) / 7f

        fun yOf(minute: Int): Dp =
            ((minute - startHour * 60).toFloat() / spanMinutes * TimelineHeight.value).dp

        Canvas(Modifier.fillMaxSize()) {
            val gutterPx = GutterWidth.toPx()
            val columnPx = (size.width - gutterPx) / 7f
            val lineWidth = 1.dp.toPx()

            days.forEachIndexed { index, day ->
                if (day == today) {
                    drawRect(
                        color = todayTint,
                        topLeft = Offset(gutterPx + columnPx * index, 0f),
                        size = Size(columnPx, size.height),
                    )
                }
            }
            for (hour in startHour..endHour) {
                val y = (hour - startHour).toFloat() / (endHour - startHour) * size.height
                drawLine(gridColor, Offset(gutterPx, y), Offset(size.width, y), lineWidth)
            }
            for (index in 0..7) {
                val x = gutterPx + columnPx * index
                drawLine(
                    gridColor.copy(alpha = gridColor.alpha * 0.6f),
                    Offset(x, 0f),
                    Offset(x, size.height),
                    lineWidth,
                )
            }
        }

        var hour = startHour
        while (hour < endHour) {
            val y = (yOf(hour * 60) - 6.dp).coerceAtLeast(0.dp)
            Text(
                text = "$hour:00",
                modifier = Modifier
                    .offset(x = 0.dp, y = y)
                    .width(GutterWidth - 6.dp),
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
                textAlign = TextAlign.End,
            )
            hour += 2
        }

        logs.forEach { log ->
            val date = Instant.ofEpochMilli(log.occurredAt).atZone(zone).toLocalDate()
            val dayIndex = ChronoUnit.DAYS.between(days.first(), date).toInt()
            if (dayIndex !in 0..6) return@forEach

            val time = Instant.ofEpochMilli(log.occurredAt).atZone(zone).toLocalTime()
            val startMinute = time.hour * 60 + time.minute
            val yTop = yOf(startMinute).coerceIn(0.dp, TimelineHeight - 12.dp)
            val centerX = GutterWidth + columnWidth * (dayIndex + 0.5f)
            val color = Color(Statistics.tagColorOf(tags, log.tagId))

            if (log.durationMinutes >= 10) {
                val endMinute = startMinute + log.durationMinutes
                val yBottom = yOf(endMinute).coerceIn(yTop + 8.dp, TimelineHeight)
                Box(
                    modifier = Modifier
                        .offset(x = centerX - 1.5.dp, y = yTop + 5.dp)
                        .width(3.dp)
                        .height(yBottom - yTop - 5.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(color.copy(alpha = 0.22f)),
                )
            }

            Box(
                modifier = Modifier
                    .offset(x = centerX - 12.dp, y = yTop - 12.dp)
                    .size(24.dp)
                    .clip(CircleShape)
                    .clickable { onSelect(log) },
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(11.dp)
                        .clip(CircleShape)
                        .background(color)
                        .border(
                            width = 2.dp,
                            color = Color.White.copy(alpha = 0.92f),
                            shape = CircleShape,
                        ),
                )
            }
        }
    }
}

@Composable
private fun TagLegend(tags: List<Tag>) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        tags.forEach { tag ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(Color(tag.color)),
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    text = tag.name,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                )
            }
        }
    }
}

@Composable
private fun LogDetailDialog(
    log: ActivityLog,
    tags: List<Tag>,
    zone: ZoneId,
    onDismiss: () -> Unit,
) {
    val time = Instant.ofEpochMilli(log.occurredAt).atZone(zone)
    val day = time.toLocalDate()
    val start = time.toLocalTime()
    val startMinute = start.hour * 60 + start.minute
    val range = if (log.durationMinutes > 0) {
        "${hm(startMinute)} – ${hm(startMinute + log.durationMinutes)}"
    } else {
        hm(startMinute)
    }
    val source = when {
        log.exactEventId != null -> "精确日程"
        log.fuzzyEventId != null -> "缓冲事项"
        else -> "记录页"
    }
    BufferDialog(
        onDismiss = onDismiss,
        title = log.content,
        subtitle = "${day.monthValue}月${day.dayOfMonth}日 ${weekdayShort(day)}",
        actions = {
            PillButton(
                text = "知道了",
                onClick = onDismiss,
                modifier = Modifier.fillMaxWidth(),
            )
        },
    ) {
        DetailRow("时间", range)
        DetailRow("时长", if (log.durationMinutes > 0) durationTextOf(log.durationMinutes.toLong()) else "未记时长")
        DetailRow("分类", Statistics.tagNameOf(tags, log.tagId))
        DetailRow("来自", source)
    }
}

@Composable
private fun DetailRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.weight(1f))
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

/** 起止小时：有记录就贴着记录开窗，没记录给 8–22 的常规区间。 */
private fun hourWindow(logs: List<ActivityLog>, zone: ZoneId): Pair<Int, Int> {
    if (logs.isEmpty()) return 8 to 22
    var minMinute = 24 * 60
    var maxMinute = 0
    logs.forEach { log ->
        val time = Instant.ofEpochMilli(log.occurredAt).atZone(zone).toLocalTime()
        val start = time.hour * 60 + time.minute
        minMinute = minOf(minMinute, start)
        maxMinute = maxOf(maxMinute, start + log.durationMinutes.coerceAtLeast(0))
    }
    val startHour = (minMinute / 60).coerceIn(0, 8)
    var endHour = ((maxMinute + 59) / 60).coerceIn(8, 24)
    if (endHour - startHour < 6) endHour = (startHour + 6).coerceAtMost(24)
    return startHour to endHour
}

private fun hm(minuteOfDay: Int): String {
    val minute = ((minuteOfDay % (24 * 60)) + 24 * 60) % (24 * 60)
    return "%02d:%02d".format(minute / 60, minute % 60)
}

private fun weekdayShort(date: LocalDate): String = when (date.dayOfWeek.value) {
    1 -> "周一"
    2 -> "周二"
    3 -> "周三"
    4 -> "周四"
    5 -> "周五"
    6 -> "周六"
    else -> "周日"
}
