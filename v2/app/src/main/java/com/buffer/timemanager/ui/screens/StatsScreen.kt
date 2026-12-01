package com.buffer.timemanager.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.buffer.timemanager.data.ActivityLog
import com.buffer.timemanager.data.ExactEvent
import com.buffer.timemanager.data.FuzzyEvent
import com.buffer.timemanager.data.FuzzyStatus
import com.buffer.timemanager.data.Tag
import com.buffer.timemanager.domain.Statistics
import com.buffer.timemanager.domain.durationTextOf
import com.buffer.timemanager.domain.endMillis
import com.buffer.timemanager.domain.monthDay
import com.buffer.timemanager.domain.overlapsDay
import com.buffer.timemanager.domain.startMillis
import com.buffer.timemanager.ui.components.BufferCard
import com.buffer.timemanager.ui.components.EmptyHint
import com.buffer.timemanager.ui.components.SectionHeader
import java.time.LocalDate
import kotlin.math.roundToInt
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalContext
import com.buffer.timemanager.io.CrashLog

/**
 * 统计页。
 *
 * 刻意不画折线图和环形图：这个 App 想说明的是「时间花在哪儿了」，
 * 柱子和横条就够了，多一种图表只多一层噪音。
 */
@Composable
fun StatsScreen(
    today: LocalDate,
    logs: List<ActivityLog>,
    fuzzies: List<FuzzyEvent>,
    exacts: List<ExactEvent>,
    tags: List<Tag>,
) {
    // 面包屑：崩溃在原生层/渲染线程时，也能知道最后停在哪一页
    val ctx = LocalContext.current
    SideEffect { CrashLog.breadcrumb(ctx, "compose=StatsScreen") }
    val week = remember(logs, tags, today) { Statistics.week(logs, tags, today) }
    val completion = remember(fuzzies) { Statistics.completionRate(fuzzies) }
    val earlyDays = remember(fuzzies) { Statistics.averageEarlyDays(fuzzies) }
    val doneCount = fuzzies.count { it.status == FuzzyStatus.DONE }
    val activeCount = fuzzies.count { it.status == FuzzyStatus.ACTIVE }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 14.dp),
    ) {
        Spacer(Modifier.height(12.dp))
        Text(
            text = "统计",
            style = MaterialTheme.typography.displaySmall,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = "时间花在哪了",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
        )

        Spacer(Modifier.height(14.dp))

        // ---------------- 本周总览 ----------------
        BufferCard(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = "${week.start.monthDay()} – ${week.end.monthDay()}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = durationTextOf(week.totalMinutes.toLong()),
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = "共 ${week.logCount} 条记录 · 日均 ${durationTextOf(week.averagePerDay.toLong())}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Spacer(Modifier.height(14.dp))

            if (!week.hasData) {
                EmptyHint("这周还没有记录。做完一件事顺手记一笔，统计才有东西可看。")
            } else {
                WeekBarChart(week)
            }
        }

        Spacer(Modifier.height(12.dp))

        // ---------------- 标签分布 ----------------
        BufferCard(modifier = Modifier.fillMaxWidth()) {
            SectionHeader(title = "时间花在哪儿", count = week.byTag.size, accent = MaterialTheme.colorScheme.tertiary)
            Spacer(Modifier.height(10.dp))
            if (week.byTag.isEmpty()) {
                EmptyHint("还没有分类数据")
            } else {
                val total = week.totalMinutes.coerceAtLeast(1L)
                week.byTag.forEach { item ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .background(androidx.compose.ui.graphics.Color(item.color), CircleShape),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = item.name,
                            modifier = Modifier.width(52.dp),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                        )
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(8.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant),
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(
                                        if (total <= 0L) {
                                            0.02f
                                        } else {
                                            (item.minutes.toFloat() / total.toFloat()).coerceIn(0.02f, 1f)
                                        },
                                    )
                                    .height(8.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(androidx.compose.ui.graphics.Color(item.color)),
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = durationTextOf(item.minutes.toLong()),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        // ---------------- 缓冲池健康度 ----------------
        BufferCard(modifier = Modifier.fillMaxWidth()) {
            SectionHeader(title = "缓冲池", accent = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                StatTile(label = "完成率", value = "${(completion * 100).roundToInt()}%", modifier = Modifier.weight(1f))
                StatTile(
                    label = "平均提前",
                    value = earlyDays?.let { "${it.roundToInt()} 天" } ?: "—",
                    modifier = Modifier.weight(1f),
                )
                StatTile(label = "在池", value = "$activeCount 件", modifier = Modifier.weight(1f))
            }
            Spacer(Modifier.height(10.dp))
            Text(
                text = when {
                    activeCount == 0 && doneCount == 0 -> "缓冲池还空着。把「不急但不能忘」的事扔进来试试。"
                    completion > 0.6f -> "不错的节奏：大部分模糊日程都在窗口内落地了。"
                    activeCount > doneCount -> "池子里排队的比落地的多，挑一件今天就能做完的。"
                    else -> "已经完成 $doneCount 件。模糊日程的真正价值，是它从没催过你。"
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        Spacer(Modifier.height(12.dp))

        // ---------------- 今日 ----------------
        val todayLogs = remember(logs, today) {
            logs.filter { it.occurredAt > today.startMillis() && it.occurredAt < today.endMillis() }
        }
        val todayDoneExacts = remember(exacts, today) {
            exacts.filter { it.done && it.overlapsDay(today) }.size
        }
        BufferCard(modifier = Modifier.fillMaxWidth()) {
            SectionHeader(title = "今天", accent = MaterialTheme.colorScheme.secondary)
            Spacer(Modifier.height(8.dp))
            Text(
                text = "完成精确日程 $todayDoneExacts 件 · 记了 ${todayLogs.size} 笔账 · 共 ${durationTextOf(todayLogs.sumOf { it.durationMinutes.toLong() })}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }

        Spacer(Modifier.height(96.dp))
    }
}

@Composable
private fun WeekBarChart(week: com.buffer.timemanager.domain.WeekStats) {
    val maxMinutes = week.days.maxOfOrNull { it.minutes }?.toLong()?.coerceAtLeast(1L) ?: 1L
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(124.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        week.days.forEach { day ->
            // 分母 <= 0 或数据异常时给 0，绝不让 NaN 走进 height
            val fraction = if (maxMinutes <= 0L) {
                0f
            } else {
                (day.minutes.toFloat() / maxMinutes.toFloat()).coerceIn(0f, 1f)
            }
            val height = (fraction * 84f).dp
            val barHeight = if (height.value.isFinite() && height.value >= 3f) height else 3.dp
            val barAlpha = if (fraction.isFinite()) (0.35f + 0.5f * fraction).coerceIn(0f, 1f) else 0.35f
            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Bottom,
            ) {
                Text(
                    text = if (day.minutes > 0) "${day.minutes / 60}h" else "",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(3.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(barHeight)
                        .clip(RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp))
                        .background(
                            if (day.minutes > 0) {
                                MaterialTheme.colorScheme.primary.copy(alpha = barAlpha)
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant
                            },
                        ),
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = weekdayChar(day.date.dayOfWeek.value),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

@Composable
private fun StatTile(label: String, value: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
            .padding(horizontal = 10.dp, vertical = 9.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

private fun weekdayChar(value: Int): String = when (value) {
    1 -> "一"
    2 -> "二"
    3 -> "三"
    4 -> "四"
    5 -> "五"
    6 -> "六"
    else -> "日"
}
