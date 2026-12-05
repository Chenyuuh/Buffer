package com.buffer.timemanager.ui.screens

import android.content.Intent
import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.buffer.timemanager.data.ExactEvent
import com.buffer.timemanager.data.FuzzyEvent
import com.buffer.timemanager.data.Tag
import com.buffer.timemanager.data.Todo
import com.buffer.timemanager.domain.UrgencyStage
import com.buffer.timemanager.domain.greeting
import com.buffer.timemanager.domain.hhmm
import com.buffer.timemanager.domain.monthDay
import com.buffer.timemanager.domain.effectiveUrgency
import com.buffer.timemanager.domain.weekday
import com.buffer.timemanager.io.CrashLog
import com.buffer.timemanager.ui.CrashActivity
import com.buffer.timemanager.ui.components.AnimatedCheckMark
import com.buffer.timemanager.ui.components.BufferCard
import com.buffer.timemanager.ui.components.BufferTextField
import com.buffer.timemanager.ui.components.CountBadge
import com.buffer.timemanager.ui.components.InsetDivider
import com.buffer.timemanager.ui.components.InsetGroup
import com.buffer.timemanager.ui.components.InsetRow
import com.buffer.timemanager.ui.components.SectionHeader
import com.buffer.timemanager.ui.components.TapAnchor
import com.buffer.timemanager.ui.tour.tourAnchor
import com.buffer.timemanager.ui.components.WaterLevelCard
import com.buffer.timemanager.ui.components.captureTapAnchor
import com.buffer.timemanager.ui.components.glassHighlight
import com.buffer.timemanager.ui.components.pressGlow
import com.buffer.timemanager.ui.components.rememberEntrancePlayback
import com.buffer.timemanager.ui.components.softShadow
import com.buffer.timemanager.ui.components.staggerEnter
import com.buffer.timemanager.ui.components.tapOrHold
import com.buffer.timemanager.ui.components.tapScale
import com.buffer.timemanager.ui.theme.BufferBlue
import com.buffer.timemanager.ui.theme.BufferGreen
import com.buffer.timemanager.ui.theme.CardShape
import com.buffer.timemanager.ui.theme.Effects
import com.buffer.timemanager.ui.liquid.liquidMaterial
import com.buffer.timemanager.ui.theme.LocalUIStyle
import com.buffer.timemanager.ui.theme.UIStyle
import com.buffer.timemanager.ui.theme.LiquidGlassSurface
import com.buffer.timemanager.ui.theme.Motion
import com.buffer.timemanager.ui.theme.springOf
import com.buffer.timemanager.ui.theme.urgencyColor
import java.time.LocalDate
import java.time.LocalTime
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt

/** Hero 数字在 hero 态的放大倍率（基准字号 × 2.6 ≈ 96sp 的视觉大字）。 */
private const val HERO_DIGIT_SCALE = 2.6f

// 工作态两栏的唯一尺寸来源：改一个地方，两栏一起变
private val HomeCardHeight = 104.dp
private val HomeCardGap = 10.dp
private val HomeHeaderHeight = 30.dp
private val HomeColumnGap = 10.dp

/**
 * 首页：两态。
 *
 * - Hero：App 名 + 两个大数字（必须准点 / 缓冲在池）+ 底部最紧迫事项的水位带。
 *   轻点任意处（日历按钮除外）收进工作态。
 * - 工作态：原来的双栏（左精确 / 右缓冲）+ 贴底随手记。点顶部日期、或向下拖 >60dp 回 Hero。
 *
 * 两态之间用 [AnimatedContent] 交叉缩放；数字由同一份 `numberMorph` 驱动
 * （hero 2.6 倍 → 工作态 1 倍），看起来像「大字缩进小徽章」。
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
    /** 长按精确日程：v2.1.0 起用来「把这件事交给一个番茄钟」。 */
    onExactLongPress: (ExactEvent) -> Unit = {},
    onFuzzyClick: (FuzzyEvent) -> Unit,
    onQuickAdd: () -> Unit,
    onOpenQuickAdd: () -> Unit = {},
    quickAddAnchor: TapAnchor? = null,
    onOpenTodoComposer: () -> Unit,
    onToggleTodo: (Todo) -> Unit,
    onDeleteTodo: (Todo) -> Unit,
    onOpenDayLog: (ExactEvent) -> Unit,
    anchor: TapAnchor? = null,
    startExpanded: Boolean = false,
    forceExpanded: Boolean = false,
    forceCollapsed: Boolean = false,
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

    // ---------------- 两态状态机 ----------------
    var hero by rememberSaveable { mutableStateOf(!startExpanded) }
    // 聚光引导指到「说一句」时必须回到收起态，否则那个控件不存在
    LaunchedEffect(forceCollapsed) { if (forceCollapsed) hero = true }

    // 引导要指出精确/缓冲两栏和随手记，这几样只在展开态里，所以引导期间钉在展开态
    LaunchedEffect(forceExpanded) {
        if (forceExpanded) hero = false
    }

    // 数字 morph 的唯一来源：hero 放大 2.6 倍，工作态回到 1 倍。
    // 欠阻尼 0.72 / 380 —— 落回小徽章时收得干脆、末尾带一点回弹。
    val numberMorph by animateFloatAsState(
        targetValue = if (hero) HERO_DIGIT_SCALE else 1f,
        animationSpec = springOf(damping = 0.72f, stiffness = 380f),
        label = "heroNumberMorph",
    )

    // Hero 数字入场：进页面 0 → N 滚一次（不是每次切态都滚）
    var entered by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { entered = true }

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

    // 紧急出口：长按标题 / 日期直接打开诊断页（没崩过也能看面包屑）
    val diagnostics = {
        Toast.makeText(ctx, "诊断信息", Toast.LENGTH_SHORT).show()
        ctx.startActivity(Intent(ctx, CrashActivity::class.java))
        Unit
    }

    BoxWithConstraints(
        Modifier.fillMaxSize().drawBehind {
            if (shade > 0f) drawRect(shadeBrush, alpha = shade)
        },
    ) {
        val compactNote = maxHeight < 140.dp
        val scrollHeader = maxHeight < 460.dp
        val narrowTitle = maxWidth < 360.dp
        val denseHero = maxHeight < 620.dp

        AnimatedContent(
            targetState = hero,
            transitionSpec = {
                (fadeIn(tween(Motion.Base)) + scaleIn(initialScale = 0.96f, animationSpec = springOf(0.8f, 380f))) togetherWith
                    (fadeOut(tween(Motion.Quick)) + scaleOut(targetScale = 1.04f)) using SizeTransform(clip = false)
            },
            label = "todayHero",
        ) { isHero ->
            if (isHero) {
                HeroToday(
                    today = today,
                    exactCount = pendingExacts.size,
                    fuzzies = fuzzies,
                    entered = entered,
                    numberMorph = numberMorph,
                    dense = denseHero,
                    narrowTitle = narrowTitle,
                    onOpenCalendar = onOpenCalendar,
                    onDiagnostics = diagnostics,
                    onQuickAdd = onQuickAdd,
                    onOpenQuickAdd = onOpenQuickAdd,
                    anchor = quickAddAnchor,
                    onCollapse = { hero = false },
                )
            } else {
                // ---------------- 工作态：双栏 + 随手记（做减法后的原结构） ----------------
                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxSize()
                        // 向下拖 >60dp 回 Hero。子级（LazyColumn / verticalScroll）先消费，
                        // 所以只有从空白处或页头下拉才触发，不会抢走列表滚动。
                        .heroPullGesture(hero, onPull = { hero = true })
                        .padding(start = 16.dp, end = 16.dp, bottom = 8.dp),
                ) {
                    // 随手记最多长到「上方还剩两张卡」的位置，再高就在卡片内部滚动
                    val todosMax = (maxHeight - 320.dp).coerceIn(130.dp, 420.dp)
                    Column(Modifier.fillMaxSize()) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .then(defocus)
                            .then(
                                if (scrollHeader) {
                                    Modifier.verticalScroll(rememberScrollState())
                                } else {
                                    Modifier
                                },
                            ),
                    ) {
                        Spacer(Modifier.height(8.dp))

                        // ---------------- 页头：日期 34sp + 缓冲数徽章 ----------------
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = today.monthDay(),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .combinedClickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null,
                                        onClick = { hero = true },
                                        onLongClick = diagnostics,
                                    )
                                    .padding(horizontal = 2.dp, vertical = 4.dp),
                                fontSize = 34.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = (-0.5).sp,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                            )
                            Spacer(Modifier.width(10.dp))
                            PoolBadge(count = fuzzies.size, morph = numberMorph)
                            Spacer(Modifier.weight(1f))
                            CalendarOrb(
                                onClick = onOpenCalendar,
                                modifier = Modifier.tourAnchor("home.calendar"),
                            )
                        }

                        Spacer(Modifier.height(8.dp))

                        // ---------------- 双栏：同构构造，第一张卡顶边严格等高 ----------------
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 8.dp)
                                .then(
                                    if (scrollHeader) {
                                        Modifier.height(200.dp)
                                    } else {
                                        Modifier.weight(1f)
                                    },
                                ),
                            horizontalArrangement = Arrangement.spacedBy(HomeColumnGap),
                        ) {
                            // 左：精确日程（普通 Column，与右栏同一套滚动容器）
                            HomeColumn(
                                modifier = Modifier
                                    .weight(leftWeight)
                                    .fillMaxHeight()
                                    .then(
                                        if (scrollHeader) {
                                            Modifier
                                        } else {
                                            Modifier.verticalScroll(rememberScrollState())
                                        },
                                    ),
                                header = {
                                    SectionHeaderRow(
                                        title = "精确日程",
                                        count = pendingExacts.size,
                                        accent = MaterialTheme.colorScheme.secondary,
                                        trailing = { AddGlyph("新建精确日程", onAddExact, anchor, Modifier.tourAnchor("home.exact")) },
                                    )
                                },
                            ) {
                                if (pendingExacts.isEmpty()) {
                                    EmptyRule(widthFraction = 0.6f)
                                } else {
                                    pendingExacts.forEachIndexed { index, event ->
                                        if (index > 0) Spacer(Modifier.height(HomeCardGap))
                                        ExactCard(
                                            event = event,
                                            tag = tags.firstOrNull { it.id == event.tagId },
                                            modifier = Modifier
                                                .staggerEnter(index, entrancePlaying)
                                                .captureTapAnchor(anchor),
                                            onClick = { onExactClick(event) },
                                            onLongClick = { onExactLongPress(event) },
                                        )
                                    }
                                }

                                if (finishedExacts.isNotEmpty()) {
                                    Spacer(Modifier.height(14.dp))
                                    SectionHeaderRow(title = "已完成", count = finishedExacts.size)
                                    Spacer(Modifier.height(HomeCardGap))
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

                            // 右：缓冲池（同样普通 Column + verticalScroll）
                            HomeColumn(
                                modifier = Modifier
                                    .weight(1f - leftWeight)
                                    .fillMaxHeight()
                                    .then(
                                        if (scrollHeader) {
                                            Modifier
                                        } else {
                                            Modifier.verticalScroll(rememberScrollState())
                                        },
                                    ),
                                header = {
                                    SectionHeaderRow(
                                        title = "缓冲池",
                                        // 徽章始终存在（即使 0）——省掉它会因内边距造成两栏高度差
                                        count = fuzzies.size,
                                        accent = MaterialTheme.colorScheme.primary,
                                        trailing = { AddGlyph("新建缓冲事项", onAddFuzzy, anchor, Modifier.tourAnchor("home.fuzzy")) },
                                    )
                                },
                            ) {
                                if (fuzzies.isEmpty()) {
                                    EmptyRule(widthFraction = 0.5f)
                                } else {
                                    fuzzies.forEachIndexed { index, event ->
                                        if (index > 0) Spacer(Modifier.height(HomeCardGap))
                                        WaterLevelCard(
                                            event = event,
                                            urgency = effectiveUrgency(event, today),
                                            tag = tags.firstOrNull { it.id == event.tagId },
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .staggerEnter(index, entrancePlaying)
                                                .captureTapAnchor(anchor),
                                            compact = true,
                                            height = HomeCardHeight,
                                            animateWaves = !noteEditing,
                                            onClick = { onFuzzyClick(event) },
                                            onComplete = { onFuzzyClick(event) },
                                        )
                                    }
                                }
                                Spacer(Modifier.height(4.dp))
                            }
                        }
                    }
                    }
                    TodosCard(
                        todos = todos,
                        openCount = openTodos.size,
                        onOpenTodoComposer = onOpenTodoComposer,
                        onToggleTodo = onToggleTodo,
                        onDeleteTodo = onDeleteTodo,
                        compact = compactNote,
                        editing = noteEditing,
                        overlay = true,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .heightIn(max = todosMax),
                    )
                }
            }
        }
    }
}

/**
 * 工作态的下拉手势：累计向下拖超过 60dp 就回 Hero。
 *
 * 只装在页面根上：滚动子级会先消费竖直拖拽，所以列表滚动不受影响，
 * 从页头 / 空白处下拉才生效。
 */
private fun Modifier.heroPullGesture(hero: Boolean, onPull: () -> Unit): Modifier =
    this.then(
        Modifier.pointerInput(hero) {
            var pulled = 0f
            detectVerticalDragGestures(
                onDragStart = { pulled = 0f },
                onDragEnd = { pulled = 0f },
                onDragCancel = { pulled = 0f },
            ) { change, dragAmount ->
                pulled = (pulled + dragAmount).coerceAtLeast(0f)
                if (pulled > 60.dp.toPx()) {
                    pulled = 0f
                    change.consume()
                    onPull()
                }
            }
        },
    )

// ---------------------------------------------------------------- Hero

/**
 * Hero 态：App 名 / 两个大数字 / 底部最紧迫事项水位带 / 下拉提示。
 *
 * 三条横带分别贴顶、居中、贴底（不用 weight），矮屏上也不会因为权重分配把内容挤没。
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun HeroToday(
    today: LocalDate,
    exactCount: Int,
    fuzzies: List<FuzzyEvent>,
    entered: Boolean,
    numberMorph: Float,
    dense: Boolean,
    narrowTitle: Boolean,
    onOpenCalendar: () -> Unit,
    onDiagnostics: () -> Unit,
    onQuickAdd: () -> Unit,
    onOpenQuickAdd: () -> Unit,
    anchor: TapAnchor? = null,
    onCollapse: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val tapSource = remember { MutableInteractionSource() }
    val haptics = LocalHapticFeedback.current

    // 「记一笔」：Hero 里长出来（0.8 → 1），工作态没有这颗
    var fabShown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { fabShown = true }
    val fabScale by animateFloatAsState(
        targetValue = if (fabShown) 1f else 0.8f,
        animationSpec = springOf(damping = 0.55f, stiffness = 520f),
        label = "heroFabScale",
    )
    val fabAlpha by animateFloatAsState(
        targetValue = if (fabShown) 1f else 0f,
        animationSpec = tween(durationMillis = Motion.Base),
        label = "heroFabAlpha",
    )

    // 进页面 0 → N 滚一次
    val exactValue by animateFloatAsState(
        targetValue = if (entered) exactCount.toFloat() else 0f,
        animationSpec = tween(durationMillis = 2 * Motion.Base, easing = Motion.standard),
        label = "heroExactCount",
    )
    val fuzzyValue by animateFloatAsState(
        targetValue = if (entered) fuzzies.size.toFloat() else 0f,
        animationSpec = tween(durationMillis = 2 * Motion.Base, easing = Motion.standard),
        label = "heroFuzzyCount",
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            // 任意处轻点收进工作态；子级的 clickable（日历、完成圆）会先消费
            .clickable(interactionSource = tapSource, indication = null, onClick = onCollapse),
    ) {
        // ---------------- 顶部：问候 → Buffer（自若垫底）→ 日期 ----------------
        Column(
            modifier = Modifier
                .align(Alignment.TopStart)
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
        ) {
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = greeting(LocalTime.now().hour),
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Medium,
                    letterSpacing = 0.2.sp,
                    color = cs.onSurfaceVariant.copy(alpha = 0.66f),
                )
                Spacer(Modifier.weight(1f))
                CalendarOrb(
                    onClick = onOpenCalendar,
                    modifier = Modifier.tourAnchor("home.calendar"),
                )
            }
            Spacer(Modifier.height(2.dp))
            Box(
                modifier = Modifier.combinedClickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                    onLongClick = onDiagnostics,
                ),
            ) {
                var bufferWidth by remember { mutableIntStateOf(0) }
                val density = LocalDensity.current
                // 「自若」垫在 Buffer 下层偏右，从 er 那个位置开始露出一半，
                // 像印章压在半透明纸下面——不抢标题，但让这一屏有个自己的记号。
                Text(
                    text = "自若",
                    modifier = Modifier
                        .offset(
                            x = with(density) { (bufferWidth * 0.50f).toDp() },
                            y = 6.dp,
                        ),
                    fontSize = 92.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = 12.sp,
                    lineHeight = 96.sp,
                    color = cs.onSurface.copy(alpha = 0.085f),
                )
                Text(
                    text = "Buffer",
                    modifier = Modifier.onSizeChanged { bufferWidth = it.width },
                    fontSize = if (narrowTitle) 56.sp else 64.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = (-2.5).sp,
                    lineHeight = 66.sp,
                    color = cs.onSurface,
                    maxLines = 1,
                    softWrap = false,
                )
            }
            Spacer(Modifier.height(8.dp))
            Row {
                Text(
                    text = today.monthDay(),
                    modifier = Modifier.alignByBaseline(),
                    fontSize = 22.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = (-0.3).sp,
                    color = cs.onSurface,
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = today.weekday(),
                    modifier = Modifier.alignByBaseline(),
                    fontSize = 15.sp,
                    letterSpacing = 0.4.sp,
                    color = cs.onSurfaceVariant.copy(alpha = 0.58f),
                )
            }
        }

        // ---------------- 中部：两个数字块 + 正下方 16dp 的下拉箭头 ----------------
        Column(
            modifier = Modifier.align(Alignment.Center).fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                HeroNumber(
                    value = exactValue,
                    label = "必须准点",
                    accent = BufferBlue,
                    morph = numberMorph,
                    modifier = Modifier.weight(1f),
                    blockHeight = if (dense) 112.dp else 152.dp,
                )
                Box(
                    Modifier
                        .width(1.dp)
                        .height(72.dp)
                        .background(cs.outline.copy(alpha = 0.2f)),
                )
                HeroNumber(
                    value = fuzzyValue,
                    label = "缓冲在池",
                    accent = BufferGreen,
                    morph = numberMorph,
                    modifier = Modifier.weight(1f),
                    blockHeight = if (dense) 112.dp else 152.dp,
                )
            }
            Spacer(Modifier.height(16.dp))
            ScrollCue()
        }

        // ---------------- 底部：右下角「记一笔」悬浮加号 ----------------
        // 自带的 clickable 会先消费点击，所以点它不会把页面展开
        Row(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .fillMaxWidth()
                .padding(start = 20.dp, end = 20.dp, bottom = 84.dp)
                .graphicsLayer {
                    scaleX = fabScale
                    scaleY = fabScale
                    alpha = fabAlpha
                },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val liquid = LocalUIStyle.current == UIStyle.LIQUID
            val quickShape = RoundedCornerShape(24.dp)
            val quickMaterial = if (liquid) {
                Modifier.liquidMaterial(quickShape, opacity = 0.11f, edgeAlpha = 1.03f)
            } else Modifier.clip(quickShape).background(cs.surface.copy(alpha = 0.62f))
            Row(
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .then(quickMaterial)
                    .then(if (liquid) Modifier.tapScale(onClick = onOpenQuickAdd) else Modifier.clickable(onClick = onOpenQuickAdd))
                    .tourAnchor("home.quickAdd")
                    .captureTapAnchor(anchor)
                    .padding(start = 16.dp, end = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "说一句，拆成几件事",
                    modifier = Modifier.weight(1f),
                    fontSize = 13.sp,
                    color = cs.onSurfaceVariant.copy(alpha = 0.75f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(cs.primary.copy(alpha = 0.12f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Rounded.Add,
                        contentDescription = null,
                        tint = cs.primary,
                        modifier = Modifier.size(17.dp),
                    )
                }
            }
            Spacer(Modifier.width(10.dp))
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .tapScale(pressedScale = 0.92f) {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        onQuickAdd()
                    },
            ) {
                LiquidGlassSurface(
                    modifier = Modifier.fillMaxSize()
                        .then(if (liquid) Modifier.background(cs.primary, CircleShape) else Modifier),
                    shape = CircleShape,
                    tint = cs.primary,
                    tintAlpha = if (liquid) 0f else 0.90f,
                    elevation = 18.dp,
                    glow = cs.primary,
                ) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Rounded.Add,
                            contentDescription = "记一笔",
                            tint = cs.onPrimary,
                            modifier = Modifier.size(26.dp),
                        )
                    }
                }
            }
        }
    }
}

/**
 * Hero 的一个数字块：呼吸环 + 大数字 + 色条 + 小标签。
 *
 * 环半径取块内可用空间的半径（≤96dp），手机上不会跨过中间那条竖线。
 */
@Composable
private fun HeroNumber(
    value: Float,
    label: String,
    accent: Color,
    morph: Float,
    modifier: Modifier = Modifier,
    blockHeight: Dp = 152.dp,
) {
    val cs = MaterialTheme.colorScheme
    val breath by rememberInfiniteTransition(label = "heroBreath").animateFloat(
        initialValue = 0.10f,
        targetValue = 0.22f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 4000, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "heroBreathAlpha",
    )
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier = Modifier.fillMaxWidth().height(blockHeight),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(Modifier.fillMaxSize()) {
                // 弹簧 / 尺寸变化都可能给到负值，先夹住再画（负半径会直接抛）
                val radius = (min(size.width, size.height) / 2f - 2.dp.toPx()).coerceAtLeast(0f)
                if (radius > 0f) {
                    drawCircle(
                        color = cs.primary.copy(alpha = breath),
                        radius = radius,
                        style = Stroke(width = 1.2.dp.toPx(), cap = StrokeCap.Round),
                    )
                }
            }
            MorphDigits(
                value = value.roundToInt(),
                morph = morph,
                // hero 视觉字号 96sp：基准字号 × 2.6
                baseSize = (96f / HERO_DIGIT_SCALE).sp,
                color = cs.onSurface,
            )
        }
        Spacer(Modifier.height(2.dp))
        Box(
            Modifier
                .width(40.dp)
                .height(4.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(accent.copy(alpha = 0.5f)),
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = label,
            fontSize = 12.sp,
            letterSpacing = 0.3.sp,
            color = cs.onSurfaceVariant.copy(alpha = 0.7f),
        )
    }
}

/**
 * 数字 morph：同一个 [AnimatedContent] 承载数字文本，外层 graphicsLayer 由 `morph` 缩放。
 *
 * Hero 里用基准字号 × 2.6（≈96sp），工作态徽章里 ×1（12sp）——
 * 切态时 `morph` 从 2.6 弹回 1，同一个数字就「缩进」了徽章。
 */
@Composable
private fun MorphDigits(
    value: Int,
    morph: Float,
    baseSize: TextUnit,
    color: Color,
    modifier: Modifier = Modifier,
    fontWeight: FontWeight = FontWeight.ExtraBold,
) {
    Box(
        modifier = modifier.graphicsLayer {
            scaleX = morph
            scaleY = morph
        },
        contentAlignment = Alignment.Center,
    ) {
        AnimatedContent(
            targetState = value,
            transitionSpec = { fadeIn(tween(Motion.Quick)) togetherWith fadeOut(tween(Motion.Quick)) },
            label = "morphDigits",
        ) { digits ->
            Text(
                text = digits.toString(),
                fontSize = baseSize,
                fontWeight = fontWeight,
                letterSpacing = (-2).sp,
                color = color,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

/** 工作态页头的小徽章：显示缓冲数，也是数字 morph 的落点。 */
@Composable
private fun PoolBadge(count: Int, morph: Float) {
    val cs = MaterialTheme.colorScheme
    Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) {
        Box(
            Modifier
                .matchParentSize()
                .background(cs.primary.copy(alpha = 0.14f), CircleShape),
        )
        MorphDigits(
            value = count,
            morph = morph,
            baseSize = 12.sp,
            color = cs.primary,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

/** 最底部的下拉提示：20dp 箭头，1.6s 上下 4dp，唯一允许的「指示」，不配文字。 */
@Composable
private fun ScrollCue() {
    val shift by rememberInfiniteTransition(label = "scrollCue").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2000, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "scrollCueShift",
    )
    Icon(
        Icons.Rounded.KeyboardArrowDown,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f),
        modifier = Modifier
            .size(20.dp)
            .offset { IntOffset(0, (shift * 4.dp.toPx()).roundToInt()) },
    )
}

/** 44dp 圆形玻璃日历按钮。 */
@Composable
private fun CalendarOrb(onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(44.dp)
            .tapScale(onClick = onClick)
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

/** 空状态：一条居中细线，没有句子。 */
@Composable
private fun EmptyRule(widthFraction: Float) {
    Box(
        modifier = Modifier.fillMaxWidth().height(64.dp),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .fillMaxWidth(widthFraction.coerceIn(0f, 1f))
                .height(1.dp)
                .background(MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)),
        )
    }
}

/** 小节标题右侧的圆形加号。 */
@Composable
private fun AddGlyph(description: String, onClick: () -> Unit, anchor: TapAnchor?, modifier: Modifier) {
    Box(
        modifier = modifier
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
/** 工作态的列：固定高表头 + 固定 10dp 间距 + 内容，两栏用同一份构造。 */
@Composable
private fun HomeColumn(
    modifier: Modifier = Modifier,
    header: @Composable () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(modifier) {
        header()
        Spacer(Modifier.height(HomeCardGap))
        content()
    }
}

/** 两栏共用的表头行：标题 + 计数徽章 + 右侧加号，全在这一行内垂直居中。 */
@Composable
private fun SectionHeaderRow(
    title: String,
    count: Int? = null,
    accent: Color = MaterialTheme.colorScheme.primary,
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = HomeHeaderHeight),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
        )
        if (count != null) {
            Spacer(Modifier.width(6.dp))
            CountBadge(count = count, color = accent)
        }
        Spacer(Modifier.weight(1f))
        trailing?.invoke()
    }
}

/**
 * 精确日程卡：上下结构 —— 时间行（20sp 起 / 14sp 止同基线）+ 标题最多两行。
 *
 * 固定 [HomeCardHeight]，与右侧水位卡同高；不用 chevron，整张卡可点。
 */
@Composable
private fun ExactCard(
    event: ExactEvent,
    tag: Tag?,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    onLongClick: () -> Unit = {},
) {
    val cs = MaterialTheme.colorScheme
    val accent = if (tag != null) Color(tag.color) else cs.secondary
    val barColor = if (event.done) cs.outlineVariant else accent
    val contentAlpha = if (event.done) 0.45f else 1f
    val timeAlpha = if (LocalUIStyle.current == UIStyle.LIQUID) 0.90f else 0.55f
    BufferCard(
        modifier = modifier
            .fillMaxWidth()
            .height(HomeCardHeight)
            .tapOrHold(onClick = onClick, onLongClick = onLongClick),
        contentPadding = 0,
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 14.dp, vertical = 12.dp),
        ) {
            Box(
                Modifier
                    .width(3.dp)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(2.dp))
                    .background(barColor),
            )
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        text = event.startAt.hhmm(),
                        fontSize = 20.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = (-0.3).sp,
                        color = cs.onSurface.copy(alpha = contentAlpha),
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.alignByBaseline(),
                    )
                    Text(
                        text = " – ",
                        fontSize = 14.sp,
                        color = cs.onSurfaceVariant.copy(alpha = timeAlpha * contentAlpha),
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.alignByBaseline(),
                    )
                    Text(
                        text = event.endAt.hhmm(),
                        fontSize = 14.sp,
                        color = cs.onSurfaceVariant.copy(alpha = timeAlpha * contentAlpha),
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.alignByBaseline(),
                    )
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = event.title,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    lineHeight = 18.sp,
                    color = cs.onSurface.copy(alpha = contentAlpha),
                    textDecoration = if (event.done) TextDecoration.LineThrough else TextDecoration.None,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/**
 * 贴底的随手记：标题 + 计数徽章 + 输入胶囊 + 待办列表。
 *
 * 卡身收紧到 96–132dp（键盘弹出时 [compact] 放开高度限制，优先显示输入行）。
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TodosCard(
    todos: List<Todo>,
    openCount: Int,
    onOpenTodoComposer: () -> Unit,
    onToggleTodo: (Todo) -> Unit,
    onDeleteTodo: (Todo) -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    editing: Boolean = false,
    overlay: Boolean = false,
) {
    val haptics = LocalHapticFeedback.current

    BufferCard(
        modifier = modifier
            .heightIn(
                min = if (compact) 0.dp else 96.dp,
                max = if (compact || overlay) Dp.Unspecified else 132.dp,
            )
            .then(if (editing) Modifier else Modifier.pressGlow(CardShape)),
        contentPadding = 12,
        showGlass = !editing && !overlay,
        color = if (overlay) MaterialTheme.colorScheme.surface.copy(alpha = 0.97f)
        else MaterialTheme.colorScheme.surface,
    ) {
        // 可用高度很小时优先显示输入行。
        if (!compact) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "随手记",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.2.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.9f),
                )
                Spacer(Modifier.width(6.dp))
                CountBadge(count = openCount, color = MaterialTheme.colorScheme.tertiary)
            }
            Spacer(Modifier.height(6.dp))
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 46.dp)
                .clip(RoundedCornerShape(23.dp))
                .clickable(onClick = onOpenTodoComposer)
                .tourAnchor("home.todo")
                .padding(start = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "随手记一句",
                modifier = Modifier.weight(1f),
                fontSize = 16.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
            )
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Rounded.Add,
                    contentDescription = "随手记",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
                    modifier = Modifier.size(20.dp),
                )
            }
        }

        if (!compact) {
            Spacer(Modifier.height(4.dp))
            if (todos.isNotEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        // 叠在日程卡上时可以长高：内部滚动只兜住极端情况
                        .heightIn(max = if (overlay) 220.dp else 40.dp)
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
