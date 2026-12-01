package com.buffer.timemanager.ui.screens

import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.buffer.timemanager.data.ExactEvent
import com.buffer.timemanager.data.FuzzyEvent
import com.buffer.timemanager.data.Tag
import com.buffer.timemanager.data.Todo
import com.buffer.timemanager.domain.greeting
import com.buffer.timemanager.domain.hhmm
import com.buffer.timemanager.domain.monthDay
import com.buffer.timemanager.domain.urgencyOf
import com.buffer.timemanager.domain.weekday
import com.buffer.timemanager.ui.components.AnimatedCheckMark
import com.buffer.timemanager.ui.components.BufferCard
import com.buffer.timemanager.ui.components.BufferTextField
import com.buffer.timemanager.ui.components.InsetDivider
import com.buffer.timemanager.ui.components.InsetGroup
import com.buffer.timemanager.ui.components.InsetRow
import com.buffer.timemanager.ui.components.SectionHeader
import com.buffer.timemanager.ui.components.TapAnchor
import com.buffer.timemanager.ui.components.WaterLevelCard
import com.buffer.timemanager.ui.components.breathingFloat
import com.buffer.timemanager.ui.components.captureTapAnchor
import com.buffer.timemanager.ui.components.glassHighlight
import com.buffer.timemanager.ui.components.pressGlow
import com.buffer.timemanager.ui.components.rememberEntrancePlayback
import com.buffer.timemanager.ui.components.softShadow
import com.buffer.timemanager.ui.components.staggerEnter
import com.buffer.timemanager.ui.components.tapScale
import com.buffer.timemanager.ui.theme.CardShape
import com.buffer.timemanager.ui.theme.Effects
import com.buffer.timemanager.ui.theme.Motion
import com.buffer.timemanager.ui.theme.springOf
import java.time.LocalDate
import java.time.LocalTime
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalContext
import com.buffer.timemanager.io.CrashLog
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import com.buffer.timemanager.ui.CrashActivity

/**
 * 首页：iOS 大字标题 + 双栏（左精确 / 右缓冲）+ 贴底的随手记。
 *
 * 两栏各自滚动。随手记在页面底部，上方区域使用剩余空间。
 */
@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
fun TodayScreen(
    today: LocalDate,
    exacts: List<ExactEvent>,
    fuzzies: List<FuzzyEvent>,
    finishedExacts: List<ExactEvent>,
    tags: List<Tag>,
    todos: List<Todo>,
    onOpenCalendar: () -> Unit,
    onAddExact: () -> Unit,
    onAddFuzzy: () -> Unit,
    onExactClick: (ExactEvent) -> Unit,
    onFuzzyClick: (FuzzyEvent) -> Unit,
    onAddTodo: (String) -> Unit,
    onToggleTodo: (Todo) -> Unit,
    onDeleteTodo: (Todo) -> Unit,
    onOpenDayLog: (ExactEvent) -> Unit,
    anchor: TapAnchor? = null,
) {
    // 面包屑：崩溃在原生层/渲染线程时，也能知道最后停在哪一页
    val ctx = LocalContext.current
    SideEffect { CrashLog.breadcrumb(ctx, "compose=TodayScreen") }
    val narrow = LocalConfiguration.current.screenWidthDp < 600
    val leftWeight = if (narrow) 0.46f else 0.5f
    val pendingExacts = exacts.filter { !it.done }
    val openTodos = todos.filter { !it.done }

    // 入场动效只播一次：rememberSaveable 标记，转屏 / 回前台都不重播
    val entrancePlaying = rememberEntrancePlayback("today")

    val subtitle = if (pendingExacts.isEmpty() && fuzzies.isEmpty()) {
        "今天没有要准点做的事"
    } else {
        "${pendingExacts.size} 件准点的事 · 缓冲池 ${fuzzies.size} 件"
    }

    val noteEditing = WindowInsets.isImeVisible
    val shade by animateFloatAsState(
        targetValue = if (noteEditing) 0.12f else 0f,
        label = "noteBackdropShade",
    )
    val defocus = if (noteEditing && Effects.glassBlurEnabled) {
        Modifier.blur(8.dp, edgeTreatment = BlurredEdgeTreatment.Unbounded)
    } else {
        Modifier
    }
    val shadeBrush = remember {
        Brush.verticalGradient(
            0f to Color.Transparent,
            0.18f to Color.Black,
            0.90f to Color.Black,
            1f to Color.Transparent,
        )
    }
    BoxWithConstraints(
        Modifier.fillMaxSize().drawBehind {
            if (shade > 0f) drawRect(shadeBrush, alpha = shade)
        },
    ) {
        val compactNote = maxHeight < 140.dp
        val scrollHeader = maxHeight < 460.dp
        Column(Modifier.fillMaxSize().padding(start = 16.dp, end = 16.dp, bottom = 8.dp)) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .then(defocus)
                    .then(if (scrollHeader) Modifier.verticalScroll(rememberScrollState()) else Modifier),
            ) {
                Spacer(Modifier.height(8.dp))

                // ---------------- 标题栏 ----------------
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(
                        Modifier
                            .weight(1f)
                            // 紧急出口：长按日期 / 问候语直接打开诊断页（没崩过也能看面包屑）
                            .combinedClickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = {},
                                onLongClick = {
                                    Toast.makeText(ctx, "诊断信息", Toast.LENGTH_SHORT).show()
                                    ctx.startActivity(Intent(ctx, CrashActivity::class.java))
                                },
                            ),
                    ) {
                        Text(
                            text = greeting(LocalTime.now().hour),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(2.dp))
                        Row(verticalAlignment = Alignment.Bottom) {
                            Text(
                                text = today.monthDay(),
                                style = MaterialTheme.typography.displaySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = today.weekday(),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                                modifier = Modifier.padding(bottom = 5.dp),
                            )
                        }
                    }
                    // 44dp 圆形玻璃按钮
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .tapScale(onClick = onOpenCalendar)
                            .softShadow(CircleShape, 12.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surface)
                            .glassHighlight(CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Rounded.CalendarMonth,
                            contentDescription = "日历",
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }

                Spacer(Modifier.height(4.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                )

                Spacer(Modifier.height(14.dp))

                // ---------------- 双栏（weight 吃剩余空间，各自滚） ----------------
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(
                            if (scrollHeader) {
                                Modifier.height(168.dp)
                            } else {
                                Modifier.weight(1f)
                            }
                        ),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    // 左：精确日程
                    Column(
                        modifier = Modifier
                            .weight(leftWeight)
                            .fillMaxHeight()
                            .verticalScroll(rememberScrollState())
                            .padding(vertical = 4.dp),
                    ) {
                        SectionHeader(
                            title = "精确日程",
                            count = pendingExacts.size,
                            accent = MaterialTheme.colorScheme.secondary,
                            trailing = { AddGlyph("新建精确日程", onAddExact, anchor) },
                        )
                        Spacer(Modifier.height(8.dp))
                        InsetGroup(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(CardShape)
                                .pressGlow(CardShape)
                                // 勾掉一条时整组高度收拢，下面的行顺势滑上来，而不是硬跳
                                .animateContentSize(springOf(damping = 0.8f, stiffness = 380f)),
                        ) {
                            if (pendingExacts.isEmpty()) {
                                // 空状态：高度被压到很小时整块垂直居中 + 文案最多两行省略，
                                // 不再出现「一行字只露出上半截」的切边
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(
                                            horizontal = 16.dp,
                                            vertical = 16.dp,
                                        )
                                        .then(if (noteEditing) Modifier else Modifier.breathingFloat()),
                                    verticalArrangement = Arrangement.Center,
                                ) {
                                    Text(
                                        text = "今天没安排",
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        text = "要准点做的，加在这里",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            } else {
                                pendingExacts.forEachIndexed { index, event ->
                                    if (index > 0) InsetDivider()
                                    ExactRowItem(
                                        event = event,
                                        tag = tags.firstOrNull { it.id == event.tagId },
                                        modifier = Modifier
                                            .staggerEnter(index, entrancePlaying)
                                            .captureTapAnchor(anchor),
                                        onClick = { onExactClick(event) },
                                    )
                                }
                            }
                        }

                        if (finishedExacts.isNotEmpty()) {
                            Spacer(Modifier.height(14.dp))
                            SectionHeader(title = "已完成", count = finishedExacts.size)
                            Spacer(Modifier.height(8.dp))
                            InsetGroup(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(CardShape)
                                    .pressGlow(CardShape)
                                    .animateContentSize(springOf(damping = 0.8f, stiffness = 380f)),
                            ) {
                                finishedExacts.forEachIndexed { index, event ->
                                    if (index > 0) InsetDivider()
                                    InsetRow(onClick = { onOpenDayLog(event) }, minHeight = 48.dp) {
                                        // 已完成行的勾也走「圆环 → 对勾」动画，首次上屏就播
                                        AnimatedCheckMark(
                                            checked = true,
                                            tint = MaterialTheme.colorScheme.primary,
                                            dimension = 16.dp,
                                            animateOnFirstAppear = true,
                                        )
                                        Spacer(Modifier.width(10.dp))
                                        Text(
                                            text = event.title,
                                            style = MaterialTheme.typography.bodyLarge,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            textDecoration = TextDecoration.LineThrough,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }
                        Spacer(Modifier.height(4.dp))
                    }

                    // 右：缓冲池，仅组合视口附近的水位卡。
                    LazyColumn(
                        modifier = Modifier
                            .weight(1f - leftWeight)
                            .fillMaxHeight(),
                        contentPadding = PaddingValues(top = 4.dp, bottom = 8.dp),
                    ) {
                        item {
                            SectionHeader(
                                title = "缓冲池",
                                count = fuzzies.size,
                                accent = MaterialTheme.colorScheme.primary,
                                trailing = { AddGlyph("新建缓冲事项", onAddFuzzy, anchor) },
                            )
                            Spacer(Modifier.height(8.dp))
                        }
                        if (fuzzies.isEmpty()) {
                            item {
                                InsetGroup(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(CardShape)
                                        .animateContentSize(springOf(damping = 0.8f, stiffness = 380f)),
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(
                                                horizontal = 16.dp,
                                                vertical = 16.dp,
                                            ),
                                        verticalArrangement = Arrangement.Center,
                                    ) {
                                        Text(
                                            text = "缓冲池空着",
                                            style = MaterialTheme.typography.bodyLarge,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Spacer(Modifier.height(2.dp))
                                        Text(
                                            text = "不着急的事先放进来",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        } else {
                            itemsIndexed(fuzzies, key = { _, event -> event.id }) { index, event ->
                                if (index > 0) Spacer(Modifier.height(10.dp))
                                WaterLevelCard(
                                    event = event,
                                    urgency = urgencyOf(event, today),
                                    tag = tags.firstOrNull { it.id == event.tagId },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .staggerEnter(index, entrancePlaying)
                                        .captureTapAnchor(anchor),
                                    compact = true,
                                    animateWaves = !noteEditing,
                                    onClick = { onFuzzyClick(event) },
                                    onComplete = { onFuzzyClick(event) },
                                )
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            TodosCard(
                todos = todos,
                openCount = openTodos.size,
                onAddTodo = onAddTodo,
                onToggleTodo = onToggleTodo,
                onDeleteTodo = onDeleteTodo,
                compact = compactNote,
                editing = noteEditing,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

/** 小节标题右侧的圆形加号。 */
@Composable
private fun AddGlyph(description: String, onClick: () -> Unit, anchor: TapAnchor? = null) {
    Box(
        modifier = Modifier
            .size(24.dp)
            .clip(CircleShape)
            .captureTapAnchor(anchor)
            .tapScale(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            Icons.Rounded.Add,
            contentDescription = description,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp),
        )
    }
}

/**
 * 左栏的精确日程行（inset grouped 里的一行）。
 *
 * 左栏只有约 46% 宽，横排「09:00 – 10:00」一定会被裁成「10:0…」，
 * 所以时间竖排两行、固定 52dp 宽；标题拿剩下的宽度，只有标题允许省略。
 */
@Composable
private fun ExactRowItem(
    event: ExactEvent,
    tag: Tag?,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val accent = if (tag != null) Color(tag.color) else MaterialTheme.colorScheme.secondary
    // 行内上下 10dp（InsetRow 自带 8 + 这里 2），三行也不会挤在一起
    InsetRow(modifier = modifier.padding(vertical = 2.dp), onClick = onClick) {
        Box(
            Modifier
                .width(4.dp)
                .height(34.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(accent)
        )
        Spacer(Modifier.width(10.dp))
        Column(Modifier.width(52.dp)) {
            Text(
                text = event.startAt.hhmm(),
                style = MaterialTheme.typography.labelLarge.copy(lineHeight = 16.sp),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                softWrap = false,
            )
            Text(
                text = event.endAt.hhmm(),
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp, lineHeight = 15.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
                maxLines = 1,
                softWrap = false,
            )
        }
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = event.title,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Icon(
            Icons.Rounded.ChevronRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
            modifier = Modifier.size(16.dp),
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TodosCard(
    todos: List<Todo>,
    openCount: Int,
    onAddTodo: (String) -> Unit,
    onToggleTodo: (Todo) -> Unit,
    onDeleteTodo: (Todo) -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    editing: Boolean = false,
) {
    var draft by rememberSaveable { mutableStateOf("") }
    val haptics = LocalHapticFeedback.current

    BufferCard(
        modifier = modifier
            .heightIn(min = if (compact) 0.dp else 132.dp)
            .then(if (editing) Modifier else Modifier.pressGlow(CardShape)),
        contentPadding = 14,
        showGlass = !editing,
    ) {
        // 可用高度很小时优先显示输入行。
        if (!compact) {
            SectionHeader(
                title = "随手记",
                count = openCount,
                accent = MaterialTheme.colorScheme.tertiary,
            )
            Spacer(Modifier.height(10.dp))
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BufferTextField(
                value = draft,
                onValueChange = { draft = it },
                placeholder = "随手记一句",
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 52.dp)
                    .wrapContentHeight(Alignment.CenterVertically),
            )
            Spacer(Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(
                        if (draft.isBlank()) {
                            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)
                        } else {
                            MaterialTheme.colorScheme.primary
                        }
                    )
                    .tapScale(enabled = draft.isNotBlank()) {
                        val text = draft.trim()
                        if (text.isNotEmpty()) {
                            onAddTodo(text)
                            draft = ""
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Rounded.Add,
                    contentDescription = "添加待办",
                    tint = if (draft.isBlank()) {
                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                    } else {
                        MaterialTheme.colorScheme.onPrimary
                    },
                    modifier = Modifier.size(20.dp),
                )
            }
        }

        if (!compact) {
        Spacer(Modifier.height(6.dp))
        if (todos.isEmpty()) {
            Text(
                text = "还没有随手记",
                // 空状态微呼吸：内容没有变化时，画面也别死着
                modifier = Modifier
                    .padding(horizontal = 4.dp, vertical = 8.dp)
                    .then(if (editing) Modifier else Modifier.breathingFloat()),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
            )
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 88.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                todos.forEach { todo ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(30.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(26.dp)
                                .clip(CircleShape)
                                .tapScale {
                                    if (!todo.done) {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                    onToggleTodo(todo)
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            // 勾选动画：圆环扫 360°（140ms）→ PathMeasure 画勾（160ms）→ 淡淡填充
                            AnimatedCheckMark(
                                checked = todo.done,
                                tint = if (todo.done) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                dimension = 18.dp,
                            )
                        }
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = todo.content,
                            modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.bodyLarge,
                            color = if (todo.done) {
                                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                            textDecoration = if (todo.done) TextDecoration.LineThrough else null,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Box(
                            modifier = Modifier
                                .size(26.dp)
                                .clip(CircleShape)
                                .tapScale { onDeleteTodo(todo) },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "×",
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                            )
                        }
                    }
                }
            }
        }
        }
    }
}
