package com.buffer.timemanager.ui.sheets

import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.buffer.timemanager.data.ActivityLog
import com.buffer.timemanager.data.FuzzyEvent
import com.buffer.timemanager.data.Tag
import com.buffer.timemanager.domain.Clock
import com.buffer.timemanager.domain.stageFor
import com.buffer.timemanager.domain.urgencyOf
import com.buffer.timemanager.domain.Urgency
import com.buffer.timemanager.domain.UrgencyStage
import com.buffer.timemanager.domain.monthDay
import com.buffer.timemanager.domain.toLocalDateTime
import com.buffer.timemanager.domain.weekday
import com.buffer.timemanager.domain.windowText
import com.buffer.timemanager.ui.components.InsetGroup
import com.buffer.timemanager.ui.components.LiquidActionButton
import com.buffer.timemanager.ui.components.LiquidActionRow
import com.buffer.timemanager.ui.components.InsetRow
import com.buffer.timemanager.ui.components.SectionHeader
import com.buffer.timemanager.ui.components.TapAnchor
import com.buffer.timemanager.ui.components.WaterLevelCard
import com.buffer.timemanager.ui.components.tapScale
import com.buffer.timemanager.ui.theme.Glass
import com.buffer.timemanager.ui.theme.LiquidGlassSurface
import com.buffer.timemanager.ui.theme.Motion
import com.buffer.timemanager.ui.theme.springOf
import java.time.LocalDate
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * 缓冲事项详情：先看清楚，再决定做什么。
 *
 * 自上而下：标题 + 编辑 → 大水位数 → 天数步进器 → 快捷档位 → 时间轴 → 做过的记录；
 * 底部固定「做完了 / 再等一周」。
 *
 * v2.7.0 起，窗口调节以「天」为单位：`days = latest − today` 才是输入，
 * 水位 `p` 只是它的显示结果（days == 0 时 p = 1.0）。
 * 旧的「反解进度」在 p 靠近 0 时 1dp 就是好几天，手指停不住，已废弃。
 */
@Composable
fun FuzzyDetailDialog(
    event: FuzzyEvent,
    urgency: Urgency,
    tag: Tag?,
    logs: List<ActivityLog>,
    onDismiss: () -> Unit,
    onComplete: () -> Unit,
    onPostpone: (days: Int) -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onAdjustWindow: (earliest: Long, latest: Long) -> Unit,
    /** 拖水位：只写紧迫度，null = 跟随时间；日期一律不动。 */
    onSetManualProgress: (Float?) -> Unit,
    anchor: TapAnchor? = null,
) {
    val earliest = event.earliestEpochDay
    val latest = event.latestEpochDay
    val todayEpoch = Clock.today().toEpochDay()
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()

    // 排水：主按钮只负责拉起信号，真正的动画和时间线都在 WaterLevelCard 里
    var draining by remember { mutableStateOf(false) }

    // ---------------- 水位 = 独立紧迫度：拖动只改它，日期一律不动 ----------------
    val cardHeight = 176.dp
    val cardHeightPx = with(LocalDensity.current) { cardHeight.toPx() }

    // 有手动值就用手动值，没有就用时间算出来的当前水位
    val startProgress = (event.manualProgress ?: urgency.progress).coerceIn(0f, 1f)
    val progressAnim = remember(event.id) { Animatable(startProgress) }
    val liveProgress = progressAnim.value.coerceIn(0f, 1f)
    val pct = (liveProgress * 100f).roundToInt()
    val liveUrgency = urgency.copy(progress = liveProgress, stage = stageFor(liveProgress))

    // 窗口天数仍然只由 earliest/latest 决定；± 与档位改的是它
    val daysAnim = remember(event.id) {
        Animatable((latest - todayEpoch).toFloat().coerceIn(0f, 365f))
    }
    val days = daysAnim.value.roundToInt().coerceIn(0, 365)

    var dragging by remember { mutableStateOf(false) }
    // 每跨 5% 震一次，不按像素抖
    var lastHapticPct by remember { mutableIntStateOf(pct) }
    // 手动改过窗口后，「期望」改用插值显示（不再假装还是原始说法）
    var manualWindow by remember(event.id) { mutableStateOf(false) }

    // 外部变化（跟随时间 / 改窗口 / 撤销）要把水位接回来
    val naturalProgress = urgencyOf(event, Clock.today()).progress
    LaunchedEffect(event.manualProgress, event.earliestEpochDay, event.latestEpochDay) {
        val manual = event.manualProgress
        if (manual == null) {
            progressAnim.animateTo(naturalProgress.coerceIn(0f, 1f), springOf(0.85f, 320f))
        } else if (kotlin.math.abs(manual - progressAnim.value) > 0.01f) {
            progressAnim.snapTo(manual.coerceIn(0f, 1f))
        }
    }
    // 窗口被外部改（「再等一周」、提交天数），天数跟着走
    LaunchedEffect(event.earliestEpochDay, event.latestEpochDay) {
        daysAnim.animateTo((event.latestEpochDay - todayEpoch).toFloat().coerceIn(0f, 365f))
    }

    // 点按 ± / 点档位：合并 300ms 内的最后一次再写库，避免每一下都打数据库
    var pendingDays by remember(event.id) { mutableStateOf<Int?>(null) }
    LaunchedEffect(pendingDays) {
        val target = pendingDays ?: return@LaunchedEffect
        delay(300)
        manualWindow = true
        onAdjustWindow(earliest, todayEpoch + target)
        if (pendingDays == target) pendingDays = null
    }

    /** 步进入口统一走这里：整数天 + 弹簧落位 + 防抖写库；改窗口会清掉手动紧迫度。 */
    fun stepTo(target: Int) {
        val clamped = target.coerceIn(0, 365)
        if (clamped == daysAnim.value.roundToInt()) return
        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        manualWindow = true
        scope.launch { daysAnim.animateTo(clamped.toFloat(), springOf(0.85f, 320f)) }
        pendingDays = clamped
    }

    /** 松手吸附到 1% 整数；commit = 是否写入 manualProgress（取消时不写）。 */
    fun settleProgress(commit: Boolean) {
        val target = (progressAnim.value * 100f).roundToInt() / 100f
        scope.launch {
            progressAnim.animateTo(target, springOf(0.85f, 320f))
            if (commit) onSetManualProgress(target)
        }
    }

    val dragScale by animateFloatAsState(
        targetValue = if (dragging) 1.02f else 1f,
        animationSpec = Motion.Bouncy,
        label = "dragScale",
    )

    // 时间轴跟着水位平滑走
    val barProgress by animateFloatAsState(
        targetValue = if (draining) 1f else liveProgress,
        animationSpec = spring(dampingRatio = 0.9f, stiffness = 120f),
        label = "timelineProgress",
    )
    // 进度点到达时回弹一次 1.15 倍
    val dotPop = remember { Animatable(1f) }
    LaunchedEffect(Unit) {
        dotPop.snapTo(1f)
        dotPop.animateTo(1.15f, tween(Motion.Quick, easing = Motion.standard))
        dotPop.animateTo(1f, tween(Motion.Base, easing = Motion.standard))
    }

    val expectedDay = if (manualWindow) {
        // 窗口被手动改过：期望改为「期限的 85% 处」，只是展示，不落库
        todayEpoch + (days * 0.85f).roundToInt()
    } else {
        (earliest + latest) / 2
    }

    BufferDialog(
        onDismiss = onDismiss,
        anchor = anchor,
        title = event.title,
        subtitle = "${urgency.stage.hint} · ${windowText(earliest, latest)}",
        titleTrailing = {
            DialogTextButton(
                text = "编辑",
                color = MaterialTheme.colorScheme.primary,
                onClick = onEdit,
            )
        },
        actions = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.weight(1f)) {
                    DialogPrimaryButton(text = "做完了") {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        draining = true
                    }
                }
                Box(Modifier.weight(1f)) {
                    DialogSecondaryButton(text = "再等一周") {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        onPostpone(7)
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            LiquidActionRow {
                LiquidActionButton(
                    text = "删除",
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        onDelete()
                    },
                    accent = MaterialTheme.colorScheme.error,
                    modifier = Modifier.weight(1f),
                )
                LiquidActionButton(
                    text = "关闭",
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f),
                )
            }
        },
    ) {
        // 大号水位卡：点它进编辑，点右上角圆圈直接排水完成；
        // 上下拖水面 = 只改紧迫度（整卡 176dp ↔ 100%，往上更急），日期不动
        Box(Modifier.fillMaxWidth()) {
            WaterLevelCard(
                event = event,
                urgency = liveUrgency,
                tag = tag,
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer {
                        scaleX = dragScale
                        scaleY = dragScale
                    },
                compact = false,
                height = cardHeight,
                onClick = onEdit,
                drainOnComplete = true,
                drainSignal = draining,
                onComplete = onComplete,
                dragEnabled = true,
                onDragStart = {
                    dragging = true
                    lastHapticPct = (progressAnim.value * 100f).roundToInt()
                },
                onDragCancel = {
                    dragging = false
                    settleProgress(commit = false)
                },
                onDragEnd = {
                    dragging = false
                    settleProgress(commit = true)
                },
                onDragDelta = { dy ->
                    // 手指向上 dragAmount 为负；减号 = 向上水位升高（更急），不能反过来
                    val next = (progressAnim.value - dy / cardHeightPx).coerceIn(0f, 1f)
                    scope.launch { progressAnim.snapTo(next) }
                    // 每跨 5% 震一次，不按像素抖
                    val step = (next * 100f).roundToInt()
                    if (kotlin.math.abs(step - lastHapticPct) >= 5) {
                        lastHapticPct = step
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }
                },
                progressOverride = liveProgress,
            )
        }

        // 一行操作提示：拖动中变成「紧迫度 63% · 差不多了」，松手淡出回操作提示。
        // 手动值生效时右侧给「跟随时间」的撤销入口。
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            androidx.compose.animation.AnimatedContent(
                targetState = dragging,
                modifier = Modifier.weight(1f),
                transitionSpec = {
                    androidx.compose.animation.fadeIn(tween(160, easing = Motion.standard)) togetherWith
                        androidx.compose.animation.fadeOut(tween(120, easing = Motion.standard))
                },
                label = "dragHint",
            ) { active ->
                Text(
                    text = if (active) {
                        "紧迫度 $pct% · ${stageShort(liveUrgency.stage)}"
                    } else {
                        "拖水面粗调 · 点 ± 改天数"
                    },
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                        .copy(alpha = if (active) 0.75f else 0.45f),
                )
            }
            if (event.manualProgress != null) {
                FollowTimePill(onClick = { onSetManualProgress(null) })
            }
        }

        // 天数步进器：只改窗口，不带拖动（水位拖动在卡片上，两条入口互不抢手势）。
        // ± 点按 1 天 / 长按 400ms 后每 80ms 连续步进。
        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            DayStepperButton(symbol = "−", enabled = days > 0) { stepTo(days - 1) }
            Column(
                modifier = Modifier.width(132.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = if (days == 0) "今天" else "$days 天",
                    fontSize = 20.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = LocalDate.ofEpochDay(latest).let { "${it.monthDay()} ${it.weekday()}" },
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                )
            }
            DayStepperButton(symbol = "+", enabled = days < 365) { stepTo(days + 1) }
        }

        // 快捷档位：写死天数（一个月按 30 天，不按日历估）
        Spacer(Modifier.height(10.dp))
        QuickDayChips(days = days, onPick = { stepTo(it) })

        Spacer(Modifier.height(12.dp))

        // 时间轴：不透明内嵌块，不再叠第二层玻璃
        InsetGroup(modifier = Modifier.fillMaxWidth(), opaque = true) {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
                Row(Modifier.fillMaxWidth()) {
                    TimelineStop("最早", earliest, Modifier.weight(1f))
                    TimelineStop(
                        label = "期望",
                        epochDay = expectedDay,
                        modifier = Modifier.weight(1f),
                        note = if (manualWindow) "按窗口推算" else null,
                    )
                    TimelineStop("最晚", latest, Modifier.weight(1f), alignEnd = true)
                }
                Spacer(Modifier.height(12.dp))
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(10.dp)
                ) {
                    val barHeight = 6.dp.toPx()
                    val top = (size.height - barHeight) / 2f
                    val radius = barHeight / 2f
                    drawRoundRect(
                        brush = Brush.horizontalGradient(
                            listOf(Glass.mint, Glass.amber, Glass.coral)
                        ),
                        topLeft = Offset(0f, top),
                        size = Size(size.width, barHeight),
                        cornerRadius = CornerRadius(radius, radius)
                    )
                    // 已经过去的那一段盖一层白，视觉上「用掉了」
                    val elapsed = size.width * barProgress
                    if (elapsed > 0.5f) {
                        drawRoundRect(
                            color = Color.White.copy(alpha = 0.75f),
                            topLeft = Offset(0f, top),
                            size = Size(elapsed, barHeight),
                            cornerRadius = CornerRadius(radius, radius)
                        )
                    }
                    // 当前进度点：白底 + 深色描边，到达时回弹
                    val cx = elapsed.coerceIn(radius, size.width - radius)
                    val cy = size.height / 2f
                    val dotRadius = 7.dp.toPx() * dotPop.value
                    drawCircle(Color.White, radius = dotRadius, center = Offset(cx, cy))
                    drawCircle(
                        color = Color(0xFF1B1E1D).copy(alpha = 0.55f),
                        radius = dotRadius,
                        center = Offset(cx, cy),
                        style = Stroke(width = 1.5.dp.toPx())
                    )
                }
            }
        }

        Spacer(Modifier.height(16.dp))

        // 做过的记录
        SectionHeader(title = "做过 ${logs.size} 次")
        Spacer(Modifier.height(8.dp))
        if (logs.isEmpty()) {
            Text(
                text = "还没有做过记录",
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
            )
        } else {
            InsetGroup(modifier = Modifier.fillMaxWidth(), opaque = true) {
                logs.take(3).forEach { log ->
                    InsetRow(minHeight = 48.dp) {
                        Text(
                            text = log.occurredAt.toLocalDateTime().toLocalDate().monthDay(),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.width(52.dp),
                        )
                        Text(
                            text = log.content,
                            modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(4.dp))
    }
}

/**
 * 40dp 圆形玻璃按钮：点按一步；按住 400ms 后每 80ms 连续步进，松手即停。
 *
 * 用一个 pointerInput 里的 onPress 协程实现，而不是 combinedClickable——
 * 后者只会触发一次 onLongClick，做不出「连续」的手感。
 */
@Composable
private fun DayStepperButton(
    symbol: String,
    enabled: Boolean,
    onStep: () -> Unit,
) {
    val scope = rememberCoroutineScope()

    Box(
        modifier = Modifier
            .size(40.dp)
            .alpha(if (enabled) 1f else 0.35f)
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                detectTapGestures(
                    onPress = {
                        var repeated = false
                        val hold = scope.launch {
                            delay(400)
                            repeated = true
                            while (isActive) {
                                onStep()
                                delay(80)
                            }
                        }
                        val released = tryAwaitRelease()
                        hold.cancel()
                        if (released && !repeated) {
                            onStep()
                        }
                    }
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        LiquidGlassSurface(
            shape = CircleShape,
            tintAlpha = if (enabled) 0.28f else 0.12f,
            elevation = 6.dp,
        ) {
            Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) {
                Text(
                    text = symbol,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}

/** 五个写死天数的快捷档位；只有天数完全相等才高亮，不做模糊匹配。 */
@Composable
private fun QuickDayChips(days: Int, onPick: (Int) -> Unit) {
    val options = listOf(
        0 to "今天",
        3 to "3 天",
        7 to "1 周",
        14 to "2 周",
        30 to "1 个月",
    )
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        options.forEach { (value, label) ->
            val selected = days == value
            LiquidGlassSurface(
                modifier = Modifier.clickableChip { onPick(value) },
                shape = RoundedCornerShape(50),
                tint = if (selected) MaterialTheme.colorScheme.primary else Color.White,
                tintAlpha = if (selected) 0.55f else 0.16f,
                elevation = if (selected) 8.dp else 2.dp,
            ) {
                Text(
                    text = label,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    fontSize = 12.sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (selected) MaterialTheme.colorScheme.onSurface else
                        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.62f),
                    maxLines = 1,
                )
            }
        }
    }
}

/** 胶囊的点击：用最小可点区域，避免每个 chip 都包一层 Button。 */
private fun Modifier.clickableChip(onClick: () -> Unit): Modifier = this.then(
    Modifier.pointerInput(onClick) {
        detectTapGestures { onClick() }
    }
)

@Composable
private fun TimelineStop(
    label: String,
    epochDay: Long,
    modifier: Modifier = Modifier,
    alignEnd: Boolean = false,
    note: String? = null,
) {
    Column(
        modifier = modifier,
        horizontalAlignment = if (alignEnd) Alignment.End else Alignment.Start,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = LocalDate.ofEpochDay(epochDay).monthDay(),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
        )
        if (note != null) {
            Text(
                text = note,
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
            )
        }
    }
}

/** 手动紧迫度的撤销入口：点一下回到「跟随时间」，水位 spring 回时间算出来的值。 */
@Composable
private fun FollowTimePill(onClick: () -> Unit) {
    LiquidGlassSurface(
        modifier = Modifier.tapScale(pressedScale = 0.94f, onClick = onClick),
        shape = RoundedCornerShape(50),
        tintAlpha = 0.5f,
        elevation = 4.dp,
    ) {
        Text(
            text = "跟随时间",
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            fontSize = 11.sp,
            color = MaterialTheme.colorScheme.primary,
        )
    }
}

/** 拖动提示里的短档位词：只说状态，不写整句（整句是解释性文案）。 */
private fun stageShort(stage: UrgencyStage): String = when (stage) {
    UrgencyStage.CALM -> "还早"
    UrgencyStage.CONSIDER -> "可以开始"
    UrgencyStage.SOON -> "差不多了"
    UrgencyStage.URGENT -> "该做了"
    UrgencyStage.OVERDUE -> "过窗口了"
    UrgencyStage.NOT_STARTED -> "还没开始"
}
