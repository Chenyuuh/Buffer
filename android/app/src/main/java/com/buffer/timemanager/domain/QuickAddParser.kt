package com.buffer.timemanager.domain

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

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
        val latestDate: LocalDate = date.plusDays(2),
    ) {
        val isExact: Boolean get() = startMinute != null

        fun startAt(): LocalDateTime? = startMinute?.let { date.atTime(it / 60, it % 60) }
    }

    private class DateMatch(
        val date: LocalDate,
        val range: IntRange,
        val latest: LocalDate? = null,
    )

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
        var text = input.map { if (it in '０'..'９') '0' + (it - '０') else it }.joinToString("")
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
    private val nextMonthToken = Regex("""(下下|下|这|本)\s*(?:个)?\s*月(?![日号\d初底末中])""")
    private const val number = "(?:[0-9]{1,3}|[零〇一二两三四五六七八九十]{1,3})"
    private const val dateUnit = "(?:天|日|周|星期|礼拜|月)"
    private const val windowLead = "(?:我\\s*)?(?:(?:想要|想|准备|打算|计划|要|务必|请)\\s*)?(?:就在|在)?\\s*"
    private const val windowDirection = "(?:接下来(?:的)?(?:这)?|未来(?:的)?|今后|往后|这(?:一?连)?|最近|近)"
    private val looseWindow = Regex(
        """^$windowLead(今明(?:(?:两|二|2)?[天日])?|(?:这|最近|近来|接下来(?:的)?|未来|往后|过)几[天日]|这些天|这段时间|近期|近日)(?:之?内|以内|里)?(?!报|的)"""
    )
    private val countWindow = Regex(
        """^$windowLead(?<direction>$windowDirection)?\s*(?<count>$number)(?:\s*(?:到|至|[–—~～-])\s*(?<max>$number))?\s*(?:个)?\s*(?<unit>$dateUnit)(?<suffix>之?内|以内|之中|期间|里)?(?!线|用量|的)"""
    )
    private val datePoint = "(?:${namedDays.joinToString("|") { it.first }}|(?:下下|下|本|这)?(?:个)?(?:周|星期|礼拜)[一二三四五六日天]|(?:[0-9]{4}年)?$number\\s*月\\s*$number\\s*[日号]|$number\\s*[日号])"
    private val dateSpan = Regex("""^$windowLead(?:从|自)?\s*($datePoint)\s*(?:起?到|至|[~～—–])\s*($datePoint)(?:为止|之间|期间)?""")
    private val deadline = Regex(
        """(?:(?:不迟于|最晚(?:在)?|截至|截止(?:到)?)\s*($datePoint)|(?:到|至)\s*($datePoint)\s*为止|($datePoint)\s*(?:之前|以前|前)(?!后|的|夕))"""
    )
    private val deadlineLead = Regex("""(?:(?:我)?(?:打算|计划|需要|要|须|必须|务必|请)?在|(?:我)?(?:需要|要|须|必须|务必|请))\s*$""")
    private val calendarDate = Regex(
        """(?:(\d{4})\s*年\s*)?(\d{1,2}|[一二两三四五六七八九十]{1,3})月(\d{1,2}|[一二两三四五六七八九十]{1,3})\s*[日号]"""
    )
    private val dayOnlyToken = Regex("""(\d{1,2}|[一二三四五六七八九十]{1,3})\s*号""")

    private val timeColon = Regex("""(凌晨|早上|早晨|上午|中午|下午|傍晚|晚上|夜里|晚)?\s*(\d{1,2})\s*[:：]\s*(\d{2})""")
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

    fun parse(input: String, today: LocalDate, now: LocalDateTime = today.atTime(LocalTime.now())): List<Draft> {
        val clauses = input
            .split(separator)
            .map { it.trim() }
            .filter { it.isNotEmpty() }

        var carriedDate: DateMatch? = null
        val drafts = mutableListOf<Draft>()

        clauses.forEach { clause ->
            var text = normalizeTimeWords(clause)

            // 0) 相对钟点：「十分钟后」「一个半小时后」「一会儿」------------------------
            val relative = relativeTime.find(text)
            if (relative != null) {
                val raw = relative.groupValues[1]
                val amount = cnNumber(raw)
                val unit = relative.groupValues[2]
                val extraHalf = relative.groupValues[3] == "半"
                val minutes = when {
                    raw == "半" && (unit == "小时" || unit == "钟头") -> 30
                    amount == null -> 0
                    unit == "小时" || unit == "钟头" -> amount * 60 + if (extraHalf) 30 else 0
                    unit == "刻钟" -> amount * 15
                    else -> amount + if (extraHalf) 30 else 0
                }
                if (minutes > 0) {
                    val at = now.plusMinutes(minutes.toLong())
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
            val soon = soonToken.find(text)
            if (soon != null) {
                val at = now.plusMinutes(30)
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
            if (match != null) {
                text = text.replaceRange(match.range, " ")
            }

            // 日期顺延：第二句起省略日期时沿用上一句
            val schedule = match ?: carriedDate
            val effectiveDate = schedule?.date ?: today
            if (match != null) carriedDate = match

            val withoutDate = text

            // 2) 钟点 ------------------------------------------------------------------
            var startMinute: Int? = null
            var endMinute: Int? = null

            val colon = timeColon.find(text)
            if (colon != null) {
                val hour = colon.groupValues[2].toIntOrNull()
                val minute = colon.groupValues[3].toIntOrNull()
                if (hour != null && hour in 0..23 && minute != null && minute in 0..59) {
                    startMinute = to24Hour(hour, colon.groupValues[1]) * 60 + minute
                    text = text.replaceRange(colon.range, " ")
                }
            }

            if (startMinute == null) {
                val chinese = timeChinese.find(text)
                if (chinese != null) {
                    val period = chinese.groups[1]?.value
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
                            text = text.replaceRange(chinese.range, " ")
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

            if (startMinute != null && schedule?.latest == null) {
                val end = endMinute ?: (startMinute + 60).coerceAtMost(23 * 60 + 59)
                drafts += Draft(title, effectiveDate, startMinute, end)
            } else {
                // 一个区间里的钟点没有指定是哪一天，保留在标题里。
                val fuzzyTitle = if (startMinute != null) {
                    cleanTitle(withoutDate)
                } else title
                drafts += Draft(fuzzyTitle, effectiveDate, latestDate = schedule?.latest ?: effectiveDate.plusDays(2))
            }
        }

        return drafts
    }

    private fun resolveDate(text: String, today: LocalDate): DateMatch? {
        dateSpan.find(text)?.let { match ->
            val first = resolveCalendarDate(match.groupValues[1], today)?.date ?: return null
            val endText = match.groupValues[2]
            val endWeekday = weekdayToken.matchEntire(endText)
            // 明天到后天、下周三到下周五都以今天为参照；省略周数的周五承接起点。
            val endBase = if (namedDays.any { it.first == endText } ||
                endWeekday?.groups?.get(1) != null
            ) today else first
            val last = resolveCalendarDate(endText, endBase)?.date ?: return null
            if (last >= first) return DateMatch(first, match.range, last)
            return null
        }
        deadline.find(text)?.let { match ->
            val phrase = match.groupValues.drop(1).first { it.isNotEmpty() }
            val day = resolveCalendarDate(phrase, today)?.date ?: return null
            val latest = if (match.groups[3] != null) day.minusDays(1) else day
            // 已经过去的期限保留原话，避免改写成用户没说过的日期。
            if (latest < today) return null
            val start = deadlineLead.find(text.substring(0, match.range.first))?.range?.first ?: match.range.first
            return DateMatch(today, start..match.range.last, latest)
        }
        looseWindow.find(text)?.let { match ->
            return when {
                match.groupValues[1].startsWith("今明") -> DateMatch(today, match.range, today.plusDays(1))
                match.groupValues[1].startsWith("过几") -> DateMatch(today.plusDays(2), match.range, today.plusDays(4))
                else -> DateMatch(today, match.range, today.plusDays(2))
            }
        }
        countWindow.find(text)?.let { match ->
            val base = cnNumber(match.groups["count"]!!.value) ?: return@let
            val count = match.groups["max"]?.value?.let(::cnNumber) ?: base
            val direction = match.groups["direction"]?.value.orEmpty()
            val suffix = match.groups["suffix"]?.value.orEmpty()
            val isDeadline = suffix.endsWith("内")
            if (base > 0 && count >= base && (direction.isNotEmpty() || isDeadline)) {
                val unit = match.groups["unit"]!!.value
                val end = addUnit(today, count, unit)
                // 沿用「这两天」的近几天口语含义，其他明确数量按包含今天的自然日计。
                val keepColloquial = direction == "这" && base == 2 && match.groups["max"] == null && unit in listOf("天", "日")
                return DateMatch(today, match.range, if (isDeadline || keepColloquial) end else end.minusDays(1))
            }
        }
        return resolveCalendarDate(text, today)
    }

    private fun resolveCalendarDate(text: String, today: LocalDate): DateMatch? {
        calendarDate.find(text)?.let { match ->
            val month = cnNumber(match.groupValues[2]) ?: return@let
            val day = cnNumber(match.groupValues[3]) ?: return@let
            val year = match.groupValues[1].toIntOrNull()
            val date = runCatching { LocalDate.of(year ?: today.year, month, day) }.getOrNull() ?: return@let
            val next = if (year == null && date < today) date.plusYears(1) else date
            return DateMatch(next, match.range)
        }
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
                "下" -> monday.plusWeeks(1).plusDays((target - 1).toLong())
                "下下" -> monday.plusWeeks(2).plusDays((target - 1).toLong())
                "这", "本" -> monday.plusDays((target - 1).toLong())
                else -> today.plusDays(((target - today.dayOfWeek.value + 7) % 7).toLong())
            }
            return DateMatch(date, m.range)
        }

        weekendToken.find(text)?.let { m ->
            val monday = today.minusDays((today.dayOfWeek.value - 1).toLong())
            var date = when (m.groupValues[1]) {
                "下" -> monday.plusWeeks(1).plusDays(5)
                "下下" -> monday.plusWeeks(2).plusDays(5)
                "这", "本" -> monday.plusDays(5)
                else -> today.plusDays(((6 - today.dayOfWeek.value + 7) % 7).toLong())
            }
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
            return DateMatch(maxOf(month, today), m.range, month.plusMonths(1).minusDays(1))
        }

        bareWeek.find(text)?.let { m ->
            val monday = today.minusDays((today.dayOfWeek.value - 1).toLong())
            val date = when (m.groupValues[1]) {
                "下" -> monday.plusWeeks(1)
                "下下" -> monday.plusWeeks(2)
                "这", "本" -> monday
                else -> today.plusDays(((1 - today.dayOfWeek.value + 7) % 7).toLong())
            }
            return DateMatch(maxOf(date, today), m.range, date.plusDays(6))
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

    // 只在能识别后面是动作时去掉意向词，保留「准备材料」「准备金」等完整事项。
    private const val titleAction = "造|建|做|写|洗|看|查|约|预约|订|买|开|取|交|整理|检查|联系|复查|参加|处理|提交|修改|确认|复习|安排|测试|更新"
    private val intentPrefix = Regex("""^(?:(?:我)?(?:打算|计划|想要|想|要|准备|去|把)\s*)+(?=$titleAction)""")
    private val softener = Regex("""^($titleAction)\s*一下(?!子)""")
    private val softenerAtEnd = Regex("""^($titleAction)(.+)一下$""")
    private val spokenPrefix = Regex("""^(?:(?:然后|接着|再|还要|记得|帮我|给我)\s*)+""")
    private val separator = Regex("""[，,、；;。！？!?\r\n]+|(?<!不)(?:然后|接着|再(?:加上|安排)?)(?=\s*(?:今[天晚早]|明[天早晚]|后天|下[下个周月星期]|这(?:$number[天日周]|几[天日]|些天|周)|近期|接下来|未来|今后|往后|[早上下午晚间]|\d{1,2}[:：点时]))""")
    private val whitespace = Regex("""\s+""")

    private fun cleanTitle(raw: String): String = raw.trim()
        .replace(whitespace, " ")
        .replace(spokenPrefix, "")
        .replace(intentPrefix, "")
        .replace(softener, "$1")
        .replace(softenerAtEnd, "$1$2")
        .trim()
}
