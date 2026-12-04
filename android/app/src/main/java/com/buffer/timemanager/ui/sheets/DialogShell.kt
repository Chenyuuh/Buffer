package com.buffer.timemanager.ui.sheets

import android.os.Build
import android.view.Gravity
import android.view.ViewGroup
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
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
import com.buffer.timemanager.ui.theme.LiquidGlassSurface
import com.buffer.timemanager.ui.theme.Motion
import com.buffer.timemanager.ui.theme.PillShape
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch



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
    content: @Composable ColumnScope.() -> Unit,
) {
    val screenHeight = LocalConfiguration.current.screenHeightDp
    val dark = LocalIsDarkTheme.current
    // 最高 86% 屏高（和文档约定一致），且封顶 640dp —— 内容再多也只撑到这里，
    // 标题区和底部按钮区永远留在屏幕内，中段自己滚
    val maxHeight = minOf((screenHeight * 0.86f).dp, 640.dp)
    // 遮罩：浅色 32%、深色 55%（深色背景本身很暗，要更重的遮罩才压得住）
    // API 31+ 用根节点实时模糊做隔离，scrim 只需 0.34；31 以下没有模糊，遮罩加重到 0.55。
    val blurSupported = Build.VERSION.SDK_INT >= 31
    val liquid = LocalUIStyle.current == UIStyle.LIQUID
    val effectiveScrim = when {
        scrimAlpha > 0f -> scrimAlpha
        // 液态模式：页面内容已经隐去，弹窗直接落在 12 档背景上，不再压任何暗遮罩。
        liquid -> 0f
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
    LaunchedEffect(Unit) { shown = true }

    // 退场：先让 scale/alpha 走到 0.92 / 0，再真的把弹窗交给调用方关掉。
    val requestClose: () -> Unit = {
        if (!closing && dismissable) {
            closing = true
            scope.launch {
                // 反向错峰退场最多占 36ms，120ms 后准时交还给调用方
                delay(120)
                onDismiss()
            }
        }
    }

    Dialog(
        onDismissRequest = requestClose,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
            dismissOnClickOutside = dismissable,
            dismissOnBackPress = dismissable,
        ),
    ) {
        // 把 Dialog 窗口铺满整屏，否则 fillMaxSize() 只等于 wrap-content 窗口
        FullScreenWindow(liquid = liquid)
        // 弹窗活着期间：下层整页模糊 + 所有循环动画停掉，关掉后自动恢复。
        HoldStillness()

        // 入场比原来的 620 慢一档：先让背景模糊落定，再让卡片「浮」上来。
        // 只动 scale / alpha / translationY，不触发布局，每一帧都留在 RenderThread。
        val scale by animateFloatAsState(
            targetValue = when {
                closing -> 0.96f
                shown -> 1f
                else -> if (liquid) 0.94f else 0.92f
            },
            animationSpec = if (closing) {
                tween(150)
            } else if (liquid) {
                spring(dampingRatio = 0.66f, stiffness = 360f)
            } else {
                spring(dampingRatio = 0.74f, stiffness = 320f)
            },
            label = "dialogScale",
        )
        val fade by animateFloatAsState(
            targetValue = if (closing || !shown) 0f else 1f,
            animationSpec = tween(if (closing) 150 else 280),
            label = "dialogAlpha",
        )
        val rise by animateDpAsState(
            targetValue = if (shown && !closing) 0.dp else if (liquid) 30.dp else 14.dp,
            animationSpec = if (closing) {
                tween(150)
            } else if (liquid) {
                spring(dampingRatio = 0.70f, stiffness = 340f)
            } else {
                spring(dampingRatio = 0.78f, stiffness = 300f)
            },
            label = "dialogRise",
        )

        // 弹放在窗口里的位置：只用来算 transformOrigin，首帧还没布局时用 0.5 兜底
        var boxLeft by remember { mutableStateOf(0f) }
        var boxTop by remember { mutableStateOf(0f) }
        var boxWidth by remember { mutableStateOf(0f) }
        var boxHeight by remember { mutableStateOf(0f) }

        val ax = anchor?.offset?.x
        val ay = anchor?.offset?.y
        // 防御 NaN/Infinity：coerceIn 遇到 NaN 会原样返回 NaN，交给 graphicsLayer 会直接崩
        val originX = if (ax != null && ax.isFinite() && boxWidth > 1f) {
            val f = (ax - boxLeft) / boxWidth
            if (f.isFinite()) f.coerceIn(0f, 1f) else 0.5f
        } else {
            0.5f
        }
        val originY = if (ay != null && ay.isFinite() && boxHeight > 1f) {
            val f = (ay - boxTop) / boxHeight
            if (f.isFinite()) f.coerceIn(0f, 1f) else 0.5f
        } else {
            0.5f
        }

        Box(modifier = Modifier.fillMaxSize()) {
            // 遮罩：铺满整个窗口（不跟着 24dp 内边距缩），和弹窗一起淡入淡出
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = effectiveScrim * fade))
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
            LiquidGlassSurface(
                modifier = Modifier
                    .widthIn(max = 420.dp)
                    .fillMaxWidth()
                    .heightIn(max = maxHeight)
                    .graphicsLayer {
                        transformOrigin = TransformOrigin(originX, originY)
                        scaleX = scale
                        scaleY = scale
                        alpha = fade
                        translationY = rise.toPx()
                    }
                    .onGloballyPositioned { coords ->
                        val pos = coords.positionInWindow()
                        boxLeft = pos.x
                        boxTop = pos.y
                        boxWidth = coords.size.width.toFloat()
                        boxHeight = coords.size.height.toFloat()
                    },
                shape = DialogShape,
                tintAlpha = 0.20f,
                // 0.16 + 0.66 ≈ 0.82 的实底：配合根节点模糊，字压在玻璃上不再互相干扰
                frost = shellFrost,
                elevation = if (LocalUIStyle.current == UIStyle.LIQUID) 0.dp else 40.dp,
                edgeAlpha = 1.15f,
            ) {
                // 底部高光：24dp 白色渐变（透明 → 0.10），和顶部 sheen 对称；压在内容下面
                Box(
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
                                .dialogChild(0, shown, closing),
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

                    // ---- 内容区（唯一可滚的一段；全弹窗只许这一处 verticalScroll） ----
                    Column(
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 22.dp)
                            .dialogChild(1, shown, closing)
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
                                .dialogChild(2, shown, closing)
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
    }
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
    if (view.isInEditMode) return
    SideEffect {
        val window = (view.parent as? DialogWindowProvider)?.window ?: return@SideEffect
        // 液态模式连系统窗口那一层默认的 dim 也关掉，只留 12 档背景本来的颜色。
        if (liquid) window.setDimAmount(0f)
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
    val dark = LocalIsDarkTheme.current
    Text(
        text = title,
        style = MaterialTheme.typography.headlineSmall.copy(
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
        style = MaterialTheme.typography.labelMedium,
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
    Row(
        modifier = modifier
            .height(DialogDateFieldHeight)
            .clip(PillShape)
            .background(cs.surfaceVariant.copy(alpha = if (LocalUIStyle.current == UIStyle.LIQUID) 0.16f else 0.44f))
            .glassHighlight(PillShape, strength = 0.5f)
            .tapScale(onClick = onClick)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                fontSize = 11.sp,
                lineHeight = 12.sp,
                color = cs.onSurfaceVariant.copy(alpha = 0.75f),
                maxLines = 1,
            )
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    text = value,
                    fontSize = 15.sp,
                    lineHeight = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = cs.onSurface,
                    maxLines = 1,
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    text = suffix,
                    fontSize = 12.sp,
                    lineHeight = 14.sp,
                    color = cs.onSurfaceVariant.copy(alpha = 0.8f),
                    maxLines = 1,
                )
            }
        }
    }
}

/**
 * 主按钮：直接复用 [PrimaryPillButton] 的同一套参数（56dp / 17sp SemiBold / 同色渐变 / 12dp 投影），
 * 只额外处理禁用态与破坏性配色——全站只能有一套主按钮语言。
 */
@Composable
fun DialogPrimaryButton(
    text: String,
    enabled: Boolean = true,
    color: Color = MaterialTheme.colorScheme.primary,
    onClick: () -> Unit,
) {
    val contentColor = when {
        color == MaterialTheme.colorScheme.error -> MaterialTheme.colorScheme.onError
        else -> MaterialTheme.colorScheme.onPrimary
    }
    PrimaryPillButton(
        text = text,
        modifier = Modifier.fillMaxWidth(),
        enabled = enabled,
        color = color,
        contentColor = contentColor,
        onClick = onClick,
    )
}

/** 次按钮：48dp 玻璃胶囊（白 0.28 + 羽化边），文字用主色 16sp。 */
@Composable
fun DialogSecondaryButton(
    text: String,
    enabled: Boolean = true,
    color: Color = MaterialTheme.colorScheme.primary,
    onClick: () -> Unit,
) {
    val dark = LocalIsDarkTheme.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .clip(PillShape)
            .background(
                Brush.verticalGradient(
                    listOf(
                        Color.White.copy(alpha = if (enabled) (if (dark) 0.12f else 0.28f) else 0.14f),
                        Color.White.copy(alpha = if (enabled) (if (dark) 0.06f else 0.14f) else 0.08f),
                    )
                )
            )
            .glassEdge(shape = PillShape, edgeAlpha = 0.95f)
            .then(if (enabled) Modifier.tapScale(onClick = onClick) else Modifier),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            fontSize = 16.sp,
            fontWeight = FontWeight.Medium,
            color = if (enabled) color else color.copy(alpha = 0.4f),
            textAlign = TextAlign.Center,
            maxLines = 1,
        )
    }
}

/**
 * 弹窗里的「纯文字」动作（取消 / 删除 / 回到今天…）：13sp Medium、onSurface 62%，
 * 没有底、没有胶囊 —— 视觉上退到最后，但点击区仍有 44dp。
 * 破坏性动作用 [destructive]，颜色自动走 error。
 */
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
