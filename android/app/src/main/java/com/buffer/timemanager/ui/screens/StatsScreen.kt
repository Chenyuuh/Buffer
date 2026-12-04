package com.buffer.timemanager.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
import com.buffer.timemanager.io.CrashLog
import com.buffer.timemanager.ui.components.BufferCard
import com.buffer.timemanager.ui.components.PageHeader
import com.buffer.timemanager.ui.components.PillButton
import com.buffer.timemanager.ui.components.liquidPress
import com.buffer.timemanager.ui.tour.tourAnchor
import com.buffer.timemanager.ui.components.EmptyMark
import com.buffer.timemanager.ui.components.SectionHeader
import com.buffer.timemanager.ui.theme.LocalIsDarkTheme
import kotlinx.coroutines.launch
import java.time.LocalDate
import kotlin.math.roundToInt

/** 统计页的三种看法，点右上角那个胶囊循环切换。 */
private enum class StatsMode(val label: String, val icon: ImageVector) {
    OVERVIEW("统计", Icons.Rounded.Insights),
    RECEIPT("生活小票", Icons.AutoMirrored.Rounded.ReceiptLong),
    WEEK("周历", Icons.Rounded.CalendarMonth),
}

/**
 * 统计页。
 *
 * 默认还是原来那三块（时间花在哪儿、缓冲池、今天）；
 * 右上角按顺序切出「生活小票」和「周历」。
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
    hiddenUsageApps: List<String> = emptyList(),
    todayHiddenUsageApps: List<String> = emptyList(),
    todayHiddenUsageDay: Long = 0L,
    onHideUsageApp: (String, Boolean) -> Unit = { _, _ -> },
    onUnhideUsageApp: (String) -> Unit = {},
    onSaveNote: (ActivityLog, String) -> Unit,
) {
    // 面包屑：崩溃在原生层/渲染线程时，也能知道最后停在哪一页
    val ctx = LocalContext.current
    SideEffect { CrashLog.breadcrumb(ctx, "compose=StatsScreen") }

    var modeIndex by rememberSaveable { mutableStateOf(0) }
    val modes = StatsMode.entries
    val mode = modes[modeIndex % modes.size]

    Column(modifier = Modifier.fillMaxSize()) {
        PageHeader(
            title = mode.label,
            trailing = {
                ModeSwitchButton(
                    next = modes[(modeIndex + 1) % modes.size],
                    modifier = Modifier.tourAnchor("stats.switch"),
                    onClick = { modeIndex = (modeIndex + 1) % modes.size },
                )
            },
        )
        Spacer(Modifier.height(10.dp))
        Box(modifier = Modifier.weight(1f)) {
            ModeEntrance(modeIndex = modeIndex) {
            when (mode) {
                StatsMode.OVERVIEW -> OverviewContent(today, logs, fuzzies, exacts, tags)
                StatsMode.RECEIPT -> LifeReceiptPage(
                    today = today,
                    hiddenUsageApps = hiddenUsageApps,
                    todayHiddenUsageApps = todayHiddenUsageApps,
                    todayHiddenUsageDay = todayHiddenUsageDay,
                    onHideUsageApp = onHideUsageApp,
                    onUnhideUsageApp = onUnhideUsageApp,
                )
                StatsMode.WEEK -> WeekTimelinePage(
                    today = today,
                    logs = logs,
                    tags = tags,
                    exacts = exacts,
                    fuzzies = fuzzies,
                    onSaveNote = onSaveNote,
                )
            }
            }
        }
    }
}

/** 统计三种视图之间切换：轻微上推 + 淡入，只组合当前视图，不叠两页。 */
@Composable
private fun ModeEntrance(modeIndex: Int, content: @Composable () -> Unit) {
    val progress = remember { Animatable(0f) }
    LaunchedEffect(modeIndex) {
        progress.snapTo(0f)
        progress.animateTo(1f, spring(dampingRatio = 0.78f, stiffness = 460f))
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                val p = progress.value
                alpha = (p * 1.8f).coerceAtMost(1f)
                translationY = (1f - p) * 12.dp.toPx()
                scaleX = 0.99f + 0.01f * p
                scaleY = 0.99f + 0.01f * p
            },
    ) {
        content()
    }
}

@Composable
private fun ModeSwitchButton(
    next: StatsMode,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val dark = LocalIsDarkTheme.current
    val haptics = LocalHapticFeedback.current
    val interaction = remember { MutableInteractionSource() }
    val scope = rememberCoroutineScope()
    // 点击时掠过一道高光：像液体被推着换向，而不是硬切
    val sweep = remember { Animatable(0f) }
    val accented = MaterialTheme.colorScheme.primary
    Box(
        modifier = modifier
            .width(108.dp)
            .height(34.dp)
            .liquidPress(interaction)
            .clip(CircleShape)
            .background(
                Brush.verticalGradient(
                    listOf(
                        accented.copy(alpha = if (dark) 0.24f else 0.14f),
                        Color.White.copy(alpha = if (dark) 0.06f else 0.16f),
                    ),
                ),
            )
            .drawBehind {
                val progress = sweep.value
                if (progress in 0.001f..0.999f) {
                    val band = size.width * 0.55f
                    val left = (size.width + band) * progress - band
                    drawRect(
                        brush = Brush.horizontalGradient(
                            0f to Color.Transparent,
                            0.45f to Color.White.copy(alpha = if (dark) 0.20f else 0.55f),
                            1f to Color.Transparent,
                            startX = left,
                            endX = left + band,
                        ),
                    )
                }
            }
            .clickable(interactionSource = interaction, indication = null) {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                scope.launch {
                    sweep.snapTo(0f)
                    sweep.animateTo(1f, tween(durationMillis = 320, easing = FastOutSlowInEasing))
                    sweep.snapTo(0f)
                }
                onClick()
            },
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = next.icon,
                contentDescription = null,
                modifier = Modifier.size(14.dp),
                tint = accented,
            )
            Spacer(Modifier.width(5.dp))
            Text(
                text = next.label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun OverviewContent(
    today: LocalDate,
    logs: List<ActivityLog>,
    fuzzies: List<FuzzyEvent>,
    exacts: List<ExactEvent>,
    tags: List<Tag>,
) {
    val week = remember(logs, tags, today) { Statistics.week(logs, tags, today) }
    val completion = remember(fuzzies) { Statistics.completionRate(fuzzies) }
    val earlyDays = remember(fuzzies) { Statistics.averageEarlyDays(fuzzies) }
    val activeCount = fuzzies.count { it.status == FuzzyStatus.ACTIVE }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 14.dp),
    ) {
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
                EmptyMark(Icons.Rounded.Insights, widthFraction = 0.6f)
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
                EmptyMark(Icons.Rounded.Insights, widthFraction = 0.45f)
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
