package com.buffer.timemanager.domain

import java.time.LocalDate
import java.time.LocalDateTime

/**
 * 「说一句话，拆成几件事」。
 *
 * 只做一件事：把中文口语句子里的日期、钟点认出来，剩下的部分当标题。
 * 认不出钟点、但认得出日子的，落成缓冲事项——这正是缓冲池存在的意义：
 * 不必为了「周日订蛋糕」硬编一个 09:00。
 *
 * 这是一套规则，不是模型：宁可漏认，也不要猜错。
 */
object QuickAddParser {

    /** 一条待创建的草稿。`startMinute == null` 表示缓冲事项（只有窗口，没有钟点）。 */
    data class Draft(
        val title: String,
        val date: LocalDate,
        val startMinute: Int? = null,
        val endMinute: Int? = null,
    ) {
        val isExact: Boolean get() = startMinute != null

        fun startAt(): LocalDateTime? = startMinute?.let { date.atTime(it / 60, it % 60) }
    }

    private val weekdays = mapOf(
        "一" to 1, "二" to 2, "三" to 3, "四" to 4,
        "五" to 5, "六" to 6, "日" to 7, "天" to 7,
    )

    private val periodBase = mapOf(
        "凌晨" to 0, "早上" to 0, "早晨" to 0, "上午" to 0,
        "中午" to 12, "下午" to 12, "傍晚" to 12,
        "晚上" to 12, "夜里" to 12, "晚" to 12,
    )

    private val dateTomorrow = Regex("""(明天|明日|大后天|后天|今天|今日)""")
    private val dateWeekday = Regex("""(下周末|这周末|本周末|下周|下星期|下礼拜|(?:周|星期|礼拜)([一二三四五六日天]))""")
    private val dateMonthDay = Regex("""(\d{1,2})\s*月\s*(\d{1,2})\s*[日号]""")
    private val dateDayOnly = Regex("""(\d{1,2})\s*号""")
    private val timeColon = Regex("""(\d{1,2})\s*[:：]\s*(\d{2})""")
    private val timeChinese = Regex(
        """(凌晨|早上|早晨|上午|中午|下午|傍晚|晚上|夜里|晚)?\s*(\d{1,2})\s*[点时]\s*(半|一刻|三刻|\d{1,2}\s*分)?"""
    )
    private val timeRangeTail = Regex(
        """(?:到|至|—|-|~|–)\s*(凌晨|早上|早晨|上午|中午|下午|傍晚|晚上|夜里|晚)?\s*(\d{1,2})\s*(?:[点时:：]\s*(\d{1,2})?\s*(?:分)?)?"""
    )

    fun parse(input: String, today: LocalDate): List<Draft> {
        val clauses = input
            .split('，', ',', '、', '；', ';', '。', '\n', '\r')
            .map { it.trim() }
            .filter { it.length >= 2 }

        var carriedDate: LocalDate? = null
        val drafts = mutableListOf<Draft>()

        clauses.forEach { clause ->
            var text = clause
            var matchedAny = false

            // 1) 日期 ------------------------------------------------------------------
            var date: LocalDate? = null
            val day = dateTomorrow.find(text)?.value
            when (day) {
                "今天", "今日" -> date = today
                "明天", "明日" -> date = today.plusDays(1)
                "后天" -> date = today.plusDays(2)
                "大后天" -> date = today.plusDays(3)
            }
            if (day != null) {
                text = text.removeRange(0, 0).replace(day, " ")
                matchedAny = true
            }

            if (date == null) {
                val weekdayMatch = dateWeekday.find(text)
                if (weekdayMatch != null) {
                    val token = weekdayMatch.value
                    val target = when {
                        token.endsWith("周末") -> 6 // 周六
                        weekdayMatch.groupValues[2].isNotEmpty() -> weekdays[weekdayMatch.groupValues[2]] ?: 1
                        else -> 1
                    }
                    date = when {
                        token.startsWith("下周") || token.startsWith("下星期") || token.startsWith("下礼拜") ->
                            nextWeek(today, target)
                        else -> upcomingWeekday(today, target)
                    }
                    text = text.replace(token, " ")
                    matchedAny = true
                }
            }

            if (date == null) {
                val monthDay = dateMonthDay.find(text)
                if (monthDay != null) {
                    val month = monthDay.groupValues[1].toIntOrNull()
                    val dayOfMonth = monthDay.groupValues[2].toIntOrNull()
                    if (month != null && dayOfMonth != null && month in 1..12 && dayOfMonth in 1..31) {
                        runCatching { LocalDate.of(today.year, month, dayOfMonth) }.getOrNull()?.let { candidate ->
                            date = if (candidate.isBefore(today.minusDays(30))) candidate.plusYears(1) else candidate
                        }
                        text = text.replace(monthDay.value, " ")
                        matchedAny = true
                    }
                }
            }

            if (date == null) {
                val dayOnly = dateDayOnly.find(text)
                if (dayOnly != null) {
                    val dayOfMonth = dayOnly.groupValues[1].toIntOrNull()
                    if (dayOfMonth != null && dayOfMonth in 1..31) {
                        val base = today.withDayOfMonth(1)
                        var candidate = runCatching { base.withDayOfMonth(dayOfMonth) }.getOrNull()
                        if (candidate != null && candidate.isBefore(today)) {
                            candidate = runCatching { base.plusMonths(1).withDayOfMonth(dayOfMonth) }.getOrNull()
                        }
                        date = candidate
                        text = text.replace(dayOnly.value, " ")
                        matchedAny = true
                    }
                }
            }

            // 日期顺延：第二句起省略日期时沿用上一句
            val effectiveDate = date ?: carriedDate ?: today
            if (date != null) carriedDate = date

            // 2) 钟点 ------------------------------------------------------------------
            var startMinute: Int? = null
            var endMinute: Int? = null

            val colon = timeColon.find(text)
            if (colon != null) {
                val hour = colon.groupValues[1].toIntOrNull()
                val minute = colon.groupValues[2].toIntOrNull()
                if (hour != null && hour in 0..23 && minute != null && minute in 0..59) {
                    startMinute = hour * 60 + minute
                    text = text.replace(colon.value, " ")
                    matchedAny = true
                }
            }

            if (startMinute == null) {
                val chinese = timeChinese.find(text)
                if (chinese != null) {
                    val period = chinese.groupValues[1]
                    val hourRaw = chinese.groupValues[2].toIntOrNull()
                    if (hourRaw != null && hourRaw in 0..24) {
                        val hour = to24Hour(hourRaw, period)
                        val tail = chinese.groupValues[3]
                        val minute = when {
                            tail == "半" -> 30
                            tail == "一刻" -> 15
                            tail == "三刻" -> 45
                            tail.endsWith("分") -> tail.removeSuffix("分").trim().toIntOrNull() ?: 0
                            else -> 0
                        }
                        if (hour in 0..23 && minute in 0..59) {
                            startMinute = hour * 60 + minute
                            text = text.replace(chinese.value, " ")
                            matchedAny = true
                        }
                    }
                }
            }

            if (startMinute != null) {
                val range = timeRangeTail.find(text)
                if (range != null) {
                    val hourRaw = range.groupValues[2].toIntOrNull()
                    val minuteRaw = range.groupValues[3].toIntOrNull() ?: 0
                    if (hourRaw != null && hourRaw in 0..24) {
                        val hour = to24Hour(hourRaw, range.groupValues[1])
                        val end = hour * 60 + minuteRaw
                        if (end in 0..1439 && end > startMinute) {
                            endMinute = end
                            text = text.replace(range.value, " ")
                        }
                    }
                }
            }

            // 3) 标题 ------------------------------------------------------------------
            val title = cleanTitle(text)
            if (title.isBlank()) return@forEach

            if (startMinute != null) {
                val end = endMinute ?: (startMinute + 60).coerceAtMost(23 * 60 + 59)
                drafts += Draft(title, effectiveDate, startMinute, end)
            } else {
                drafts += Draft(title, effectiveDate, null, null)
            }
        }

        // 一个词都没认出来的整句：给一条「今天开始的缓冲」，别让它凭空消失
        if (drafts.isEmpty() && input.isNotBlank()) {
            drafts += Draft(cleanTitle(input), today, null, null)
        }
        return drafts
    }

    private fun nextWeek(today: LocalDate, target: Int): LocalDate {
        val monday = today.minusDays((today.dayOfWeek.value - 1).toLong())
        return monday.plusWeeks(1).plusDays((target - 1).toLong())
    }

    private fun upcomingWeekday(today: LocalDate, target: Int): LocalDate {
        val delta = (target - today.dayOfWeek.value + 7) % 7
        return today.plusDays(delta.toLong())
    }

    private fun to24Hour(hour: Int, period: String?): Int {
        if (period == null) return if (hour == 24) 0 else hour
        val base = periodBase[period] ?: 0
        return when {
            base == 12 && hour in 1..11 -> hour + 12
            base == 0 && hour == 12 -> 0
            hour == 24 -> 0
            else -> hour
        }
    }

    private fun cleanTitle(raw: String): String = raw
        .replace(Regex("""^[，,、。；;\s]+"""), "")
        .replace(Regex("""\s+"""), " ")
        .replace(Regex("""^(然后|接着|再|还要|记得|帮我|给我|去|要|把|在)\s*"""), "")
        .replace(Regex("""\s*(的|了)$"""), "")
        .trim()
}
