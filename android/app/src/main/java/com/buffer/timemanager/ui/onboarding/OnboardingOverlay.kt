package com.buffer.timemanager.ui.onboarding

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.buffer.timemanager.ui.components.tapScale
import com.buffer.timemanager.ui.theme.GlassBackdrop
import com.buffer.timemanager.ui.theme.LiquidGlassSurface
import com.buffer.timemanager.ui.theme.Motion
import kotlinx.coroutines.launch

/**
 * 新手教程：九页，一页讲一件事。
 *
 * 顺序不是按代码模块排的，是按第一次用的人会遇到它的顺序：
 * 先讲这个 App 为什么有两种日程，再讲首页怎么用，然后把每条功能线走一遍，
 * 最后落在「数据在哪、怎么不丢」。设置页可以「再看一遍」。
 */
@Composable
fun OnboardingOverlay(
    visible: Boolean,
    onDone: () -> Unit,
    onOpenGuide: () -> Unit = {},
) {
    val pagerState = rememberPagerState(pageCount = { PAGE_COUNT })
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val page = pagerState.currentPage
    val lastPage = page == PAGE_COUNT - 1

    LaunchedEffect(page) {
        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(220)) + scaleIn(initialScale = 0.98f, animationSpec = Motion.Soft),
        exit = fadeOut(tween(160)),
        modifier = Modifier.fillMaxSize().zIndex(10f),
    ) {
        GlassBackdrop {
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.46f)))
            // 挡住底下的底栏和 FAB：教程期间只许看，不许点
            Box(
                Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { } },
            )
            Column(
                Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(horizontal = 26.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().height(46.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "新手教程",
                        style = MaterialTheme.typography.labelMedium,
                        letterSpacing = 2.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.weight(1f))
                    AnimatedVisibility(visible = !lastPage, enter = fadeIn(), exit = fadeOut()) {
                        SkipPill(onClick = onDone)
                    }
                }

                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier.weight(1f),
                ) { index ->
                    when (index) {
                        0 -> PageIntro()
                        1 -> PageHome()
                        2 -> PageExact()
                        3 -> PageFuzzy()
                        4 -> PageLog()
                        5 -> PageTodo()
                        6 -> PageFocus()
                        7 -> PageStats()
                        else -> PageData()
                    }
                }

                Spacer(Modifier.height(10.dp))
                PageDots(page)
                Spacer(Modifier.height(14.dp))
                MainCta(text = if (lastPage) "开始使用" else "下一步") {
                    if (lastPage) {
                        onDone()
                    } else {
                        scope.launch { pagerState.animateScrollToPage(page + 1) }
                    }
                }
                if (lastPage) {
                    TextButton(
                        onClick = onOpenGuide,
                        modifier = Modifier.fillMaxWidth().height(44.dp),
                    ) {
                        Text(
                            text = "打开功能手册，逐条看",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                } else {
                    Spacer(Modifier.height(44.dp))
                }
                Spacer(Modifier.height(8.dp))
            }
        }
    }
}

private const val PAGE_COUNT = 9

// ---------------------------------------------------------------- 页骨架

@Composable
private fun TutorialPage(
    step: String,
    title: String,
    body: String,
    bullets: List<String>,
    visual: @Composable () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
    ) {
        Box(
            modifier = Modifier.fillMaxWidth().height(278.dp),
            contentAlignment = Alignment.Center,
        ) {
            visual()
        }
        Spacer(Modifier.height(10.dp))
        Text(
            text = step,
            style = MaterialTheme.typography.labelMedium,
            letterSpacing = 2.sp,
            color = MaterialTheme.colorScheme.primary,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(Modifier.height(10.dp))
        Text(
            text = body,
            style = MaterialTheme.typography.bodyMedium,
            lineHeight = 23.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(18.dp))
        bullets.forEach { line ->
            Row(
                modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
                verticalAlignment = Alignment.Top,
            ) {
                Box(
                    modifier = Modifier
                        .padding(top = 6.dp)
                        .size(5.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)),
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    text = line,
                    style = MaterialTheme.typography.bodySmall,
                    lineHeight = 21.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.82f),
                )
            }
        }
        Spacer(Modifier.height(12.dp))
    }
}

// ---------------------------------------------------------------- 1 双轨

@Composable
private fun PageIntro() {
    TutorialPage(
        step = "01 · 两种日程",
        title = "该精确的精确\n不必精确的留点弹性",
        body = "Buffer 把事分成两轨：有明确起止时间的走精确日程，"
            + "只给一个「最早到最晚」窗口的进缓冲池。窗口里哪天做都算数，没有逾期。",
        bullets = listOf(
            "精确日程：几点开始、几点结束，到点提醒一次。",
            "缓冲池：只给窗口和水位，越接近窗口末尾水越高。",
            "两轨共用一套标签和记录，最后都落在「记录」里。",
        ),
    ) {
        Box(contentAlignment = Alignment.Center) {
            LiquidGlassSurface(
                modifier = Modifier.size(228.dp),
                shape = RoundedCornerShape(34.dp),
            ) {}
            Box(
                modifier = Modifier.size(228.dp).clip(RoundedCornerShape(34.dp)),
            ) {
                Canvas(Modifier.fillMaxSize()) {
                    val h = size.height * 0.46f
                    drawRect(
                        brush = Brush.verticalGradient(
                            listOf(
                                Color(0xFFF0B36A).copy(alpha = 0.52f),
                                Color(0xFFE2914C).copy(alpha = 0.80f),
                            ),
                        ),
                        topLeft = Offset(0f, size.height - h),
                        size = androidx.compose.ui.geometry.Size(size.width, h),
                    )
                    drawCircle(
                        color = Color.White.copy(alpha = 0.22f),
                        radius = size.width * 0.62f,
                        center = Offset(size.width * 0.18f, size.height - h),
                    )
                }
                Column(
                    modifier = Modifier.fillMaxSize().padding(22.dp),
                    verticalArrangement = Arrangement.Bottom,
                ) {
                    Text(
                        text = "17",
                        fontSize = 62.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = (-3).sp,
                        color = Color(0xFF2B2B28),
                    )
                    Text(
                        text = "天后到期望日",
                        style = MaterialTheme.typography.labelMedium,
                        color = Color(0xFF4A463F),
                    )
                }
            }
        }
    }
}

// ---------------------------------------------------------------- 2 首页

@Composable
private fun PageHome() {
    TutorialPage(
        step = "02 · 首页",
        title = "一眼看到今天\n点一下日期就展开",
        body = "收起时只有两个计数圆：左边精确日程，右边缓冲池。"
            + "点左上角日期会展开成左右两栏，今天要做的事全在这一屏。",
        bullets = listOf(
            "点日期：收起 / 展开两种首页状态来回切。",
            "右下角「+」：新建精确日程或缓冲事项。",
            "左下角随手记：随手一句话，不用选时间。",
        ),
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                CountBubble("3", "精确日程", MaterialTheme.colorScheme.primary)
                CountBubble("5", "缓冲池", Color(0xFFE2914C))
            }
            Spacer(Modifier.height(18.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MiniColumn("已完成", "1", Modifier.height(96.dp))
                MiniColumn("缓冲池", "3", Modifier.height(96.dp))
            }
        }
    }
}

@Composable
private fun CountBubble(value: String, label: String, tint: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier = Modifier.size(84.dp).clip(CircleShape)
                .background(tint.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = value,
                fontSize = 34.sp,
                fontWeight = FontWeight.Bold,
                color = tint,
            )
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun MiniColumn(title: String, count: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.width(116.dp).clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.28f))
            .padding(10.dp),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = count,
            fontSize = 22.sp,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(Modifier.height(6.dp))
        Box(
            Modifier.fillMaxWidth().height(5.dp).clip(CircleShape)
                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)),
        )
    }
}

// ---------------------------------------------------------------- 3 精确日程

@Composable
private fun PageExact() {
    TutorialPage(
        step = "03 · 精确日程",
        title = "有确定时间的事\n交给精确日程",
        body = "设好开始和结束，到点提醒一次；还能设重复，每天 / 每周都行。"
            + "通知栏里直接点完成，不用先打开 App。",
        bullets = listOf(
            "新建：首页右下角「+」→ 精确日程。",
            "重复：每天、工作日、每周都可以设。",
            "完成：点开卡片按「标记完成」，记录会自动写上原始日程时间。",
        ),
    ) {
        LiquidGlassSurface(
            modifier = Modifier.width(300.dp),
            shape = RoundedCornerShape(26.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(18.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.width(74.dp)) {
                    Text(
                        text = "09:00",
                        fontSize = 22.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = "10:00 结束",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Box(
                    Modifier.width(2.dp).height(44.dp).clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)),
                )
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = "准备组会",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = "工作 · 每天重复",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Icon(
                    Icons.Rounded.NotificationsActive,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

// ---------------------------------------------------------------- 4 缓冲池

@Composable
private fun PageFuzzy() {
    var filled by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { filled = true }
    val level by animateFloatAsState(
        targetValue = if (filled) 0.64f else 0.08f,
        animationSpec = tween(1200, easing = FastOutSlowInEasing),
        label = "fuzzyLevel",
    )
    TutorialPage(
        step = "04 · 缓冲池",
        title = "不确定哪天做\n就只给一个窗口",
        body = "「大概一个月做一次」就够了。窗口的最晚日过了，它只是变灰、说一句「该做了」，"
            + "不会标红，也不会算你逾期。",
        bullets = listOf(
            "水位越接近窗口末尾越高，卡片颜色跟着水位走。",
            "拖动只改水位，不改天数；天数只由三个日期决定。",
            "点卡片看详情，长按可以直接开始一次专注。",
        ),
    ) {
        Box(
            modifier = Modifier.width(228.dp).height(170.dp)
                .clip(RoundedCornerShape(28.dp))
                .background(Color(0xFFF4EFE4)),
        ) {
            Column(Modifier.fillMaxSize().padding(18.dp)) {
                Text(
                    text = "准备临床组会",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Medium,
                    color = Color(0xFF2B2B28),
                    modifier = Modifier.align(Alignment.CenterHorizontally),
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "窗口还剩 1 天",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFF6B6459),
                    modifier = Modifier.align(Alignment.CenterHorizontally),
                )
            }
            Canvas(Modifier.fillMaxSize()) {
                val h = size.height * level
                drawRect(
                    brush = Brush.verticalGradient(
                        listOf(
                            Color(0xFFF3C07A).copy(alpha = 0.78f),
                            Color(0xFFE2914C).copy(alpha = 0.92f),
                        ),
                    ),
                    topLeft = Offset(0f, size.height - h),
                    size = androidx.compose.ui.geometry.Size(size.width, h),
                )
                drawCircle(
                    color = Color.White.copy(alpha = 0.20f),
                    radius = size.width * 0.55f,
                    center = Offset(size.width * 0.16f, size.height - h),
                )
            }
        }
    }
}

// ---------------------------------------------------------------- 5 记录

@Composable
private fun PageLog() {
    TutorialPage(
        step = "05 · 记录",
        title = "做完不用再写一遍\n它会自己记一笔",
        body = "完成日程或缓冲事项时会写一条活动记录，分类跟着原事项走；"
            + "在记录里点开任何一条，可以补备注、改分类、改时长。",
        bullets = listOf(
            "记录的时间是事项原本的时间，不是点完成的那一刻。",
            "周历里点某一天，可以给当天每条记录补一句备注。",
            "设置里的「整理记录」能合并历史重复、补齐缺失的分类。",
        ),
    ) {
        LiquidGlassSurface(Modifier.width(300.dp), shape = RoundedCornerShape(24.dp)) {
            Column(Modifier.padding(16.dp)) {
                LogRow("准备组会", "45 分钟", Color(0xFF3E8E7E))
                Spacer(Modifier.height(12.dp))
                LogRow("跑步", "30 分钟", Color(0xFF7C9BE8))
                Spacer(Modifier.height(12.dp))
                LogRow("读书", "20 分钟", Color(0xFFD9A98F))
            }
        }
    }
}

@Composable
private fun LogRow(title: String, duration: String, tint: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(tint))
        Spacer(Modifier.width(10.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = duration,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

// ---------------------------------------------------------------- 6 随手记

@Composable
private fun PageTodo() {
    TutorialPage(
        step = "06 · 随手记",
        title = "来得及记一句\n就成功一半",
        body = "首页左下角随手记，不选时间、不选分类，先写下来。"
            + "输入框会浮到日程上面，背景糊一层，不挤占下面的布局。",
        bullets = listOf(
            "优先级：重要 / 普通 / 随手，长按可以调。",
            "勾掉就是完成，不会进活动记录，也不打扰统计。",
            "多于一条时在浮层里直接翻着看，不用滚到底。",
        ),
    ) {
        LiquidGlassSurface(Modifier.width(300.dp), shape = RoundedCornerShape(24.dp)) {
            Column(Modifier.padding(16.dp)) {
                TodoRow("把冰箱里的牛奶喝掉", checked = false, priority = Color(0xFFE2914C))
                Spacer(Modifier.height(12.dp))
                TodoRow("回邮件", checked = true, priority = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.height(12.dp))
                TodoRow("买洗衣液", checked = false, priority = MaterialTheme.colorScheme.primary)
            }
        }
    }
}

@Composable
private fun TodoRow(text: String, checked: Boolean, priority: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier.size(19.dp).clip(CircleShape)
                .background(
                    if (checked) priority.copy(alpha = 0.85f)
                    else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f),
                ),
            contentAlignment = Alignment.Center,
        ) {
            if (checked) {
                Icon(
                    Icons.Rounded.Check,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(13.dp),
                )
            }
        }
        Spacer(Modifier.width(10.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = if (checked) 0.45f else 1f),
            modifier = Modifier.weight(1f),
        )
        Box(Modifier.size(5.dp).clip(CircleShape).background(priority))
    }
}

// ---------------------------------------------------------------- 7 专注

@Composable
private fun PageFocus() {
    val ring by animateFloatAsState(
        targetValue = 0.68f,
        animationSpec = tween(1400, easing = FastOutSlowInEasing),
        label = "ring",
    )
    TutorialPage(
        step = "07 · 专注",
        title = "要一段安静时间\n就开一次专注",
        body = "长按首页的精确日程，直接开始 25 分钟专注；也可以从底栏计时图标进入。"
            + "专注结束会写成一条记录，分类跟着所绑定的日程。",
        bullets = listOf(
            "全屏专注层：只留一个环形计时和这一轮要做的事。",
            "时长、短休息、长休息、提示音都可以在设置里改。",
            "中途退出会记成一次中断，不会假装完成。",
        ),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Canvas(Modifier.size(196.dp)) {
                val stroke = 10.dp.toPx()
                drawArc(
                    color = Color.White.copy(alpha = 0.16f),
                    startAngle = -90f,
                    sweepAngle = 360f,
                    useCenter = false,
                    style = Stroke(width = stroke, cap = StrokeCap.Round),
                )
                drawArc(
                    color = Color(0xFFE2914C),
                    startAngle = -90f,
                    sweepAngle = 360f * ring,
                    useCenter = false,
                    style = Stroke(width = stroke, cap = StrokeCap.Round),
                )
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = "24:59",
                    fontSize = 40.sp,
                    fontWeight = FontWeight.Light,
                    letterSpacing = 1.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "准备组会",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

// ---------------------------------------------------------------- 8 统计

@Composable
private fun PageStats() {
    TutorialPage(
        step = "08 · 统计",
        title = "每周翻一次\n知道时间去了哪",
        body = "统计页右上角切换三种视图：数字概览、每天的手机使用小票、"
            + "以及一张按小时排的周历。",
        bullets = listOf(
            "生活小票要授权使用情况权限；点任意应用可以只藏今天或永久隐藏。",
            "周历铺满一屏，左右箭头切周，点日期跳周，点某天看当天详情。",
            "当天详情里点一条记录，可以直接写一句备注。",
        ),
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatsPill("统计", selected = false)
                StatsPill("生活小票", selected = true)
                StatsPill("周历", selected = false)
            }
            Spacer(Modifier.height(18.dp))
            Row(
                modifier = Modifier.height(96.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.Bottom,
            ) {
                listOf(0.45f, 0.72f, 0.30f, 0.88f, 0.55f, 0.66f, 0.38f).forEach { h ->
                    Box(
                        Modifier.width(20.dp).height((96 * h).dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                    )
                }
            }
        }
    }
}

@Composable
private fun StatsPill(text: String, selected: Boolean) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(16.dp))
            .background(
                if (selected) MaterialTheme.colorScheme.onSurface
                else Color.White.copy(alpha = 0.14f),
            )
            .padding(horizontal = 14.dp, vertical = 7.dp),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = if (selected) MaterialTheme.colorScheme.surface
            else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

// ---------------------------------------------------------------- 9 数据

@Composable
private fun PageData() {
    TutorialPage(
        step = "09 · 数据",
        title = "东西都在你手机上\n记得偶尔备份",
        body = "没有账号、没有服务器。设置页可以把全部数据导出成一个 JSON，"
            + "换手机、重装、装回旧版本，都靠它恢复。",
        bullets = listOf(
            "备份文件自己保管，别只留在将要清空的手机里。",
            "覆盖安装不会清数据，版本号只增不减。",
            "设置里还有功能手册、隐私说明和「再看一遍教程」。",
        ),
    ) {
        LiquidGlassSurface(Modifier.width(300.dp), shape = RoundedCornerShape(24.dp)) {
            Column(Modifier.padding(16.dp)) {
                DataRow(Icons.Rounded.FileDownload, "导出备份", "buffer-2026-12-03.json")
                Spacer(Modifier.height(14.dp))
                DataRow(Icons.Rounded.CalendarMonth, "从备份恢复", "覆盖当前数据")
                Spacer(Modifier.height(14.dp))
                DataRow(Icons.Rounded.Notifications, "检查更新", "有新版本会提示")
            }
        }
    }
}

@Composable
private fun DataRow(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, sub: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.size(32.dp).clip(CircleShape)
                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(17.dp),
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = sub,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

// ---------------------------------------------------------------- 通用件

@Composable
private fun PageDots(page: Int) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        repeat(PAGE_COUNT) { index ->
            val active = index == page
            val dotWidth by animateFloatAsState(
                targetValue = if (active) 18f else 6f,
                animationSpec = Motion.Soft,
                label = "dot$index",
            )
            Box(
                modifier = Modifier
                    .padding(horizontal = 3.dp)
                    .width(dotWidth.dp)
                    .height(6.dp)
                    .clip(CircleShape)
                    .background(
                        if (active) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.18f),
                    ),
            )
        }
    }
}

@Composable
private fun SkipPill(onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(16.dp))
            .tapScale(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 7.dp),
    ) {
        Text(
            text = "跳过",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun MainCta(text: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp)
            .clip(RoundedCornerShape(26.dp))
            .background(MaterialTheme.colorScheme.onSurface)
            .tapScale(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.surface,
            textAlign = TextAlign.Center,
        )
    }
}
