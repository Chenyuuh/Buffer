package com.buffer.timemanager.domain

import com.buffer.timemanager.data.ExactEvent
import com.buffer.timemanager.data.FuzzyEvent
import com.buffer.timemanager.data.FuzzyStatus
import java.time.DayOfWeek
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

/**
 * 时间读数的唯一出口。
 *
 * 之所以集中在这里：Kotlin 里 Long(毫秒)、Long(epochDay)、LocalDate 三种表示
 * 到处混用，分散写 format 一定会出现「有的地方显示 2026-11-20、有的地方显示 11/20」。
 */
object Clock {
    val zone: ZoneId get() = ZoneId.systemDefault()

    fun today(): LocalDate = LocalDate.now(zone)

    fun nowMillis(): Long = System.currentTimeMillis()

    fun nowDateTime(): LocalDateTime = LocalDateTime.now(zone)
}

private val MD = DateTimeFormatter.ofPattern("M/d")
private val MONTH_DAY = DateTimeFormatter.ofPattern("M月d日")
private val HM = DateTimeFormatter.ofPattern("HH:mm")
private val FULL = DateTimeFormatter.ofPattern("yyyy年M月d日")
private val WEEKDAY = DateTimeFormatter.ofPattern("EEE")

// ---------------------------------------------------------------- 日期 ↔ 毫秒

fun LocalDate.startMillis(): Long = atStartOfDay(Clock.zone).toInstant().toEpochMilli()

/** 当天最后一毫秒；配合 `BETWEEN` 查询时两端都是闭区间，不会漏午夜整点。 */
fun LocalDate.endMillis(): Long =
    plusDays(1).atStartOfDay(Clock.zone).toInstant().toEpochMilli() - 1

fun Long.toLocalDate(): LocalDate = Instant.ofEpochMilli(this).atZone(Clock.zone).toLocalDate()

fun Long.toLocalDateTime(): LocalDateTime =
    LocalDateTime.ofInstant(Instant.ofEpochMilli(this), Clock.zone)

fun LocalDate.atClock(hour: Int, minute: Int): Long =
    atTime(LocalTime.of(hour, minute)).atZone(Clock.zone).toInstant().toEpochMilli()

/** epochDay(存库用) → LocalDate */
fun Long.toEpochDate(): LocalDate = LocalDate.ofEpochDay(this)

fun LocalDate.toEpochDayLong(): Long = toEpochDay()

fun Instant.toLocalDateHere(): LocalDate = atZone(Clock.zone).toLocalDate()

// ---------------------------------------------------------------- 显示文本

/** "11/20" */
fun LocalDate.md(): String = format(MD)

/** "11月20日" */
fun LocalDate.monthDay(): String = format(MONTH_DAY)

/** "2026年11月20日" */
fun LocalDate.fullDate(): String = format(FULL)

/** "周五" */
fun LocalDate.weekday(): String = format(WEEKDAY)

/** "11月20日 周五" */
fun LocalDate.monthDayWeekday(): String = "${format(MONTH_DAY)} ${format(WEEKDAY)}"

/** 相对今天：今天 / 明天 / 昨天 / 11月20日 */
fun LocalDate.shortText(today: LocalDate): String = when (this) {
    today -> "今天"
    today.plusDays(1) -> "明天"
    today.minusDays(1) -> "昨天"
    else -> if (year == today.year) monthDay() else fullDate()
}

/** 时间戳 → "11/20" */
fun Long.mdText(): String = toLocalDate().md()

/** 时间戳 → "11:30" */
fun Long.hhmm(): String = toLocalDateTime().format(HM)

/** 时间戳 → "11月20日 周五" */
fun Long.monthDayText(): String = toLocalDate().monthDayWeekday()

/** 时间戳 → 相对今天的短文本 */
fun Long.shortText(today: LocalDate = Clock.today()): String =
    toLocalDate().shortText(today)

/** epochDay → "11/20" */
fun Long.epochDayMd(): String = toEpochDate().md()

/** epochDay → "11月20日" */
fun Long.epochDayMonthDay(): String = toEpochDate().monthDay()

/** 剩余天数 → "今天截止" / "还剩 6 天" / "已过 2 天" */
fun Long.daysLeftText(): String = when {
    this > 1 -> "还剩 $this 天"
    this == 1L -> "还剩 1 天"
    this == 0L -> "今天截止"
    this == -1L -> "已过 1 天"
    else -> "已过 ${-this} 天"
}

fun Long.daysToStartText(): String = when {
    this <= 0 -> "已开始"
    this == 1L -> "明天开始"
    else -> "$this 天后开始"
}

/** 时长：<60 分钟显示 "45 分钟"，否则 "1 小时 30 分" */
fun durationTextOf(minutes: Long): String {
    if (minutes <= 0) return "未设时长"
    if (minutes < 60) return "$minutes 分钟"
    val h = minutes / 60
    val m = minutes % 60
    return if (m == 0L) "$h 小时" else "$h 小时 $m 分"
}

fun ExactEvent.durationText(): String =
    durationTextOf(Duration.ofMillis((endAt - startAt).coerceAtLeast(0L)).toMinutes())

/** 一天里的问候语，按小时切换，不用“亲爱的用户”这种腔调。 */
fun greeting(hour: Int): String = when (hour) {
    in 5..10 -> "早上好"
    in 11..13 -> "中午好"
    in 14..17 -> "下午好"
    in 18..22 -> "晚上好"
    else -> "夜深了"
}

// ---------------------------------------------------------------- 紧迫度

enum class UrgencyStage(val hint: String) {
    NOT_STARTED("还没开始"),
    CALM("时间还早"),
    CONSIDER("可以开始做了"),
    SOON("这几天该做了"),
    URGENT("再拖就过窗口了"),
    OVERDUE("窗口已经过了")
}

/**
 * 模糊日程的紧迫度。
 *
 * [progress] 是「窗口内已流逝的时间比例」，也就是卡片里的水位高度。
 * 唯一的真相来源，UI 和通知都从这里取数，避免两处算法漂移。
 */
data class Urgency(
    val progress: Float,
    val stage: UrgencyStage,
    val daysLeft: Long,
    val daysToStart: Long,
    val totalDays: Long
) {
    val inWindow: Boolean get() = daysToStart <= 0 && daysLeft >= 0
}

fun urgencyOf(event: FuzzyEvent, today: LocalDate = Clock.today()): Urgency {
    val todayDay = today.toEpochDay()
    val earliest = event.earliestEpochDay
    val latest = event.latestEpochDay
    val totalDays = (latest - earliest).coerceAtLeast(0L)
    val daysToStart = earliest - todayDay
    val daysLeft = latest - todayDay

    if (daysToStart > 0) {
        return Urgency(
            progress = 0f,
            stage = UrgencyStage.NOT_STARTED,
            daysLeft = daysLeft,
            daysToStart = daysToStart,
            totalDays = totalDays
        )
    }

    val progress = if (totalDays <= 0L) {
        1f
    } else {
        ((todayDay - earliest).toFloat() / totalDays.toFloat()).coerceIn(0f, 1f)
    }

    val stage = when {
        daysLeft < 0 -> UrgencyStage.OVERDUE
        progress < 0.30f -> UrgencyStage.CALM
        progress < 0.60f -> UrgencyStage.CONSIDER
        progress < 0.85f -> UrgencyStage.SOON
        else -> UrgencyStage.URGENT
    }

    return Urgency(
        progress = progress,
        stage = stage,
        daysLeft = daysLeft,
        daysToStart = daysToStart,
        totalDays = totalDays
    )
}

/** 按进度分档（不含 OVERDUE；窗口是否过期看日期）。 */
fun stageFor(progress: Float): UrgencyStage = when {
    progress < 0.30f -> UrgencyStage.CALM
    progress < 0.60f -> UrgencyStage.CONSIDER
    progress < 0.85f -> UrgencyStage.SOON
    else -> UrgencyStage.URGENT
}

/**
 * 有效紧迫度：手动旋钮优先，null 时回落到时间计算。
 *
 * 这是「水位 = 独立紧迫度」的唯一入口——拖动只写 manualProgress，
 * earliest/latest 一分不动；通知仍用 [urgencyOf]（按日期分档），避免手动值打乱提醒节奏。
 */
fun effectiveProgress(event: FuzzyEvent, today: LocalDate = Clock.today()): Float =
    event.manualProgress?.coerceIn(0f, 1f) ?: urgencyOf(event, today).progress

/**
 * 供 UI 渲染用的版本：手动值重算 stage，其余字段（天数、是否过窗口）仍来自时间。
 *
 * 手动值对所有事项一律生效，包括已过窗口的——旋钮必须「拖得动」；
 * 日期事实仍通过 `daysLeft` 传达（卡片照旧显示「N 天前」）。
 */
fun effectiveUrgency(event: FuzzyEvent, today: LocalDate = Clock.today()): Urgency {
    val base = urgencyOf(event, today)
    val manual = event.manualProgress ?: return base
    val p = manual.coerceIn(0f, 1f)
    return base.copy(progress = p, stage = stageFor(p))
}

/** 还剩几天到最早日（负数表示窗口已开）。 */
fun daysUntilStart(event: FuzzyEvent, today: LocalDate = Clock.today()): Long =
    event.earliestEpochDay - today.toEpochDay()

/** 「提前这么多天就完成了」——统计页用，反映模糊日程真正的价值。 */
fun earlyDaysOf(event: FuzzyEvent): Long? {
    val completed = event.completedAt ?: return null
    val doneDay = Instant.ofEpochMilli(completed).atZone(Clock.zone).toLocalDate().toEpochDay()
    return event.latestEpochDay - doneDay
}

fun FuzzyEvent.isActive(): Boolean = status == FuzzyStatus.ACTIVE

/** 精确日程是否落在某天（跨天事件会同时出现在两天）。 */
fun ExactEvent.overlapsDay(day: LocalDate): Boolean {
    val dayStart = day.startMillis()
    val dayEnd = day.endMillis()
    return startAt <= dayEnd && endAt >= dayStart
}

/** 两个时间段是否冲突（用于新建日程时的温柔提示）。 */
fun ExactEvent.conflictsWith(otherStart: Long, otherEnd: Long, otherId: Long): Boolean =
    id != otherId && startAt < otherEnd && endAt > otherStart

fun weekDays(start: LocalDate, mondayFirst: Boolean): List<LocalDate> {
    val offset = if (mondayFirst) {
        (start.dayOfWeek.value - DayOfWeek.MONDAY.value + 7) % 7
    } else {
        start.dayOfWeek.value % 7
    }
    val first = start.minusDays(offset.toLong())
    return (0 until 7).map { first.plusDays(it.toLong()) }
}

fun LocalDate.daysBetweenTo(other: LocalDate): Long = ChronoUnit.DAYS.between(this, other)
