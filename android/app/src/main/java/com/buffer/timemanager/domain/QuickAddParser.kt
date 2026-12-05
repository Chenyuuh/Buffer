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

    private class DateMatch(val date: LocalDate, val range: IntRange)

    private val cnDigits = mapOf(
        '零' to 0, '〇' to 0, '一' to 1, '二' to 2, '两' to 2, '三' to 3,
        '四' to 4, '五' to 5, '六' to 6, '七' to 7, '八' to 8, '九' to 9,
    )

    /** 「九」「十一」「二十三」→ 9 / 11 / 23。 */
    private fun cnNumber(token: String): Int? {
        if (token.isEmpty()) return null
        token.toIntOrNull()?.let { return it }
        if (token == "十") return 10
        if (token.length == 1) return cnDigits[token[0]]
        val tenIndex = token.indexOf('十')
        if (tenIndex < 0) {
            return token.mapNotNull { cnDigits[it] }
                .takeIf { it.size == token.length }
                ?.fold(0) { acc, d -> acc * 10 + d }
        }
        val tens = if (tenIndex == 0) 1 else cnDigits[token[tenIndex - 1]] ?: return null
        val ones = if (tenIndex == token.lastIndex) 0 else cnDigits[token[tenIndex + 1]] ?: return null
        return tens * 10 + ones
    }

    /**
     * 把常见口语写法收敛成现有正则能吃的形式：
     * 「今晚八点」→「今天晚上8点」；「九点半」→「9点半」；「九点一刻」同理。
     * 只动时间词，不动「周三」「三号」这些日期。
     */
    private fun normalizeTimeWords(input: String): String {
        var text = input
        listOf(
            "今晚" to "今天晚上", "今夜" to "今天晚上",
            "明早" to "明天早上", "明晚" to "明天晚上", "明儿早" to "明天早上",
            "今早" to "今天早上", "今儿早" to "今天早上",
            "后早" to "后天早上",
        ).forEach { (from, to) -> text = text.replace(from, to) }
        val cnHour = Regex("""([一二两三四五六七八九十]{1,3})\s*([点时])""")
        text = cnHour.replace(text) { m ->
            val n = cnNumber(m.groupValues[1]) ?: return@replace m.value
            "${n}点"
        }
        // 「点二十」「点零五」这种省略「分」的写法
        val cnMinute = Regex("""(\d{1,2})\s*点\s*([一二两三四五六七八九十]{1,3})(?![月号周星期])""")
        text = cnMinute.replace(text) { m ->
            val n = cnNumber(m.groupValues[2]) ?: return@replace m.value
            "${m.groupValues[1]}点${n}分"
        }
        return text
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

    // 日期：按「越具体越先匹配」排序 ------------------------------------------------
    private val namedDays = listOf(
        "大后天" to 3L, "大后日" to 3L,
        "后天" to 2L, "后日" to 2L,
        "明天" to 1L, "明日" to 1L, "明儿" to 1L,
        "今天" to 0L, "今日" to 0L, "今儿" to 0L,
        "隔天" to 1L, "次日" to 1L, "第二天" to 1L,
    )
    /** 「3 天后」「两个星期后」「半年后」 */
    private val relativeAfter = Regex(
        """(\d{1,2}|[一二两三四五六七八九十]{1,3})\s*(?:个)?\s*(天|日|周|星期|礼拜|月|年)\s*(?:之?后|以后)"""
    )
    /** 「过两天」「隔一周」「再过一个月」 */
    private val relativeOver = Regex(
        """(?:过|再过|隔)\s*(\d{1,2}|[一二两三四五六七八九十]{1,3})\s*(?:个)?\s*(天|日|周|星期|礼拜|月|年)\s*(?:之?后|以后)?"""
    )
    private val weekdayToken = Regex(
        """(下下|下|这|本)?\s*(?:个)?\s*(?:周|星期|礼拜)\s*([一二三四五六日天])"""
    )
    private val weekendToken = Regex("""(下下|下|这|本)?\s*(?:个)?\s*周末""")
    private val bareWeek = Regex("""(下下|下|这|本)\s*(?:个)?\s*(?:周|星期|礼拜)(?![一二三四五六日天末])""")
    private val monthDayToken = Regex(
        """(下下|下|这|本)?\s*(?:个)?\s*月\s*(\d{1,2}|[一二三四五六七八九十]{1,3})\s*[日号]"""
    )
    private val monthEdgeToken = Regex("""(下下|下|这|本)?\s*(?:个)?\s*月\s*(初|中旬|中|底|末)""")
    private val nextMonthToken = Regex("""(下下|下|这|本)?\s*(?:个)?\s*月(?![日号\d初底末中])""")
    private val dayOnlyToken = Regex("""(\d{1,2}|[一二三四五六七八九十]{1,3})\s*号""")

    private val timeColon = Regex("""(\d{1,2})\s*[:：]\s*(\d{2})""")
    private val timeChinese = Regex(
        """(凌晨|早上|早晨|上午|中午|下午|傍晚|晚上|夜里|晚)?\s*(\d{1,2})\s*[点时]\s*(半|一刻|三刻|\d{1,2}\s*分?)?"""
    )
    private val timeRangeTail = Regex(
        """(?:到|至|—|-|~|–)\s*(凌晨|早上|早晨|上午|中午|下午|傍晚|晚上|夜里|晚)?\s*(\d{1,2})\s*(?:[点时:：]\s*(\d{1,2})?\s*(半|一刻|三刻)?\s*(?:分)?)?"""
    )
    /** 「十分钟后」「一个半小时后」「一刻钟后」「一会儿」 */
    private val relativeTime = Regex(
        """(半|\d{1,2}|[一二两三四五六七八九十]{1,3})\s*(?:个)?\s*(小时|钟头|分钟|刻钟)\s*(半)?\s*(?:之?后)"""
    )
    private val soonToken = Regex("""(?:一会?儿|待会?儿|等会?儿|过会?儿)(?:之?后)?""")

    fun parse(input: String, today: LocalDate): List<Draft> {
        val clauses = input
            .split('，', ',', '、', '；', ';', '。', '\n', '\r')
            .map { it.trim() }
            .filter { it.length >= 2 }

        var carriedDate: LocalDate? = null
        val drafts = mutableListOf<Draft>()

        clauses.forEach { clause ->
            var text = normalizeTimeWords(clause)
            var matchedAny = false

            // 0) 相对钟点：「十分钟后」「一个半小时后」「一会儿」------------------------
            val relative = relativeTime.find(text)
            if (relative != null) {
                val amount = when (val raw = relative.groupValues[1]) {
                    "半" -> 30
                    else -> cnNumber(raw)
                }
                val unit = relative.groupValues[2]
                val extraHalf = relative.groupValues[3] == "半"
                if (amount != null) {
                    val minutes = when {
                        unit == "小时" || unit == "钟头" -> amount * 60 + if (extraHalf) 30 else 0
                        unit == "刻钟" -> amount * 15
                        else -> amount + if (extraHalf) 30 else 0
                    }
                    if (minutes > 0) {
                        val at = LocalDateTime.now().plusMinutes(minutes.toLong())
                        val title = cleanTitle(text.replace(relative.value, " "))
                        if (title.isNotBlank()) {
                            drafts += Draft(
                                title = title,
                                date = at.toLocalDate(),
                                startMinute = at.hour * 60 + at.minute,
                                endMinute = (at.hour * 60 + at.minute + 60).coerceAtMost(23 * 60 + 59),
                            )
                        }
                        return@forEach
                    }
                }
            }
            val soon = soonToken.find(text)
            if (soon != null) {
                val at = LocalDateTime.now().plusMinutes(30)
                val title = cleanTitle(text.replace(soon.value, " "))
                if (title.isNotBlank()) {
                    drafts += Draft(
                        title = title,
                        date = at.toLocalDate(),
                        startMinute = at.hour * 60 + at.minute,
                        endMinute = (at.hour * 60 + at.minute + 60).coerceAtMost(23 * 60 + 59),
                    )
                }
                return@forEach
            }

            // 1) 日期 ------------------------------------------------------------------
            val match = resolveDate(text, today)
            val date = match?.date
            if (match != null) {
                text = text.replaceRange(match.range, " ")
                matchedAny = true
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
                            tail.isNotEmpty() -> tail.trim().toIntOrNull() ?: 0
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
                        var end = to24Hour(hourRaw, range.groupValues[1]) * 60 + when (range.groupValues[4]) {
                            "半" -> 30
                            "一刻" -> 15
                            "三刻" -> 45
                            else -> minuteRaw
                        }
                        // 「晚上八点到十点」：后半段省略时段词，按前半段补齐
                        if (end <= startMinute && startMinute >= 12 * 60) end += 12 * 60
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

    /** 依次尝试「今天/明天…」「三天后」「下周X」「周末」「X月X日」「月底」「X号」。 */
    private fun resolveDate(text: String, today: LocalDate): DateMatch? {
        namedDays.forEach { (word, offset) ->
            val index = text.indexOf(word)
            if (index >= 0) return DateMatch(today.plusDays(offset), index until index + word.length)
        }

        relativeAfter.find(text)?.let { m ->
            cnNumber(m.groupValues[1])?.let { n ->
                return DateMatch(addUnit(today, n, m.groupValues[2]), m.range)
            }
        }
        relativeOver.find(text)?.let { m ->
            cnNumber(m.groupValues[1])?.let { n ->
                return DateMatch(addUnit(today, n, m.groupValues[2]), m.range)
            }
        }

        weekdayToken.find(text)?.let { m ->
            val target = weekdays[m.groupValues[2]] ?: return@let
            val monday = today.minusDays((today.dayOfWeek.value - 1).toLong())
            val date = when (m.groupValues[1]) {
                "下" -> monday.plusWeeks(1)
                "下下" -> monday.plusWeeks(2)
                "这", "本" -> monday
                else -> today.plusDays(((target - today.dayOfWeek.value + 7) % 7).toLong())
            }.plusDays((target - 1).toLong())
            return DateMatch(date, m.range)
        }

        weekendToken.find(text)?.let { m ->
            val monday = today.minusDays((today.dayOfWeek.value - 1).toLong())
            var date = when (m.groupValues[1]) {
                "下" -> monday.plusWeeks(1)
                "下下" -> monday.plusWeeks(2)
                "这", "本" -> monday
                else -> today.plusDays(((6 - today.dayOfWeek.value + 7) % 7).toLong())
            }.plusDays(5)
            // 周日说「这周末」，指的是已经过去的周六；顺延到下周
            if (date.isBefore(today)) date = date.plusWeeks(1)
            return DateMatch(date, m.range)
        }

        monthDayToken.find(text)?.let { m ->
            val day = cnNumber(m.groupValues[2]) ?: return@let
            if (day !in 1..31) return@let
            val month = monthBase(today, m.groupValues[1])
            val candidate = runCatching { month.withDayOfMonth(day) }.getOrNull() ?: return@let
            return DateMatch(candidate, m.range)
        }

        monthEdgeToken.find(text)?.let { m ->
            val month = monthBase(today, m.groupValues[1])
            val date = when (m.groupValues[2]) {
                "初" -> month
                "中", "中旬" -> month.withDayOfMonth(15)
                else -> month.plusMonths(1).minusDays(1)
            }
            val fixed = if (date.isBefore(today) && m.groupValues[1].isEmpty()) {
                when (m.groupValues[2]) {
                    "初" -> month.plusMonths(1)
                    "中", "中旬" -> month.plusMonths(1).withDayOfMonth(15)
                    else -> date
                }
            } else date
            return DateMatch(fixed, m.range)
        }

        nextMonthToken.find(text)?.let { m ->
            val month = monthBase(today, m.groupValues[1])
            return DateMatch(month, m.range)
        }

        bareWeek.find(text)?.let { m ->
            val monday = today.minusDays((today.dayOfWeek.value - 1).toLong())
            val date = when (m.groupValues[1]) {
                "下" -> monday.plusWeeks(1)
                "下下" -> monday.plusWeeks(2)
                "这", "本" -> monday
                else -> today.plusDays(((1 - today.dayOfWeek.value + 7) % 7).toLong())
            }
            return DateMatch(date, m.range)
        }

        dayOnlyToken.find(text)?.let { m ->
            val day = cnNumber(m.groupValues[1]) ?: return@let
            if (day !in 1..31) return@let
            val base = today.withDayOfMonth(1)
            var candidate = runCatching { base.withDayOfMonth(day) }.getOrNull() ?: return@let
            if (candidate.isBefore(today)) {
                candidate = runCatching { base.plusMonths(1).withDayOfMonth(day) }.getOrNull() ?: candidate
            }
            return DateMatch(candidate, m.range)
        }

        return null
    }

    private fun addUnit(today: LocalDate, n: Int, unit: String): LocalDate = when (unit) {
        "天", "日" -> today.plusDays(n.toLong())
        "周", "星期", "礼拜" -> today.plusWeeks(n.toLong())
        "月" -> today.plusMonths(n.toLong())
        else -> today.plusYears(n.toLong())
    }

    /** 「下个月」= 下个月 1 号；「这个月」= 本月 1 号；不带前缀时取本月 1 号。 */
    private fun monthBase(today: LocalDate, prefix: String): LocalDate {
        val first = today.withDayOfMonth(1)
        return when (prefix) {
            "下" -> first.plusMonths(1)
            "下下" -> first.plusMonths(2)
            else -> first
        }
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
