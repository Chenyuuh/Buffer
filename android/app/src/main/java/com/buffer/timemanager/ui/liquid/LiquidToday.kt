package com.buffer.timemanager.ui.liquid

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.KeyboardArrowRight
import com.buffer.timemanager.data.ActivityLog
import com.buffer.timemanager.data.ExactEvent
import com.buffer.timemanager.data.FuzzyEvent
import com.buffer.timemanager.data.Tag
import com.buffer.timemanager.data.Todo
import com.buffer.timemanager.domain.Clock
import com.buffer.timemanager.domain.Statistics
import com.buffer.timemanager.domain.monthDay
import com.buffer.timemanager.domain.toLocalDateTime
import com.buffer.timemanager.domain.weekday
import com.buffer.timemanager.ui.theme.LocalIsDarkTheme
import java.time.LocalDate
import java.time.LocalTime

/**
 * 液态玻璃版首页。不是给经典首页换皮：结构改成「玻璃透镜（计数）+ 玻璃列表 + 底部一句话入口」，
 * 交互动线也不同（所有卡片都是整块玻璃，点整块进编辑，不再有卡片内的小按钮）。
 */
@Composable
fun LiquidToday(
    today: LocalDate,
    exacts: List<ExactEvent>,
    fuzzies: List<FuzzyEvent>,
    tags: List<Tag>,
    todos: List<Todo>,
    onOpenCalendar: () -> Unit,
    onAddExact: () -> Unit,
    onAddFuzzy: () -> Unit,
    onExactClick: (ExactEvent) -> Unit,
    onFuzzyClick: (FuzzyEvent) -> Unit,
    onOpenQuickAdd: () -> Unit,
    onQuickAdd: () -> Unit,
    onOpenTodoComposer: () -> Unit,
    onToggleTodo: (Todo) -> Unit,
) {
    val dark = LocalIsDarkTheme.current
    val haptic = LocalHapticFeedback.current
    val scroll = rememberScrollState()
    val hour = LocalTime.now().hour
    val openTodos = todos.count { !it.done }
    val doneExacts = exacts.count { it.done }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(scroll)
            .padding(horizontal = 18.dp)
            .padding(top = 14.dp, bottom = 26.dp),
    ) {
        // 顶栏：日期胶囊 + 日历
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = greeting(hour),
                    fontSize = 13.sp,
                    letterSpacing = 2.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.62f),
                )
                Text(
                    text = "${today.monthDay()}  ${today.weekday()}",
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            LiquidGlass(
                modifier = Modifier.size(48.dp),
                shape = CircleShape,
                cornerRadius = 24.dp,
                tintAlpha = 0.10f,
                pressable = true,
                onClick = onOpenCalendar,
            ) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.CalendarMonth, contentDescription = "日历", tint = MaterialTheme.colorScheme.onSurface)
                }
            }
        }

        Spacer(Modifier.height(18.dp))

        // 计数透镜
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            CounterLens(number = exacts.size.toString(), label = "精确日程", hint = "${doneExacts} 件已完成", modifier = Modifier.weight(1f))
            CounterLens(number = fuzzies.size.toString(), label = "缓冲池", hint = "这段日子想做", modifier = Modifier.weight(1f))
        }

        Spacer(Modifier.height(22.dp))

        SectionLine(title = "精确日程", trailing = exacts.size.toString(), onAdd = onAddExact)
        if (exacts.isEmpty()) {
            EmptyGlassLine("今天还没有必须准点的事")
        } else {
            exacts.forEach { event ->
                ExactLiquidRow(
                    event = event,
                    tagName = tags.firstOrNull { it.id == event.tagId }?.name,
                    onClick = { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); onExactClick(event) },
                )
                Spacer(Modifier.height(8.dp))
            }
        }

        Spacer(Modifier.height(18.dp))

        SectionLine(title = "缓冲池", trailing = fuzzies.size.toString(), onAdd = onAddFuzzy)
        if (fuzzies.isEmpty()) {
            EmptyGlassLine("池子是空的，随手放一件事进来吧")
        } else {
            fuzzies.forEach { fuzzy ->
                FuzzyLiquidRow(
                    fuzzy = fuzzy,
                    today = today,
                    tint = colorOf(Statistics.tagColorOf(tags, fuzzy.tagId)),
                    onClick = { onFuzzyClick(fuzzy) },
                )
                Spacer(Modifier.height(8.dp))
            }
        }

        Spacer(Modifier.height(22.dp))

        // 随手记
        LiquidGlass(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            cornerRadius = 24.dp,
            tintAlpha = 0.14f,
            pressable = true,
            onClick = onOpenTodoComposer,
        ) {
            Column(Modifier.padding(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("随手记", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        if (openTodos == 0) "想到什么先记一句" else "$openTodos 条还没做",
                        fontSize = 12.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                        modifier = Modifier.weight(1f),
                    )
                    Icon(Icons.Rounded.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f))
                }
                todos.filter { !it.done }.take(3).forEach { todo ->
                    Row(
                        Modifier.fillMaxWidth().padding(top = 8.dp).clip(RoundedCornerShape(10.dp)).clickable { onToggleTodo(todo) },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            Modifier.size(17.dp).clip(CircleShape)
                                .background(if (dark) Color.White.copy(alpha = 0.12f) else Color.Black.copy(alpha = 0.06f)),
                        )
                        Spacer(Modifier.width(9.dp))
                        Text(
                            todo.content,
                            fontSize = 13.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.9f),
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(16.dp))

        // 一句话入口
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            LiquidGlass(
                modifier = Modifier.weight(1f).height(52.dp),
                shape = RoundedCornerShape(26.dp),
                cornerRadius = 26.dp,
                tintAlpha = 0.12f,
                pressable = true,
                onClick = onOpenQuickAdd,
            ) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "说一句，拆成几件事",
                        fontSize = 14.5.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.72f),
                        modifier = Modifier.weight(1f),
                    )
                    Text("›", fontSize = 18.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f))
                }
            }
            LiquidGlass(
                modifier = Modifier.size(52.dp),
                shape = CircleShape,
                cornerRadius = 26.dp,
                tintAlpha = 0.18f,
                pressable = true,
                onClick = onQuickAdd,
            ) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.Add, contentDescription = "新建", tint = MaterialTheme.colorScheme.primary)
                }
            }
        }
    }
}

@Composable
private fun CounterLens(number: String, label: String, hint: String, modifier: Modifier = Modifier) {
    LiquidGlass(
        modifier = modifier.height(104.dp),
        shape = RoundedCornerShape(26.dp),
        cornerRadius = 26.dp,
        tintAlpha = 0.13f,
    ) {
        Column(Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.Bottom) {
            Text(
                number,
                fontSize = 44.sp,
                fontWeight = FontWeight.Light,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(label, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSurface)
            Text(hint, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.62f))
        }
    }
}

@Composable
private fun SectionLine(title: String, trailing: String, onAdd: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
        Spacer(Modifier.width(7.dp))
        Text("· $trailing", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f))
        Spacer(Modifier.weight(1f))
        LiquidGlass(
            modifier = Modifier.height(30.dp).widthIn(min = 30.dp),
            shape = RoundedCornerShape(15.dp),
            cornerRadius = 15.dp,
            tintAlpha = 0.10f,
            elevation = 6.dp,
            pressable = true,
            onClick = onAdd,
        ) {
            Box(Modifier.fillMaxSize().padding(horizontal = 8.dp), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.Add, contentDescription = "添加", modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f))
            }
        }
    }
}

@Composable
private fun EmptyGlassLine(text: String) {
    LiquidGlass(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        cornerRadius = 20.dp,
        tintAlpha = 0.08f,
        elevation = 8.dp,
    ) {
        Text(
            text,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            fontSize = 12.5.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.66f),
        )
    }
}

@Composable
private fun ExactLiquidRow(event: ExactEvent, tagName: String?, onClick: () -> Unit) {
    val start = event.startAt.toLocalDateTime().toLocalTime()
    LiquidGlass(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        cornerRadius = 22.dp,
        tintAlpha = 0.11f,
        elevation = 10.dp,
        pressable = true,
        onClick = onClick,
    ) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 13.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "%02d:%02d".format(start.hour, start.minute),
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.width(12.dp))
            Text(
                text = event.title,
                fontSize = 15.sp,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = if (event.done) MaterialTheme.colorScheme.onSurface.copy(alpha = 0.45f) else MaterialTheme.colorScheme.onSurface,
            )
            if (event.done) {
                Text("完成", fontSize = 11.sp, color = MaterialTheme.colorScheme.primary.copy(alpha = 0.8f))
            } else if (tagName != null) {
                Text("· $tagName", fontSize = 11.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.66f))
            }
        }
    }
}

@Composable
private fun FuzzyLiquidRow(fuzzy: FuzzyEvent, today: LocalDate, tint: Color, onClick: () -> Unit) {
    val left = fuzzy.latestEpochDay - today.toEpochDay()
    val status = if (left < 0) "窗口过了，还能补" else if (left == 0L) "最晚就是今天" else "还剩 $left 天"
    LiquidGlass(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        cornerRadius = 22.dp,
        tintAlpha = 0.10f,
        elevation = 10.dp,
        pressable = true,
        onClick = onClick,
    ) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(9.dp).clip(CircleShape).background(tint))
            Spacer(Modifier.width(11.dp))
            Text(
                fuzzy.title,
                fontSize = 15.sp,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(status, fontSize = 11.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.62f))
        }
    }
}

private fun greeting(hour: Int): String = when {
    hour < 5 -> "还没睡"
    hour < 11 -> "早上好"
    hour < 14 -> "中午好"
    hour < 18 -> "下午好"
    hour < 23 -> "晚上好"
    else -> "夜深了"
}

private fun colorOf(argb: Long): Color = Color(argb)
