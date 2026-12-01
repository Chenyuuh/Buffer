package com.buffer.timemanager.ui.sheets

import android.view.Gravity
import android.view.ViewGroup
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
import com.buffer.timemanager.ui.components.tapScale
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
    val dark = isSystemInDarkTheme()
    // 最高 78% 屏高，且封顶 640dp —— 弹窗下缘永远和底栏之间留一条干净呼吸带
    val maxHeight = minOf((screenHeight * 0.78f).dp, 640.dp)
    // 遮罩：浅色 32%、深色 55%（深色背景本身很暗，要更重的遮罩才压得住）
    val effectiveScrim = if (scrimAlpha > 0f) scrimAlpha else if (dark) 0.55f else 0.32f

    var shown by remember { mutableStateOf(false) }
    var closing by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) { shown = true }

    // 退场：先让 scale/alpha 走到 0.92 / 0，再真的把弹窗交给调用方关掉。
    val requestClose: () -> Unit = {
        if (!closing) {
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
            dismissOnClickOutside = true,
            dismissOnBackPress = true,
        ),
    ) {
        // 把 Dialog 窗口铺满整屏，否则 fillMaxSize() 只等于 wrap-content 窗口
        FullScreenWindow()

        val scale by animateFloatAsState(
            targetValue = when {
                closing -> 0.92f
                shown -> 1f
                else -> 0.86f
            },
            animationSpec = if (closing) {
                tween(Motion.Quick)
            } else {
                // 0.86 → 1：带一点过冲，像玻璃被「弹」出来
                spring(dampingRatio = 0.62f, stiffness = 620f)
            },
            label = "dialogScale",
        )
        val fade by animateFloatAsState(
            targetValue = if (closing || !shown) 0f else 1f,
            animationSpec = tween(Motion.Quick),
            label = "dialogAlpha",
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
                    }
                    .onGloballyPositioned { coords ->
                        val pos = coords.positionInWindow()
                        boxLeft = pos.x
                        boxTop = pos.y
                        boxWidth = coords.size.width.toFloat()
                        boxHeight = coords.size.height.toFloat()
                    },
                shape = DialogShape,
                tintAlpha = 0.10f,
                // 0.10 + 0.54 ≈ 0.64 的实底：更像 iOS 的「厚玻璃」，标题/正文压在玻璃上也 ≥ 4.5:1
                frost = 0.54f,
                elevation = 40.dp,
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
                        // 底部留 16dp：按钮区再也不会贴到屏幕边缘 / 底部导航条
                        .padding(bottom = 16.dp)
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

                    // ---- 内容区（唯一可滚的一段） ----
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
                            Spacer(Modifier.height(10.dp))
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
private fun FullScreenWindow() {    val view = LocalView.current
    if (view.isInEditMode) return
    SideEffect {
        val window = (view.parent as? DialogWindowProvider)?.window ?: return@SideEffect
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
    val dark = isSystemInDarkTheme()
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
 * 主按钮：52dp 高胶囊，primary 横向渐变 + 同色投影（破坏性动作用 error 传 color）。
 * 禁用态退成 14% 的浅底 + 50% 的字，看得出「还没轮到」，而不是一块灰疙瘩。
 */
@Composable
fun DialogPrimaryButton(
    text: String,
    enabled: Boolean = true,
    color: Color = MaterialTheme.colorScheme.primary,
    onClick: () -> Unit,
) {
    val contentColor = when {
        !enabled -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
        color == MaterialTheme.colorScheme.error -> MaterialTheme.colorScheme.onError
        else -> MaterialTheme.colorScheme.onPrimary
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp)
            // 投影只在可用时存在：禁用态不能有「浮起来」的错觉
            .shadow(
                elevation = if (enabled) 12.dp else 0.dp,
                shape = PillShape,
                clip = false,
                ambientColor = color.copy(alpha = if (enabled) 0.30f else 0f),
                spotColor = color.copy(alpha = if (enabled) 0.35f else 0f),
            )
            .clip(PillShape)
            .background(
                if (enabled) {
                    Brush.horizontalGradient(listOf(color, color.copy(alpha = 0.88f)))
                } else {
                    SolidColor(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.14f))
                }
            )
            .then(
                if (enabled) {
                    Modifier.tapScale(pressedScale = 0.97f, onClick = onClick)
                } else {
                    Modifier
                }
            )
            .padding(horizontal = 24.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            fontSize = 17.sp,
            fontWeight = FontWeight.SemiBold,
            color = contentColor,
            textAlign = TextAlign.Center,
            maxLines = 1,
        )
    }
}

/** 次按钮：48dp 玻璃胶囊（白 0.28 + 羽化边），文字用主色 16sp。 */
@Composable
fun DialogSecondaryButton(
    text: String,
    enabled: Boolean = true,
    color: Color = MaterialTheme.colorScheme.primary,
    onClick: () -> Unit,
) {
    val dark = isSystemInDarkTheme()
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
    val tint = when {
        !enabled -> color.copy(alpha = 0.35f)
        destructive -> MaterialTheme.colorScheme.error
        else -> color
    }
    Box(
        modifier = modifier
            .heightIn(min = 44.dp)
            .then(if (enabled) Modifier.tapScale(onClick = onClick) else Modifier)
            .padding(horizontal = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            color = tint,
            maxLines = 1,
        )
    }
}
