package com.buffer.timemanager.ui.screens

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.buffer.timemanager.data.PomodoroStats
import com.buffer.timemanager.data.entity.PomodoroSession
import com.buffer.timemanager.domain.PomodoroPhase
import com.buffer.timemanager.domain.PomodoroPlan
import com.buffer.timemanager.domain.hhmm
import com.buffer.timemanager.domain.toLocalDate
import com.buffer.timemanager.ui.PomodoroTimerState
import com.buffer.timemanager.ui.components.ConfirmDialog
import com.buffer.timemanager.ui.components.EmptyMark
import com.buffer.timemanager.ui.components.InsetDivider
import com.buffer.timemanager.ui.components.InsetGroup
import com.buffer.timemanager.ui.components.InsetRow
import com.buffer.timemanager.ui.components.PillButton
import com.buffer.timemanager.ui.components.PrimaryPillButton
import com.buffer.timemanager.ui.components.SecondaryPillButton
import com.buffer.timemanager.ui.sheets.DialogTextButton
import com.buffer.timemanager.ui.theme.LiquidGlassSurface
import com.buffer.timemanager.ui.theme.Spacing
import java.time.LocalDate
import java.util.Locale
import kotlin.math.roundToInt

/** 时长预设：只影响「还没开始」的那一次专注。 */
private val PRESET_MINUTES = listOf(15, 20, 25, 30, 45, 60)

private fun mmss(seconds: Int): String {
    val safe = seconds.coerceAtLeast(0)
    return String.format(Locale.US, "%02d:%02d", safe / 60, safe % 60)
}

/**
 * 专注页：一个圆环 + 三个动作 + 今日战绩 + 最近记录。
 *
 * 只管画，不管计时：所有状态都从 [timer] 来，[onStart] 等回调交给
 * [com.buffer.timemanager.ui.PomodoroViewModel] —— 这样从「今天」长按日程跳过来时，
 * 看到的是同一个计时器。
 */
@Composable
fun PomodoroScreen(
    today: LocalDate,
    plan: PomodoroPlan,
    timer: PomodoroTimerState,
    stats: PomodoroStats,
    sessions: List<PomodoroSession>,
    onStart: (Int) -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onStop: () -> Unit,
    onReset: () -> Unit,
    onMinutesChange: (Int) -> Unit,
    focusLabel: String? = null,
    onOpenHabits: () -> Unit = {},
) {
    val colorScheme = MaterialTheme.colorScheme
    var showResetConfirm by remember { mutableStateOf(false) }
    val todaySessions = remember(sessions, today) {
        sessions.filter { it.startTime.toLocalDate() == today }
    }
    val completedToday = todaySessions.count { it.completed }
    val startRate = if (todaySessions.isEmpty()) 0f else completedToday.toFloat() / todaySessions.size
    val dayText = remember(today) { "${today.monthValue} 月 ${today.dayOfMonth} 日" }

    // 只在真正跑着的时候呼吸；暂停/空闲时圆环静止，避免「看起来还在走」
    val transition = rememberInfiniteTransition(label = "pomodoroBreath")
    val breath by transition.animateFloat(
        initialValue = 1f,
        targetValue = 1.02f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2000, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "pomodoroBreathScale",
    )
    val circleScale = if (timer.running) breath else 1f

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 14.dp),
    ) {
        Spacer(Modifier.height(Spacing.m))
        DeepenHeader(
            focus = true,
            subtitle = "把时间沉进去",
            onToggle = onOpenHabits,
        )
        Spacer(Modifier.height(10.dp))

        if (focusLabel != null) {
            Text(
                text = "正在专注：$focusLabel",
                style = MaterialTheme.typography.titleSmall,
                color = colorScheme.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(10.dp))
        }

        // ---------------- 圆环 ----------------
        Box(
            modifier = Modifier
                .align(Alignment.CenterHorizontally)
                .size(280.dp)
                .graphicsLayer {
                    scaleX = circleScale
                    scaleY = circleScale
                },
            contentAlignment = Alignment.Center,
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val stroke = 12.dp.toPx()
                val half = stroke / 2f
                val arcSize = Size(size.width - stroke, size.height - stroke)
                val topLeft = Offset(half, half)
                drawArc(
                    color = colorScheme.outline.copy(alpha = 0.18f),
                    startAngle = -90f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = stroke, cap = StrokeCap.Round),
                )
                if (timer.progress > 0f) {
                    drawArc(
                        color = colorScheme.primary,
                        startAngle = -90f,
                        sweepAngle = 360f * timer.progress,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = stroke, cap = StrokeCap.Round),
                    )
                }
            }

            LiquidGlassSurface(
                modifier = Modifier.size(240.dp),
                shape = CircleShape,
                tintAlpha = 0.30f,
                elevation = 18.dp,
                glow = colorScheme.primary,
            ) {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text(
                        text = mmss(timer.remainingSeconds),
                        fontSize = 56.sp,
                        fontWeight = FontWeight.Light,
                        letterSpacing = 1.sp,
                        color = colorScheme.onSurface,
                        maxLines = 1,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = timer.phase.label,
                        style = MaterialTheme.typography.bodySmall,
                        color = colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                    )
                }
            }
        }

        Spacer(Modifier.height(Spacing.l))

        // ---------------- 控制：三种层级只用这一套语言 ----------------
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(Spacing.m),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val mainText = when {
                timer.running -> "暂停"
                timer.paused -> "继续"
                else -> "开始专注"
            }
            PrimaryPillButton(
                text = mainText,
                modifier = Modifier.weight(1f),
                onClick = {
                    when {
                        timer.running -> onPause()
                        timer.paused -> onResume()
                        else -> onStart(timer.totalSeconds / 60)
                    }
                },
            )
            SecondaryPillButton(
                text = "结束",
                modifier = Modifier.width(120.dp),
                enabled = timer.started,
                onClick = onStop,
            )
            DialogTextButton(
                text = "重置",
                color = colorScheme.error.copy(alpha = 0.9f),
                onClick = { showResetConfirm = true },
            )
        }

        if (showResetConfirm) {
            ConfirmDialog(
                title = "重置这一轮？",
                text = "这一轮的计时不会计入记录",
                confirmLabel = "重置",
                destructive = true,
                onConfirm = {
                    showResetConfirm = false
                    onReset()
                },
                onDismiss = { showResetConfirm = false },
            )
        }

        Spacer(Modifier.height(Spacing.m))

        // ---------------- 时长预设 ----------------
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            PRESET_MINUTES.forEach { minutes ->
                val selected = !timer.started && timer.totalSeconds / 60 == minutes
                PillButton(
                    text = "$minutes 分",
                    onClick = { onMinutesChange(minutes) },
                    selected = selected,
                    enabled = !timer.started,
                )
            }
        }

        Spacer(Modifier.height(20.dp))

        // ---------------- 今日战绩 ----------------
        Text(
            text = "今日 · $dayText",
            style = MaterialTheme.typography.titleSmall,
            color = colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
        )
        Spacer(Modifier.height(8.dp))
        InsetGroup(modifier = Modifier.fillMaxWidth()) {
            StatRow(label = "番茄数", value = "${stats.count}")
            InsetDivider()
            StatRow(label = "专注分钟", value = "${stats.minutes} 分钟")
            InsetDivider()
            StatRow(
                label = "完成率",
                value = if (todaySessions.isEmpty()) "—" else "${(startRate * 100).roundToInt()}%",
            )
        }

        Spacer(Modifier.height(20.dp))

        // ---------------- 最近记录 ----------------
        Text(
            text = "最近记录",
            style = MaterialTheme.typography.titleSmall,
            color = colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
        )
        Spacer(Modifier.height(8.dp))
        InsetGroup(modifier = Modifier.fillMaxWidth()) {
            val recent = sessions.take(6)
            if (recent.isEmpty()) {
                EmptyMark(Icons.Rounded.Timer, widthFraction = 0.45f)
            } else {
                recent.forEachIndexed { index, session ->
                    if (index > 0) InsetDivider()
                    SessionRow(session)
                }
            }
        }

        Spacer(Modifier.height(28.dp))
        // 底栏是悬浮的，留一段安全距离，最后一行不被盖住
        Spacer(Modifier.height(72.dp))
    }
}

@Composable
private fun StatRow(label: String, value: String) {
    val colorScheme = MaterialTheme.colorScheme
    InsetRow {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = colorScheme.onSurface,
        )
        Spacer(Modifier.weight(1f))
        Text(
            text = value,
            style = MaterialTheme.typography.titleSmall,
            color = colorScheme.primary,
        )
    }
}

@Composable
private fun SessionRow(session: PomodoroSession) {
    val colorScheme = MaterialTheme.colorScheme
    val phaseLabel = runCatching { PomodoroPhase.valueOf(session.phase).label }
        .getOrDefault(session.phase)
    val minutes = session.actualDuration ?: session.plannedDuration
    val status = when {
        session.completed -> "完成"
        session.interruptedAt != null -> "中断"
        else -> "进行中"
    }
    val statusColor = when {
        session.completed -> colorScheme.primary
        session.interruptedAt != null -> colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
        else -> colorScheme.secondary
    }
    InsetRow {
        Text(
            text = session.startTime.hhmm(),
            style = MaterialTheme.typography.labelLarge,
            color = colorScheme.onSurface,
        )
        Spacer(Modifier.width(12.dp))
        Text(
            text = phaseLabel,
            style = MaterialTheme.typography.bodyMedium,
            color = colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.weight(1f))
        Text(
            text = "$minutes 分钟",
            style = MaterialTheme.typography.bodySmall,
            color = colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
        )
        Spacer(Modifier.width(10.dp))
        Text(
            text = status,
            style = MaterialTheme.typography.labelSmall,
            color = statusColor,
        )
    }
}
