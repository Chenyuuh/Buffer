package com.buffer.timemanager.ui.onboarding

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.buffer.timemanager.ui.components.tapScale
import com.buffer.timemanager.ui.theme.GlassBackdrop
import com.buffer.timemanager.ui.theme.LiquidGlassSurface
import com.buffer.timemanager.ui.theme.Motion
import com.buffer.timemanager.ui.theme.urgencyColor
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * 四步新手教程：品牌 → 精确日程 → 缓冲池 → 完成与回顾。
 *
 * 首次启动自动出现（`hasSeenOnboarding == false`），设置页可「再看一遍」。
 * 覆盖整个窗口（含底栏与 FAB），并吞掉所有落在内容之外的点击 —— 底下的东西
 * 只许看、不许点，可见性本身不改。
 */
@Composable
fun OnboardingOverlay(visible: Boolean, onDone: () -> Unit) {
    val pagerState = rememberPagerState(pageCount = { PAGE_COUNT })
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val page = pagerState.currentPage

    // 翻页反馈：轻扫 / 点「下一步」都走这里
    LaunchedEffect(pagerState.currentPage) {
        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(240)) + scaleIn(initialScale = 0.98f, animationSpec = Motion.Soft),
        exit = fadeOut(tween(180)),
        modifier = Modifier.fillMaxSize().zIndex(10f),
    ) {
        GlassBackdrop {
            // 压暗一层：底下的首页还看得见轮廓，但不再是主角
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.42f)))
            // 挡住底栏与 FAB：内容之外的点击全部停在这里（不改它们的可见性）
            Box(
                Modifier.fillMaxSize().pointerInput(Unit) {
                    detectTapGestures { }
                },
            )
            Column(
                Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(horizontal = 28.dp),
            ) {
                // 顶部：第 4 页隐藏「跳过」
                Row(
                    modifier = Modifier.fillMaxWidth().height(44.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Spacer(Modifier.weight(1f))
                    AnimatedVisibility(
                        visible = page < PAGE_COUNT - 1,
                        enter = fadeIn(tween(180)),
                        exit = fadeOut(tween(120)),
                    ) {
                        SkipPill(onClick = onDone)
                    }
                }

                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier.weight(1f),
                ) { index ->
                    when (index) {
                        0 -> PageBrand()
                        1 -> PageExact()
                        2 -> PageFuzzy()
                        else -> PageDone()
                    }
                }

                // 底部：四段进度 + 主按钮
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    repeat(PAGE_COUNT) { index ->
                        Box(
                            Modifier
                                .weight(1f)
                                .height(3.dp)
                                .then(
                                    Modifier.background(
                                        color = if (index == page) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.18f)
                                        },
                                        shape = CircleShape,
                                    ),
                                ),
                        )
                    }
                }
                Spacer(Modifier.height(16.dp))
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    MainCta(text = if (page == PAGE_COUNT - 1) "开始使用" else "下一步") {
                        if (page == PAGE_COUNT - 1) {
                            onDone()
                        } else {
                            scope.launch { pagerState.animateScrollToPage(page + 1) }
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
            }
        }
    }
}

private const val PAGE_COUNT = 4

// ---------------------------------------------------------------- 四页

/** 第 1 页：品牌页 —— 220dp 玻璃卡，水位涨到 60%，卡里是「17 天」。 */
@Composable
private fun PageBrand() {
    var risen by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { risen = true }
    val level by animateFloatAsState(
        targetValue = if (risen) 0.6f else 0f,
        animationSpec = tween(durationMillis = 1400, easing = FastOutSlowInEasing),
        label = "brandWater",
    )
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.SpaceBetween) {
        Box(
            modifier = Modifier.fillMaxWidth().weight(1f),
            contentAlignment = Alignment.Center,
        ) {
            DemoWaterCard(
                level = level,
                days = 17,
                width = 220.dp,
                height = 220.dp,
            )
        }
        PageCopy(
            title = "留点从容",
            subtitle = "不用每天重排，先记着，到点了它会来找你",
            titleSize = 34.sp,
        )
        Spacer(Modifier.height(28.dp))
    }
}

/** 第 2 页：精确日程 —— 轻点卡片，铃铛弹出来。 */
@Composable
private fun PageExact() {
    var tapped by remember { mutableStateOf(false) }
    val bellScale by animateFloatAsState(
        targetValue = if (tapped) 1f else 0f,
        animationSpec = Motion.Bouncy,
        label = "bellScale",
    )
    val ripple by animateFloatAsState(
        targetValue = if (tapped) 1f else 0f,
        animationSpec = Motion.Bouncy,
        label = "ripple",
    )
    val press by animateFloatAsState(
        targetValue = if (tapped) 0.97f else 1f,
        animationSpec = Motion.Soft,
        label = "cardPress",
    )
    val cs = MaterialTheme.colorScheme

    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.SpaceBetween) {
        Box(
            modifier = Modifier.fillMaxWidth().weight(1f),
            contentAlignment = Alignment.Center,
        ) {
            Box(contentAlignment = Alignment.Center) {
                // 细波纹：点一下扩散一圈
                Canvas(Modifier.size(300.dp)) {
                    if (ripple > 0.01f) {
                        drawCircle(
                            color = cs.primary.copy(alpha = 0.22f * (1f - ripple)),
                            radius = (90.dp + 70.dp * ripple).toPx(),
                            style = Stroke(width = 1.dp.toPx()),
                        )
                    }
                }
                LiquidGlassSurface(
                    modifier = Modifier
                        .width(300.dp)
                        .height(118.dp)
                        .graphicsLayer {
                            scaleX = press
                            scaleY = press
                        }
                        .tapScale { tapped = !tapped },
                    shape = RoundedCornerShape(24.dp),
                    tintAlpha = 0.30f,
                ) {
                    Row(
                        modifier = Modifier.fillMaxSize().padding(horizontal = 18.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            Modifier
                                .width(4.dp)
                                .height(44.dp)
                                .background(cs.secondary.copy(alpha = 0.85f), RoundedCornerShape(2.dp)),
                        )
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(
                                text = "09:00 – 10:00",
                                fontSize = 13.sp,
                                letterSpacing = 0.2.sp,
                                color = cs.onSurfaceVariant.copy(alpha = 0.75f),
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = "开会",
                                fontSize = 20.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = cs.onSurface,
                            )
                        }
                    }
                }
                // 铃铛：从 0 弹到 1，压在卡片右缘
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .graphicsLayer {
                            translationX = 16.dp.toPx()
                            scaleX = bellScale
                            scaleY = bellScale
                            alpha = bellScale.coerceIn(0f, 1f)
                        },
                ) {
                    Icon(
                        Icons.Rounded.NotificationsActive,
                        contentDescription = null,
                        tint = cs.primary,
                        modifier = Modifier.size(26.dp),
                    )
                }
            }
        }
        PageCopy(
            title = "有起止时间的事",
            subtitle = "到点前提醒你一次，就这么简单",
        )
        Spacer(Modifier.height(28.dp))
    }
}

/** 第 3 页：缓冲池 —— 水面能拖，拖到哪就是哪。 */
@Composable
private fun PageFuzzy() {
    var auto by remember { mutableStateOf(true) }
    var level by remember { mutableFloatStateOf(0.35f) }

    // 进页自动涨到 0.85；用户一碰就停
    LaunchedEffect(auto) {
        if (!auto) return@LaunchedEffect
        val start = level
        animate(0f, 1f, animationSpec = tween(durationMillis = 900, easing = FastOutSlowInEasing)) { value, _ ->
            level = start + (0.85f - start) * value
        }
    }

    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.SpaceBetween) {
        Box(
            modifier = Modifier.fillMaxWidth().weight(1f),
            contentAlignment = Alignment.Center,
        ) {
            DemoWaterCard(
                level = level,
                days = (level * 30).roundToInt(),
                onDragStart = { auto = false },
                onDragDelta = { delta -> level = (level - delta).coerceIn(0.05f, 1f) },
            )
        }
        PageCopy(
            title = "只给窗口，不给 DeadLine",
            subtitle = "窗口过半、快结束时各提醒一次；没有红色逾期",
        )
        Spacer(Modifier.height(28.dp))
    }
}

/** 第 4 页：完成与回顾 —— 点「做完了」，水位排空、日志滑入、右侧 +1。 */
@Composable
private fun PageDone() {
    var done by remember { mutableStateOf(false) }
    val level by animateFloatAsState(
        targetValue = if (done) 0.02f else 0.8f,
        animationSpec = tween(durationMillis = 400, easing = FastOutSlowInEasing),
        label = "doneWater",
    )
    val plusOne by animateIntAsState(
        targetValue = if (done) 1 else 0,
        animationSpec = tween(durationMillis = Motion.Base, easing = Motion.standard),
        label = "plusOne",
    )
    val cs = MaterialTheme.colorScheme

    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.SpaceBetween) {
        Column(
            modifier = Modifier.fillMaxWidth().weight(1f),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box {
                DemoWaterCard(
                    level = level,
                    days = if (done) 0 else 6,
                    height = 150.dp,
                )
                if (plusOne > 0) {
                    Text(
                        text = "+1",
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .graphicsLayer {
                                alpha = plusOne.toFloat().coerceIn(0f, 1f)
                                scaleX = 0.8f + 0.2f * plusOne
                                scaleY = 0.8f + 0.2f * plusOne
                            }
                            .padding(14.dp),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = cs.primary,
                    )
                }
            }
            Spacer(Modifier.height(18.dp))
            Box(
                modifier = Modifier
                    .width(200.dp)
                    .height(52.dp)
                    .background(
                        color = if (done) cs.primary.copy(alpha = 0.35f) else cs.primary,
                        shape = CircleShape,
                    )
                    .tapScale(enabled = !done) { done = true },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "做完了",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = cs.onPrimary,
                )
            }
            AnimatedVisibility(
                visible = done,
                enter = slideInVertically { it / 2 } + fadeIn(tween(200)),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 14.dp)
                        .height(40.dp)
                        .background(cs.onSurface.copy(alpha = 0.06f), RoundedCornerShape(14.dp))
                        .padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        Icons.Rounded.Check,
                        contentDescription = null,
                        tint = cs.primary,
                        modifier = Modifier.size(14.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "完成了：换季收纳 · 25 分钟",
                        modifier = Modifier.weight(1f),
                        fontSize = 12.sp,
                        color = cs.onSurface.copy(alpha = 0.8f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "+$plusOne",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = cs.primary,
                    )
                }
            }
        }
        PageCopy(
            title = "做完记一笔",
            subtitle = "时间会自己攒成统计，不用你填表",
        )
        Spacer(Modifier.height(28.dp))
    }
}

// ---------------------------------------------------------------- 零件

/** 一页的文案：标题 + 一句短话，最多两行。 */
@Composable
private fun PageCopy(title: String, subtitle: String, titleSize: TextUnit = 26.sp) {
    Column(Modifier.fillMaxWidth()) {
        Text(
            text = title,
            fontSize = titleSize,
            fontWeight = FontWeight.Bold,
            letterSpacing = (-1).sp,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = subtitle,
            fontSize = 15.sp,
            lineHeight = 21.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
        )
    }
}

/** 演示用的小水位卡：水面高度 = level，颜色走真实的 urgencyColor。 */
@Composable
private fun DemoWaterCard(
    level: Float,
    days: Int,
    modifier: Modifier = Modifier,
    width: Dp = 300.dp,
    height: Dp = 176.dp,
    numberSize: TextUnit = 64.sp,
    unitSize: TextUnit = 20.sp,
    onDragStart: (() -> Unit)? = null,
    onDragDelta: ((Float) -> Unit)? = null,
) {
    val cs = MaterialTheme.colorScheme
    val safeLevel = level.coerceIn(0f, 1f)
    val water = urgencyColor(safeLevel)
    val drag = if (onDragDelta != null) {
        Modifier.pointerInput(Unit) {
            detectVerticalDragGestures(
                onDragStart = { onDragStart?.invoke() },
                onDragCancel = { onDragStart?.invoke() },
            ) { change, dragAmount ->
                // 卡片自己吃掉竖直拖拽，别让外面的手势抢
                change.consume()
                val span = size.height.coerceAtLeast(1).toFloat()
                onDragDelta(dragAmount / span)
            }
        }
    } else {
        Modifier
    }

    LiquidGlassSurface(
        modifier = modifier.width(width).height(height).then(drag),
        shape = RoundedCornerShape(28.dp),
        tint = water,
        tintAlpha = 0.22f,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val waterHeight = size.height * safeLevel
            if (waterHeight > 0f) {
                drawRect(
                    color = water.copy(alpha = 0.30f),
                    topLeft = Offset(0f, size.height - waterHeight),
                    size = Size(size.width, waterHeight),
                )
                drawLine(
                    color = water.copy(alpha = 0.55f),
                    start = Offset(0f, size.height - waterHeight),
                    end = Offset(size.width, size.height - waterHeight),
                    strokeWidth = 2.dp.toPx(),
                )
            }
        }
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    text = "$days",
                    fontSize = numberSize,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-2).sp,
                    color = cs.onSurface,
                )
                Text(
                    text = "天",
                    fontSize = unitSize,
                    color = cs.onSurfaceVariant.copy(alpha = 0.6f),
                    modifier = Modifier.padding(start = 2.dp, bottom = 10.dp),
                )
            }
        }
    }
}

/** 顶部「跳过」：34dp 玻璃胶囊。 */
@Composable
private fun SkipPill(onClick: () -> Unit) {
    LiquidGlassSurface(
        modifier = Modifier.height(34.dp).tapScale(onClick = onClick),
        shape = CircleShape,
        tintAlpha = 0.26f,
        elevation = 8.dp,
        glow = null,
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "跳过",
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f),
            )
        }
    }
}

/** 底部主按钮：200 × 28 胶囊。 */
@Composable
private fun MainCta(text: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .width(200.dp)
            .height(28.dp)
            .background(MaterialTheme.colorScheme.primary, CircleShape)
            .tapScale(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onPrimary,
        )
    }
}
