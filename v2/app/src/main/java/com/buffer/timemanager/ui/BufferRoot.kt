package com.buffer.timemanager.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.unit.IntOffset
import com.buffer.timemanager.ui.theme.LiquidGlassSurface
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.border
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.add
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.EditCalendar
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.List
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Today
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.buffer.timemanager.AppContainer
import com.buffer.timemanager.io.CrashLog
import com.buffer.timemanager.data.ActivityLog
import com.buffer.timemanager.data.AppSettings
import com.buffer.timemanager.data.ExactEvent
import com.buffer.timemanager.data.FuzzyEvent
import com.buffer.timemanager.data.RepeatRule
import com.buffer.timemanager.data.Todo
import com.buffer.timemanager.domain.Clock
import com.buffer.timemanager.domain.isActive
import com.buffer.timemanager.domain.overlapsDay
import com.buffer.timemanager.domain.toLocalDateTime
import com.buffer.timemanager.domain.urgencyOf
import com.buffer.timemanager.ui.components.InsetDivider
import com.buffer.timemanager.ui.components.TapAnchor
import com.buffer.timemanager.ui.components.captureTapAnchor
import com.buffer.timemanager.ui.components.InsetGroup
import com.buffer.timemanager.ui.components.InsetRow
import com.buffer.timemanager.ui.components.glassHighlight
import com.buffer.timemanager.ui.components.softShadow
import com.buffer.timemanager.ui.components.tapScale
import com.buffer.timemanager.ui.screens.RecordsScreen
import kotlin.math.roundToInt
import com.buffer.timemanager.ui.screens.SettingsScreen
import com.buffer.timemanager.ui.screens.StatsScreen
import com.buffer.timemanager.ui.screens.TodayScreen
import com.buffer.timemanager.ui.sheets.BufferDialog
import com.buffer.timemanager.ui.sheets.CalendarDialog
import com.buffer.timemanager.ui.sheets.DayScheduleDialog
import com.buffer.timemanager.ui.sheets.DialogHeading
import com.buffer.timemanager.ui.sheets.DialogSecondaryButton
import com.buffer.timemanager.ui.sheets.ExactEditorDialog
import com.buffer.timemanager.ui.sheets.FuzzyDetailDialog
import com.buffer.timemanager.ui.sheets.FuzzyEditorDialog
import com.buffer.timemanager.ui.sheets.LogDialog
import com.buffer.timemanager.ui.theme.Motion
import com.buffer.timemanager.ui.theme.glassEdge
import com.buffer.timemanager.ui.theme.glassFillBrush
import com.buffer.timemanager.ui.theme.glassBlurBehind
import com.buffer.timemanager.ui.theme.glassSheen
import com.buffer.timemanager.ui.theme.springOf
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalTime

private enum class Tab(val label: String, val icon: ImageVector) {
    TODAY("今天", Icons.Rounded.Today),
    RECORDS("记录", Icons.Rounded.List),
    STATS("统计", Icons.Rounded.Insights),
    SETTINGS("设置", Icons.Rounded.Settings),
}

/** 精确日程编辑器的初始值。 */
private data class ExactForm(
    val base: ExactEvent?,
    val day: LocalDate,
    val start: LocalTime,
    val end: LocalTime,
)

private data class FuzzyForm(val base: FuzzyEvent?)

private data class LogForm(
    val title: String,
    val minutes: Int,
    val tagId: Long?,
    val exactId: Long?,
    val fuzzyId: Long?,
)

/**
 * 全 App 的唯一入口。这里只做三件事：
 * 1. 把仓库的 Flow 收集成列表；
 * 2. 维护「当前 tab + 哪个弹层开着」这点界面状态；
 * 3. 把用户操作翻译成仓库调用。
 *
 * 没有 ViewModel 层是有意的：数据全在 Room/DataStore 里，界面状态极小，
 * 用 rememberSaveable 就够了，少一层就少一处状态不一致。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BufferRoot(container: AppContainer) {
    val repo = container.repository
    val store = container.settings
    val scope = rememberCoroutineScope()

    val tags by repo.tags.collectAsStateWithLifecycle(initialValue = emptyList())
    val exacts by repo.allExacts.collectAsStateWithLifecycle(initialValue = emptyList())
    val fuzzies by repo.allFuzzies.collectAsStateWithLifecycle(initialValue = emptyList())
    val logs by repo.allLogs.collectAsStateWithLifecycle(initialValue = emptyList())
    val todos by repo.todos.collectAsStateWithLifecycle(initialValue = emptyList())
    val settings by store.settings.collectAsStateWithLifecycle(initialValue = AppSettings())

    val today = Clock.today()
    val todayExacts = remember(exacts, today) {
        exacts.filter { it.overlapsDay(today) }.sortedWith(compareBy({ it.startAt }, { it.id }))
    }
    val activeFuzzies = remember(fuzzies, today) {
        fuzzies.filter { it.isActive() }
            .sortedByDescending { urgencyOf(it, today).progress }
    }

    var tabIndex by rememberSaveable { mutableIntStateOf(0) }
    var showAddChooser by remember { mutableStateOf(false) }
    var showCalendar by remember { mutableStateOf(false) }
    var dayDetail by remember { mutableStateOf<LocalDate?>(null) }
    var detail by remember { mutableStateOf<FuzzyEvent?>(null) }
    var exactForm by remember { mutableStateOf<ExactForm?>(null) }
    var fuzzyForm by remember { mutableStateOf<FuzzyForm?>(null) }
    var logForm by remember { mutableStateOf<LogForm?>(null) }

    // 弹窗缩放起点：记录最近一次点击元素的窗口中心
    val anchor = remember { TapAnchor() }

    // 面包屑要用的 context：崩溃在原生层时，这里记的「最后停在哪」就是唯一线索
    val context = LocalContext.current

    // 切 tab 记一条面包屑（LaunchedEffect：每次切换只写一次）
    LaunchedEffect(tabIndex) {
        CrashLog.breadcrumb(context, "tab=" + Tab.entries[tabIndex].name)
    }

    // 任何一个弹层开着，就把背后页面虚化
    val overlayOpen = showAddChooser || showCalendar || dayDetail != null || detail != null ||
        exactForm != null || fuzzyForm != null || logForm != null

    val rise = with(LocalDensity.current) { 12.dp.roundToPx() }

    Scaffold(
        modifier = Modifier.fillMaxSize().windowInsetsPadding(
            WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
        ),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0),
        bottomBar = {
            // 键盘弹起：底栏整体滑走（弹簧），把屏幕全留给输入框
            val imeVisible = WindowInsets.isImeVisible
            // 弹窗打开：底栏不消失，只「退后」—— 失焦 + 缩小，落在遮罩下面
            val barAlpha by animateFloatAsState(
                targetValue = if (overlayOpen) 0.35f else 1f,
                animationSpec = springOf(damping = 0.8f, stiffness = 380f),
                label = "barAlpha",
            )
            val barScale by animateFloatAsState(
                targetValue = if (overlayOpen) 0.97f else 1f,
                animationSpec = springOf(damping = 0.8f, stiffness = 380f),
                label = "barScale",
            )
            // 底栏退场只改变绘制。正文底部取底栏占位与当前键盘高度的较大值。
            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.BottomCenter) {
                Spacer(
                    Modifier.windowInsetsBottomHeight(WindowInsets.ime.add(WindowInsets(bottom = 12.dp))),
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .windowInsetsPadding(
                            WindowInsets.navigationBars.union(WindowInsets.displayCutout)
                                .only(WindowInsetsSides.Bottom),
                        )
                        .padding(top = 6.dp, bottom = 12.dp)
                        .height(64.dp),
                ) {
                    AnimatedVisibility(
                        visible = !imeVisible,
                        enter = slideInVertically(
                            animationSpec = springOf(damping = 0.78f, stiffness = 380f),
                            initialOffsetY = { it },
                        ) + fadeIn(Motion.Soft),
                        exit = slideOutVertically(
                            animationSpec = springOf(damping = 0.78f, stiffness = 380f),
                            targetOffsetY = { it },
                        ) + fadeOut(Motion.Soft),
                    ) {
                        Box(
                            modifier = Modifier
                                // 弹层打开时底栏自己也轻微失焦，视觉上退到 scrim 后面
                                .glassBlurBehind(overlayOpen, radiusDp = 10f)
                                .graphicsLayer {
                                    alpha = barAlpha
                                    scaleX = barScale
                                    scaleY = barScale
                                }
                        ) {
                            BufferBottomBar(
                                current = tabIndex,
                                onChange = { next ->
                                    // 先落一条面包屑再切：万一新页面在组合期就崩，文件里能看见「想切到哪」
                                    CrashLog.breadcrumb(context, "tab→" + Tab.entries[next].name)
                                    tabIndex = next
                                },
                            )
                        }
                    }
                }
            }
        },
        floatingActionButton = {
            if (Tab.entries[tabIndex] != Tab.TODAY) {
                // 打开选择器时：图标转 45°、整体轻微收缩、阴影抬起 —— 一眼看出「已展开」
                // 弹层打开：FAB 和底栏一起「退后」——失焦、缩小、轻微虚化，落在 scrim 后面
                val fabAlpha by animateFloatAsState(
                    targetValue = if (overlayOpen) 0.35f else 1f,
                    animationSpec = springOf(damping = 0.8f, stiffness = 380f),
                    label = "fabAlpha",
                )
                val fabRetreat by animateFloatAsState(
                    targetValue = if (overlayOpen) 0.97f else 1f,
                    animationSpec = springOf(damping = 0.8f, stiffness = 380f),
                    label = "fabRetreat",
                )
                val chooserOpen = showAddChooser
                val fabRotation by animateFloatAsState(
                    targetValue = if (chooserOpen) 45f else 0f,
                    animationSpec = springOf(damping = 0.5f, stiffness = 600f),
                    label = "fabRotation",
                )
                val fabScale by animateFloatAsState(
                    targetValue = if (chooserOpen) 0.94f else 1f,
                    animationSpec = springOf(damping = 0.55f, stiffness = 620f),
                    label = "fabScale",
                )
                val fabElevation by animateDpAsState(
                    targetValue = if (chooserOpen) 20.dp else 12.dp,
                    animationSpec = springOf(damping = 0.78f, stiffness = 380f),
                    label = "fabElevation",
                )
                // 和底栏同一套「浮层」修饰：同半径虚化 + 同弹簧失焦/缩小
                Box(
                    modifier = Modifier
                        .glassBlurBehind(overlayOpen, radiusDp = 10f)
                        .graphicsLayer {
                            alpha = fabAlpha
                            scaleX = fabRetreat
                            scaleY = fabRetreat
                        },
                ) {
                    FloatingActionButton(
                        onClick = {
                            if (Tab.entries[tabIndex] == Tab.RECORDS) {
                                logForm = LogForm("", 30, null, null, null)
                            } else {
                                showAddChooser = true
                            }
                        },
                        modifier = Modifier
                            .graphicsLayer {
                                rotationZ = fabRotation
                                scaleX = fabScale
                                scaleY = fabScale
                            }
                            .shadow(elevation = fabElevation, shape = CircleShape, clip = false),
                        shape = CircleShape,
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        // 阴影交给上面的 Modifier.shadow，FloatingActionButton 自带的这套关掉
                        elevation = FloatingActionButtonDefaults.elevation(
                            defaultElevation = 0.dp,
                            pressedElevation = 0.dp,
                            focusedElevation = 0.dp,
                            hoveredElevation = 0.dp,
                        ),
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = "新建")
                    }
                }
            }
        },
    ) { inner ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(inner)
                .consumeWindowInsets(inner)
                .glassBlurBehind(overlayOpen),
        ) {
            // BISECT：切 tab 不加过渡动画，任何时刻只有一个页面在 composition 里。
            // 若这样就不崩了，说明 AnimatedContent 的“两屏同场”才是本因，
            // 后续再换 Crossfade / 简单 alpha 动画重做。
            Box(modifier = Modifier.fillMaxSize()) {
                when (Tab.entries[tabIndex]) {
                    Tab.TODAY -> TodayScreen(
                        today = today,
                        exacts = todayExacts,
                        fuzzies = activeFuzzies,
                        finishedExacts = todayExacts.filter { it.done },
                        tags = tags,
                        todos = todos,
                        onOpenCalendar = { showCalendar = true },
                        onAddExact = {
                            exactForm = ExactForm(null, today, LocalTime.of(9, 0), LocalTime.of(10, 0))
                        },
                        onAddFuzzy = { fuzzyForm = FuzzyForm(null) },
                        onExactClick = { event ->
                            val start = event.startAt.toLocalDateTime()
                            exactForm = ExactForm(
                                base = event,
                                day = start.toLocalDate(),
                                start = start.toLocalTime(),
                                end = event.endAt.toLocalDateTime().toLocalTime(),
                            )
                        },
                        // 点缓冲卡先看详情，不再直接进编辑
                        onFuzzyClick = { event -> detail = event },
                        onAddTodo = { text -> scope.launch { repo.addTodo(text) } },
                        onToggleTodo = { todo -> scope.launch { repo.toggleTodo(todo) } },
                        onDeleteTodo = { todo -> scope.launch { repo.deleteTodo(todo) } },
                        onOpenDayLog = { event ->
                            logForm = LogForm("完成了：${event.title}", 30, event.tagId, event.id, null)
                        },
                        anchor = anchor,
                    )

                    Tab.RECORDS -> RecordsScreen(
                        today = today,
                        exacts = exacts,
                        fuzzies = fuzzies,
                        logs = logs,
                        tags = tags,
                        onExactClick = { event ->
                            val start = event.startAt.toLocalDateTime()
                            exactForm = ExactForm(
                                base = event,
                                day = start.toLocalDate(),
                                start = start.toLocalTime(),
                                end = event.endAt.toLocalDateTime().toLocalTime(),
                            )
                        },
                        onFuzzyClick = { event -> detail = event },
                        onLogClick = { log ->
                            logForm = LogForm(log.content, log.durationMinutes, log.tagId, log.exactEventId, log.fuzzyEventId)
                        },
                        onDeleteLog = { log -> scope.launch { repo.deleteLog(log) } },
                        anchor = anchor,
                    )

                    Tab.STATS -> StatsScreen(
                        today = today,
                        logs = logs,
                        fuzzies = fuzzies,
                        exacts = exacts,
                        tags = tags,
                    )

                    Tab.SETTINGS -> SettingsScreen(
                        container = container,
                        settings = settings,
                        anchor = anchor,
                    )
                }
            }

            /*
             * —— 原 shared-axis 切页动画（BISECT 期间停用，保留备查）——
             * 若确认是 AnimatedContent 的“两屏同场”导致崩溃，后续可换成 Crossfade / 简单 alpha 重做。
             * 页面分支与上方 when 完全一致，此处只保留动画壳：
             *
             * AnimatedContent(
             *     targetState = Tab.entries[tabIndex],
             *     transitionSpec = {
             *         // 向前切页：新页从右侧带弹簧滑入；旧页往左退出、略微缩小，形成视差
             *         val dir = if (targetState.ordinal >= initialState.ordinal) 1 else -1
             *         (
             *             slideInHorizontally(
             *                 animationSpec = springOf(damping = 0.8f, stiffness = 400f),
             *             ) { width -> (dir * width.coerceAtLeast(1).toFloat() / 6f).roundToInt() } +
             *                 fadeIn(tween(Motion.Base, easing = Motion.standard))
             *             ) togetherWith (
             *             slideOutHorizontally(
             *                 animationSpec = tween(Motion.Quick, easing = Motion.emphasized),
             *             ) { width -> (-dir * width.coerceAtLeast(1).toFloat() / 7f).roundToInt() } +
             *                 fadeOut(tween(Motion.Quick)) +
             *                 scaleOut(
             *                     targetScale = 0.98f,
             *                     animationSpec = tween(Motion.Base, easing = Motion.standard),
             *                 )
             *             )
             *     },
             *     contentKey = { it },
             *     label = "tab",
             *     modifier = Modifier.fillMaxSize(),
             * ) { tab -> when (tab) { /* 同上方箱子里的四个分支 */ } }
             */
        }
    }

    // ---------------- 弹层 ----------------

    if (showAddChooser) {
        BufferDialog(
            onDismiss = { showAddChooser = false },
            anchor = anchor,
            title = "记点什么？",
            subtitle = "精确、模糊，或者只是记一笔",
            actions = {
                DialogSecondaryButton(text = "取消") { showAddChooser = false }
            },
        ) {
            Spacer(Modifier.height(4.dp))
            InsetGroup(modifier = Modifier.fillMaxWidth(), opaque = true) {
                AddChoiceRow(
                    title = "精确日程",
                    subtitle = "有明确起止时间，到点提醒",
                    icon = Icons.Rounded.EditCalendar,
                    tint = MaterialTheme.colorScheme.secondary,
                ) {
                    showAddChooser = false
                    exactForm = ExactForm(null, today, LocalTime.of(9, 0), LocalTime.of(10, 0))
                }
                InsetDivider()
                AddChoiceRow(
                    title = "模糊日程",
                    subtitle = "只有一个时间窗口，什么时候做都行",
                    icon = Icons.Rounded.Bolt,
                    tint = MaterialTheme.colorScheme.primary,
                ) {
                    showAddChooser = false
                    fuzzyForm = FuzzyForm(null)
                }
                InsetDivider()
                AddChoiceRow(
                    title = "活动记录",
                    subtitle = "把刚做完的事记一笔",
                    icon = Icons.Rounded.Description,
                    tint = MaterialTheme.colorScheme.tertiary,
                ) {
                    showAddChooser = false
                    logForm = LogForm("", 30, null, null, null)
                }
            }
        }
    }

    // 缓冲事项详情（浏览 → 再决定编辑/完成/推迟/删除）
    detail?.let { event ->
        FuzzyDetailDialog(
            anchor = anchor,
            event = event,
            urgency = urgencyOf(event, today),
            tag = tags.firstOrNull { it.id == event.tagId },
            logs = logs.filter { it.fuzzyEventId == event.id }.sortedByDescending { it.occurredAt },
            onDismiss = { detail = null },
            onComplete = {
                scope.launch { repo.completeFuzzy(event) }
                detail = null
                logForm = LogForm("完成了：${event.title}", 30, event.tagId, null, event.id)
            },
            onPostpone = { days ->
                scope.launch { repo.postponeFuzzy(event, days.toLong()) }
                detail = null
            },
            onEdit = {
                detail = null
                fuzzyForm = FuzzyForm(event)
            },
            onDelete = {
                scope.launch { repo.deleteFuzzy(event) }
                detail = null
            },
        )
    }

    exactForm?.let { form ->
        ExactEditorDialog(
            anchor = anchor,
            tags = tags,
            base = form.base,
            initialDay = form.day,
            initialStart = form.start,
            initialEnd = form.end,
            onDismiss = { exactForm = null },
            onSubmit = { title, note, startAt, endAt, tagId, reminder, repeat ->
                scope.launch {
                    repo.saveExact(
                        ExactEvent(
                            id = form.base?.id ?: 0L,
                            title = title,
                            note = note,
                            startAt = startAt,
                            endAt = endAt,
                            tagId = tagId,
                            reminderOffsetMinutes = reminder,
                            repeatRule = repeat,
                            done = form.base?.done ?: false,
                            createdAt = form.base?.createdAt ?: System.currentTimeMillis(),
                        ),
                    )
                }
                exactForm = null
            },
            onDelete = form.base?.let { base ->
                { scope.launch { repo.deleteExact(base) }; exactForm = null }
            },
            onComplete = form.base?.let { base ->
                { scope.launch { repo.completeExact(base) }; exactForm = null }
            },
        )
    }

    fuzzyForm?.let { form ->
        FuzzyEditorDialog(
            anchor = anchor,
            tags = tags,
            base = form.base,
            today = today,
            onDismiss = { fuzzyForm = null },
            onSubmit = { title, note, earliest, latest, tagId ->
                scope.launch {
                    repo.saveFuzzy(
                        FuzzyEvent(
                            id = form.base?.id ?: 0L,
                            title = title,
                            note = note,
                            earliestEpochDay = earliest,
                            latestEpochDay = latest,
                            tagId = tagId,
                            status = form.base?.status ?: com.buffer.timemanager.data.FuzzyStatus.ACTIVE,
                            createdAt = form.base?.createdAt ?: System.currentTimeMillis(),
                            completedAt = form.base?.completedAt,
                            notifiedStage = form.base?.notifiedStage ?: "",
                        ),
                    )
                }
                fuzzyForm = null
            },
            onDelete = form.base?.let { base ->
                { scope.launch { repo.deleteFuzzy(base) }; fuzzyForm = null }
            },
            onComplete = form.base?.let { base ->
                {
                    scope.launch { repo.completeFuzzy(base) }
                    logForm = LogForm("完成了：${base.title}", 30, base.tagId, null, base.id)
                    fuzzyForm = null
                }
            },
            onPostpone = form.base?.let { base ->
                { days ->
                    scope.launch { repo.postponeFuzzy(base, days.toLong()) }
                    fuzzyForm = null
                }
            },
        )
    }

    logForm?.let { form ->
        LogDialog(
            anchor = anchor,
            tags = tags,
            initialTitle = form.title,
            initialMinutes = form.minutes,
            initialTagId = form.tagId,
            onDismiss = { logForm = null },
            onSave = { content, minutes, tagId ->
                scope.launch {
                    repo.addLog(
                        ActivityLog(
                            id = 0L,
                            content = content,
                            durationMinutes = minutes,
                            tagId = tagId,
                            occurredAt = Clock.nowMillis(),
                            exactEventId = form.exactId,
                            fuzzyEventId = form.fuzzyId,
                        ),
                    )
                }
                logForm = null
            },
        )
    }

    if (showCalendar) {
        CalendarDialog(
            anchor = anchor,
            today = today,
            exacts = exacts,
            fuzzies = fuzzies,
            onDismiss = { showCalendar = false },
            onPick = { day ->
                showCalendar = false
                dayDetail = day
            },
        )
    }

    dayDetail?.let { day ->
        DayScheduleDialog(
            anchor = anchor,
            day = day,
            exacts = exacts.filter { it.overlapsDay(day) }.sortedBy { it.startAt },
            fuzzies = fuzzies.filter {
                it.isActive() && day.toEpochDay() in it.earliestEpochDay..it.latestEpochDay
            },
            tags = tags,
            onDismiss = { dayDetail = null },
            onExactClick = { event ->
                dayDetail = null
                val start = event.startAt.toLocalDateTime()
                exactForm = ExactForm(event, start.toLocalDate(), start.toLocalTime(), event.endAt.toLocalDateTime().toLocalTime())
            },
            onAddExact = {
                dayDetail = null
                exactForm = ExactForm(null, day, LocalTime.of(9, 0), LocalTime.of(10, 0))
            },
        )
    }
}

@Composable
private fun AddChoiceRow(
    title: String,
    subtitle: String,
    icon: ImageVector,
    tint: Color,
    onClick: () -> Unit,
) {
    InsetRow(onClick = onClick) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(tint.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.92f),
            )
        }
        Spacer(Modifier.width(6.dp))
        Icon(
            Icons.Rounded.ChevronRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
            modifier = Modifier.size(16.dp),
        )
    }
}

/**
 * 悬浮胶囊底栏：左右各 16dp、距底 12dp、高 64dp、圆角 32dp。
 * 选中态只有**一颗**玻璃胶囊：位置由弹簧驱动，滑动过程中拉宽、圆角略增，
 * 停下后回落成整格宽 —— 视觉上像胶囊在 tab 之间「流」过去。
 * tab 自己不再画背景，只负责变色 + 图标弹跳 + 按压缩放。
 */
@Composable
private fun BufferBottomBar(current: Int, onChange: (Int) -> Unit) {
    val dark = isSystemInDarkTheme()
    val barShape = RoundedCornerShape(32.dp)
    val surface = MaterialTheme.colorScheme.surface
    val primary = MaterialTheme.colorScheme.primary
    val inactive = MaterialTheme.colorScheme.onSurfaceVariant

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(64.dp)
                .softShadow(barShape, 20.dp)
                .clip(barShape)
                .background(glassFillBrush(0.34f, dark, surface))
                .glassSheen(dark)
                .glassEdge(shape = barShape, edgeAlpha = 0.85f)
        ) {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val cell = maxWidth / Tab.entries.size

                // 唯一一颗胶囊的横坐标：弹簧跟随，位移不用 padding（负数会崩）
                val pillX by animateDpAsState(
                    targetValue = cell * current,
                    animationSpec = springOf(damping = 0.72f, stiffness = 380f),
                    label = "barPillX",
                )
                // 形变：先拉宽到 16%（140ms），再收回；停下时正好一格宽
                val stretch = remember { Animatable(0f) }
                var firstLayout by remember { mutableStateOf(true) }
                LaunchedEffect(current) {
                    if (firstLayout) {
                        firstLayout = false
                        return@LaunchedEffect
                    }
                    stretch.snapTo(0f)
                    stretch.animateTo(
                        targetValue = 0.16f,
                        animationSpec = tween(durationMillis = 140, easing = FastOutSlowInEasing),
                    )
                    stretch.animateTo(
                        targetValue = 0f,
                        animationSpec = springOf(damping = 0.78f, stiffness = 380f),
                    )
                }
                val pillHeight = 58.dp

                LiquidGlassSurface(
                    modifier = Modifier
                        .offset {
                            IntOffset(
                                x = pillX.roundToPx(),
                                y = ((64.dp - pillHeight) / 2f).roundToPx(),
                            )
                        }
                        .width(cell)
                        .height(pillHeight)
                        .graphicsLayer { scaleX = 1f + stretch.value },
                    shape = RoundedCornerShape(29.dp),
                    tint = if (dark) Color(0xFF2A3430) else Color.White,
                    tintAlpha = if (dark) 0.20f else 0.30f,
                    elevation = 8.dp,
                    glow = primary,
                    edgeAlpha = 0.9f,
                ) {}

                Row(modifier = Modifier.fillMaxSize()) {
                    Tab.entries.forEachIndexed { index, item ->
                        val selected = index == current
                        // 选中图标 1 → 1.08 → 1 的弹跳；切走时 Soft 落回
                        val iconPop = remember { Animatable(1f) }
                        LaunchedEffect(selected) {
                            if (selected) {
                                iconPop.animateTo(1.08f, springOf(damping = 0.38f, stiffness = 640f))
                                iconPop.animateTo(1f, springOf(damping = 0.38f, stiffness = 640f))
                            } else {
                                iconPop.animateTo(1f, Motion.Soft)
                            }
                        }
                        // 颜色跟着胶囊走：180ms 过渡，不做瞬切
                        val tint by animateColorAsState(
                            targetValue = if (selected) primary else inactive.copy(alpha = 0.55f),
                            animationSpec = tween(durationMillis = 180),
                            label = "tabTint",
                        )
                        Column(
                            modifier = Modifier
                                .width(cell)
                                .fillMaxHeight()
                                .tapScale { onChange(index) },
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            Icon(
                                item.icon,
                                contentDescription = item.label,
                                tint = tint,
                                modifier = Modifier
                                    .size(22.dp)
                                    .graphicsLayer {
                                        scaleX = iconPop.value
                                        scaleY = iconPop.value
                                    },
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                item.label,
                                style = MaterialTheme.typography.labelSmall,
                                color = tint,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                            )
                        }
                    }
                }
            }
        }
    }
}
