package com.buffer.timemanager.ui.components

import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.lerp
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.buffer.timemanager.data.FuzzyEvent
import com.buffer.timemanager.data.Tag
import com.buffer.timemanager.domain.Urgency
import com.buffer.timemanager.domain.UrgencyStage
import com.buffer.timemanager.domain.windowText
import com.buffer.timemanager.ui.theme.LocalIsDarkTheme
import com.buffer.timemanager.ui.theme.CardShape
import com.buffer.timemanager.ui.theme.LiquidGlassSurface
import com.buffer.timemanager.ui.theme.Motion
import com.buffer.timemanager.ui.theme.Stillness
import com.buffer.timemanager.ui.theme.springOf
import com.buffer.timemanager.ui.theme.urgencyColor
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.sin
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalContext
import com.buffer.timemanager.io.CrashLog

/**
 * 水位卡（液态玻璃版）。
 *
 * 整张卡是一片玻璃：半透明淡色底 + 上缘高光 + 彩色投影；
 * 玻璃里面注着一杯水，水从底部往上走，水面由两层不同速度的波峰和一条高光组成。
 * 水位再低也保留 8% 的底水，保证波浪永远看得见。
 *
 * 三档色：还早（薄荷）/ 差不多了（琥珀）/ 该做了（珊瑚，含超期）。
 * 超期不做灰化、不标红字，只把数字换成"N 天前"。
 */

// ---------------------------------------------------------------- palette
private val Ink = Color(0xFF0E3A34)

internal data class WaterTone(
    val water: Color,
    val deep: Color,
    val pale: Color
)

/**
 * 连续水位色：直接复用主题里的 5 段色标（0 草绿 → 0.35 黄绿 → 0.6 琥珀 → 0.8 橙 → 1 珊瑚）。
 * 传 0..1 的任意浮点都能取到插值色，所以拖动水面时颜色是连续走的，
 * 不会再出现「只有绿/黄红两档」的跳变。详情页、首页、编辑器预览共用这一份。
 */
internal fun waterRamp(progress: Float, dark: Boolean = false): WaterTone {
    val p = progress.coerceIn(0f, 1f)
    val water = urgencyColor(p)
    return WaterTone(
        water = water,
        // 投影/深水用同色压暗，不做第二套色标
        deep = water.copy(alpha = 0.72f),
        pale = if (dark) {
            lerp(Color(0xFF1D2421), water, 0.22f)
        } else {
            lerp(Color.White, water, 0.16f)
        }
    )
}

private val WaveAmplitude = 8.dp

/** 水位下限：低于这个值的时候仍按 8% 画，否则波浪会整条沉到卡底外面。 */
private const val MinLevel = 0.08f

/** 点击涟漪总时长：两圈扩散 + 淡出，控制在 420ms 内。 */
private const val RingDuration = 420

/**
 * 点击涟漪：两圈同心圆从触点扩散到卡宽 1.4 倍以外，420ms 内淡出。
 * 画在卡内的 Canvas 上（水面之上、文字之下），所以不会被玻璃底遮住。
 */
private fun DrawScope.drawTapRipples(
    center: Offset?,
    progress: Float,
    spanPx: Float,
    color: Color,
) {
    if (center == null) return
    if (progress <= 0f || progress >= 1f) return
    listOf(0f, 0.32f).forEach { lag ->
        val phase = ((progress - lag) / (1f - lag)).coerceIn(0f, 1f)
        if (phase > 0f) {
            val fade = 1f - phase
            drawCircle(
                color = color.copy(alpha = 0.28f * fade),
                radius = spanPx * 1.4f * phase,
                center = center,
                style = Stroke(width = (2.6f * fade + 0.4f).dp.toPx()),
            )
        }
    }
}

// ---------------------------------------------------------------- wave
private val Tau = (2 * PI).toFloat()

/** 缓存足够覆盖一次完整平移的波形，二次谐波让波峰两侧形成不同坡度。 */
private fun wavePath(
    surfaceY: Float,
    amplitude: Float,
    wavelength: Float,
    width: Float,
    bottom: Float? = null,
): Path {
    val samples = 32
    val cycles = ceil(width / wavelength).toInt() + 1
    val path = Path().apply { moveTo(0f, surfaceY) }
    for (sample in 1..cycles * samples) {
        val angle = (sample % samples).toFloat() / samples * Tau
        val wave = sin(angle) + 0.18f * sin(2f * angle)
        path.lineTo(sample * wavelength / samples, surfaceY + amplitude * wave)
    }
    if (bottom != null) {
        path.lineTo(cycles * wavelength, bottom)
        path.lineTo(0f, bottom)
        path.close()
    }
    return path
}

// ---------------------------------------------------------------- card
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun WaterLevelCard(
    event: FuzzyEvent,
    urgency: Urgency,
    tag: Tag?,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    /** 指定高度（如详情弹窗里 176dp、编辑器预览 92dp）；null 时用 compact/常规高度。 */
    height: Dp? = null,
    onClick: () -> Unit = {},
    /** true 时点「做完了」先播排水动画（水位涨满 + 下沉 + 淡出）再回调；详情弹窗用。 */
    drainOnComplete: Boolean = false,
    /** 从外部（详情弹窗的主按钮）触发同一条排水动画。 */
    drainSignal: Boolean = false,
    animateWaves: Boolean = true,
    onComplete: () -> Unit = {},
    /** 详情页手动拖水位：给卡片挂上垂直拖拽（其他位置保持 false）。 */
    dragEnabled: Boolean = false,
    onDragStart: () -> Unit = {},
    onDragCancel: () -> Unit = {},
    onDragEnd: () -> Unit = {},
    /** 每次拖动的竖向增量（px，向下为正），由调用方换算成进度。 */
    onDragDelta: (Float) -> Unit = {},
    /** 拖动中的实时水位（0..1）：非 null 时直接按它画，不再走弹簧跟随。 */
    progressOverride: Float? = null,
) {
    // 面包屑：崩溃在原生层/渲染线程时，也能知道最后停在哪一页
    val ctx = LocalContext.current
    SideEffect { CrashLog.breadcrumb(ctx, "water=draw") }
    val cardHeight = height ?: if (compact) 104.dp else 150.dp
    val numberSize = if (compact) 32.sp else 44.sp
    val corner = if (compact) RoundedCornerShape(22.dp) else CardShape

    // 水位平滑跟随：进度变化时「涨潮/退潮」，而不是瞬移
    val follow by animateFloatAsState(
        targetValue = urgency.progress.coerceIn(0f, 1f),
        animationSpec = spring(dampingRatio = 0.9f, stiffness = 120f),
        label = "waterFollow"
    )
    // 手动拖水位时，手指就是水位：直接用 override，弹簧跟随只负责非拖动场景
    val live = progressOverride?.coerceIn(0f, 1f)
    // 颜色跟着水位连续走：拖动中用手指值，平时跟着弹簧值
    val tone = waterRamp(live ?: follow, LocalIsDarkTheme.current)
    // 拖拽手势单独挂：只在详情页开，卡片自己的点击/长按保持不变
    val dragModifier = if (dragEnabled) {
        Modifier.pointerInput(Unit) {
            detectVerticalDragGestures(
                onDragStart = { onDragStart() },
                onDragCancel = { onDragCancel() },
                onDragEnd = { onDragEnd() },
            ) { change, dragAmount ->
                // 卡片自己吃掉竖直拖拽，别让弹窗外壳的手势抢走
                change.consume()
                onDragDelta(dragAmount)
            }
        }
    } else {
        Modifier
    }

    // 排水：0 → 1 的补充量，叠在 follow 之上，所以最终一定涨满
    val drain = remember { Animatable(0f) }
    var draining by remember { mutableStateOf(false) }
    var gone by remember { mutableStateOf(false) }
    // 点击涟漪：两圈从触点扩散，排水之前先把「按到了」讲清楚
    var tapCenter by remember { mutableStateOf<Offset?>(null) }
    var tapSeq by remember { mutableIntStateOf(0) }
    val ripple = remember { Animatable(1f) }
    LaunchedEffect(tapSeq) {
        if (tapSeq > 0) {
            ripple.snapTo(0f)
            ripple.animateTo(1f, tween(RingDuration, easing = LinearEasing))
        }
    }
    val cardScale by animateFloatAsState(
        targetValue = if (draining) 0.98f else 1f,
        // 先沉一下再退场：弹簧比 tween 更像「按下去」的物理反馈
        animationSpec = springOf(damping = 0.55f, stiffness = 520f),
        label = "waterSink"
    )
    val cardAlpha by animateFloatAsState(
        targetValue = if (gone) 0f else 1f,
        animationSpec = tween(Motion.Base, easing = Motion.standard),
        label = "waterFade"
    )
    // 长按抬起：1.02 + 阴影 22→30，松手用 Soft 落回。纯反馈，不弹菜单。
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    var lifted by remember { mutableStateOf(false) }
    val haptics = LocalHapticFeedback.current
    LaunchedEffect(pressed) {
        // 手指一离开就落回，长按状态不残留
        if (!pressed) lifted = false
    }
    val pressLift by animateFloatAsState(
        targetValue = when {
            lifted && pressed -> 1.02f
            pressed -> 0.97f
            else -> 1f
        },
        // 普通按压跟手（0.42 / 700），长按抬起 / 落回走 Soft
        animationSpec = if (pressed && !lifted) {
            springOf(damping = 0.42f, stiffness = 700f)
        } else {
            Motion.Soft
        },
        label = "waterLift"
    )
    val liftElevation by animateDpAsState(
        targetValue = if (lifted && pressed) 30.dp else 18.dp,
        animationSpec = springOf(damping = 0.78f, stiffness = 380f),
        label = "waterElevation"
    )
    val scope = rememberCoroutineScope()
    val ringSpanPx = with(LocalDensity.current) {
        LocalConfiguration.current.screenWidthDp.dp.toPx()
    }

    // 「做完了」：普通卡直接回调；详情里先排水再回调，别让卡片「啪」地消失
    val runDrain: suspend () -> Unit = {
        draining = true
        drain.animateTo(1f, tween(Motion.Base, easing = Motion.standard))
        delay(240)
        gone = true
        delay(Motion.Base.toLong())
        onComplete()
    }
    val finish: () -> Unit = {
        if (!drainOnComplete) {
            onComplete()
        } else if (!draining) {
            scope.launch { runDrain() }
        }
    }
    // 详情弹窗底部的主按钮也能拉起同一段排水动画
    LaunchedEffect(drainSignal) {
        if (drainSignal && drainOnComplete && !draining) runDrain()
    }

    // 相位只驱动绘制，暂停后从同一位置接着流动。
    val phaseOffset = (event.id % 7) / 7f
    var waveTime by remember(event.id) { mutableLongStateOf(0L) }
    // 弹窗打开时整页都在模糊，波纹继续算也没有人看得见：直接停掉，省下每帧重绘。
    // 静止态只停页面背景；水位本身是内容，弹窗里也要继续动。
    LaunchedEffect(event.id, animateWaves) {
        if (!animateWaves) return@LaunchedEffect
        var previousFrame = withFrameNanos { it }
        var elapsed = waveTime
        while (true) {
            val frame = withFrameNanos { it }
            elapsed += frame - previousFrame
            previousFrame = frame
            waveTime = elapsed
        }
    }

    // 缓冲池不数「还有几天开始」：先给出这件事大概占几周、几个月，
    // 只有真的快到了（不足一周）才落回具体天数。
    val spanDays = (event.latestEpochDay - event.earliestEpochDay).toInt().coerceAtLeast(1)
    val (number, suffix) = when (urgency.stage) {
        UrgencyStage.OVERDUE -> (-urgency.daysLeft) to "天前"
        else -> {
            val left = urgency.daysLeft
            when {
                left < 7 -> left to "天"
                spanDays >= 60 -> ((spanDays + 15) / 30).coerceAtLeast(1) to "个月"
                else -> ((spanDays + 6) / 7).coerceAtLeast(1) to "周"
            }
        }
    }

    LiquidGlassSurface(
        modifier = modifier
            .fillMaxWidth()
            .height(cardHeight)
            // 按压高光：白色径向光在触点浮起，160ms 进 / 240ms 出
            .pressGlow(corner)
            .graphicsLayer {
                scaleX = pressLift * cardScale
                scaleY = pressLift * cardScale
                alpha = cardAlpha
            }
            // 涟漪从触点扩散，不越出圆角
            .clip(corner)
            .then(dragModifier)
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull() ?: continue
                        if (event.type == PointerEventType.Press) {
                            tapCenter = change.position
                            tapSeq++
                        }
                    }
                }
            }
            .combinedClickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
                onLongClick = {
                    lifted = true
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                },
            ),
        shape = corner,
        tint = tone.pale,
        tintAlpha = if (compact) 0.30f else 0.26f,
        elevation = liftElevation.coerceAtLeast(0.dp),
        glow = tone.deep
    ) {
        // 玻璃里的水：tone 已经按当前水位连续取色，不再有「拖动色 / 静止色」两套
        val waterTint = tone.water
        val deepTint = tone.deep
        Spacer(
            Modifier
                .matchParentSize()
                .drawWithCache {
                    val w = size.width
                    val h = size.height
                    if (w <= 0f || h <= 0f) {
                        onDrawBehind { }
                    } else {
                        val base = live ?: follow
                        val level = base + drain.value * (1f - base)
                        val depth = h * level.coerceIn(MinLevel, 1f)
                        val surface = h - depth
                        val amplitude = minOf(WaveAmplitude.toPx(), h * 0.073f, depth * 0.62f)
                        val bob = minOf(1.6.dp.toPx(), depth * 0.16f)
                        val frontLength = w * 0.88f
                        val backLength = w * 0.68f
                        val backSurface = surface - amplitude * 0.54f
                        val bottom = h + bob + amplitude
                        val back = wavePath(backSurface, amplitude * 0.7f, backLength, w, bottom)
                        val front = wavePath(surface, amplitude, frontLength, w, bottom)
                        val crest = wavePath(surface, amplitude, frontLength, w)
                        val backFill = Brush.verticalGradient(
                            colors = listOf(tone.pale.copy(alpha = 0.78f), deepTint.copy(alpha = 0.54f)),
                            startY = backSurface - amplitude,
                            endY = h,
                        )
                        val frontFill = Brush.verticalGradient(
                            colors = listOf(waterTint.copy(alpha = 0.92f), deepTint.copy(alpha = 0.94f)),
                            startY = surface - amplitude,
                            endY = h,
                        )
                        val sheen = tone.pale.copy(alpha = 0.58f)
                        val highlightStroke = Stroke(width = 0.8.dp.toPx())
                        onDrawBehind {
                            val time = waveTime
                            val frontPhase = ((time % 7_800_000_000L) / 7_800_000_000f + phaseOffset) % 1f
                            val backPhase = ((time % 11_200_000_000L) / 11_200_000_000f + phaseOffset + 0.34f) % 1f
                            val lift = sin((time % 5_700_000_000L) / 5_700_000_000f * Tau)
                            clipRect(0f, 0f, w, h) {
                                translate(left = (backPhase - 1f) * backLength, top = -lift * bob) {
                                    drawPath(back, backFill)
                                }
                                translate(left = -frontPhase * frontLength, top = lift * bob * 0.65f) {
                                    drawPath(front, frontFill)
                                    drawPath(crest, sheen, style = highlightStroke)
                                }
                            }
                        }
                    }
                }
        )

        // 涟漪：水面之上、文字之下的那一层
        Canvas(Modifier.matchParentSize()) {
            drawTapRipples(
                center = tapCenter,
                progress = ripple.value,
                spanPx = ringSpanPx,
                color = tone.deep,
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = 14.dp, end = 14.dp, top = 10.dp, bottom = 12.dp)
        ) {
            Row(verticalAlignment = Alignment.Bottom) {
                // 数字滚动：旧数字往上淡出，新数字从下方滑上来
                AnimatedContent(
                    targetState = number,
                    transitionSpec = {
                        // 旧数字往上飘 60% 高度淡出，新数字携 Motion.Soft 从下方上来
                        (
                            slideInVertically(
                                animationSpec = springOf(damping = 0.78f, stiffness = 380f),
                                initialOffsetY = { (it * 0.6f).toInt() }
                            ) + fadeIn(tween(Motion.Quick, easing = Motion.standard))
                            ) togetherWith (
                            slideOutVertically(
                                animationSpec = tween(Motion.Quick, easing = Motion.standard),
                                targetOffsetY = { -(it * 0.6f).toInt() }
                            ) + fadeOut(tween(Motion.Quick, easing = Motion.standard))
                            )
                    },
                    label = "waterNumber",
                ) { value ->
                    // 新数字落地时 1.04 → 1 的 80ms 微过冲
                    var appeared by remember { mutableStateOf(false) }
                    LaunchedEffect(Unit) { appeared = true }
                    val pop by animateFloatAsState(
                        targetValue = if (appeared) 1f else 1.04f,
                        animationSpec = tween(Motion.Quick, easing = Motion.standard),
                        label = "numberPop",
                    )
                    Text(
                        text = "$value",
                        modifier = Modifier.graphicsLayer {
                            scaleX = pop
                            scaleY = pop
                        },
                        color = Ink,
                        style = TextStyle(
                            shadow = Shadow(
                                color = Color.Black.copy(alpha = if (LocalIsDarkTheme.current) 0.22f else 0.08f),
                                blurRadius = 6f,
                            )
                        ),
                        fontSize = numberSize,
                        fontWeight = FontWeight.ExtraBold,
                        lineHeight = numberSize,
                        letterSpacing = (-1).sp,
                        maxLines = 1
                    )
                }
                Spacer(Modifier.width(3.dp))
                Text(
                    text = suffix,
                    color = Ink.copy(alpha = 0.72f),
                    fontSize = if (compact) 11.sp else 13.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.padding(bottom = if (compact) 4.dp else 7.dp)
                )
            }

            if (!compact) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = urgency.stage.hint,
                    color = Ink.copy(alpha = 0.78f),
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(Modifier.weight(1f))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(tagColorOf(tag))
                )
                Text(
                    text = event.title,
                    color = Ink,
                    fontSize = if (compact) 13.sp else 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (!compact) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = windowText(event.earliestEpochDay, event.latestEpochDay),
                    color = Ink.copy(alpha = 0.62f),
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        // 右上角：做完了
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = 10.dp, end = 10.dp)
                .size(if (compact) 24.dp else 26.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.34f))
                .border(1.4.dp, Color.White.copy(alpha = 0.75f), CircleShape)
                .tapScale(onClick = finish)
        )
    }
}
