package com.buffer.timemanager.ui.focus

import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.drawable.ColorDrawable
import android.os.Build
import android.view.ViewGroup
import android.view.WindowManager
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas as GraphicsCanvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.buffer.timemanager.io.CrashLog
import com.buffer.timemanager.ui.components.tapScale
import com.buffer.timemanager.ui.theme.Glass
import com.buffer.timemanager.ui.theme.LiquidGlassSurface
import com.buffer.timemanager.ui.theme.PaintBackdrop
import com.buffer.timemanager.ui.theme.safeCorner
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import java.util.Locale

/** 专注层的底色：不透明，背后内容一律不可见。 */
private val Night = Color(0xFF070A0C)

/**
 * 专注覆盖层：**全屏 Dialog**，不是一个 sibling 布局。
 *
 * 3.9.2 之前它是 Box 里的兄弟节点，被 Scaffold 的内容 padding 约束住，底栏和页面按钮会透出来；
 * 现在改成 `usePlatformDefaultWidth = false` + `decorFitsSystemWindows = false` 的 Dialog，
 * 窗口本身 MATCH_PARENT，背景 #070A0C 完全不透明，状态栏 / 导航栏 / 底栏区域全被盖住。
 *
 * 倒计时用**逐字符**动画（见 [CountdownDigits]），秒变化时只有那一位在动。
 * 常亮与隐藏系统栏都作用在 Dialog 自己的 window 上，退出时在 onDispose 里成对恢复。
 */
@Composable
fun FocusOverlay(
    visible: Boolean,
    remainingSeconds: () -> Int,
    totalSeconds: Int,
    prompt: String,
    paused: Boolean,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onFinish: () -> Unit,
    onExit: () -> Unit,
) {
    if (!visible) return

    val haptics = LocalHapticFeedback.current
    var controlsShown by remember { mutableStateOf(true) }
    val controlsDim by animateFloatAsState(
        targetValue = if (controlsShown) 0.15f else 0f,
        animationSpec = tween(300),
        label = "focusControlsDim",
    )

    Dialog(
        onDismissRequest = {},
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
            dismissOnClickOutside = false,
            dismissOnBackPress = false,
        ),
    ) {
        // Dialog 窗口默认是 wrap-content 且带 dim / 窗口动画；这里把三者都关掉，
        // 让 fillMaxSize() 真正等于整屏，并避免窗口淡入时露出背后的页面。
        val dialogView = LocalView.current
        val dialogWindow = (dialogView.parent as? DialogWindowProvider)?.window
        LaunchedEffect(Unit) {
            CrashLog.breadcrumb(dialogView.context, "focus=enter")
        }
        DisposableEffect(dialogWindow) {
            val previousKeepScreenOn = dialogView.keepScreenOn
            dialogView.keepScreenOn = true
            dialogWindow?.let { window ->
                window.setDimAmount(0f)
                window.setWindowAnimations(0)
                window.setLayout(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT,
                )
                // 窗口自身也要有不透明底色：Dialog 的 windowBackground 来自主题，
                // 内容 Box 铺满之前，状态栏那一条露出的就是它。
                window.setBackgroundDrawable(ColorDrawable(Night.toArgb()))
                WindowCompat.setDecorFitsSystemWindows(window, false)
                window.addFlags(
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                        WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                )
                if (Build.VERSION.SDK_INT < 35) {
                    window.statusBarColor = android.graphics.Color.TRANSPARENT
                    window.navigationBarColor = android.graphics.Color.TRANSPARENT
                }
            }
            val controller = dialogWindow?.let {
                WindowCompat.getInsetsController(it, dialogView)
            }
            controller?.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller?.hide(WindowInsetsCompat.Type.systemBars())
            onDispose {
                dialogView.keepScreenOn = previousKeepScreenOn
                controller?.show(WindowInsetsCompat.Type.systemBars())
                CrashLog.breadcrumb(dialogView.context, "focus=exit")
            }
        }

        // 圆角遮罩 → 铺满 + 轻微放大：不是硬切。圆角用 tween（3.9.1 起不再用弹簧，避免负过冲）。
        val enter = remember { Animatable(0f) }
        val corner = remember { Animatable(32f) }
        LaunchedEffect(Unit) {
            launch { enter.animateTo(1f, spring(dampingRatio = 0.82f, stiffness = 320f)) }
            corner.animateTo(0f, tween(240, easing = FastOutSlowInEasing))
        }

        Box(Modifier.fillMaxSize().background(Night)) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        alpha = enter.value
                        val s = 0.92f + 0.08f * enter.value
                        scaleX = s
                        scaleY = s
                        clip = true
                        shape = RoundedCornerShape(corner.value.dp.safeCorner())
                    }
                    .background(Night),
            ) {
                // 板绘涂抹背景：强制深色，颜色随时辰取（不再用固定四色团）。
                //
                // 内容必须放进 content lambda：PaintBackdrop 是在 lambda 里 provide
                // LocalGlassBackdrop 的，留在外面 FocusContent 里的玻璃拿不到背景源，
                // 会整层降级成纯 tint（之前就是这样）。
                //
                // 但采样层重画的是**未压暗**的 PaintBackdrop，采不到下面这层 FocusVeil，
                // 所以玻璃会比周围亮一档。补不回精确值（veil 是径向的），
                // 只能用 LiquidGlassSurface 的 tone 统一压回去，别让它「浮」在压暗的背景上。
                PaintBackdrop(Modifier.fillMaxSize(), dark = true) {
                    FocusVeil(dim = controlsDim, modifier = Modifier.fillMaxSize())
                    // 尘埃：12 个 2–3dp 白点，40s 一轮，withFrameMillis 驱动
                    DustLayer(Modifier.fillMaxSize())

                    FocusContent(
                        remainingSeconds = remainingSeconds,
                        totalSeconds = totalSeconds,
                        prompt = prompt,
                        paused = paused,
                        onPause = onPause,
                        onResume = onResume,
                        onFinish = onFinish,
                        onExit = onExit,
                        onControlsVisibilityChange = { controlsShown = it },
                        haptics = haptics,
                    )
                }
            }
        }
    }
}

@Composable
private fun FocusContent(
    remainingSeconds: () -> Int,
    totalSeconds: Int,
    prompt: String,
    paused: Boolean,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onFinish: () -> Unit,
    onExit: () -> Unit,
    onControlsVisibilityChange: (Boolean) -> Unit,
    haptics: HapticFeedback,
) {
    var controlsVisible by remember { mutableStateOf(true) }
    var controlsTick by remember { mutableLongStateOf(0L) }
    LaunchedEffect(controlsVisible, controlsTick) {
        if (controlsVisible) {
            delay(3000)
            controlsVisible = false
        }
    }
    LaunchedEffect(controlsVisible) {
        onControlsVisibilityChange(controlsVisible)
    }

    // 分批入场：环 0ms / 数字 60ms / 控件 140ms，各自 fade + 8dp 上移
    val ringEnter = remember { Animatable(0f) }
    val digitsEnter = remember { Animatable(0f) }
    val controlsEnter = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        launch { ringEnter.animateTo(1f, tween(420)) }
        launch { delay(60); digitsEnter.animateTo(1f, tween(420)) }
        launch { delay(140); controlsEnter.animateTo(1f, tween(420)) }
    }

    // 呼吸：环外 1.06→1.10，同时白光 alpha 0.16→0.22（都在 draw 阶段才读，不触发重组）
    val transition = rememberInfiniteTransition(label = "focusBreath")
    val breath by transition.animateFloat(
        initialValue = 1.06f,
        targetValue = 1.10f,
        animationSpec = infiniteRepeatable(
            animation = tween(4000, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "breathScale",
    )
    val breathAlpha by transition.animateFloat(
        initialValue = 0.16f,
        targetValue = 0.22f,
        animationSpec = infiniteRepeatable(
            animation = tween(4000, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "breathAlpha",
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                detectTapGestures {
                    controlsVisible = !controlsVisible
                    controlsTick++
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                }
            },
    ) {
        BoxWithConstraints(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center,
        ) {
            // 环直径与数字字号都按屏宽推导，59:59 这种最宽形态也不会被裁。
            val ring: Dp = minOf(maxWidth * 0.80f, 340.dp)
            val digitSize = minOf(ring.value * 0.34f, maxWidth.value * 0.26f)
                .coerceIn(56f, 128f)
            val digitStyle = MaterialTheme.typography.displayLarge.copy(
                fontSize = digitSize.sp,
                // 关键：lineHeight 必须跟 fontSize 一致，否则上下会被行高裁掉
                lineHeight = digitSize.sp,
                fontWeight = FontWeight.Black,
                letterSpacing = (-digitSize * 0.02f).sp,
                fontFeatureSettings = "tnum",
                platformStyle = PlatformTextStyle(includeFontPadding = false),
            )

            Box(
                modifier = Modifier
                    .size(ring)
                    .graphicsLayer {
                        alpha = ringEnter.value
                        val p = ringEnter.value
                        scaleX = 0.96f + 0.04f * p
                        scaleY = 0.96f + 0.04f * p
                        translationY = (1f - p) * 8.dp.toPx()
                    }
                    .drawBehind {
                        // 呼吸光：只在环外扩，不动 layout
                        drawCircle(
                            color = Color.White.copy(alpha = breathAlpha),
                            radius = size.minDimension / 2f * breath,
                            style = Stroke(width = 18.dp.toPx()),
                        )
                    },
                contentAlignment = Alignment.Center,
            ) {
                FocusRing(
                    ring = ring,
                    totalSeconds = totalSeconds,
                    remainingSeconds = remainingSeconds,
                )
                Column(
                    modifier = Modifier.graphicsLayer {
                        alpha = digitsEnter.value
                        translationY = (1f - digitsEnter.value) * 8.dp.toPx()
                    },
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    CountdownDigits(
                        remainingSeconds = remainingSeconds,
                        style = digitStyle,
                        color = Color.White,
                    )
                    Spacer(Modifier.height(24.dp))
                    Text(
                        text = prompt.ifBlank { if (paused) "已暂停" else "专注中" },
                        fontSize = 13.sp,
                        color = Color.White.copy(alpha = 0.45f),
                        maxLines = 2,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 12.dp),
                    )
                }
            }
        }

        AnimatedVisibility(
            visible = controlsVisible,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 48.dp),
            enter = fadeIn(tween(200)) +
                scaleIn(
                    initialScale = 0.98f,
                    animationSpec = spring(dampingRatio = 0.8f, stiffness = 300f),
                ),
            exit = fadeOut(tween(200)),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer {
                        alpha = controlsEnter.value
                        translationY = (1f - controlsEnter.value) * 8.dp.toPx()
                    }
                    .padding(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FocusCapsule(
                    text = if (paused) "继续" else "暂停",
                    modifier = Modifier.weight(1f),
                    height = 56.dp,
                    fontSize = 16.sp,
                ) {
                    controlsTick++
                    if (paused) onResume() else onPause()
                }
                FocusCapsule(
                    text = "结束",
                    modifier = Modifier.width(88.dp),
                    height = 48.dp,
                    fontSize = 14.sp,
                ) {
                    controlsTick++
                    onFinish()
                }
                FocusCapsule(
                    text = "退出聚焦",
                    modifier = Modifier.width(96.dp),
                    height = 48.dp,
                    fontSize = 14.sp,
                ) {
                    controlsTick++
                    onExit()
                }
            }
        }
    }
}

/**
 * 计时环：进度用 [animateFloatAsState] 单独驱动，且只在 draw 阶段读值，
 * 秒数变化不会触发这一层的重组。
 */
@Composable
private fun FocusRing(
    ring: Dp,
    totalSeconds: Int,
    remainingSeconds: () -> Int,
) {
    val seconds = remainingSeconds().coerceAtLeast(0)
    val fractionLeft = if (totalSeconds <= 0) 1f else
        (seconds.toFloat() / totalSeconds.toFloat()).coerceIn(0f, 1f)
    val heat = (1f - fractionLeft).coerceIn(0f, 1f)
    val ringColor = lerp(Glass.mint, Glass.coral, heat * heat)
    val progressState = animateFloatAsState(
        targetValue = 1f - fractionLeft,
        animationSpec = tween(240, easing = LinearEasing),
        label = "focusRing",
    )
    Canvas(Modifier.size(ring)) {
        val stroke = 6.dp.toPx()
        val inset = stroke / 2f
        drawArc(
            color = Color.White.copy(alpha = 0.10f),
            startAngle = -90f,
            sweepAngle = 360f,
            useCenter = false,
            topLeft = Offset(inset, inset),
            size = Size(size.width - stroke, size.height - stroke),
            style = Stroke(width = stroke, cap = StrokeCap.Round),
        )
        val progress = progressState.value
        if (progress > 0.001f) {
            drawArc(
                color = ringColor,
                startAngle = -90f,
                sweepAngle = 360f * progress,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = Size(size.width - stroke, size.height - stroke),
                style = Stroke(width = stroke, cap = StrokeCap.Round),
            )
        }
    }
}

/**
 * 逐字符倒计时：`mm:ss` 拆成 5 个槽位，只有字符真正变化的那一位会滑入滑出，
 * 分钟不变时分钟位一帧都不动；冒号是静态 Text，不参与动画。
 *
 * 每个数字槽位宽 = 量出来的 "0" 宽度 + 2dp，高 = lineHeight，并 `clipToBounds()`：
 * 这样相邻字符的滑入滑出不会溢出，也不会把整串撑宽。
 */
@Composable
private fun CountdownDigits(
    remainingSeconds: () -> Int,
    style: TextStyle,
    color: Color,
) {
    val total = remainingSeconds().coerceAtLeast(0)
    val text = String.format(Locale.US, "%02d:%02d", total / 60, total % 60)
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val digitWidth = remember(style, density) {
        with(density) { measurer.measure("0", style).size.width.toDp() } + 2.dp
    }
    val digitHeight = remember(style, density) {
        with(density) { style.fontSize.toDp() }
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        text.forEachIndexed { index, ch ->
            if (ch == ':') {
                Text(":", style = style, color = color, maxLines = 1, softWrap = false)
            } else {
                Box(
                    modifier = Modifier
                        .width(digitWidth)
                        .height(digitHeight)
                        .clipToBounds(),
                    contentAlignment = Alignment.Center,
                ) {
                    AnimatedContent(
                        targetState = ch,
                        transitionSpec = {
                            (slideInVertically(
                                animationSpec = spring(dampingRatio = 0.9f, stiffness = 500f)
                            ) { height -> height } + fadeIn(tween(90)))
                                .togetherWith(
                                    slideOutVertically(
                                        animationSpec = spring(dampingRatio = 0.9f, stiffness = 500f)
                                    ) { height -> -height } + fadeOut(tween(90))
                                )
                        },
                        label = "digit-$index",
                    ) { digit ->
                        Text(
                            text = digit.toString(),
                            style = style,
                            color = color,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }
            }
        }
    }
}

/**
 * 专注层里的控件：玻璃胶囊 + 白字，不用彩色渐变（彩色在暗背景上会抢注意力）。
 * 只在这里用，不进通用组件库。
 */
@Composable
private fun FocusCapsule(
    text: String,
    modifier: Modifier = Modifier,
    height: Dp,
    fontSize: TextUnit,
    onClick: () -> Unit,
) {
    Box(
        modifier = modifier
            .height(height)
            .tapScale(pressedScale = 0.97f, onClick = onClick),
    ) {
        LiquidGlassSurface(
            modifier = Modifier.fillMaxSize(),
            shape = CircleShape,
            tint = Color.White,
            tintAlpha = 0.10f,
            elevation = 6.dp,
            glow = Color.Black,
            edgeAlpha = 0.55f,
            // 采样层重画不到 FocusVeil 的压暗（它画在玻璃下面、采样源外面），
            // 玻璃会比周围亮一档；用固定黑平涂压回去。42% 是估算值（veil 是径向的，
            // 精确补偿做不到），真机上需要一眼微调。
            tone = Color.Black.copy(alpha = 0.42f),
        ) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    text = text,
                    fontSize = fontSize,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                    maxLines = 1,
                )
            }
        }
    }
}

/**
 * 尘埃：12 个 2–3dp 白点，各自随机初始位置与速度，40 秒走完一轮。
 *
 * 用 withFrameMillis 驱动一个时间状态，而不是 60fps 无限动画：
 * 与 GlassBackdrop 的做法一致，页面不可见时自然停摆。
 */
@Composable
private fun DustLayer(modifier: Modifier = Modifier) {
    val seeds = remember {
        List(12) {
            val r = kotlin.random.Random(it * 31 + 7)
            Dust(
                x = r.nextFloat(),
                y = r.nextFloat(),
                speed = 0.004f + r.nextFloat() * 0.010f,
                radius = 2f + r.nextFloat(),
                alpha = 0.08f + r.nextFloat() * 0.04f,
                drift = (r.nextFloat() - 0.5f) * 0.002f,
            )
        }
    }
    var timeMs by remember { mutableLongStateOf(0L) }
    LaunchedEffect(Unit) {
        val start = withFrameMillis { it }
        while (true) {
            withFrameMillis { frame ->
                timeMs = frame - start
            }
        }
    }
    Canvas(modifier) {
        val cycle = 40_000f
        seeds.forEach { dust ->
            val t = (timeMs % 40_000L) / cycle
            val y = ((dust.y - t * dust.speed * 40f) % 1f + 1f) % 1f
            val x = (dust.x + t * dust.drift * 400f % 1f + 1f) % 1f
            drawCircle(
                color = Color.White.copy(alpha = dust.alpha),
                radius = dust.radius.dp.toPx() / 2f,
                center = Offset(x * size.width, y * size.height),
            )
        }
    }
}

/**
 * 专注层的压暗：中心 0.45 半径内 0.55 黑保住数字对比度，边缘 vignette 到 0.5 黑，
 * 控件浮出时再叠一层极淡的 dim。纯 draw 阶段，不进 layout。
 */
@Composable
private fun FocusVeil(dim: Float, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val center = Offset(w / 2f, h / 2f)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color.Black.copy(alpha = 0.55f), Color.Transparent),
                center = center,
                radius = minOf(w, h) * 0.45f,
            ),
            radius = minOf(w, h) * 0.45f,
            center = center,
        )
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.5f)),
                center = center,
                radius = maxOf(w, h) * 0.70f,
            ),
        )
        if (dim > 0.001f) {
            drawRect(Color.Black.copy(alpha = 0.15f * dim))
        }
    }
}

private data class Dust(
    val x: Float,
    val y: Float,
    val speed: Float,
    val radius: Float,
    val alpha: Float,
    val drift: Float,
)
