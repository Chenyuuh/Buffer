package com.buffer.timemanager.ui.sheets

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.Icon
import com.buffer.timemanager.ui.components.LiquidActionButton
import com.buffer.timemanager.ui.components.LiquidActionRow
import com.buffer.timemanager.ui.components.LiquidIconButton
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.buffer.timemanager.data.ExactEvent
import com.buffer.timemanager.data.FuzzyEvent
import com.buffer.timemanager.data.FuzzyStatus
import com.buffer.timemanager.data.Tag
import com.buffer.timemanager.domain.Clock
import com.buffer.timemanager.domain.hhmm
import com.buffer.timemanager.domain.isActive
import com.buffer.timemanager.domain.overlapsDay
import com.buffer.timemanager.domain.weekday
import com.buffer.timemanager.ui.components.TapAnchor
import com.buffer.timemanager.ui.components.tapScale
import java.time.LocalDate
import java.time.YearMonth

private val WeekLabels = listOf("一", "二", "三", "四", "五", "六", "日")

/**
 * 自绘的月份选择器。
 *
 * 没用 Material3 的 DatePicker：它的默认高度会把整个编辑弹层顶出屏幕，
 * 而且这里只需要「点一个日期」，不需要选年份的那种重型交互。
 */
@Composable
fun MonthPickerDialog(
    initial: LocalDate,
    onPick: (LocalDate) -> Unit,
    onDismiss: () -> Unit,
    anchor: TapAnchor? = null,
    /** 从另一个弹窗里打开时压暗后面，避免两层玻璃字叠字。 */
    dimBackdrop: Boolean = false,
) {
    var month by remember { mutableStateOf(YearMonth.from(initial)) }
    val today = remember { Clock.today() }

    BufferDialog(
        onDismiss = onDismiss,
        anchor = anchor,
        scrimAlpha = if (dimBackdrop) 0.62f else 0f,
        solidPanel = dimBackdrop,
        title = "${month.year}年${month.monthValue}月",
        titleTrailing = {
            MonthNavigation({ month = month.minusMonths(1) }, { month = month.plusMonths(1) })
        },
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
        Spacer(Modifier.height(8.dp))
        WeekLabelRow()
        MonthGrid(
            month = month,
            today = today,
            selected = initial,
            onPick = { onPick(it) },
        )
    }
}

@Composable
private fun MonthNavigation(onPrev: () -> Unit, onNext: () -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        LiquidIconButton(onClick = onPrev, modifier = Modifier.size(38.dp)) {
            Icon(Icons.Rounded.ChevronLeft, "上个月", tint = MaterialTheme.colorScheme.onSurface)
        }
        LiquidIconButton(onClick = onNext, modifier = Modifier.size(38.dp)) {
            Icon(Icons.Rounded.ChevronRight, "下个月", tint = MaterialTheme.colorScheme.onSurface)
        }
    }
}

@Composable
private fun WeekLabelRow() {
    Row(modifier = Modifier.fillMaxWidth()) {
        WeekLabels.forEach { label ->
            Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun MonthGrid(
    month: YearMonth,
    today: LocalDate,
    selected: LocalDate?,
    exactDates: Set<LocalDate> = emptySet(),
    fuzzyDates: Set<LocalDate> = emptySet(),
    onPick: (LocalDate) -> Unit,
) {
    val first = month.atDay(1)
    val offset = (first.dayOfWeek.value - 1 + 7) % 7
    val cells = remember(month) {
        val list = mutableListOf<LocalDate?>()
        repeat(offset) { list.add(null) }
        for (day in 1..month.lengthOfMonth()) list.add(month.atDay(day))
        while (list.size % 7 != 0) list.add(null)
        list
    }

    Column(modifier = Modifier.fillMaxWidth().padding(top = 5.dp)) {
        cells.chunked(7).forEach { week ->
            Row(modifier = Modifier.fillMaxWidth()) {
                week.forEach { date ->
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .padding(vertical = 2.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (date == null) {
                            Spacer(Modifier.height(42.dp))
                        } else {
                            val isToday = date == today
                            val isSelected = date == selected
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(42.dp)
                                    .clip(CircleShape)
                                    .background(
                                        when {
                                            isSelected -> MaterialTheme.colorScheme.primary
                                            isToday -> MaterialTheme.colorScheme.primaryContainer
                                            else -> androidx.compose.ui.graphics.Color.Transparent
                                        },
                                    )
                                    .semantics {
                                        contentDescription = "${date.monthValue}月${date.dayOfMonth}日"
                                        stateDescription = listOfNotNull(
                                            "今天".takeIf { isToday },
                                            "有精确日程".takeIf { date in exactDates },
                                            "有缓冲事项".takeIf { date in fuzzyDates },
                                        ).joinToString("，")
                                    }
                                    .tapScale { onPick(date) },
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center,
                            ) {
                                Text(
                                    text = date.dayOfMonth.toString(),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = if (isToday || isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                    color = when {
                                        isSelected -> MaterialTheme.colorScheme.onPrimary
                                        isToday -> MaterialTheme.colorScheme.primary
                                        else -> MaterialTheme.colorScheme.onSurface
                                    },
                                )
                                Row(Modifier.height(4.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                    if (date in exactDates) {
                                        Dot(if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.secondary)
                                    }
                                    if (date in fuzzyDates) {
                                        Dot(if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.primary)
                                    }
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
private fun Dot(color: androidx.compose.ui.graphics.Color) {
    Box(
        modifier = Modifier
            .size(4.dp)
            .clip(CircleShape)
            .background(color),
    )
}

/**
 * 日历总览：一个月里哪天有硬日程（蓝点）、哪天落在某个缓冲窗口里（绿点）。
 */
@Composable
fun CalendarDialog(
    today: LocalDate,
    exacts: List<ExactEvent>,
    fuzzies: List<FuzzyEvent>,
    onDismiss: () -> Unit,
    onPick: (LocalDate) -> Unit,
    anchor: TapAnchor? = null,
) {
    var month by remember { mutableStateOf(YearMonth.from(today)) }
    val active = remember(fuzzies) { fuzzies.filter { it.isActive() } }

    val exactDates = remember(exacts, month) {
        (1..month.lengthOfMonth()).map(month::atDay).filter { date ->
            exacts.any { it.overlapsDay(date) }
        }.toSet()
    }
    val fuzzyDates = remember(active, month) {
        buildSet {
            for (day in 1..month.lengthOfMonth()) {
                val date = month.atDay(day)
                val epoch = date.toEpochDay()
                if (active.any { epoch in it.earliestEpochDay..it.latestEpochDay }) add(date)
            }
        }
    }

    BufferDialog(
        onDismiss = onDismiss,
        anchor = anchor,
        title = "${month.year}年${month.monthValue}月",
        titleTrailing = {
            MonthNavigation({ month = month.minusMonths(1) }, { month = month.plusMonths(1) })
        },
        actions = {
            LiquidActionRow {
                LiquidActionButton(
                    text = "回到今天",
                    onClick = { month = YearMonth.from(today) },
                    filled = true,
                    modifier = Modifier.weight(1f),
                )
                LiquidActionButton(
                    text = "关闭",
                    onClick = LocalDialogDismiss.current ?: onDismiss,
                    modifier = Modifier.weight(1f),
                )
            }
        },
    ) {
        Spacer(Modifier.height(8.dp))
        WeekLabelRow()
        MonthGrid(
            month = month,
            today = today,
            selected = today,
            exactDates = exactDates,
            fuzzyDates = fuzzyDates,
            onPick = onPick,
        )
    }
}

/** 某一天的安排：点日历里的日期就到这里。 */
@Composable
fun DayScheduleDialog(
    day: LocalDate,
    exacts: List<ExactEvent>,
    fuzzies: List<FuzzyEvent>,
    tags: List<Tag>,
    onDismiss: () -> Unit,
    onExactClick: (ExactEvent) -> Unit,
    onAddExact: () -> Unit,
    anchor: TapAnchor? = null,
) {
    BufferDialog(
        onDismiss = onDismiss,
        anchor = anchor,
        title = "${day.monthValue}月${day.dayOfMonth}日 ${day.weekday()}",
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
        // ★ 这里不要再套 verticalScroll / LazyColumn。
        // BufferDialog 的内容区已经是全弹窗唯一的纵向滚动容器（DialogShell.kt 里的
        // weight(1f, fill = false) + verticalScroll）。同向滚动嵌套时，内层会被外层
        // 以 Infinity 的 maxHeight 测量，Compose 直接抛
        // "Vertically scrollable component was measured with an infinity maximum height constraints"
        // —— 这正是 v2.1.1（versionCode 22）在 TODAY → 日历 → 某一天 弹窗上的真机崩溃根因。
        // 内容超一屏由外壳统一滚，底部按钮区仍然固定。
        Column(modifier = Modifier.fillMaxWidth()) {
            SectionLabel("精确日程")
            if (exacts.isEmpty()) {
                Text(
                    text = "这天没有硬时间。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 6.dp),
                )
            } else {
                exacts.forEach { event ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                            .tapScale { onExactClick(event) },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "${event.startAt.hhmm()} – ${event.endAt.hhmm()}",
                            modifier = Modifier.width(92.dp),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.secondary,
                        )
                        Text(
                            text = event.title,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }

            Spacer(Modifier.height(10.dp))
            SectionLabel("可以做的缓冲事")
            if (fuzzies.isEmpty()) {
                Text(
                    text = "没有落在这天的缓冲事项。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 6.dp),
                )
            } else {
                fuzzies.forEach { event ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .background(MaterialTheme.colorScheme.primary, CircleShape),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = event.title,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(bottom = 4.dp),
    )
}
