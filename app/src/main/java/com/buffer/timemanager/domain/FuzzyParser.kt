package com.buffer.timemanager.domain

import java.time.LocalDate

/**
 * 模糊事项的时间模型：**期限模型（deadline horizon）**。
 *
 * 用户说「1 个月」，意思不是「把这 30 天当成一个区间的中段」，
 * 而是「我希望在一个月后（12 月 29 日左右）把这件事了掉」。
 * 所以窗口是：
 *
 *     最早 = 今天
 *     期望 = 今天 + N 天            ← 用户想要的那一天
 *     最晚 = 期望 + 宽限几天         ← 「前后几天」的「后」
 *
 * 于是 11/29 建一条「1 个月」的事，窗口是 11/29 – 01/01，
 * 水位从 0 开始花一个月涨满，12/29 那天到 90% 左右 —— 这才是「一个月之内弄完」的直觉。
 *
 * 早先的「以中点为轴、上下浮动 20%」是错的：它把 11/29 的「1 个月」算成了 12/11–12/17，
 * 既没到 12/29，窗口还被压成 7 天。
 */
enum class SpanUnit(val label: String, val days: Long) {
    DAY("天", 1),
    WEEK("周", 7),
    MONTH("个月", 30),
    QUARTER("个季度", 91),
    HALF_YEAR("半年", 183),
    YEAR("年", 365),
}

data class Span(
    val unit: SpanUnit,
    val amount: Int,
    /** 期望完成点：距今天多少天。 */
    val centerDays: Long,
    /** 窗口最早：距今天多少天（期限模型下恒为 0 = 今天）。 */
    val earliestDays: Long,
    /** 窗口最晚：距今天多少天。 */
    val latestDays: Long,
) {
    val totalDays: Long get() = latestDays - earliestDays + 1

    val label: String
        get() = when (unit) {
            SpanUnit.HALF_YEAR -> "半年"
            SpanUnit.MONTH -> if (amount == 1) "1 个月" else "$amount 个月"
            SpanUnit.QUARTER -> if (amount == 1) "1 个季度" else "$amount 个季度"
            SpanUnit.YEAR -> if (amount == 1) "1 年" else "$amount 年"
            SpanUnit.WEEK -> if (amount == 1) "1 周" else "$amount 周"
            SpanUnit.DAY -> "$amount 天"
        }
}

/** 宽限天数：短期事别给太多浮动，长期事给一周左右。 */
private fun slackOf(spanDays: Long): Long = when {
    spanDays <= 3L -> 0L
    spanDays <= 10L -> 1L
    spanDays <= 45L -> 3L
    spanDays <= 120L -> 5L
    else -> 7L
}

object FuzzyParser {

    /** 从「N 个单位」构造窗口：今天 → 今天+N+宽限。 */
    fun spanOf(unit: SpanUnit, amount: Int, today: LocalDate): Span {
        val n = amount.coerceAtLeast(1)
        val center = unit.days * n
        return Span(
            unit = unit,
            amount = n,
            centerDays = center,
            earliestDays = 0L,
            latestDays = center + slackOf(center),
        )
    }

    /** 期望完成日（用户心里那个「12 月 29 日」）。 */
    fun targetDate(span: Span, today: LocalDate): LocalDate = today.plusDays(span.centerDays)

    /** 把窗口摊到具体日期上，返回 (最早, 最晚) 的 epochDay。 */
    fun apply(span: Span, today: LocalDate): Pair<Long, Long> {
        val base = today.toEpochDay()
        val earliest = base + span.earliestDays
        val latest = base + span.latestDays
        return earliest to latest
    }

    /** 已存在的事项（窗口是绝对值）反推一个 Span，用于编辑时回显。 */
    fun spanFromWindow(earliestEpochDay: Long, latestEpochDay: Long, today: LocalDate): Span {
        val base = today.toEpochDay()
        val earliestDays = earliestEpochDay - base
        val latestDays = latestEpochDay - base
        val center = latestDays.coerceAtLeast(earliestDays)
        return Span(
            unit = SpanUnit.DAY,
            amount = center.coerceAtLeast(1L).toInt(),
            centerDays = center,
            earliestDays = earliestDays,
            latestDays = latestDays,
        )
    }

    private val pattern = Regex(
        "(\\d+(?:\\.\\d+)?|[零一二三四五六七八九十百两半几]+)\\s*(?:个)?\\s*(个季度|季度|个月|星期|礼拜|月|周|天|日|年)",
    )

    /**
     * 从自然语言里读出一段时间：「1 个月」「2 周」「半年」「半个月」「三天」「1.5 个月」。
     * 读不出来就返回 null，让界面保留用户手动选的日期。
     */
    fun parse(input: String, today: LocalDate): Span? {
        val text = input.trim().replace(" ", "").replace("　", "")
        if (text.isEmpty()) return null

        val match = pattern.find(text) ?: return null
        val numberText = match.groupValues[1]
        val unitText = match.groupValues[2]

        val unit = when (unitText) {
            "天", "日" -> SpanUnit.DAY
            "周", "星期", "礼拜" -> SpanUnit.WEEK
            "月", "个月" -> SpanUnit.MONTH
            "季度", "个季度" -> SpanUnit.QUARTER
            "年" -> SpanUnit.YEAR
            else -> return null
        }

        // 「半年」「半个月」：把半个单位折算成天，避免出现「1 半年」这种说法
        if (numberText == "半") {
            val halfDays = (unit.days / 2).coerceAtLeast(1L)
            return Span(
                unit = SpanUnit.DAY,
                amount = halfDays.toInt(),
                centerDays = halfDays,
                earliestDays = 0L,
                latestDays = halfDays + slackOf(halfDays),
            )
        }

        val value = numberText.toDoubleOrNull() ?: cnNumber(numberText)?.toDouble() ?: return null
        if (value <= 0.0) return null
        // 非整数倍（「半个月」「1.5 个月」）折算成天，别让标签说出「0.5 个月」这种话
        if (value % 1.0 != 0.0) {
            val days = (unit.days * value).toLong().coerceAtLeast(1L)
            return Span(
                unit = SpanUnit.DAY,
                amount = days.toInt(),
                centerDays = days,
                earliestDays = 0L,
                latestDays = days + slackOf(days),
            )
        }
        return spanOf(unit, value.toInt(), today)
    }

    /** 预设 chips。第二个值是单位，具体倍数见 [presetSpan]。 */
    val presets: List<Pair<String, SpanUnit>> = listOf(
        "3 天" to SpanUnit.DAY,
        "1 周" to SpanUnit.WEEK,
        "2 周" to SpanUnit.WEEK,
        "1 个月" to SpanUnit.MONTH,
        "3 个月" to SpanUnit.MONTH,
        "半年" to SpanUnit.HALF_YEAR,
        "1 年" to SpanUnit.YEAR,
    )

    private fun norm(text: String): String = text.replace(" ", "").replace("　", "").trim()

    private val presetAmounts: Map<String, Pair<SpanUnit, Int>> = mapOf(
        norm("3 天") to (SpanUnit.DAY to 3),
        norm("1 周") to (SpanUnit.WEEK to 1),
        norm("2 周") to (SpanUnit.WEEK to 2),
        norm("1 个月") to (SpanUnit.MONTH to 1),
        norm("3 个月") to (SpanUnit.MONTH to 3),
        norm("半年") to (SpanUnit.HALF_YEAR to 1),
        norm("1 年") to (SpanUnit.YEAR to 1),
    )

    /** 点预设按钮时用：从标签反查单位与倍数。 */
    fun presetSpan(label: String, today: LocalDate): Span? {
        val key = norm(label)
        val entry = presetAmounts[key]
        if (entry != null) {
            val (unit, amount) = entry
            return spanOf(unit, amount, today)
        }
        return parse(label, today)
    }

    /** 默认窗口：两周之内（新建缓冲事项时的初值）。 */
    fun defaultSpan(today: LocalDate): Span = spanOf(SpanUnit.WEEK, 2, today)

    private val CN_DIGITS = "零一二三四五六七八九"

    private fun cnNumber(text: String): Int? {
        if (text == "几") return 3
        if (text == "两") return 2
        if (text.length == 1) {
            val index = CN_DIGITS.indexOf(text[0])
            return if (index >= 0) index else null
        }
        var total = 0
        var section = 0
        for (char in text) {
            when (char) {
                '百' -> {
                    total += (if (section == 0) 1 else section) * 100
                    section = 0
                }
                '十' -> {
                    total += (if (section == 0) 1 else section) * 10
                    section = 0
                }
                else -> section = CN_DIGITS.indexOf(char).takeIf { it >= 0 } ?: return null
            }
        }
        return total + section
    }
}

/** 「11/29 – 01/01 · 共 34 天」 */
fun windowText(earliest: Long, latest: Long): String {
    val start = LocalDate.ofEpochDay(earliest)
    val end = LocalDate.ofEpochDay(latest)
    val days = (latest - earliest + 1).coerceAtLeast(1L)
    return "${start.md()} – ${end.md()} · 共 $days 天"
}
