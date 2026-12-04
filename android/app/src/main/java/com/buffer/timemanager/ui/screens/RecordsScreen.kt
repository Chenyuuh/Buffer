package com.buffer.timemanager.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.List
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Icon
import com.buffer.timemanager.ui.components.LiquidIconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.buffer.timemanager.data.ActivityLog
import com.buffer.timemanager.data.ExactEvent
import com.buffer.timemanager.data.FuzzyEvent
import com.buffer.timemanager.data.FuzzyStatus
import com.buffer.timemanager.data.Tag
import com.buffer.timemanager.ui.components.TapAnchor
import com.buffer.timemanager.ui.components.tapScale
import com.buffer.timemanager.ui.liquid.liquidMaterial
import com.buffer.timemanager.ui.theme.LocalUIStyle
import com.buffer.timemanager.ui.theme.UIStyle
import com.buffer.timemanager.ui.components.captureTapAnchor
import com.buffer.timemanager.ui.components.rememberEntrancePlayback
import com.buffer.timemanager.ui.components.staggerEnter
import com.buffer.timemanager.domain.Statistics
import com.buffer.timemanager.domain.durationTextOf
import com.buffer.timemanager.domain.hhmm
import com.buffer.timemanager.domain.monthDayText
import com.buffer.timemanager.domain.effectiveUrgency
import com.buffer.timemanager.domain.windowText
import com.buffer.timemanager.ui.components.EmptyMark
import com.buffer.timemanager.ui.components.PageHeader
import com.buffer.timemanager.ui.components.PillButton
import com.buffer.timemanager.ui.tour.tourAnchor
import com.buffer.timemanager.ui.components.SectionHeader
import java.time.LocalDate
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalContext
import com.buffer.timemanager.io.CrashLog

private enum class RecordFilter(val label: String) {
    ALL("全部"),
    EXACT("精确"),
    FUZZY("缓冲"),
    LOG("记录"),
}

/** 记录页：把三类事实摊平摆出来，不做取舍。 */
@Composable
fun RecordsScreen(
    today: LocalDate,
    exacts: List<ExactEvent>,
    fuzzies: List<FuzzyEvent>,
    logs: List<ActivityLog>,
    tags: List<Tag>,
    onExactClick: (ExactEvent) -> Unit,
    onFuzzyClick: (FuzzyEvent) -> Unit,
    onLogClick: (ActivityLog) -> Unit,
    onDeleteLog: (ActivityLog) -> Unit,
    anchor: TapAnchor? = null,
) {
    // 面包屑：崩溃在原生层/渲染线程时，也能知道最后停在哪一页
    val ctx = LocalContext.current
    SideEffect { CrashLog.breadcrumb(ctx, "compose=RecordsScreen") }
    var filter by remember { mutableIntStateOf(0) }
    val entrancePlaying = rememberEntrancePlayback("records")
    val current = RecordFilter.entries[filter]

    val sortedExacts = remember(exacts) { exacts.sortedByDescending { it.startAt } }
    val sortedFuzzies = remember(fuzzies) {
        fuzzies.sortedWith(compareByDescending<FuzzyEvent> { it.status == FuzzyStatus.ACTIVE }.thenByDescending { it.createdAt })
    }
    val sortedLogs = remember(logs) { logs.sortedByDescending { it.occurredAt } }

    LazyColumn(
        contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 0.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item {
            Column {
                PageHeader(title = "记录", horizontalPadding = 0.dp)
                Row(
                    modifier = Modifier.tourAnchor("records.filter"),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    RecordFilter.entries.forEachIndexed { index, item ->
                        PillButton(
                            text = item.label,
                            selected = filter == index,
                            onClick = { filter = index },
                        )
                    }
                }
                Spacer(Modifier.height(4.dp))
            }
        }

        if (current == RecordFilter.ALL || current == RecordFilter.EXACT) {
            item {
                Spacer(Modifier.height(4.dp))
                SectionHeader(
                    title = "精确日程",
                    count = sortedExacts.size,
                    accent = MaterialTheme.colorScheme.secondary,
                )
            }
            if (sortedExacts.isEmpty()) {
                item { EmptyMark(Icons.Rounded.CalendarMonth, widthFraction = 0.55f) }
            } else {
                itemsIndexed(sortedExacts, key = { _, it -> "exact-${it.id}" }) { index, event ->
                    RecordExactRow(
                        event = event,
                        tags = tags,
                        modifier = Modifier
                            .animateItem()
                            .staggerEnter(index, entrancePlaying)
                            .captureTapAnchor(anchor),
                        onClick = { onExactClick(event) },
                    )
                }
            }
        }

        if (current == RecordFilter.ALL || current == RecordFilter.FUZZY) {
            item {
                Spacer(Modifier.height(4.dp))
                SectionHeader(
                    title = "缓冲池",
                    count = sortedFuzzies.size,
                    accent = MaterialTheme.colorScheme.primary,
                )
            }
            if (sortedFuzzies.isEmpty()) {
                item { EmptyMark(Icons.Rounded.List, widthFraction = 0.5f) }
            } else {
                itemsIndexed(sortedFuzzies, key = { _, it -> "fuzzy-${it.id}" }) { index, event ->
                    RecordFuzzyRow(
                        event = event,
                        tags = tags,
                        modifier = Modifier
                            .animateItem()
                            .staggerEnter(index, entrancePlaying)
                            .captureTapAnchor(anchor),
                        onClick = { onFuzzyClick(event) },
                    )
                }
            }
        }

        if (current == RecordFilter.ALL || current == RecordFilter.LOG) {
            item {
                Spacer(Modifier.height(4.dp))
                SectionHeader(
                    title = "活动记录",
                    count = sortedLogs.size,
                    accent = MaterialTheme.colorScheme.tertiary,
                )
            }
            if (sortedLogs.isEmpty()) {
                item { EmptyMark(Icons.Rounded.Timer, widthFraction = 0.5f) }
            } else {
                itemsIndexed(sortedLogs, key = { _, it -> "log-${it.id}" }) { index, log ->
                    RecordLogRow(
                        log = log,
                        tags = tags,
                        modifier = Modifier
                            .animateItem()
                            .staggerEnter(index, entrancePlaying)
                            .captureTapAnchor(anchor),
                        onClick = { onLogClick(log) },
                        onDelete = { onDeleteLog(log) },
                    )
                }
            }
        }
    }
}

@Composable
private fun RecordRowShell(
    onClick: () -> Unit,
    accent: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val shape = RoundedCornerShape(20.dp)
    val liquid = LocalUIStyle.current == UIStyle.LIQUID
    val inner: @Composable () -> Unit = {
        Row {
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .height(48.dp)
                    .background(accent.copy(alpha = 0.85f)),
            )
            Box(modifier = Modifier.padding(horizontal = 11.dp, vertical = 9.dp)) {
                content()
            }
        }
    }
    if (liquid) {
        Box(
            modifier = modifier.fillMaxWidth()
                .tapScale(onClick = onClick)
                .liquidMaterial(shape, opacity = 0.38f, elevation = 0.dp, edgeAlpha = 0.58f),
        ) { inner() }
    } else {
        Surface(
            onClick = onClick,
            modifier = modifier.fillMaxWidth(),
            shape = shape,
            color = MaterialTheme.colorScheme.surface,
        ) { inner() }
    }
}

@Composable
private fun RecordExactRow(
    event: ExactEvent,
    tags: List<Tag>,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    RecordRowShell(
        onClick = onClick,
        accent = MaterialTheme.colorScheme.secondary,
        modifier = modifier,
    ) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = event.startAt.monthDayText(),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.width(6.dp))
                // 时间行也走「起 18sp 粗 / 止 13sp 淡」同基线，与首页的精确卡同源
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        text = event.startAt.hhmm(),
                        fontSize = 18.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = (-0.3).sp,
                        color = MaterialTheme.colorScheme.secondary,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.alignByBaseline(),
                    )
                    Text(
                        text = " – ",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.alignByBaseline(),
                    )
                    Text(
                        text = event.endAt.hhmm(),
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.alignByBaseline(),
                    )
                }
                Spacer(Modifier.width(6.dp))
                Text(
                    text = durationTextOf(event.durationMinutes),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                )
            }
            Spacer(Modifier.height(2.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = event.title,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (event.done) {
                    Spacer(Modifier.width(6.dp))
                    Icon(
                        Icons.Rounded.Check,
                        contentDescription = "已完成",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(14.dp),
                    )
                }
                val tag = tags.firstOrNull { it.id == event.tagId }
                if (tag != null) {
                    Spacer(Modifier.width(6.dp))
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .background(
                                androidx.compose.ui.graphics.Color(Statistics.tagColorOf(tags, tag.id)),
                                CircleShape,
                            ),
                    )
                }
            }
        }
    }
}

@Composable
private fun RecordFuzzyRow(
    event: FuzzyEvent,
    tags: List<Tag>,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val done = event.status != FuzzyStatus.ACTIVE
    val urgency = effectiveUrgency(event)
    RecordRowShell(
        onClick = onClick,
        accent = if (done) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.primary,
        modifier = modifier,
    ) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = windowText(event.earliestEpochDay, event.latestEpochDay),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(2.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = event.title,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (done) {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                    textDecoration = if (done) TextDecoration.LineThrough else null,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = if (done) FuzzyStatus.label(event.status) else urgency.stage.hint,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (done) {
                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                    } else {
                        MaterialTheme.colorScheme.primary
                    },
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun RecordLogRow(
    log: ActivityLog,
    tags: List<Tag>,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    onDelete: () -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
    ) {
        Row(
            modifier = Modifier.padding(start = 11.dp, end = 2.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f).padding(top = 2.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = log.occurredAt.monthDayText(),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = log.occurredAt.hhmm(),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.tertiary,
                    )
                    Spacer(Modifier.width(6.dp))
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .background(
                                androidx.compose.ui.graphics.Color(Statistics.tagColorOf(tags, log.tagId)),
                                CircleShape,
                            ),
                    )
                    if (log.tagId != null) {
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = Statistics.tagNameOf(tags, log.tagId),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                        )
                    }
                }
                Spacer(Modifier.height(2.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = log.content,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (log.durationMinutes > 0) {
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "· " + durationTextOf(log.durationMinutes.toLong()),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
                        )
                    }
                }
            }
            Box(
                modifier = Modifier
                    .height(34.dp)
                    .clip(RoundedCornerShape(17.dp))
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f))
                    .tapScale {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onClick()
                    }
                    .padding(horizontal = 14.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "改",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            LiquidIconButton(
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    onDelete()
                },
                modifier = Modifier.size(32.dp),
            ) {
                Icon(
                    Icons.Rounded.Close,
                    contentDescription = "删除记录",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
                    modifier = Modifier.size(15.dp),
                )
            }
        }
    }
}
