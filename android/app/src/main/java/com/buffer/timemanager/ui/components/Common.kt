package com.buffer.timemanager.ui.components

import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.unit.takeOrElse
import androidx.compose.animation.animateColorAsState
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
import com.buffer.timemanager.ui.theme.UIStyle
import com.buffer.timemanager.ui.theme.LocalUIStyle
import com.buffer.timemanager.ui.theme.LiquidGlassPane
import com.buffer.timemanager.ui.theme.LocalIsDarkTheme
import com.buffer.timemanager.ui.liquid.liquidMaterial
import com.buffer.timemanager.ui.theme.glassFillBrush
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.buffer.timemanager.data.ReminderOffset
import com.buffer.timemanager.data.Tag
import com.buffer.timemanager.domain.Statistics
import com.buffer.timemanager.ui.sheets.BufferDialog
import com.buffer.timemanager.ui.sheets.DialogPrimaryButton
import com.buffer.timemanager.ui.sheets.DialogTextButton
import com.buffer.timemanager.ui.theme.CardShape
import com.buffer.timemanager.ui.theme.Motion
import com.buffer.timemanager.ui.theme.PillShape
import com.buffer.timemanager.ui.theme.ShadowInk
import com.buffer.timemanager.ui.theme.Spacing
import com.buffer.timemanager.ui.theme.glassEdge
import com.buffer.timemanager.ui.theme.glassSheen
import com.buffer.timemanager.ui.theme.springPress
import com.buffer.timemanager.ui.theme.springOf
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalTime
import kotlin.math.sin

// ---------------------------------------------------------------- 交互
/**
 * 统一点按反馈：按下缩到 0.97，松手用弹簧回弹。iOS 没有 ripple，只有这个。
 *
 * 用法：`Box(Modifier.pressScale(source))` + 自己的 `clickable(indication = null)`；
 * 只想快速接一个点击时用下面的 [tapScale]。
 */
fun Modifier.pressScale(
    interactionSource: MutableInteractionSource,
    pressedScale: Float = 0.97f,
): Modifier = composed {
    // 按下 0.97、松手弹回：弹簧 0.42 / 700，比 Motion.Bouncy 更急（[springPress]）
    springPress(scale = pressedScale, interactionSource = interactionSource)
}

/** 自带 interactionSource 的点按 + 缩放，替代原来的 `clickable`（无 ripple）。 */
fun Modifier.tapScale(
    enabled: Boolean = true,
    pressedScale: Float = 0.97f,
    onClick: () -> Unit,
): Modifier = composed {
    val source = remember { MutableInteractionSource() }
    this
        .pressScale(source, pressedScale)
        .clickable(
            interactionSource = source,
            indication = null,
            enabled = enabled,
            onClick = onClick
        )
}

/**
 * [tapScale] 的长按版本：点击 + 长按共用一个按压缩放的 interactionSource。
 *
 * 只给「行既能点开、又能长按出快捷动作」的场景用（如今日日程 → 开番茄钟）；
 * 普通按钮继续用 [tapScale]，别为了长按到处换实现。
 */
@OptIn(ExperimentalFoundationApi::class)
fun Modifier.tapOrHold(
    enabled: Boolean = true,
    pressedScale: Float = 0.97f,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
): Modifier = composed {
    val source = remember { MutableInteractionSource() }
    this
        .pressScale(source, pressedScale)
        .combinedClickable(
            interactionSource = source,
            indication = null,
            enabled = enabled,
            onClick = onClick,
            onLongClick = onLongClick,
        )
}

/**
 * 按压高光：按下时在触点位置浮起一团白色径向光（亮点向外渐隐），
 * 75ms 淡入、210ms 淡出 —— 玻璃被手指压住时「亮一下」。
 *
 * 只观察不消费指针事件（Initial pass），所以外面/里面的 clickable 都照常工作。
 * [shape] 用于把光裁在卡片圆角里。
 */
fun Modifier.pressGlow(shape: Shape): Modifier = composed {
    var pressed by remember { mutableStateOf(false) }
    var touch by remember { mutableStateOf(Offset.Zero) }
    val glow by animateFloatAsState(
        targetValue = if (pressed) 1f else 0f,
        animationSpec = tween(durationMillis = if (pressed) Motion.Quick / 2 else Motion.Base),
        label = "pressGlow",
    )
    this
        .pointerInput(Unit) {
            awaitPointerEventScope {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    if (event.type == PointerEventType.Press) {
                        event.changes.firstOrNull()?.let { touch = it.position }
                        pressed = true
                    } else if (event.changes.none { it.pressed }) {
                        pressed = false
                    }
                }
            }
        }
        .drawWithCache {
            val center = touch
            val radius = (size.width * 0.8f).coerceIn(1f, 124.dp.toPx())
            val outline = shape.createOutline(size, layoutDirection, this)
            val path = Path().apply { addOutline(outline) }
            val brush = Brush.radialGradient(
                colors = listOf(Color.White.copy(alpha = 0.32f), Color.Transparent),
                center = center,
                radius = radius,
            )
            onDrawWithContent {
                drawContent()
                if (glow > 0.01f) {
                    clipPath(path) {
                        drawCircle(brush, radius, center, alpha = glow)
                    }
                }
            }
        }
}

/**
 * 空状态微呼吸：上下各漂 2dp、一个来回 3.2s —— 让「什么都没有」的地方看起来是活的。
 * 用 sin 曲线，反向重复，不会在端点停住。
 */
@Composable
fun Modifier.breathingFloat(amplitude: Dp = 2.dp, periodMillis: Int = 3200): Modifier {
    val transition = rememberInfiniteTransition(label = "breath")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * Math.PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = periodMillis, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "breathPhase",
    )
    val amplitudePx = with(LocalDensity.current) { amplitude.toPx() }
    return this.graphicsLayer { translationY = sin(phase) * amplitudePx }
}

// ---------------------------------------------------------------- 点击锚点
/**
 * 「从点击处放大」用的轻量锚点：记录某个可点组件在**窗口坐标**里的中心点。
 *
 * 用法：`val anchor = remember { TapAnchor() }`，
 * 给可点元素加 `.captureTapAnchor(anchor)`，开弹窗时把 anchor 传进去；
 * 弹窗拿自己的窗口位置换算成 0~1 的 transformOrigin，缩放就从那个点长出来。
 *
 * 不需要在点击回调里做任何事 —— 组件布局完成后锚点就已经是最新的了。
 */
class TapAnchor {
    var offset by mutableStateOf(Offset.Zero)
    var ready by mutableStateOf(false)
}

/** 记录本组件窗口坐标的中心点；传 null 时原样返回（方便可选参数一路传下去）。 */
fun Modifier.captureTapAnchor(anchor: TapAnchor?): Modifier = composed {
    if (anchor == null) {
        this
    } else {
        this.onGloballyPositioned { coords ->
            val pos = coords.positionInWindow()
            val w = coords.size.width
            val h = coords.size.height
            // 防御 0 尺寸/NaN：坐标污染往往就从这里开始，一路传到弹窗 transformOrigin
            if (w > 0 && h > 0 && pos.x.isFinite() && pos.y.isFinite()) {
                anchor.offset = Offset(pos.x + w / 2f, pos.y + h / 2f)
                anchor.ready = true
            }
        }
    }
}

// ---------------------------------------------------------------- 列表入场
/**
 * 列表首次出现时的「错峰入场」开关：返回 true 表示这轮该播动画。
 * 播完（约 640ms）自动变 false，并且用 rememberSaveable 记住 —— 转屏、回退都不重播。
 */
@Composable
fun rememberEntrancePlayback(key: String = "default"): Boolean {
    // 进程级记录：同一个页面只播一次错峰入场。二次切回来直接静止显示，
    // 避免「切 tab 时十几个行入场动画同时启动」的重组风暴。
    val alreadyPlayed = remember(key) { entrancePlayed.contains(key) }
    var playing by remember(key) { mutableStateOf(!alreadyPlayed) }
    LaunchedEffect(key) {
        if (alreadyPlayed) return@LaunchedEffect
        delay(640)
        entrancePlayed.add(key)
        playing = false
    }
    return playing
}

/** 已播放过入场的页面 key（进程内有效，杀进程后重置一次，可接受）。 */
private val entrancePlayed = mutableSetOf<String>()

/**
 * 单行入场：淡入 + 从下方 14dp 弹起，延迟 = min(index, 6) * 28ms。
 * [playing] 为 false（这轮已经播过）时直接静止显示。
 *
 * 用弹簧而不是 tween：落位时会轻微过冲，整列看起来像「被推上来」而不是「淡出来」。
 */
@Composable
fun Modifier.staggerEnter(index: Int, playing: Boolean): Modifier {
    var visible by remember { mutableStateOf(!playing) }
    LaunchedEffect(Unit) {
        if (playing) {
            delay(index.coerceIn(0, 6) * 24L)
            visible = true
        }
    }
    val alpha by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = springOf(damping = 0.9f, stiffness = 500f),
        label = "enterAlpha"
    )
    val lift by animateDpAsState(
        targetValue = if (visible) 0.dp else 10.dp,
        animationSpec = springOf(damping = 0.9f, stiffness = 500f),
        label = "enterLift"
    )
    val liftPx = with(LocalDensity.current) { lift.toPx() }
    return this.graphicsLayer {
        this.alpha = alpha
        translationY = liftPx
    }
}

/**
 * 玻璃上缘的 1dp 内在高光：上亮下透的描边，替代以前的灰硬边框。
 * 这就是"新 iOS"和"10 年代安卓"最大的观感差别。
 */
fun Modifier.glassHighlight(shape: Shape, strength: Float = 1f): Modifier = border(
    width = 0.9.dp,
    brush = Brush.verticalGradient(
        listOf(
            Color.White.copy(alpha = 0.55f * strength),
            Color.White.copy(alpha = 0.10f * strength),
            Color.Transparent
        )
    ),
    shape = shape
)

/** 卡片投影：几乎看不见的灰，只用来把卡片从背景里托起来。 */
@Composable
fun Modifier.softShadow(shape: Shape, elevation: Dp = 18.dp): Modifier {
    // 液态玻璃靠边缘光线分层，不需要投影；投影还会在玻璃下面留一圈灰边。
    if (LocalUIStyle.current == UIStyle.LIQUID) return this
    return shadow(
        elevation = elevation,
        shape = shape,
        clip = false,
        ambientColor = ShadowInk.copy(alpha = 0.05f),
        spotColor = ShadowInk.copy(alpha = 0.09f),
    )
}

/**
 * 勾选动画：圆环先扫 360°（140ms），再用 PathMeasure 把对勾画出来（160ms），
 * 同时填充一点点色（勾完才看得见）。未勾选时只留一个 45% 的空心圈。
 *
 * [animateOnFirstAppear] = true 时，首次上屏也会播放（「已完成」列表用）；
 * 普通待办只在 true → false 状态变化时播，避免进页面时整列一起抖。
 */
@Composable
fun AnimatedCheckMark(
    checked: Boolean,
    modifier: Modifier = Modifier,
    tint: Color = MaterialTheme.colorScheme.primary,
    dimension: Dp = 18.dp,
    animateOnFirstAppear: Boolean = false,
) {
    val initial = if (checked && !animateOnFirstAppear) 1f else 0f
    val ring = remember { Animatable(initial) }
    val tick = remember { Animatable(initial) }
    LaunchedEffect(checked) {
        if (checked) {
            if (tick.value > 0.99f) return@LaunchedEffect
            ring.snapTo(0f)
            tick.snapTo(0f)
            ring.animateTo(1f, tween(140))
            tick.animateTo(1f, tween(160))
        } else {
            ring.snapTo(0f)
            tick.snapTo(0f)
        }
    }
    Canvas(modifier = modifier.size(dimension)) {
        val w = size.width
        val h = size.height
        val stroke = (w * 0.095f).coerceAtLeast(1f)
        val radius = (minOf(w, h) - stroke) / 2f
        val center = Offset(w / 2f, h / 2f)
        if (ring.value <= 0.001f && tick.value <= 0.001f) {
            drawCircle(
                color = tint.copy(alpha = 0.42f),
                radius = radius,
                center = center,
                style = Stroke(width = stroke),
            )
            return@Canvas
        }
        drawCircle(
            color = tint.copy(alpha = 0.18f * tick.value),
            radius = radius,
            center = center,
        )
        drawArc(
            color = tint,
            startAngle = -90f,
            sweepAngle = 360f * ring.value,
            useCenter = false,
            topLeft = Offset(center.x - radius, center.y - radius),
            size = Size(radius * 2f, radius * 2f),
            style = Stroke(width = stroke, cap = StrokeCap.Round),
        )
        if (tick.value > 0.001f) {
            val path = Path().apply {
                moveTo(w * 0.27f, h * 0.52f)
                lineTo(w * 0.44f, h * 0.70f)
                lineTo(w * 0.75f, h * 0.32f)
            }
            val measure = PathMeasure().apply { setPath(path, false) }
            val partial = Path()
            measure.getSegment(0f, measure.length * tick.value, partial, true)
            drawPath(
                path = partial,
                color = tint,
                style = Stroke(
                    width = stroke * 1.08f,
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round,
                ),
            )
        }
    }
}

// ---------------------------------------------------------------- 标题
/** 小节标题：15sp 半粗、onSurface 90%，上方留 18dp 呼吸（iOS section header）。 */@Composable
fun SectionHeader(
    title: String,
    count: Int? = null,
    accent: Color = MaterialTheme.colorScheme.primary,
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 4.dp, end = 4.dp, top = 18.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.2.sp,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.9f),
        )
        if (count != null) {
            Spacer(Modifier.width(6.dp))
            CountBadge(count = count, color = accent)
        }
        Spacer(Modifier.weight(1f))
        trailing?.invoke()
    }
}

@Composable
fun CountBadge(count: Int, color: Color) {
    Box(
        modifier = Modifier
            .size(20.dp)
            .background(color.copy(alpha = 0.14f), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = count.toString(),
            style = MaterialTheme.typography.labelSmall,
            color = color,
        )
    }
}

// ---------------------------------------------------------------- 容器
/**
 * 独立玻璃卡：圆角 28、无硬描边、上缘高光 + 极淡投影 + 羽化边。
 * 内容是整块的东西（水位卡、随手记、统计）用它；成组列表用 [InsetGroup]。
 */
@Composable
fun BufferCard(
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.surface,
    contentPadding: Int = Spacing.l.value.toInt(),
    shape: Shape = CardShape,
    elevation: Dp = 18.dp,
    onClick: (() -> Unit)? = null,
    showGlass: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    val dark = LocalIsDarkTheme.current
    // 液态模式的内容卡只在边缘成形，保留时辰背景。
    if (showGlass && LocalUIStyle.current == UIStyle.LIQUID) {
        Column(
            modifier = modifier
                .then(if (onClick != null) Modifier.tapScale(onClick = onClick) else Modifier)
                .liquidMaterial(shape, opacity = 0.055f, edgeAlpha = 1.22f)
                .padding(contentPadding.dp),
            content = content,
        )
        return
    }
    val surface = if (showGlass) {
        Modifier
            .softShadow(shape, elevation)
            .clip(shape)
            .background(glassFillBrush(0.30f, dark, color))
            .glassSheen(dark)
            .glassEdge(shape = shape, edgeAlpha = 0.85f)
    } else {
        Modifier
    }
    Box(
        modifier = modifier
            .then(if (onClick != null) Modifier.tapScale(onClick = onClick) else Modifier)
            .then(surface),
    ) {
        Column(modifier = Modifier.padding(contentPadding.dp)) {
            content()
        }
    }
}

/**
 * iOS inset grouped：一组内容装进同一个 28dp 玻璃容器，组内用细线分隔，
 * 每行不再单独描边/单独圆角。
 *
 * [tintAlpha] 是底色浓度：默认 0.26（列表页），设置页传 0.40 —— 底更实、字更清楚。
 * [title] 给了就在组内顶部渲染 15sp 半粗标题（设置页用），不再用组外 SectionHeader。
 */
@Composable
fun InsetGroup(
    modifier: Modifier = Modifier,
    tintAlpha: Float = 0.26f,
    title: String? = null,
    /**
     * true = 不透明内嵌块（弹窗里用）：白 62% / 深色 #232A27 72%，不描边、不投影、圆角 20dp。
     * 弹窗本身已经是玻璃，再叠第二层玻璃会让画面发灰 —— 层级只保留一层「透」。
     */
    opaque: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    val dark = LocalIsDarkTheme.current
    val shape = if (opaque) RoundedCornerShape(20.dp) else CardShape
    val surface = if (opaque) {
        // 实心浅块：比弹窗玻璃再亮一档，文字落上去就是「内容层」
        if (LocalUIStyle.current == UIStyle.LIQUID) {
            if (dark) Color(0xFF232A27).copy(alpha = 0.06f) else Color.White.copy(alpha = 0.05f)
        } else if (dark) Color(0xFF232A27).copy(alpha = 0.72f) else Color.White.copy(alpha = 0.62f)
    } else {
        null
    }
    if (surface == null && LocalUIStyle.current == UIStyle.LIQUID) {
        // 只有一层玻璃：分组不再套第二块面板，也不再有自己的底色，
        // 只留标题和行，行与行之间用细线分开。
        Column(modifier = modifier.padding(vertical = 2.dp)) {
            if (title != null) {
                Text(
                    text = title,
                    modifier = Modifier.padding(start = 18.dp, end = 18.dp, top = 10.dp, bottom = 4.dp),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Medium,
                    letterSpacing = 0.3.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                )
            }
            content()
        }
        return
    }
    Box(
        modifier = if (surface != null) {
            modifier
                .clip(shape)
                .background(surface)
        } else {
            modifier
                .softShadow(CardShape, 18.dp)
                .clip(CardShape)
                .background(glassFillBrush(tintAlpha, dark, MaterialTheme.colorScheme.surface))
                .glassSheen(dark)
                .glassEdge(shape = CardShape, edgeAlpha = 0.85f)
        }
    ) {
        Column(modifier = Modifier.padding(vertical = 6.dp)) {
            if (title != null) {
                Text(
                    text = title,
                    modifier = Modifier.padding(start = 18.dp, end = 18.dp, top = 8.dp, bottom = 2.dp),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.2.sp,
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.92f),
                )
            }
            content()
        }
    }
}

/** 组内单行：左右 18dp、最小高 62dp、上下 14dp，可点则带缩放反馈。 */
@Composable
fun InsetRow(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    minHeight: Dp = 62.dp,
    content: @Composable RowScope.() -> Unit,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.tapScale(onClick = onClick) else Modifier)
            .heightIn(min = minHeight)
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

/** 组内分隔线：1dp、outline 12%、左右各缩进 18dp、不加到末行后面。 */
@Composable
fun InsetDivider(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp)
            .height(1.dp)
            .background(MaterialTheme.colorScheme.outline.copy(alpha = 0.12f))
    )
}

// ---------------------------------------------------------------- 按钮
/** 全胶囊按钮：选中填 accent@16%，未选中玻璃底 + 0.5dp 内在白高光。 */
@Composable
fun PillButton(
    text: String,
    onClick: () -> Unit,
    selected: Boolean = false,
    accent: Color = MaterialTheme.colorScheme.primary,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val dark = LocalIsDarkTheme.current
    // 底色跟着选中状态过 240ms，不再瞬间跳色
    val background by animateColorAsState(
        targetValue = when {
            !enabled -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.14f)
            selected -> accent.copy(alpha = 0.16f)
            else -> Color.White.copy(
                alpha = if (LocalUIStyle.current == UIStyle.LIQUID) (if (dark) 0.05f else 0.10f)
                else if (dark) 0.10f else 0.34f,
            )
        },
        animationSpec = tween(Motion.Base),
        label = "pillBackground",
    )
    val textColor = when {
        // 禁用态也要能读出来：文字 62%，不是「灰糊成一团」
        !enabled -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.62f)
        selected -> accent
        else -> MaterialTheme.colorScheme.onSurface
    }
    // 选中回弹 1.0 → 1.06 → 1.0，共 220ms；第一次组合不播，免得整屏 chip 一起抖
    val pop = remember { Animatable(1f) }
    var primed by remember { mutableStateOf(false) }
    LaunchedEffect(selected) {
        if (!primed) {
            primed = true
            return@LaunchedEffect
        }
        if (selected) {
            pop.snapTo(1f)
            pop.animateTo(1.06f, tween(Motion.Bounce / 2, easing = Motion.standard))
            pop.animateTo(1f, tween(Motion.Bounce / 2, easing = Motion.standard))
        } else {
            pop.animateTo(1f, tween(Motion.Quick))
        }
    }
    val liquidSource = remember { MutableInteractionSource() }
    Box(
        modifier = modifier
            .graphicsLayer {
                scaleX = pop.value
                scaleY = pop.value
            }
            .liquidPress(liquidSource)
            .clip(PillShape)
            .background(background)
            .drawBehind {
                drawRect(
                    brush = Brush.verticalGradient(
                        listOf(Color.White.copy(alpha = 0.20f), Color.Transparent),
                        endY = size.height * 0.6f,
                    ),
                )
            }
            .border(
                width = 0.5.dp,
                brush = Brush.verticalGradient(
                    listOf(Color.White.copy(alpha = 0.5f), Color.White.copy(alpha = 0.06f))
                ),
                shape = PillShape
            )
            .then(
                if (enabled) {
                    Modifier.clickable(
                        interactionSource = liquidSource,
                        indication = null,
                        onClick = onClick,
                    )
                } else {
                    Modifier
                }
            )
            .padding(horizontal = 14.dp, vertical = 8.dp)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = textColor,
            textAlign = TextAlign.Center,
            // 胶囊里的字绝不折行：换行会把行高撑成两倍、把整行胶囊顶出屏幕。
            // 真放不下就省略号 —— 视觉上仍然是「一颗胶囊」。
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

// ---------------------------------------------------------------- 开关
/**
 * 自绘玻璃开关：轨道 46×28、滑块 24dp，开启时轨道渐变到 primary。
 *
 * 为什么不用 Material3 Switch：默认开关在玻璃上像一块「没做完的灰控件」。
 * 这里滑块切换时先挤扁 90ms（0.86 / 1.10）再用 Bouncy 弹回正圆，轨道颜色 140ms 过渡。
 */
@Composable
fun GlassSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val dark = LocalIsDarkTheme.current
    val offset by animateDpAsState(
        targetValue = if (checked) 21.dp else 3.dp,
        animationSpec = springOf(damping = 0.55f, stiffness = 460f),
        label = "switchThumbX",
    )
    val track by animateColorAsState(
        targetValue = if (checked) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = if (dark) 0.26f else 0.18f)
        },
        animationSpec = tween(Motion.Quick),
        label = "switchTrack",
    )
    // 起步 90ms 挤扁（横向 0.86 / 纵向 1.10），再交给 Bouncy 弹回正圆 —— 像被轨道「挤」过去
    val thumbX = remember { Animatable(1f) }
    val thumbY = remember { Animatable(1f) }
    var primed by remember { mutableStateOf(false) }
    LaunchedEffect(checked) {
        // 首次组合不弹，避免整页开关一起抖
        if (!primed) {
            primed = true
            return@LaunchedEffect
        }
        launch {
            thumbX.snapTo(0.86f)
            delay(90)
            thumbX.animateTo(1f, Motion.Bouncy)
        }
        launch {
            thumbY.snapTo(1.10f)
            delay(90)
            thumbY.animateTo(1f, Motion.Bouncy)
        }
    }
    Box(
        modifier = modifier
            .then(
                if (enabled) {
                    Modifier.tapScale(pressedScale = 0.94f) { onCheckedChange(!checked) }
                } else {
                    Modifier
                }
            )
            .size(width = 46.dp, height = 28.dp)
            .clip(PillShape)
            .background(track),
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            modifier = Modifier
                .graphicsLayer {
                    scaleX = thumbX.value
                    scaleY = thumbY.value
                    translationX = offset.toPx()
                }
                .shadow(3.dp, CircleShape)
                .size(24.dp)
                .background(Color.White, CircleShape)
        )
    }
}

// ---------------------------------------------------------------- 输入
/**
 * 无框胶囊输入：高 52、全圆角、内左右 16，没有下划线也没有 OutlinedTextField 的边框。
 * 多行（备注）时高度自动长。
 */
@Composable
fun BufferTextField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    singleLine: Boolean = true,
    textStyle: TextStyle = MaterialTheme.typography.bodyLarge,
    isError: Boolean = false,
    keyboardType: KeyboardType = KeyboardType.Text,
    // 数字输入框（自定义时长）要靠右对齐：默认 Start 会让 76dp 的窄框里的数字左右跳
    textAlign: TextAlign = TextAlign.Start,
    onFocusChanged: ((Boolean) -> Unit)? = null,
    focusRequester: FocusRequester? = null,
    prominent: Boolean = false,
) {
    val dark = LocalIsDarkTheme.current
    val liquid = LocalUIStyle.current == UIStyle.LIQUID
    val fill = when {
        isError -> MaterialTheme.colorScheme.error.copy(alpha = 0.12f)
        liquid -> Color.White.copy(alpha = if (dark) 0.05f else 0.08f)
        dark -> Color.White.copy(alpha = 0.10f)
        else -> Color.White.copy(alpha = 0.42f)
    }
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    // 聚焦反馈：整体放大 1.2%、填充提亮 0.06 —— 一眼看出光标落在哪个输入框
    val focusScale by animateFloatAsState(
        targetValue = if (focused) 1.012f else 1f,
        animationSpec = Motion.Soft,
        label = "fieldScale",
    )
    val focusLift by animateFloatAsState(
        targetValue = if (focused) 0.06f else 0f,
        animationSpec = Motion.Soft,
        label = "fieldFill",
    )
    LaunchedEffect(focused) { onFocusChanged?.invoke(focused) }
    // 字号/行高/字形内边距全部显式写死，且**键盘态与常态完全一致**：
    // Android 的 includeFontPadding 默认 true，会在字形上下各留一截，
    // 正是「只显示半个字」的元凶；关掉它再配 20sp 行高，字形盒子最小且可预测。
    val prominentInk = MaterialTheme.colorScheme.onSurface
    val fieldTextStyle = textStyle.copy(
        fontSize = if (prominent) 23.sp else 16.sp,
        lineHeight = if (prominent) 30.sp else 20.sp,
        platformStyle = PlatformTextStyle(includeFontPadding = false),
        textAlign = textAlign,
        color = MaterialTheme.colorScheme.onSurface,
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = focusScale
                scaleY = focusScale
            }
            // 只给下限、不写死高度：系统字号调大 / 多行时容器自己长高
            .heightIn(min = 52.dp)
            // 外层不 clip：clip 会把字形超出圆角的部分切掉；
            // 圆角只由 background/border 的 shape 负责
                        .then(
                if (!prominent) Modifier
                else Modifier.drawBehind {
                    val y = size.height - 0.5.dp.toPx()
                    drawLine(
                        color = prominentInk.copy(alpha = if (focused) 0.55f else 0.20f),
                        start = Offset(0f, y),
                        end = Offset(size.width, y),
                        strokeWidth = if (focused) 1.4.dp.toPx() else 1.dp.toPx(),
                    )
                },
            )
            .then(if (prominent) Modifier else Modifier.background(
                fill.copy(alpha = (fill.alpha + focusLift).coerceAtMost(1f)), PillShape,
            ))
            .then(
                if (prominent) Modifier
                else if (liquid) Modifier.glassEdge(PillShape, edgeAlpha = if (focused) 1.32f else 0.75f)
                else Modifier.border(
                    width = 0.5.dp,
                    brush = Brush.verticalGradient(
                        listOf(Color.White.copy(alpha = 0.55f), Color.White.copy(alpha = 0.04f))
                    ),
                    shape = PillShape,
                )
            ),
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = if (prominent) 2.dp else 16.dp, vertical = 6.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            if (value.isEmpty()) {
                Text(
                    text = placeholder,
                    style = fieldTextStyle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                    maxLines = 1,
                )
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                modifier = Modifier
                    .fillMaxWidth()
                    .then(
                        if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier
                    ),
                textStyle = fieldTextStyle,
                singleLine = singleLine,
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
                interactionSource = interaction,
            )
        }
    }
}

/** 带说明文字的输入行：左边小标签，右边控件。 */
@Composable
fun LabeledRow(
    label: String,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            modifier = Modifier.width(56.dp),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        content()
    }
}

/** 可横向滚动的胶囊选择行。 */
@Composable
fun ChipRow(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        content()
    }
}

@Composable
fun TagSelector(
    tags: List<Tag>,
    selectedId: Long?,
    onSelect: (Long?) -> Unit,
    modifier: Modifier = Modifier,
) {
    ChipRow(modifier = modifier) {
        PillButton(
            text = "未分类",
            selected = selectedId == null,
            accent = MaterialTheme.colorScheme.onSurfaceVariant,
            onClick = { onSelect(null) },
        )
        tags.forEach { tag ->
            PillButton(
                text = tag.name,
                selected = selectedId == tag.id,
                accent = Color(Statistics.tagColorOf(tags, tag.id)),
                onClick = { onSelect(tag.id) },
            )
        }
    }
}

@Composable
fun ReminderSelector(
    value: Int,
    onChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    ChipRow(modifier = modifier) {
        ReminderOffset.all.forEach { offset ->
            PillButton(
                text = ReminderOffset.label(offset),
                selected = value == offset,
                onClick = { onChange(offset) },
            )
        }
    }
}

@Composable
fun DurationSelector(
    minutes: Int,
    onChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val options = listOf(15, 30, 45, 60, 90, 120)
    ChipRow(modifier = modifier) {
        options.forEach { value ->
            PillButton(
                text = if (value < 60) "${value}分钟" else "${value / 60}小时" + if (value % 60 != 0) "半" else "",
                selected = minutes == value,
                onClick = { onChange(value) },
            )
        }
    }
}

@Composable
fun EmptyMark(
    icon: ImageVector,
    modifier: Modifier = Modifier,
    widthFraction: Float = 0.5f,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f),
            modifier = Modifier.size(22.dp),
        )
        Spacer(Modifier.height(10.dp))
        Box(
            Modifier
                .fillMaxWidth(widthFraction.coerceIn(0f, 1f))
                .height(1.dp)
                .background(MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)),
        )
    }
}

@Composable
fun ConfirmDialog(
    title: String,
    text: String,
    confirmLabel: String = "确定",
    destructive: Boolean = false,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    BufferDialog(
        onDismiss = onDismiss,
        title = title,
        // 破坏性确认：遮罩更实，画面先「压暗一层」，读起来才不飘
        scrimAlpha = 0.45f,
        actions = {
            LiquidActionRow {
                LiquidActionButton(
                    text = "取消",
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f),
                )
                LiquidActionButton(
                    text = confirmLabel,
                    filled = true,
                    accent = if (destructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                    onClick = {
                        onConfirm()
                        onDismiss()
                    },
                    modifier = Modifier.weight(1f),
                )
            }
        },
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.86f),
        )
    }
}

/**
 * 同组行之间的分隔：1dp、outline 12%，由调用方保证不画在最后一行后面。
 */
@Composable
fun FormDivider(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(MaterialTheme.colorScheme.outline.copy(alpha = 0.12f)),
    )
}

/**
 * 把用户随手敲的时间变成 LocalTime。
 * 接受 930 / 9:30 / 09:30 / 9：30 这几种写法 —— 手机上打冒号很烦。
 */
fun parseTime(raw: String): LocalTime? {
    val cleaned = raw.trim().replace('：', ':').replace(" ", "")
    if (cleaned.isEmpty()) return null
    val parts = cleaned.split(":")
    return try {
        when {
            parts.size == 2 -> {
                val hour = parts[0].toIntOrNull() ?: return null
                val minute = parts[1].toIntOrNull() ?: return null
                if (hour !in 0..23 || minute !in 0..59) null else LocalTime.of(hour, minute)
            }
            cleaned.length in 3..4 -> {
                val hour = cleaned.dropLast(2).toIntOrNull() ?: return null
                val minute = cleaned.takeLast(2).toIntOrNull() ?: return null
                if (hour !in 0..23 || minute !in 0..59) null else LocalTime.of(hour, minute)
            }
            else -> null
        }
    } catch (e: Exception) {
        null
    }
}

fun formatTime(time: LocalTime): String =
    "%02d:%02d".format(time.hour, time.minute)

// ---------------------------------------------------------------- 统一胶囊按钮（v3.9.0）

/**
 * 主操作胶囊：56dp，水平渐变 primary → primary(88%)，12dp 主色投影。
 *
 * 番茄钟「开始/继续」与弹窗主按钮共用这一份参数，避免两套语言；
 * 按下用 spring(0.62, 620) 只缩 0.97，不动圆角（圆角跟着缩会显脏）。
 */
@Composable
fun PrimaryPillButton(
    text: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    color: Color = MaterialTheme.colorScheme.primary,
    contentColor: Color = Color.Unspecified,
    onClick: () -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val haptics = androidx.compose.ui.platform.LocalHapticFeedback.current
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.93f else 1f,
        animationSpec = spring(dampingRatio = 0.32f, stiffness = 620f),
        label = "primaryPillPress",
    )
    Box(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                alpha = if (enabled) 1f else 0.5f
            }
            .height(56.dp)
            .shadow(
                elevation = if (enabled) 12.dp else 0.dp,
                shape = PillShape,
                ambientColor = color.copy(alpha = 0.35f),
                spotColor = color.copy(alpha = 0.45f),
            )
            .clip(PillShape)
            .background(
                Brush.horizontalGradient(listOf(color, color.copy(alpha = 0.88f)))
            )
            .clickable(
                interactionSource = source,
                indication = null,
                enabled = enabled,
                onClick = {
                    haptics.performHapticFeedback(
                        androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove,
                    )
                    onClick()
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            fontSize = 17.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (contentColor == Color.Unspecified) MaterialTheme.colorScheme.onPrimary else contentColor,
        )
    }
}

/**
 * 次操作胶囊：48dp 玻璃质感，无投影。结束/取消这类动作只在主按钮旁边站着，
 * 不抢主按钮的位置。
 */
@Composable
fun SecondaryPillButton(
    text: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.97f else 1f,
        animationSpec = spring(dampingRatio = 0.62f, stiffness = 620f),
        label = "secondaryPillPress",
    )
    val dark = LocalIsDarkTheme.current
    Box(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                alpha = if (enabled) 1f else 0.5f
            }
            .height(48.dp)
            .clip(PillShape)
            .background(
                Brush.verticalGradient(
                    if (dark) {
                        listOf(Color.White.copy(alpha = 0.12f), Color.White.copy(alpha = 0.06f))
                    } else {
                        listOf(Color.White.copy(alpha = 0.28f), Color.White.copy(alpha = 0.14f))
                    }
                )
            )
            .glassEdge(shape = PillShape, edgeAlpha = 0.95f)
            .clickable(
                interactionSource = source,
                indication = null,
                enabled = enabled,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            fontSize = 15.sp,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.9f),
        )
    }
}
