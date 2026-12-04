package com.buffer.timemanager.ui

import android.os.Build

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.unit.IntOffset
import com.buffer.timemanager.ui.theme.LocalIsDarkTheme
import com.buffer.timemanager.ui.theme.LocalUIStyle
import com.buffer.timemanager.ui.theme.UIStyle
import com.buffer.timemanager.ui.liquid.LiquidGlass
import com.buffer.timemanager.ui.liquid.liquidMaterial
import com.buffer.timemanager.ui.theme.LiquidGlassSurface
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.LinearEasing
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
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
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
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.core.content.ContextCompat
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.buffer.timemanager.AppContainer
import com.buffer.timemanager.io.CrashLog
import com.buffer.timemanager.data.ActivityLog
import com.buffer.timemanager.data.AppSettings
import com.buffer.timemanager.data.ExactEvent
import com.buffer.timemanager.data.FuzzyEvent
import com.buffer.timemanager.data.RepeatRule
import com.buffer.timemanager.data.Todo
import com.buffer.timemanager.domain.Clock
import com.buffer.timemanager.domain.QuickAddParser
import com.buffer.timemanager.domain.hhmm
import com.buffer.timemanager.domain.isActive
import com.buffer.timemanager.domain.overlapsDay
import com.buffer.timemanager.domain.toLocalDateTime
import com.buffer.timemanager.domain.effectiveUrgency
import com.buffer.timemanager.ui.components.InsetDivider
import com.buffer.timemanager.ui.components.TapAnchor
import com.buffer.timemanager.ui.components.captureTapAnchor
import com.buffer.timemanager.ui.components.InsetGroup
import com.buffer.timemanager.ui.components.InsetRow
import com.buffer.timemanager.ui.components.liquidTapRipple
import com.buffer.timemanager.ui.components.pressGlow
import com.buffer.timemanager.ui.components.glassHighlight
import com.buffer.timemanager.ui.components.softShadow
import com.buffer.timemanager.ui.components.tapScale
import com.buffer.timemanager.ui.components.CountBadge
import com.buffer.timemanager.ui.components.BufferTextField
import com.buffer.timemanager.ui.components.BufferCard
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.material.icons.rounded.Check
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.activity.compose.BackHandler
import com.buffer.timemanager.ui.tour.TourAnchors
import com.buffer.timemanager.ui.tour.TourOverlay
import com.buffer.timemanager.ui.tour.TourStep
import com.buffer.timemanager.ui.tour.tourAnchor
import com.buffer.timemanager.ui.screens.HabitsScreen
import com.buffer.timemanager.ui.screens.PomodoroScreen
import com.buffer.timemanager.ui.screens.RecordsScreen
import kotlin.math.roundToInt
import com.buffer.timemanager.ui.screens.SettingsScreen
import com.buffer.timemanager.ui.screens.StatsScreen
import com.buffer.timemanager.ui.screens.TodayScreen
import com.buffer.timemanager.ui.sheets.BufferDialog
import com.buffer.timemanager.ui.sheets.CalendarDialog
import com.buffer.timemanager.ui.sheets.DayScheduleDialog
import com.buffer.timemanager.ui.sheets.DialogHeading
import com.buffer.timemanager.ui.sheets.DialogPrimaryButton
import com.buffer.timemanager.ui.sheets.DialogSecondaryButton
import com.buffer.timemanager.ui.sheets.ExactEditorDialog
import com.buffer.timemanager.ui.focus.FocusOverlay
import com.buffer.timemanager.focus.FocusService
import com.buffer.timemanager.ui.sheets.FuzzyDetailDialog
import com.buffer.timemanager.ui.sheets.FuzzyEditorDialog
import com.buffer.timemanager.ui.sheets.LogDialog
import com.buffer.timemanager.ui.sheets.QuickAddOverlay
import com.buffer.timemanager.ui.theme.Effects
import com.buffer.timemanager.ui.theme.Motion
import com.buffer.timemanager.ui.theme.Stillness
import com.buffer.timemanager.ui.theme.glassEdge
import com.buffer.timemanager.ui.theme.glassFillBrush
import com.buffer.timemanager.ui.theme.glassBlurBehind
import com.buffer.timemanager.ui.theme.glassSheen
import com.buffer.timemanager.ui.theme.springOf
import com.buffer.timemanager.ui.update.UpdateDialog
import com.buffer.timemanager.ui.update.UpdateViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

private enum class Tab(val label: String, val icon: ImageVector) {
    TODAY("今天", Icons.Rounded.Today),
    FOCUS("Deepen", Icons.Rounded.Timer),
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
    /** 非空＝在改一条已有记录；为空＝新建。以前这里没有 id，导致「改」变成了「新增」。 */
    val id: Long? = null,
    /** 已有记录的原发生时间：改分类不该把这条记录挪到「刚刚」。 */
    val occurredAt: Long? = null,
)

/** 「记一笔」里排在「未分类」后面的最近标签个数。 */
private const val RECENT_TAG_LIMIT = 3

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
fun BufferRoot(
    container: AppContainer,
    /**
     * 桌面小组件点进来时要打开的那条日程 id（字符串形态，契约见
     * `com.buffer.timemanager.ui.widget.EXTRA_OPEN_EXACT_ID`）。
     *
     * 为 null 表示普通启动；查不到对应日程时静默停在今日页。
     */
    initialExactId: String? = null,
    /**
     * 四段提醒的通知点进来时要打开的那条模糊事项 id（契约见
     * `com.buffer.timemanager.notify.Notifications.EXTRA_OPEN_FUZZY_ID`）。
     *
     * 数据还没读回来时先什么都不做，等 fuzzies 到了再匹配。
     */
    initialFuzzyId: String? = null,
    /** 专注通知点进来：直接进专注覆盖层（真实剩余时间从 DataStore 的 focus_end_at 来）。 */
    initialFocus: Boolean = false,
    /**
     * 由 MainActivity 持有：BufferRoot 把「是否有弹层开着」回写进去，
     * 根节点据此对「背景 + 内容」整层做模糊（Dialog 在独立 window，不受影响）。
     */
    overlayFlag: MutableState<Boolean>? = null,
) {
    val repo = container.repository
    val store = container.settings
    val scope = rememberCoroutineScope()

    val tags by repo.tags.collectAsStateWithLifecycle(initialValue = emptyList())
    val exacts by repo.allExacts.collectAsStateWithLifecycle(initialValue = emptyList())
    val fuzzies by repo.allFuzzies.collectAsStateWithLifecycle(initialValue = emptyList())
    val logs by repo.allLogs.collectAsStateWithLifecycle(initialValue = emptyList())
    // 「最近用过的标签」：按 occurredAt 倒序扫日志，取前 3 个去重后的非空 tagId。
    // 只认还活着的标签（删掉的标签不该在弹窗里留一个空胶囊）。
    // 在这里算好、以参数交给 LogDialog：弹窗内不再订阅第二条 allLogs，排序只做一次。
    val recentTagIds = remember(logs, tags) {
        val alive = tags.mapTo(HashSet()) { it.id }
        val seen = LinkedHashSet<Long>()
        for (log in logs.sortedByDescending { it.occurredAt }) {
            val id = log.tagId ?: continue
            if (id !in alive || !seen.add(id)) continue
            if (seen.size == RECENT_TAG_LIMIT) break
        }
        seen.toList()
    }
    val todos by repo.todos.collectAsStateWithLifecycle(initialValue = emptyList())
    val habits by repo.habits.collectAsStateWithLifecycle(initialValue = emptyList())
    val habitCheckIns by repo.habitCheckIns.collectAsStateWithLifecycle(initialValue = emptyList())
    // null = 数据还没读回来。故意不用 AppSettings() 占位：占位会让教程在第 1 帧
    // 读到 hasSeenOnboarding=false 而闪一下，老用户每次冷启动都会看到。
    val settings by store.settings.collectAsState(initial = null as AppSettings?)

    // 番茄钟：提到这里创建，5 个 tab 共享同一份计时状态 ——
    // 从「今天」长按日程跳过来时，看到的还是同一个倒计时。
    val pomodoroVm: PomodoroViewModel = viewModel(
        factory = PomodoroViewModel.factory(
            container = container,
            appContext = LocalContext.current.applicationContext,
        )
    )
    val pomodoroTimer by pomodoroVm.timer.collectAsStateWithLifecycle()
    val pomodoroPlan by pomodoroVm.plan.collectAsStateWithLifecycle()
    val pomodoroStats by pomodoroVm.stats.collectAsStateWithLifecycle()
    val pomodoroSessions by pomodoroVm.sessions.collectAsStateWithLifecycle()

    // 升级：拉清单、下载、校验全在 ViewModel 里，界面只消费状态 ——
    // 放这里创建才能跨 tab 存活，切到设置页再回来不会丢掉「下载中」。
    val updateVm: UpdateViewModel = viewModel(
        factory = UpdateViewModel.factory(
            LocalContext.current.applicationContext as Application,
        )
    )
    // 这里只收「弹窗开没开」这一个布尔，用于给底下的页面加模糊；
    // 具体状态由 UpdateHost 自己收，避免下载进度把整棵树带着重组。
    val updateDialogVisible by updateVm.dialogVisible.collectAsStateWithLifecycle()
    val today = Clock.today()
    val todayExacts = remember(exacts, today) {
        exacts.filter { it.overlapsDay(today) }.sortedWith(compareBy({ it.startAt }, { it.id }))
    }
    val activeFuzzies = remember(fuzzies, today) {
        fuzzies.filter { it.isActive() }
            .sortedByDescending { effectiveUrgency(it, today).progress }
    }

    var tabIndex by rememberSaveable { mutableIntStateOf(0) }
    var showAddChooser by remember { mutableStateOf(false) }
    // 随手记浮动输入层：打开时把整页糊掉，键盘只顶这个浮层，不压上面的日程区
    var todoComposer by rememberSaveable { mutableStateOf(false) }
    // Deepen 页：false = 番茄钟，true = 习惯养成
    var deepenHabits by rememberSaveable { mutableStateOf(false) }
    // 切换不改透明度：半透明会把后面那层模糊透上来，看起来就是「闪一下」。
    // 只做一次轻微的缩放回弹，页面全程是实的。
    val deepenPop = remember { Animatable(1f) }

    fun goDeepen(toHabits: Boolean) {
        if (toHabits == deepenHabits) return
        deepenHabits = toHabits
        scope.launch {
            deepenPop.snapTo(0.955f)
            deepenPop.animateTo(
                targetValue = 1f,
                animationSpec = spring(dampingRatio = 0.34f, stiffness = 540f),
            )
        }
    }
    var quickAddOpen by rememberSaveable { mutableStateOf(false) }
    var showCalendar by remember { mutableStateOf(false) }
    var dayDetail by remember { mutableStateOf<LocalDate?>(null) }
    var detail by remember { mutableStateOf<FuzzyEvent?>(null) }
    var exactForm by remember { mutableStateOf<ExactForm?>(null) }
    var fuzzyForm by remember { mutableStateOf<FuzzyForm?>(null) }
    var logForm by remember { mutableStateOf<LogForm?>(null) }
    // 长按今日日程 → 这个弹窗问「要不要开始一个番茄钟」
    var pomodoroTarget by remember { mutableStateOf<ExactEvent?>(null) }
    // 新手教程：首次启动自动弹一次；设置页「再看一遍」随时重放
    var tourIndex by rememberSaveable { mutableIntStateOf(-1) }
    var tourReady by rememberSaveable { mutableStateOf(false) }
    val tourSteps = remember {
        listOf(
            TourStep(
                anchor = "home.calendar",
                title = "日历在这里",
                body = "点它翻到任意一天，也能回到今天。首页只显示你选中的那一天。",
                tab = "TODAY",
            ),
            TourStep(
                anchor = "home.exact",
                title = "精确日程",
                body = "左边这列是几点做什么。点一下新建，到点只提醒一次。",
                tab = "TODAY",
            ),
            TourStep(
                anchor = "home.fuzzy",
                title = "缓冲池",
                body = "只给一个时间窗口，这周做完都行。水越高越该做，没有「逾期」。",
                tab = "TODAY",
            ),
            TourStep(
                anchor = "home.todo",
                title = "随手记",
                body = "临时想到一句就放这儿，不占时间，也不催你。",
                tab = "TODAY",
            ),
            TourStep(
                anchor = "home.quickAdd",
                title = "说一句就够了",
                body = "「明天九点开会，下午三点取快递」——它会把一句话拆成几件事，时间自动填好。",
                tab = "TODAY",
            ),
            TourStep(
                anchor = "tab.bar",
                title = "四个地方",
                body = "记录看你做过的事，Deepen 是你的专注与习惯，统计里有小票和周历。",
                tab = "TODAY",
            ),
            TourStep(
                anchor = "deepen.switch",
                title = "Deepen 有两种模式",
                body = "右上角在「专注 / 习惯」之间切换，番茄钟和每天的打卡都在这里。",
                tab = "FOCUS",
            ),
            TourStep(
                anchor = "deepen.habit",
                title = "习惯可以这样看",
                body = "清单、卡片、日历、热力图四种视角，点一下今天的圈就算打过卡。",
                tab = "FOCUS",
            ),
            TourStep(
                anchor = "records.filter",
                title = "记录页",
                body = "按精确、缓冲、记录筛。右上角的加号可以手动补一笔。",
                tab = "RECORDS",
            ),
            TourStep(
                anchor = "stats.switch",
                title = "统计不止一种",
                body = "右上角这个胶囊在「统计 / 生活小票 / 周历」之间切换。",
                tab = "STATS",
            ),
        )
    }

    // 面包屑/前台服务共用的 context（专注服务要它）
    val context = LocalContext.current

    // 专注覆盖层：endAt 是绝对时间戳，DataStore 与前台服务共用同一个值
    var focusOpen by rememberSaveable { mutableStateOf(false) }
    var focusEndAt by rememberSaveable { mutableStateOf(0L) }
    var focusTotalSeconds by rememberSaveable { mutableStateOf(0L) }
    var focusPrompt by rememberSaveable { mutableStateOf("") }
    var focusRemaining by remember { mutableLongStateOf(0L) }
    var focusPaused by rememberSaveable { mutableStateOf(false) }

    // settings 为 null（还没读回来）时不动作，等真实值到了再判断 —— 避免老用户闪一下教程
    LaunchedEffect(settings?.hasSeenOnboarding) {
        if (settings?.hasSeenOnboarding == false && tourIndex < 0) {
            TourAnchors.bounds.clear()
            tourIndex = 0
            tourReady = false
        }
    }

    // 启动 1.5s 后静默查一次：等首帧画完再发请求，别和冷启动抢 IO；
    // 静默失败不打扰用户，只有手动检查才把错误摆到弹窗上。
    LaunchedEffect(Unit) {
        delay(1500)
        updateVm.check(manual = false)
    }

    // 冷启动 / 从通知回来：DataStore 里还有未结束的专注 → 直接盖上去（含锁屏解锁回家）
    LaunchedEffect(settings?.focusEndAt, initialFocus) {
        if (focusOpen) return@LaunchedEffect
        val end = settings?.focusEndAt ?: 0L
        if (end > System.currentTimeMillis()) {
            focusEndAt = end
            focusTotalSeconds = settings?.focusTotalSeconds ?: 0L
            focusPrompt = settings?.focusPrompt.orEmpty()
            focusRemaining = ((end - System.currentTimeMillis()) / 1000).coerceAtLeast(0)
            focusPaused = false
            focusOpen = true
            FocusService.start(context, end, focusTotalSeconds, focusPrompt)
        }
    }

    // 覆盖层自己走秒：只用来更新数字，系统通知栏由 chronometer 自绘
    LaunchedEffect(focusOpen, focusEndAt, focusPaused) {
        if (!focusOpen || focusPaused) return@LaunchedEffect
        while (true) {
            val left = ((focusEndAt - System.currentTimeMillis()) / 1000).coerceAtLeast(0)
            focusRemaining = left
            if (left <= 0L) {
                focusOpen = false
                scope.launch { store.clearFocusState() }
                FocusService.stop(context)
                break
            }
            delay(1000)
        }
    }

    // 弹窗缩放起点：记录最近一次点击元素的窗口中心
    val anchor = remember { TapAnchor() }


    // 切 tab 记一条面包屑（LaunchedEffect：每次切换只写一次）
    LaunchedEffect(tabIndex) {
        CrashLog.breadcrumb(context, "tab=" + Tab.entries[tabIndex].name)
    }

    // 桌面小组件点进来：把 extra 里那条日程还原成既有的编辑弹窗（复用 ExactForm / 同一个对话框），
    // 不新开页面也不改首页布局。key 用 initialExactId，所以同一次启动只会处理一次。
    // 查不到（已删除 / 数据库还没恢复）就什么都不做 —— 停在今日页，不弹任何错误。
    LaunchedEffect(initialExactId) {
        val id = initialExactId?.toLongOrNull() ?: return@LaunchedEffect
        val event = runCatching { repo.exactById(id) }.getOrNull() ?: return@LaunchedEffect
        val start = event.startAt.toLocalDateTime()
        exactForm = ExactForm(
            base = event,
            day = start.toLocalDate(),
            start = start.toLocalTime(),
            end = event.endAt.toLocalDateTime().toLocalTime(),
        )
    }

    // 通知（四段提醒）点进来：等数据到齐后，把这条模糊事项的详情弹窗打开。
    // 以 fuzzies 为 key，所以冷启动时数据后到也能命中；已经在看同一条则不重复赋。
    LaunchedEffect(initialFuzzyId, fuzzies) {
        val id = initialFuzzyId?.toLongOrNull() ?: return@LaunchedEffect
        if (detail?.id == id) return@LaunchedEffect
        fuzzies.firstOrNull { it.id == id }?.let { detail = it }
    }

    // 详情页里改过窗口后，Room 回写的新对象追进 detail，避免弹窗仍显示旧天数
    LaunchedEffect(fuzzies) {
        val current = detail ?: return@LaunchedEffect
        fuzzies.firstOrNull { it.id == current.id }?.let { fresh ->
            if (fresh != current) detail = fresh
        }
    }

    // 任何一个弹层开着，就把背后页面虚化：统一派生，别在各处逐个 if。
    val overlayOpen by remember {
        derivedStateOf {
            showAddChooser || showCalendar || dayDetail != null || detail != null ||
                exactForm != null || fuzzyForm != null || logForm != null ||
                updateDialogVisible || quickAddOpen || todoComposer
        }
    }
    // 页面里自己开的弹窗（设置里的隐私说明、习惯编辑等）通过 DialogShell 占住 Stillness；
    // 它们同样要把整页糊掉、把背景时钟停掉。
    val contentBlur = overlayOpen || Stillness.active
    // 液态模式：弹层出现时整页往后收一点，视觉上「退到后面」，和弹窗形成层次；
    // 经典模式保持原样，不做缩放。
    val sceneScale by animateFloatAsState(
        targetValue = if (LocalUIStyle.current == UIStyle.LIQUID && overlayOpen) 0.945f else 1f,
        animationSpec = springOf(damping = 0.78f, stiffness = 280f),
        label = "sceneScale",
    )
    // 玻璃后保留页面轮廓，固定半径模糊配合短淡入，避免正文瞬间抽走。
    val sceneAlpha by animateFloatAsState(
        targetValue = if (LocalUIStyle.current == UIStyle.LIQUID && contentBlur) 0.62f else 1f,
        animationSpec = tween(if (contentBlur) 190 else 240, easing = LinearEasing),
        label = "sceneAlpha",
    )
    // 回写到 MainActivity 的根节点；离开页面时务必复位，避免模糊残留。
    LaunchedEffect(contentBlur) { overlayFlag?.value = contentBlur }
    // BufferRoot 自己托管的弹层（编辑日程、日历、随手记…）也要把底下的时钟与动画停住。
    LaunchedEffect(overlayOpen) { Stillness.setBusy(overlayOpen) }
    DisposableEffect(overlayFlag) { onDispose { overlayFlag?.value = false } }

    val rise = with(LocalDensity.current) { 12.dp.roundToPx() }

    /** 开始/继续：写 endAt + 起前台服务，界面与锁屏共用同一个截止时间。 */
    fun beginFocus(endAt: Long, totalSeconds: Long, prompt: String) {
        focusEndAt = endAt
        focusTotalSeconds = totalSeconds
        focusPrompt = prompt
        focusRemaining = ((endAt - System.currentTimeMillis()) / 1000).coerceAtLeast(0)
        focusPaused = false
        focusOpen = true
        scope.launch { store.setFocusState(endAt, totalSeconds, prompt) }
        FocusService.start(context, endAt, totalSeconds, prompt)
    }

    /** 暂停/结束/退出：撤通知、清 DataStore，覆盖层是否关闭由调用方决定。 */
    fun endFocus(closeOverlay: Boolean) {
        if (closeOverlay) focusOpen = false
        scope.launch { store.clearFocusState() }
        FocusService.stop(context)
    }

    fun focusPromptOf(minutes: Int): String =
        pomodoroTimer.focusLabel?.takeIf { it.isNotBlank() } ?: "专注 $minutes 分钟"

    // 通知栏点「暂停 / 结束」时服务会发一条进程内广播：覆盖层立刻跟着变，不等 DataStore 回流
    val currentEndAt by rememberUpdatedState(focusEndAt)
    val currentFocusOpen by rememberUpdatedState(focusOpen)
    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                when (intent?.getStringExtra(FocusService.EXTRA_EVENT)) {
                    "pause" -> if (currentFocusOpen) {
                        focusRemaining =
                            ((currentEndAt - System.currentTimeMillis()) / 1000).coerceAtLeast(0L)
                        focusPaused = true
                        pomodoroVm.pause()
                    }
                    "end" -> if (currentFocusOpen) {
                        pomodoroVm.stop()
                        focusOpen = false
                        endFocus(closeOverlay = true)
                    }
                }
            }
        }
        ContextCompat.registerReceiver(
            context,
            receiver,
            IntentFilter(FocusService.ACTION_FOCUS_EVENT),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        onDispose { runCatching { context.unregisterReceiver(receiver) } }
    }

    // 教程必须盖住底栏与 FAB，所以它是 Scaffold 的兄弟节点、且排在它后面
    // 水波纹挂在这一层：在内容模糊之上、弹层之下。
    Box(Modifier.fillMaxSize().then(if (contentBlur) Modifier else Modifier.liquidTapRipple())) {
    Scaffold(
        modifier = Modifier.fillMaxSize().windowInsetsPadding(
            WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
        ),
        // 显式透明：页面级容器绝不能盖住根节点的 PaintBackdrop
        containerColor = androidx.compose.ui.graphics.Color.Transparent,
        contentWindowInsets = WindowInsets(0),
        bottomBar = {
            // 键盘弹起：底栏整体滑走（弹簧），把屏幕全留给输入框
            val imeVisible = WindowInsets.isImeVisible
            // 弹窗打开：底栏不消失，只「退后」—— 失焦 + 缩小，落在遮罩下面
            val barAlpha by animateFloatAsState(
                targetValue = if (overlayOpen) {
                    if (LocalUIStyle.current == UIStyle.LIQUID) 0f else 0.35f
                } else 1f,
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
                Spacer(Modifier.height(12.dp))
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
            // 只有「记录」页需要这个 FAB：
            // 今天页自己有一个悬浮「+」，专注页整页是计时器，统计页是纯图表；
            // 设置页尤其不能有 —— 它会压在「清空所有数据」那一行上，还挡住通知横幅的「去开」
            if (Tab.entries[tabIndex] == Tab.RECORDS) {
                // 打开选择器时：图标转 45°、整体轻微收缩、阴影抬起 —— 一眼看出「已展开」
                // 弹层打开：FAB 和底栏一起「退后」——失焦、缩小、轻微虚化，落在 scrim 后面
                val fabAlpha by animateFloatAsState(
                    targetValue = if (overlayOpen) {
                        if (LocalUIStyle.current == UIStyle.LIQUID) 0f else 0.35f
                    } else 1f,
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
                // 底栏与浮动按钮随弹层退到背景。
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
                        onClick = { logForm = LogForm("", 30, null, null, null) },
                        modifier = Modifier
                            .graphicsLayer {
                                rotationZ = fabRotation
                                scaleX = fabScale
                                scaleY = fabScale
                            }
                            .shadow(elevation = fabElevation, shape = CircleShape, clip = false)
                            .then(if (LocalUIStyle.current == UIStyle.LIQUID) Modifier.pressGlow(CircleShape) else Modifier),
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
                .graphicsLayer {
                    scaleX = sceneScale
                    scaleY = sceneScale
                    alpha = sceneAlpha
                }
                // 弹层打开时把整页内容糊掉（API 31+ 生效，低版本退化为只压暗）。
                // 专注层是全屏不透明 Dialog，不再需要这里再糊一次。
                .glassBlurBehind(
                    contentBlur,
                    radiusDp = if (LocalUIStyle.current == UIStyle.LIQUID) 24f else 14f,
                    animated = false,
                ),
        ) {
            // BISECT：切 tab 不加过渡动画，任何时刻只有一个页面在 composition 里。
            // 若这样就不崩了，说明 AnimatedContent 的“两屏同场”才是本因，
            // 后续再换 Crossfade / 简单 alpha 动画重做。
            TabEntrance(tabIndex = tabIndex) {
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
                        // 长按 = 把这段日程变成一次专注，先问一句再切页
                        onExactLongPress = { event -> pomodoroTarget = event },
                        // 点缓冲卡先看详情，不再直接进编辑
                        onFuzzyClick = { event -> detail = event },
                        onQuickAdd = { showAddChooser = true },
                        onOpenQuickAdd = { quickAddOpen = true },
                        onOpenTodoComposer = { todoComposer = true },
                        onToggleTodo = { todo -> scope.launch { repo.toggleTodo(todo) } },
                        onDeleteTodo = { todo -> scope.launch { repo.deleteTodo(todo) } },
                        onOpenDayLog = { event ->
                            logForm = LogForm("完成了：${event.title}", 30, event.tagId, event.id, null)
                        },
                        anchor = anchor,
                        startExpanded = settings?.homeExpandedByDefault == true,
                        forceExpanded = tourIndex >= 0,
                        forceCollapsed = tourSteps.getOrNull(tourIndex)?.anchor == "home.quickAdd",
                    )

                    Tab.FOCUS -> Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                scaleX = deepenPop.value
                                scaleY = deepenPop.value
                            },
                    ) {
                    if (deepenHabits) {
                        HabitsScreen(
                            today = today,
                            habits = habits,
                            checkIns = habitCheckIns,
                            onToggle = { habit, day, current ->
                                scope.launch { repo.toggleHabitCheck(habit, day.toEpochDay(), current) }
                            },
                            onSaveHabit = { habit -> scope.launch { repo.saveHabit(habit) } },
                            onDeleteHabit = { habit -> scope.launch { repo.deleteHabit(habit) } },
                            onOpenFocus = { goDeepen(false) },
                        )
                    } else PomodoroScreen(
                        today = today,
                        plan = pomodoroPlan,
                        timer = pomodoroTimer,
                        stats = pomodoroStats,
                        sessions = pomodoroSessions,
                        onStart = { minutes ->
                            pomodoroVm.start(minutes)
                            beginFocus(
                                endAt = System.currentTimeMillis() + minutes * 60_000L,
                                totalSeconds = minutes * 60L,
                                prompt = focusPromptOf(minutes),
                            )
                        },
                        onPause = {
                            val left = ((focusEndAt - System.currentTimeMillis()) / 1000)
                                .coerceAtLeast(0L)
                            if (focusOpen) focusRemaining = left
                            pomodoroVm.pause()
                            focusPaused = true
                            endFocus(closeOverlay = false)
                        },
                        onResume = {
                            pomodoroVm.resume()
                            val left = pomodoroTimer.remainingSeconds.coerceAtLeast(1)
                            beginFocus(
                                endAt = System.currentTimeMillis() + left * 1000L,
                                totalSeconds = pomodoroTimer.totalSeconds.coerceAtLeast(left).toLong(),
                                prompt = focusPromptOf(pomodoroTimer.totalSeconds / 60),
                            )
                        },
                        onStop = {
                            pomodoroVm.stop()
                            endFocus(closeOverlay = true)
                        },
                        onReset = {
                            pomodoroVm.reset()
                            endFocus(closeOverlay = true)
                        },
                        onMinutesChange = { minutes -> pomodoroVm.onMinutesChange(minutes) },
                        focusLabel = pomodoroTimer.focusLabel,
                        onOpenHabits = { goDeepen(true) },
                    )
                    }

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
                            logForm = LogForm(
                                title = log.content,
                                minutes = log.durationMinutes,
                                tagId = log.tagId,
                                exactId = log.exactEventId,
                                fuzzyId = log.fuzzyEventId,
                                id = log.id,
                                occurredAt = log.occurredAt,
                            )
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
                        hiddenUsageApps = settings?.hiddenUsageApps.orEmpty(),
                        todayHiddenUsageApps = settings?.todayHiddenUsageApps.orEmpty(),
                        todayHiddenUsageDay = settings?.todayHiddenUsageDay ?: 0L,
                        onHideUsageApp = { pkg, forever ->
                            scope.launch { store.hideUsageApp(pkg, forever) }
                        },
                        onUnhideUsageApp = { pkg -> scope.launch { store.unhideUsageApp(pkg) } },
                        onSaveNote = { log, note ->
                            scope.launch { repo.updateLog(log.copy(note = note)) }
                        },
                    )

                    Tab.SETTINGS -> {
                        // settings 还没读回来时先不画设置页，避免用默认值闪一下
                        val s = settings
                        if (s != null) {
                            SettingsScreen(
                                container = container,
                                settings = s,
                                anchor = anchor,
                                onStartTour = {
                                    TourAnchors.bounds.clear()
                                    tourIndex = 0
                                    tourReady = false
                                },
                                onCheckUpdate = { updateVm.check(manual = true) },
                                updateStateFlow = updateVm.state,
                            )
                        }
                    }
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

        TodoComposerOverlay(
            visible = todoComposer,
            todos = todos,
            onDismiss = { todoComposer = false },
            onAdd = { text -> scope.launch { repo.addTodo(text) } },
            onToggle = { todo -> scope.launch { repo.toggleTodo(todo) } },
            onDelete = { todo -> scope.launch { repo.deleteTodo(todo) } },
        )

        QuickAddOverlay(
            visible = quickAddOpen,
            today = today,
            onDismiss = { quickAddOpen = false },
            onCreate = { drafts ->
                scope.launch {
                    drafts.forEach { draft ->
                        val zone = ZoneId.systemDefault()
                        if (draft.isExact) {
                            val startMinute = draft.startMinute ?: 9 * 60
                            val endMinute = draft.endMinute ?: (startMinute + 60)
                            val start = LocalDateTime.of(
                                draft.date,
                                LocalTime.of(startMinute / 60, startMinute % 60),
                            )
                            val end = LocalDateTime.of(
                                draft.date,
                                LocalTime.of((endMinute / 60) % 24, endMinute % 60),
                            )
                            repo.saveExact(
                                ExactEvent(
                                    title = draft.title,
                                    startAt = start.atZone(zone).toInstant().toEpochMilli(),
                                    endAt = end.atZone(zone).toInstant().toEpochMilli(),
                                ),
                            )
                        } else {
                            repo.saveFuzzy(
                                FuzzyEvent(
                                    title = draft.title,
                                    earliestEpochDay = draft.date.toEpochDay(),
                                    latestEpochDay = draft.date.plusDays(2).toEpochDay(),
                                ),
                            )
                        }
                    }
                }
                quickAddOpen = false
            },
        )

        // 引导：切到目标页，等界面停稳再亮高亮（否则会先闪一帧没有挖洞的暗屏）
        LaunchedEffect(tourIndex, stepTabOf(tourSteps, tourIndex)) {
            val step = tourSteps.getOrNull(tourIndex) ?: return@LaunchedEffect
            val targetTab = step.tab?.let { name -> Tab.entries.indexOfFirst { it.name == name } } ?: -1
            when (step.anchor) {
                "deepen.habit" -> deepenHabits = true
                "deepen.switch" -> deepenHabits = false
            }
            if (targetTab >= 0 && targetTab != tabIndex) {
                tabIndex = targetTab
                kotlinx.coroutines.delay(420)
            } else {
                kotlinx.coroutines.delay(180)
            }
            tourReady = true
        }

        // 聚光引导：压暗整屏，只亮当前控件
        TourOverlay(
            visible = tourIndex in tourSteps.indices && tourReady,
            steps = tourSteps,
            index = tourIndex.coerceAtLeast(0),
            onNext = {
                if (tourIndex >= tourSteps.lastIndex) {
                    tourIndex = -1
                    tourReady = false
                    settings?.let { scope.launch { store.markOnboardingSeen() } }
                } else {
                    tourReady = false
                    tourIndex += 1
                }
            },
            onSkip = {
                tourIndex = -1
                tourReady = false
                settings?.let { scope.launch { store.markOnboardingSeen() } }
            },
        )

        // 专注：整层覆盖（含底栏、FAB、状态栏区域），教程之上、弹层之下
        FocusOverlay(
            visible = focusOpen,
            remainingSeconds = { focusRemaining.toInt() },
            totalSeconds = (if (focusTotalSeconds > 0) focusTotalSeconds else pomodoroTimer.totalSeconds.toLong()).toInt(),
            prompt = focusPrompt.ifBlank { pomodoroTimer.focusLabel ?: "这一轮只做一件事" },
            paused = focusPaused || pomodoroTimer.paused,
            onPause = {
                val left = ((focusEndAt - System.currentTimeMillis()) / 1000).coerceAtLeast(0L)
                focusRemaining = left
                pomodoroVm.pause()
                focusPaused = true
                endFocus(closeOverlay = false)
            },
            onResume = {
                val left = if (focusPaused) focusRemaining.coerceAtLeast(1L).toInt()
                else pomodoroTimer.remainingSeconds.coerceAtLeast(1)
                pomodoroVm.resume()
                beginFocus(
                    endAt = System.currentTimeMillis() + left * 1000L,
                    totalSeconds = (if (focusTotalSeconds > 0) focusTotalSeconds
                    else pomodoroTimer.totalSeconds.toLong()).coerceAtLeast(left.toLong()),
                    prompt = focusPrompt.ifBlank { focusPromptOf(pomodoroTimer.totalSeconds / 60) },
                )
            },
            onFinish = {
                pomodoroVm.stop()
                focusOpen = false
                endFocus(closeOverlay = true)
            },
            onExit = {
                pomodoroVm.stop()
                focusOpen = false
                endFocus(closeOverlay = true)
            },
        )
    }

    // ---------------- 弹层 ----------------

    // 长按今日日程：极简确认，问完直接切到专注页并把日程绑定交给计时器
    val focusTarget = pomodoroTarget
    if (focusTarget != null) {
        BufferDialog(
            onDismiss = { pomodoroTarget = null },
            anchor = anchor,
            title = focusTarget.title,
            subtitle = "${focusTarget.startAt.hhmm()} – ${focusTarget.endAt.hhmm()}",
            actions = {
                DialogSecondaryButton(text = "取消") { pomodoroTarget = null }
                Spacer(Modifier.height(10.dp))
                DialogPrimaryButton(text = "开始 25 分钟专注") {
                    val scheduleId = focusTarget.id
                    pomodoroTarget = null
                    pomodoroVm.startForSchedule(scheduleId, 25)
                    tabIndex = Tab.entries.indexOf(Tab.FOCUS)
                    CrashLog.breadcrumb(context, "tab→FOCUS")
                }
            },
        ) {
            Text(
                text = "把这段时间交给一个番茄钟：25 分钟内只做这件事，结束时自动开始休息。",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }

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
            urgency = effectiveUrgency(event, today),
            tag = tags.firstOrNull { it.id == event.tagId },
            logs = logs.filter { it.fuzzyEventId == event.id }.sortedByDescending { it.occurredAt },
            onDismiss = { detail = null },
            onComplete = {
                scope.launch {
                    // completeFuzzy 自己已经写了一条「完成了：…」的记录，
                    // 这里把它的 id 接回来，弹窗就变成「改那一条」，只补时长，
                    // 不再另插一条（以前会多出一条 0 分钟的重复记录）。
                    val logId = repo.completeFuzzy(event)
                    logForm = LogForm("完成了：${event.title}", 30, event.tagId, null, event.id, logId)
                }
                detail = null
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
            // ± / 档位 = 改窗口天数；窗口一动，手动紧迫度自动作废
            onAdjustWindow = { earliest, latest ->
                // 先本地回写，弹窗立即显示新天数与新的自然水位；再落库
                detail = event.copy(
                    earliestEpochDay = earliest,
                    latestEpochDay = latest,
                    manualProgress = null,
                )
                scope.launch {
                    repo.updateFuzzyWindow(event, earliest, latest)
                    repo.markFuzzyNotified(event.id, "")
                }
            },
            // 拖水面 = 只写紧迫度，日期不动；null = 跟随时间
            onSetManualProgress = { value ->
                detail = event.copy(manualProgress = value)
                scope.launch { repo.setFuzzyManualProgress(event.id, value) }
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
                { tagId ->
                    // 弹窗里刚选的分类要跟着完成一起落库，不能还用打开时的旧快照
                    scope.launch { repo.completeExact(base.copy(tagId = tagId)) }
                    exactForm = null
                }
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
                { tagId ->
                    scope.launch {
                        val logId = repo.completeFuzzy(base.copy(tagId = tagId))
                        logForm = LogForm("完成了：${base.title}", 30, tagId, null, base.id, logId)
                    }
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
            recentTagIds = recentTagIds,
            // 新建标签：写库拿到新 id 再回填选中，颜色由 repo 按调色板顺序取
            onCreateTag = { name, onCreated ->
                scope.launch {
                    val id = repo.addTagWithNextColor(name)
                    onCreated(id)
                }
            },
            onDismiss = { logForm = null },
            onSave = { content, minutes, tagId ->
                scope.launch {
                    // 有 id 就是改那一条；否则才是新增。
                    // 以前无条件 addLog，于是「改」之后原记录还在、又插一条新的，
                    // 记录页两条并存、统计也跟着翻倍。
                    val log = ActivityLog(
                        id = form.id ?: 0L,
                        content = content,
                        durationMinutes = minutes,
                        tagId = tagId,
                        occurredAt = form.occurredAt ?: Clock.nowMillis(),
                        exactEventId = form.exactId,
                        fuzzyEventId = form.fuzzyId,
                    )
                    if (form.id != null) repo.updateLog(log) else repo.addLog(log)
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

    // 升级弹窗放在最后：全局唯一的弹层，不该被某个 tab 的进入动画盖住。
    // 状态在这一层单独收集，下载进度每 1% 更新时只重组这一小块，
    // 不再把整棵 BufferRoot（五个 tab、日历、弹窗）跟着重算一遍。
    UpdateHost(updateVm)
}

@Composable
private fun UpdateHost(vm: UpdateViewModel) {
    val state by vm.state.collectAsStateWithLifecycle()
    val visible by vm.dialogVisible.collectAsStateWithLifecycle()
    if (!visible) return
    UpdateDialog(
        state = state,
        onDismiss = vm::dismiss,
        onDownload = vm::download,
        onInstall = vm::install,
        onRetry = vm::retry,
    )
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
    val dark = LocalIsDarkTheme.current
    val barShape = RoundedCornerShape(32.dp)
    val surface = MaterialTheme.colorScheme.surface
    val primary = MaterialTheme.colorScheme.primary
    val inactive = MaterialTheme.colorScheme.onSurfaceVariant
    val liquid = LocalUIStyle.current == UIStyle.LIQUID
    val material = if (liquid) {
        Modifier.liquidMaterial(barShape, opacity = 0.70f, elevation = 12.dp)
    } else {
        Modifier.softShadow(barShape, 20.dp)
            .clip(barShape)
            .background(glassFillBrush(0.34f, dark, surface))
            .glassSheen(dark)
            .glassEdge(shape = barShape, edgeAlpha = 0.85f)
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
    ) {
        Box(
            modifier = Modifier
                .tourAnchor("tab.bar")
                .fillMaxWidth()
                .height(64.dp)
                .then(material)
        ) {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val cell = maxWidth / Tab.entries.size

                // 唯一一颗胶囊的横坐标：弹簧跟随，位移不用 padding（负数会崩）
                val pillX by animateDpAsState(
                    targetValue = cell * current,
                    animationSpec = springOf(damping = 0.72f, stiffness = 380f),
                    label = "barPillX",
                )
                // 液态拉丝：先朝目标方向拉长 26%，再用带回弹的弹簧收圆。
                // 拉伸时纵向压扁 6%，看起来像被「吸」过去的一团液体，而不是色块平移。
                val stretch = remember { Animatable(0f) }
                var firstLayout by remember { mutableStateOf(true) }
                val haptics = LocalHapticFeedback.current
                LaunchedEffect(current) {
                    if (firstLayout) {
                        firstLayout = false
                        return@LaunchedEffect
                    }
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    if (!liquid) stretch.snapTo(0f)
                    stretch.animateTo(
                        targetValue = if (liquid) 0.14f else 0.26f,
                        animationSpec = tween(durationMillis = 120, easing = FastOutSlowInEasing),
                    )
                    stretch.animateTo(
                        targetValue = 0f,
                        animationSpec = springOf(damping = 0.42f, stiffness = 460f),
                    )
                }
                val pillHeight = 58.dp

                // 尾迹：拉丝方向后方留一层很淡的强调色，给「液体被拖着走」补一口气
                Box(
                    modifier = Modifier
                        .offset {
                            IntOffset(
                                x = (pillX + ((cell * 0.18f) * -stretch.value * 6f)).roundToPx(),
                                y = ((64.dp - pillHeight) / 2f).roundToPx(),
                            )
                        }
                        .width(cell)
                        .height(pillHeight)
                        .graphicsLayer {
                            scaleX = 1f + stretch.value * 1.9f
                            scaleY = 1f - stretch.value * 0.30f
                            alpha = (stretch.value * 2.2f).coerceIn(0f, 0.34f)
                        }
                        .background(
                            Brush.horizontalGradient(
                                listOf(Color.Transparent, primary.copy(alpha = 0.35f), Color.Transparent),
                            ),
                            RoundedCornerShape(29.dp),
                        ),
                )

                val pillShape = RoundedCornerShape(29.dp)
                val pillModifier = Modifier
                    .offset {
                        IntOffset(
                            x = pillX.roundToPx(),
                            y = ((64.dp - pillHeight) / 2f).roundToPx(),
                        )
                    }
                    .width(cell)
                    .height(pillHeight)
                    .graphicsLayer {
                        scaleX = 1f + stretch.value
                        scaleY = 1f - stretch.value * 0.22f
                    }
                if (liquid) {
                    LiquidGlass(
                        modifier = pillModifier.clip(pillShape).drawWithCache {
                            val gleam = Brush.horizontalGradient(
                                colors = listOf(Color.Transparent, Color.White, Color.Transparent),
                            )
                            onDrawWithContent {
                                drawContent()
                                val amount = stretch.value.coerceIn(0f, 0.14f) / 0.14f
                                if (amount > 0.01f) drawRect(gleam, alpha = amount * 0.23f)
                            }
                        },
                        shape = pillShape,
                        tintAlpha = if (dark) 0.72f else 0.86f,
                        frost = 0.55f,
                    ) {}
                } else {
                    LiquidGlassSurface(
                        modifier = pillModifier,
                        shape = pillShape,
                        tint = if (dark) Color(0xFF2A3430) else Color.White,
                        tintAlpha = if (dark) 0.20f else 0.30f,
                        elevation = 8.dp,
                        glow = primary,
                        edgeAlpha = 0.9f,
                    ) {}
                }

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

/**
 * Tab 切换：空间连续——旧内容不横向滑动，新页从 0.98 / 8dp 下方淡进来。
 * 只有一个页面在 composition 里（沿用 BISECT 结论：不同场两屏）。
 */
@Composable
private fun TabEntrance(tabIndex: Int, content: @Composable () -> Unit) {
    // 只组合当前这一页：跨 tab 时从切换方向轻轻推入，别让两页同时在场（以前 AnimatedContent 崩过）。
    var lastTab by remember { mutableIntStateOf(tabIndex) }
    val direction = remember { mutableIntStateOf(1) }
    val progress = remember { Animatable(0f) }
    val liquid = LocalUIStyle.current == UIStyle.LIQUID
    LaunchedEffect(tabIndex) {
        direction.intValue = if (tabIndex >= lastTab) 1 else -1
        lastTab = tabIndex
        progress.snapTo(0f)
        progress.animateTo(1f, spring(dampingRatio = if (liquid) 0.85f else 0.72f, stiffness = 420f))
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                val p = if (liquid) progress.value.coerceIn(0f, 1f) else progress.value
                alpha = (p * 1.7f).coerceAtMost(1f)
                scaleX = 0.985f + 0.015f * p
                scaleY = 0.985f + 0.015f * p
                translationX = direction.intValue * (1f - p) * (if (liquid) 17.dp else 26.dp).toPx()
                translationY = (1f - p) * 4.dp.toPx()
                transformOrigin = TransformOrigin(0.5f, 0.55f)
            },
    ) {
        content()
    }
}


/**
 * 随手记浮层：贴底、跟着键盘走，背景整页虚化。
 *
 * 以前输入框长在待办卡里，键盘一弹就把上面的日程区压扁；
 * 现在输入挪到浮层，日程区一动不动，只负责被糊掉。
 */
@Composable
@OptIn(ExperimentalLayoutApi::class)
private fun TodoComposerOverlay(
    visible: Boolean,
    todos: List<Todo>,
    onDismiss: () -> Unit,
    onAdd: (String) -> Unit,
    onToggle: (Todo) -> Unit,
    onDelete: (Todo) -> Unit,
) {
    if (!visible) return
    val focus = remember { FocusRequester() }
    var draft by remember { mutableStateOf("") }
    val keyboard = LocalSoftwareKeyboardController.current

    fun close() {
        keyboard?.hide()
        onDismiss()
    }

    val liquid = LocalUIStyle.current == UIStyle.LIQUID
    val dark = LocalIsDarkTheme.current
    val entry = remember { Animatable(if (liquid) 0f else 1f) }
    BackHandler(enabled = visible) { close() }
    LaunchedEffect(Unit) {
        focus.requestFocus()
        entry.animateTo(1f, tween(210, easing = Motion.standard))
    }

    // 收键盘就收起这张卡：以前收起键盘卡片还留着，和首页那张随手记叠成两份。
    // 先等键盘真的出现过一次再监听，否则刚弹出、键盘还没起来的这一帧会被误判成「收掉了」。
    val imeVisible = WindowInsets.isImeVisible
    var imeShown by remember { mutableStateOf(false) }
    LaunchedEffect(imeVisible) {
        if (imeVisible) {
            imeShown = true
        } else if (imeShown) {
            close()
        }
    }

    val shape = RoundedCornerShape(28.dp)
    val material = if (liquid) {
        Modifier.liquidMaterial(
            shape,
            opacity = if (Effects.glassBlurEnabled && Build.VERSION.SDK_INT >= 31) 0.85f else 0.96f,
            elevation = 16.dp,
        )
    } else {
        Modifier.shadow(22.dp, shape).clip(shape)
            .background(if (dark) Color(0xFF20262A) else Color(0xFFFFFCF7))
    }
    Box(Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .drawBehind {
                    drawRect(Color.Black.copy(alpha = (if (liquid && dark) 0.23f else 0.16f) * entry.value))
                }
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = { close() },
                ),
        )
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.safeDrawing.union(WindowInsets.ime))
                .padding(horizontal = 12.dp)
                .padding(bottom = 10.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer {
                        val progress = entry.value
                        alpha = progress
                        translationY = 12.dp.toPx() * (1f - progress)
                    }
                    .then(material)
                    .padding(14.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "随手记",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.9f),
                    )
                    Spacer(Modifier.width(6.dp))
                    CountBadge(
                        count = todos.count { !it.done },
                        color = MaterialTheme.colorScheme.tertiary,
                    )
                    Spacer(Modifier.weight(1f))
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .clickable { close() },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "×",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    BufferTextField(
                        value = draft,
                        onValueChange = { draft = it },
                        placeholder = "随手记一句",
                        modifier = Modifier.weight(1f),
                        focusRequester = focus,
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
                            .clickable(enabled = draft.isNotBlank()) {
                                val text = draft.trim()
                                if (text.isNotEmpty()) {
                                    onAdd(text)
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
                if (todos.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 240.dp)
                            .verticalScroll(rememberScrollState()),
                    ) {
                        todos.forEach { todo ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 36.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(24.dp)
                                        .clickable { onToggle(todo) },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(18.dp)
                                            .clip(CircleShape)
                                            .background(
                                                if (todo.done) {
                                                    MaterialTheme.colorScheme.primary
                                                } else {
                                                    Color.Transparent
                                                }
                                            )
                                            .border(
                                                1.5.dp,
                                                if (todo.done) {
                                                    MaterialTheme.colorScheme.primary
                                                } else {
                                                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                                                },
                                                CircleShape,
                                            ),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        if (todo.done) {
                                            Icon(
                                                Icons.Rounded.Check,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onPrimary,
                                                modifier = Modifier.size(12.dp),
                                            )
                                        }
                                    }
                                }
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = todo.content,
                                    modifier = Modifier.weight(1f),
                                    style = MaterialTheme.typography.bodyMedium,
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
                                        .clickable { onDelete(todo) },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = "×",
                                        style = MaterialTheme.typography.bodyMedium,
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
}


/** 取得这一步要求的 tab 名（用于 LaunchedEffect 的 key，未用可忽略）。 */
private fun stepTabOf(steps: List<TourStep>, index: Int): String? =
    steps.getOrNull(index)?.tab
