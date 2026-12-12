package com.buffer.timemanager.ui.sheets

import com.buffer.timemanager.ui.liquid.LocalLiquidBackdrop
import com.buffer.timemanager.ui.liquid.liquidMaterial
import com.buffer.timemanager.ui.components.LiquidIconButton
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.Icons
import android.os.Build
import android.os.SystemClock
import androidx.core.view.WindowCompat
import android.view.Gravity
import android.view.ViewGroup
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.buffer.timemanager.ui.components.LiquidActionButton
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import com.buffer.timemanager.ui.components.TapAnchor
import com.buffer.timemanager.ui.theme.HoldStillness
import com.buffer.timemanager.ui.components.PrimaryPillButton
import com.buffer.timemanager.ui.components.glassHighlight
import com.buffer.timemanager.ui.components.tapScale
import com.buffer.timemanager.ui.theme.LocalIsDarkTheme
import com.buffer.timemanager.ui.theme.LocalUIStyle
import com.buffer.timemanager.ui.theme.UIStyle
import com.buffer.timemanager.ui.theme.DialogShape
import com.buffer.timemanager.ui.theme.glassEdge
import com.buffer.timemanager.ui.theme.Effects
import com.buffer.timemanager.ui.theme.LiquidGlassSurface
import com.buffer.timemanager.ui.theme.Motion
import com.buffer.timemanager.ui.theme.PillShape
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch



internal val LocalLiquidDialogScene = compositionLocalOf<LiquidDialogScene?> { null }
internal val LocalDialogDismiss = compositionLocalOf<(() -> Unit)?> { null }

internal class LiquidDialogScene {
    val dialogs = mutableStateListOf<State<Float>>()
    private var tap: Offset? = null
    private var tapTime = 0L

    fun recordTap(position: Offset) {
        tap = position
        tapTime = SystemClock.uptimeMillis()
    }

    fun takeTap(): Offset? {
        val position = tap
        tap = null
        return position?.takeIf { SystemClock.uptimeMillis() - tapTime < 500L }
    }
}

private val DialogEnter = tween<Float>(Motion.Slow, easing = CubicBezierEasing(0.20f, 0.72f, 0.30f, 1f))
private val DialogExit = tween<Float>(Motion.Base, easing = CubicBezierEasing(0.42f, 0f, 0.80f, 0.55f))

/**
 * 所有弹层的统一外壳：**居中**弹窗（不再是底部 sheet）。
 *
 * 三条硬规矩：
 * 1. 结构固定三段 —— 标题区（固定）/ 内容区（可滚，最多占满剩余高度）/ 按钮区（固定）。
 *    只有内容区会滚，所以按钮永远看得见，横竖屏都一样。
 *    **content 里禁止再嵌套同向滚动**（verticalScroll / LazyColumn / LazyVerticalGrid）：
 *    滚动容器测量子级时给的是 Infinity 的 maxHeight，嵌套后内层会直接抛
 *    "Vertically scrollable component was measured with an infinity maximum height constraints"。
 *    要滚就交给这一层，调用方只负责排版。
 * 2. 从点击处放大：调用方把 [TapAnchor] 传进来，弹窗把自己的窗口位置和尺寸量出来，
 *    换算成 0~1 的 `transformOrigin`，缩放就从那个点长出来。
 * 3. 点窗外空白、按返回键都能关；退场时先缩到 0.92 再真正 dismiss，
 *    不会「啪」一下消失（[Motion.Quick] 之后才回调 onDismiss）。
 *
 * 弹窗本体：宽最多 420dp、高最多屏幕 86%、四角 34dp 玻璃、离屏幕边缘 24dp。
 */
@Composable
fun BufferDialog(
    onDismiss: () -> Unit,
    anchor: TapAnchor? = null,
    /**
     * 能不能被关掉（点遮罩 / 返回键）。强制更新要传 false —— 只把 onDismiss 写成空实现
     * 是不够的：requestClose 会先把 closing 置 true、透明度降到 0，弹窗会「隐形」卡在屏幕上。
     */
    dismissable: Boolean = true,
    title: String? = null,
    subtitle: String? = null,
    /** 标题右侧的小动作（如「编辑」胶囊）。 */
    titleTrailing: (@Composable () -> Unit)? = null,
    /** 遮罩浓度：0 = 自动（浅色 0.32 / 深色 0.55）；破坏性确认传 0.45。 */
    scrimAlpha: Float = 0f,
    /** 固定按钮区。不放就自动留 18dp 收尾。 */
    actions: (@Composable ColumnScope.() -> Unit)? = null,
    /** 从另一个弹窗里叠开时用：面板接近不透明，避免下层文字透上来。 */
    solidPanel: Boolean = false,
    scrollContent: Boolean = true,
    userDismissEnabled: Boolean = true,
    finishExit: suspend () -> Unit = {},
    foreground: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val screenHeight = LocalConfiguration.current.screenHeightDp
    val dark = LocalIsDarkTheme.current
    // 最高 86% 屏高（和文档约定一致），且封顶 640dp —— 内容再多也只撑到这里，
    // 标题区和底部按钮区永远留在屏幕内，中段自己滚
    val maxHeight = minOf((screenHeight * 0.86f).dp, 640.dp)
    // 遮罩：浅色 32%、深色 55%（深色背景本身很暗，要更重的遮罩才压得住）
    // API 31+ 用根节点实时模糊做隔离，scrim 只需 0.34；31 以下没有模糊，遮罩加重到 0.55。
    val blurSupported = Build.VERSION.SDK_INT >= 31 && Effects.glassBlurEnabled
    val liquid = LocalUIStyle.current == UIStyle.LIQUID
    val effectiveScrim = when {
        scrimAlpha > 0f -> scrimAlpha
        solidPanel -> 0.60f
        liquid -> 0.05f
        blurSupported -> 0.44f
        else -> 0.55f
    }
    // 31 以下再补一层几乎不透明的 frost，保证字不互相干扰。
    val shellFrost = when {
        !blurSupported -> 0.86f
        dark -> 0.80f
        else -> 0.66f
    }

    var shown by remember { mutableStateOf(false) }
    var closing by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val currentDismiss by rememberUpdatedState(onDismiss)
    val currentFinishExit by rememberUpdatedState(finishExit)
    val scene = LocalLiquidDialogScene.current.takeIf { liquid }
    val progress = remember { Animatable(0f) }
    val progressState = remember(progress) { progress.asState() }
    val touchOrigin = remember(scene) { scene?.takeTap() }
    val replacesDialog = remember(scene) { (scene?.dialogs?.lastOrNull()?.value ?: 0f) >= 0.70f }
    val sceneProgress = remember(progressState, replacesDialog) {
        derivedStateOf { if (replacesDialog && !closing) 1f else progressState.value }
    }
    DisposableEffect(scene, sceneProgress) {
        scene?.dialogs?.add(sceneProgress)
        onDispose { scene?.dialogs?.remove(sceneProgress) }
    }
    LaunchedEffect(liquid) {
        shown = true
        if (liquid) progress.animateTo(1f, DialogEnter)
    }

    val requestClose: () -> Unit = {
        if (!closing && dismissable) {
            closing = true
            scope.launch {
                kotlinx.coroutines.coroutineScope {
                    launch { currentFinishExit() }
                    if (liquid) progress.animateTo(0f, DialogExit) else delay(Motion.Quick.toLong())
                }
                currentDismiss()
            }
        }
    }

    Dialog(
        onDismissRequest = requestClose,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
            dismissOnClickOutside = dismissable && userDismissEnabled,
            dismissOnBackPress = dismissable && userDismissEnabled,
        ),
    ) {
        // 把 Dialog 窗口铺满整屏，否则 fillMaxSize() 只等于 wrap-content 窗口
        FullScreenWindow(liquid = liquid)
        HoldStillness()

        val scale = if (liquid) null else animateFloatAsState(
            targetValue = if (closing) 0.96f else if (shown) 1f else 0.92f,
            animationSpec = if (closing) tween(Motion.Quick) else spring(dampingRatio = 0.74f, stiffness = 320f),
            label = "dialogScale",
        )
        val fade = if (liquid) null else animateFloatAsState(
            targetValue = if (closing || !shown) 0f else 1f,
            animationSpec = tween(if (closing) Motion.Quick else Motion.Base),
            label = "dialogAlpha",
        )
        val rise = if (liquid) null else animateDpAsState(
            targetValue = if (shown && !closing) 0.dp else 14.dp,
            animationSpec = if (closing) tween(Motion.Quick) else spring(dampingRatio = 0.78f, stiffness = 300f),
            label = "dialogRise",
        )
        var panel by remember { mutableStateOf<Rect?>(null) }
        val latestClose by rememberUpdatedState(requestClose)
        val outsideTap = if (dismissable && userDismissEnabled) Modifier.pointerInput(Unit) {
            detectTapGestures { point ->
                if (panel?.contains(point) == false) latestClose()
            }
        } else Modifier

        CompositionLocalProvider(
            // 弹窗是独立 window，投影采样会错位；这里退回 5.2.6 的平面玻璃
            LocalLiquidBackdrop provides null,
            LocalDialogDismiss provides requestClose,
        ) {
        Box(modifier = Modifier.fillMaxSize().then(outsideTap)) {
            Box(
                modifier = Modifier.fillMaxSize().drawBehind {
                    val fraction = if (liquid) progress.value else fade!!.value
                    drawRect(Color.Black.copy(alpha = effectiveScrim * fraction))
                },
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    // 键盘：内容区被压缩、按钮区仍钉在底部
                    .imePadding()
                    .padding(horizontal = 24.dp)
                    .padding(top = 24.dp, bottom = 28.dp),
                contentAlignment = Alignment.Center,
            ) {
            Box(
                modifier = Modifier
                    .widthIn(max = 420.dp)
                    .fillMaxWidth()
                    .heightIn(max = maxHeight)
                    .onGloballyPositioned { coords ->
                        val pos = coords.positionInWindow()
                        if (pos.x.isFinite() && pos.y.isFinite()) {
                            panel = Rect(pos, Size(coords.size.width.toFloat(), coords.size.height.toFloat()))
                        }
                    },
            ) {
            LiquidGlassSurface(
                modifier = Modifier.fillMaxWidth().graphicsLayer {
                    val bounds = panel
                    if (liquid) {
                        val fraction = progress.value
                        val travel = 1f - fraction
                        scaleX = 0.18f + 0.82f * fraction
                        scaleY = 0.13f + 0.87f * fraction
                        alpha = if (bounds == null) 0f else (fraction * 4f).coerceAtMost(1f)
                        if (touchOrigin != null && bounds != null) {
                            translationX = (touchOrigin.x - bounds.center.x) * travel
                            translationY = (touchOrigin.y - bounds.center.y) * travel
                        }
                    } else {
                        if (anchor?.ready == true && bounds != null && bounds.width > 1f && bounds.height > 1f) {
                            transformOrigin = TransformOrigin(
                                ((anchor.offset.x - bounds.left) / bounds.width).coerceIn(0f, 1f),
                                ((anchor.offset.y - bounds.top) / bounds.height).coerceIn(0f, 1f),
                            )
                        }
                        scaleX = scale!!.value
                        scaleY = scale.value
                        alpha = fade!!.value
                        translationY = rise!!.value.toPx()
                    }
                },
                shape = DialogShape,
                tintAlpha = if (solidPanel) 0.98f else 0.20f,
                frost = if (solidPanel) 1f else shellFrost,
                elevation = if (solidPanel) 0.dp else if (liquid) 16.dp else 40.dp,
                edgeAlpha = 1.15f,
                solid = solidPanel,
            ) {
                if (!liquid) Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(24.dp)
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Transparent, Color.White.copy(alpha = 0.10f))
                            )
                        )
                )
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        // 手势条之外再补 8dp；按钮区离屏幕底更远，不再和手势条打架
                        .padding(bottom = 24.dp)
                ) {
                    // ---- 标题区（固定） ----
                    if (title != null) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 22.dp)
                                .padding(top = 20.dp, bottom = 2.dp)
                                .then(if (liquid) Modifier.liquidDialogChild(0, progressState)
                                    else Modifier.dialogChild(0, shown, closing)),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                DialogHeading(title, subtitle)
                            }
                            if (titleTrailing != null) {
                                Spacer(Modifier.width(10.dp))
                                titleTrailing()
                            }
                        }
                    }

                    // ---- 内容区，默认整体滚动，随手记把滚动留给记录列表 ----
                    Column(
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .then(if (scrollContent) Modifier.verticalScroll(rememberScrollState()) else Modifier)
                            .padding(horizontal = 22.dp)
                            .then(if (liquid) Modifier.liquidDialogChild(1, progressState)
                                    else Modifier.dialogChild(1, shown, closing))
                    ) {
                        Spacer(Modifier.height(if (title != null) 10.dp else 20.dp))
                        content()
                        Spacer(Modifier.height(8.dp))
                    }

                    // ---- 按钮区（固定，永不被内容挤走） ----
                    if (actions != null) {
                        Column(
                            modifier = Modifier
                                .padding(horizontal = 22.dp)
                                .padding(bottom = 10.dp)
                                .then(if (liquid) Modifier.liquidDialogChild(2, progressState)
                                    else Modifier.dialogChild(2, shown, closing))
                        ) {
                            // 「取消」不再贴底：与内容留 20dp
                            Spacer(Modifier.height(20.dp))
                            actions()
                        }
                    } else {
                        Spacer(Modifier.height(18.dp))
                    }
                }
            }
            }
            }
            foreground?.invoke()
        }
        }
    }
}

private fun Modifier.liquidDialogChild(index: Int, progress: State<Float>): Modifier = graphicsLayer {
    val content = ((progress.value - (0.28f + index * 0.10f)) / 0.42f).coerceIn(0f, 1f)
    alpha = content
    translationY = 8.dp.toPx() * (1f - content)
}

/**
 * 弹窗子块：入场淡入 + 下沉 8dp（[index] × 26ms 错峰）；
 * 退场**反向**走 —— 按钮区先、标题最后，每块错 18ms、下方 6dp，全程 ≤ 136ms。
 */
@Composable
private fun Modifier.dialogChild(index: Int, shown: Boolean, closing: Boolean): Modifier {
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(shown, closing) {
        if (closing) {
            // 反向顺序：最后一个子块（按钮区）先退
            delay((2 - index).coerceAtLeast(0) * 18L)
            visible = false
        } else if (shown) {
            delay(index * 26L)
            visible = true
        }
    }
    val alpha by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = tween(if (closing) 100 else Motion.Quick),
        label = "childAlpha"
    )
    val shift by animateFloatAsState(
        targetValue = when {
            visible -> 0f
            closing -> 6f
            else -> 8f
        },
        animationSpec = spring(dampingRatio = 0.75f, stiffness = 420f),
        label = "childShift"
    )
    return this.graphicsLayer {
        this.alpha = alpha
        translationY = shift.dp.toPx()
    }
}

/** 把 Dialog 窗口铺满整屏并居中，fillMaxSize 才等于整屏。 */
@Composable
private fun FullScreenWindow(liquid: Boolean = false) {
    val view = LocalView.current
    val dark = LocalIsDarkTheme.current
    if (view.isInEditMode) return
    SideEffect {
        val window = (view.parent as? DialogWindowProvider)?.window ?: return@SideEffect
        // 液态模式连系统窗口那一层默认的 dim 也关掉，只留 12 档背景本来的颜色。
        if (liquid) {
            window.setDimAmount(0f)
            WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = !dark
        }
        window.setGravity(Gravity.CENTER)
        window.setLayout(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT
        )
    }
}

/** 弹窗标题：22sp Bold，副标题 13sp。 */
@Composable
fun DialogHeading(title: String, subtitle: String? = null) {
    val liquid = LocalUIStyle.current == UIStyle.LIQUID
    val dark = LocalIsDarkTheme.current
    Text(
        text = title,
        style = if (liquid) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.headlineSmall.copy(
            shadow = Shadow(
                color = Color.Black.copy(alpha = if (dark) 0.22f else 0.08f),
                blurRadius = 6f,
            )
        ),
        color = MaterialTheme.colorScheme.onSurface,
        maxLines = 2,
    )
    if (subtitle != null) {
        Spacer(Modifier.height(4.dp))
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
            maxLines = 3,
        )
    }
}

@Composable
fun DialogCloseButton(onClick: () -> Unit) {
    LiquidIconButton(onClick = LocalDialogDismiss.current ?: onClick, modifier = Modifier.size(40.dp)) {
        Icon(Icons.Rounded.Close, "关闭", Modifier.size(19.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun DialogEditorOptions(content: @Composable ColumnScope.() -> Unit) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    Row(
        modifier = Modifier.fillMaxWidth().tapScale { expanded = !expanded }
            .padding(vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("更多选项", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface)
        Icon(if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
            if (expanded) "收起选项" else "展开选项", tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    if (expanded) Column(content = content)
}

/**
 * 弹窗里的行内小标签（「提前提醒」「重复」「标签」「花了多久」…）。
 *
 * 字号/字重只在这里定义一次：13sp Medium 再抬到 SemiBold。三个编辑器以前各写各的
 * （labelMedium / labelSmall / 手写 12sp），同一屏里能数出三种大小，看着就散。
 */
@Composable
fun DialogFieldLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = if (LocalUIStyle.current == UIStyle.LIQUID) MaterialTheme.typography.titleSmall
        else MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier,
    )
}

/** 弹窗里日期胶囊的高度：三个编辑器统一 58dp，别再用 52dp 那种「差一点」的尺寸。 */
private val DialogDateFieldHeight = 58.dp

/**
 * 弹窗里的日期胶囊：上标签 11sp + 日期 15sp SemiBold + 星期 12sp 淡色。
 *
 * 「精确日程 / 缓冲事项 / 记一笔」共用同一个尺寸与字级；点击后由调用方决定弹出哪种日历。
 */
@Composable
fun DialogDateField(
    label: String,
    value: String,
    suffix: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val liquid = LocalUIStyle.current == UIStyle.LIQUID
    val material = if (liquid) Modifier.liquidMaterial(RoundedCornerShape(18.dp), opacity = 0.12f)
    else Modifier.clip(PillShape).background(cs.surfaceVariant.copy(alpha = 0.44f))
        .glassHighlight(PillShape, strength = 0.5f)
    Column(
        modifier = modifier.heightIn(min = DialogDateFieldHeight).tapScale(onClick = onClick)
            .then(material).padding(horizontal = 13.dp, vertical = 9.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = cs.onSurfaceVariant, maxLines = 1)
        Text(
            if (liquid) value else "$value $suffix",
            style = if (liquid) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold, color = cs.onSurface, maxLines = 1,
        )
    }
}

/**
 * 主按钮：48dp / 14sp / 填满宽，和弹窗里其它动作同一套规格。
 */
@Composable
fun DialogPrimaryButton(
    text: String,
    enabled: Boolean = true,
    color: Color = MaterialTheme.colorScheme.primary,
    onClick: () -> Unit,
) {
    // 和弹窗里其它动作同一个规格：48dp、14sp、整颗胶囊，不再和 Secondary 长得不一样。
    LiquidActionButton(
        text = text,
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        accent = color,
        filled = true,
        enabled = enabled,
    )
}

/** 次按钮：和主按钮同高同字的淡色胶囊。 */
@Composable
fun DialogSecondaryButton(
    text: String,
    enabled: Boolean = true,
    color: Color = MaterialTheme.colorScheme.primary,
    onClick: () -> Unit,
) {
    LiquidActionButton(
        text = text,
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        accent = color,
        filled = false,
        enabled = enabled,
    )
}
@Composable
fun DialogTextButton(
    text: String,
    color: Color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.62f),
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
    destructive: Boolean = false,
    onClick: () -> Unit,
) {
    // 灰字按钮看起来像「禁用」，统一用页面强调色；深浅只靠填充浓淡区分。
    // 中性文字按钮用 onSurface 而不是强调色：弹窗落在彩色玻璃上时，
    // 绿色小字对比度不够，看起来像禁用；黑色/白色正文色最稳。
    val accent = if (destructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
    com.buffer.timemanager.ui.components.LiquidTextButton(
        text = text,
        onClick = onClick,
        modifier = modifier,
        accent = accent,
        enabled = enabled,
        destructive = destructive,
        height = 34.dp,
        fontSize = 13.sp,
        horizontalPadding = 12.dp,
    )
}
