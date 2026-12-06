package com.buffer.timemanager.domain

import java.time.LocalDate
import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class QuickAddParserTest {

    private val today: LocalDate = LocalDate.of(2026, 12, 6) // 周日

    @Test
    fun `一个星期后`() {
        val draft = QuickAddParser.parse("一个星期后准备洗被子", today).single()
        assertEquals(LocalDate.of(2026, 12, 13), draft.date)
        assertNull(draft.startMinute)
        assertEquals("洗被子", draft.title)
    }

    @Test
    fun `过一个星期`() {
        val draft = QuickAddParser.parse("过一个星期准备洗被子", today).single()
        assertEquals(LocalDate.of(2026, 12, 13), draft.date)
        assertEquals("洗被子", draft.title)
    }

    @Test
    fun `三天后`() {
        val draft = QuickAddParser.parse("三天后交房租", today).single()
        assertEquals(LocalDate.of(2026, 12, 9), draft.date)
        assertEquals("交房租", draft.title)
    }

    @Test
    fun `两个星期后`() {
        val draft = QuickAddParser.parse("两个星期后体检", today).single()
        assertEquals(LocalDate.of(2026, 12, 20), draft.date)
    }

    @Test
    fun `一个月后`() {
        val draft = QuickAddParser.parse("一个月后复查", today).single()
        assertEquals(LocalDate.of(2027, 1, 6), draft.date)
    }

    @Test
    fun `下周没有具体星期几`() {
        val draft = QuickAddParser.parse("下周开会", today).single()
        assertEquals(LocalDate.of(2026, 12, 7), draft.date)
    }

    @Test
    fun `下周三下午三点`() {
        val draft = QuickAddParser.parse("下周三下午三点开会", today).single()
        assertEquals(LocalDate.of(2026, 12, 9), draft.date)
        assertEquals(LocalTime.of(15, 0), LocalTime.of(draft.startMinute!! / 60, draft.startMinute % 60))
        assertEquals("开会", draft.title)
    }

    @Test
    fun `下个星期五`() {
        val draft = QuickAddParser.parse("下个星期五交材料", today).single()
        assertEquals(LocalDate.of(2026, 12, 11), draft.date)
    }

    @Test
    fun `下下周一`() {
        val draft = QuickAddParser.parse("下下周一早会", today).single()
        assertEquals(LocalDate.of(2026, 12, 14), draft.date)
    }

    @Test
    fun `这周末`() {
        val draft = QuickAddParser.parse("这周末看电影", today).single()
        assertEquals(LocalDate.of(2026, 12, 12), draft.date)
    }

    @Test
    fun `月底`() {
        val draft = QuickAddParser.parse("月底交房租", today).single()
        assertEquals(LocalDate.of(2026, 12, 31), draft.date)
    }

    @Test
    fun `下个月五号`() {
        val draft = QuickAddParser.parse("下个月五号交房租", today).single()
        assertEquals(LocalDate.of(2027, 1, 5), draft.date)
    }

    @Test
    fun `十二和中文数字时间`() {
        val draft = QuickAddParser.parse("明天下午两点半到四点开会", today).single()
        assertEquals(LocalDate.of(2026, 12, 7), draft.date)
        assertEquals(14 * 60 + 30, draft.startMinute)
        assertEquals(16 * 60, draft.endMinute)
    }

    @Test
    fun `晚上八点到十点补时段`() {
        val draft = QuickAddParser.parse("晚上八点到十点看书", today).single()
        assertEquals(20 * 60, draft.startMinute)
        assertEquals(22 * 60, draft.endMinute)
        assertEquals("看书", draft.title)
    }

    @Test
    fun `中文钟点没日期`() {
        val draft = QuickAddParser.parse("九点半开周会", today).single()
        assertEquals(today, draft.date)
        assertEquals(9 * 60 + 30, draft.startMinute)
        assertEquals("开周会", draft.title)
    }

    @Test
    fun `只认日期就落缓冲`() {
        val draft = QuickAddParser.parse("明天买菜", today).single()
        assertEquals(LocalDate.of(2026, 12, 7), draft.date)
        assertNull(draft.startMinute)
        assertEquals("买菜", draft.title)
    }
    @Test
    fun `截图原句拆成两个窗口和一个精确日程`() {
        val drafts = QuickAddParser.parse("这两天准备造一下小鼠模型，下个月要预约车票，后天下午3点开会", today)
        assertEquals(listOf("造小鼠模型", "预约车票", "开会"), drafts.map { it.title })
        assertEquals(listOf(false, false, true), drafts.map { it.isExact })
        assertEquals(today, drafts[0].date)
        assertEquals(today.plusDays(2), drafts[0].latestDate)
        assertEquals(LocalDate.of(2027, 1, 1), drafts[1].date)
        assertEquals(LocalDate.of(2027, 1, 31), drafts[1].latestDate)
        assertEquals(today.plusDays(2), drafts[2].date)
        assertEquals(15 * 60, drafts[2].startMinute)
    }

    @Test
    fun `口语近几天和书面期限`() {
        val inputs = mapOf(
            "今明两天检查文稿" to 1L, "最近几天检查文稿" to 2L,
            "我这两天想检查一下文稿" to 2L, "未来几天检查文稿" to 2L,
            "在两天内检查文稿" to 2L, "3日之内检查文稿" to 3L,
        )
        inputs.forEach { (input, length) ->
            val draft = QuickAddParser.parse(input, today).single()
            assertEquals(input, "检查文稿", draft.title)
            assertEquals(input, today, draft.date)
            assertEquals(input, today.plusDays(length), draft.latestDate)
            assertNull(input, draft.startMinute)
        }
    }

    @Test
    fun `保留有任务含义的词`() {
        listOf("准备会议资料", "准备材料", "清点准备金", "阅读月报", "找一下子系列的资料", "材料准备工作").forEach { title ->
            assertEquals(title, QuickAddParser.parse("这两天$title", today).single().title)
        }
    }

    @Test
    fun `第二件事可以省略日期和标点`() {
        val (first, second) = QuickAddParser.parse("明早九点开会然后下午3:30取快递", today)
        assertEquals(today.plusDays(1), first.date)
        assertEquals(first.date, second.date)
        assertEquals(15 * 60 + 30, second.startMinute)
        assertEquals("取快递", second.title)
    }

    @Test
    fun `窗口加钟点不指定某一天`() {
        val draft = QuickAddParser.parse("下个月下午三点取快递", today).single()
        assertEquals(LocalDate.of(2027, 1, 31), draft.latestDate)
        assertNull(draft.startMinute)
        assertEquals("下午3点取快递", draft.title)
    }

    @Test
    fun `下个月昵称和绝对日期跨年`() {
        val endOfYear = LocalDate.of(2026, 12, 31)
        assertEquals(LocalDate.of(2027, 1, 4), QuickAddParser.parse("1月4日下午两点复查", endOfYear).single().date)
        assertEquals(LocalDate.of(2027, 1, 2), QuickAddParser.parse("这两天写报告", endOfYear).single().latestDate)
    }

    @Test
    fun `显式天数泛化并计入今天`() {
        listOf(
            Triple("这五天准备造模", "造模", 4L),
            Triple("这5天准备查一下资料", "查资料", 4L),
            Triple("接下来的五天里整理资料", "整理资料", 4L),
            Triple("我打算在接下来这五天里整理资料", "整理资料", 4L),
            Triple("未来十五日核对账单", "核对账单", 14L),
            Triple("未来５天核对账单", "核对账单", 4L),
            Triple("接下来两个星期看书", "看书", 13L),
            Triple("接下来三到五天检查材料", "检查材料", 4L),
            Triple("今明两日内准备会议资料", "准备会议资料", 1L),
            Triple("未来三天之内提交材料", "提交材料", 3L),
            Triple("这些天看一下书", "看书", 2L),
        ).forEach { (input, title, offset) ->
            val draft = QuickAddParser.parse(input, today).single()
            assertEquals(input, title, draft.title)
            assertEquals(input, today, draft.date)
            assertEquals(input, today.plusDays(offset), draft.latestDate)
            assertNull(input, draft.startMinute)
        }
    }

    @Test
    fun `日期范围和截止期限`() {
        listOf(
            Triple("从下周三到周五准备交稿", 3L, 5L),
            Triple("下周三到下周五交稿", 3L, 5L),
            Triple("明天到后天交稿", 1L, 2L),
            Triple("12月29日至1月3日复查", 23L, 28L),
            Triple("后天前提交材料", 0L, 1L),
            Triple("最晚下周五提交材料", 0L, 5L),
            Triple("提交材料要在下周五前", 0L, 4L),
        ).forEach { (input, start, end) ->
            val draft = QuickAddParser.parse(input, today).single()
            assertEquals(input, today.plusDays(start), draft.date)
            assertEquals(input, today.plusDays(end), draft.latestDate)
            assertNull(input, draft.startMinute)
            assertEquals(input, if (input.endsWith("复查")) "复查" else if (input.endsWith("交稿")) "交稿" else "提交材料", draft.title)
        }
    }

    @Test
    fun `有任务含义的时间和量词保留在标题`() {
        listOf("整理这五天的记录", "准备五天用量的材料", "整理最近三天的账单", "买五天线材", "这五天准备工作").forEach { input ->
            val draft = QuickAddParser.parse(input, today).single()
            assertEquals(input, input.removePrefix("这五天"), draft.title)
            assertNull(input, draft.startMinute)
        }
    }

    @Test
    fun `多件事可以相邻地使用不同时间窗口`() {
        val drafts = QuickAddParser.parse("这五天准备造模然后未来两周整理资料；明天下午两点开会", today)
        assertEquals(listOf("造模", "整理资料", "开会"), drafts.map { it.title })
        assertEquals(today.plusDays(4), drafts[0].latestDate)
        assertEquals(today.plusDays(13), drafts[1].latestDate)
        assertEquals(today.plusDays(1), drafts[2].date)
        assertEquals(14 * 60, drafts[2].startMinute)
    }

    @Test
    fun `周几钟点和相对时长用同一参照时刻`() {
        val reference = today.atTime(23, 45)
        val (relative, deadline) = QuickAddParser.parse("半小时后打电话，明天上午九点复查", today, reference)
        assertEquals(today.plusDays(1).atTime(0, 15), relative.startAt())
        assertEquals(today.plusDays(1).atTime(9, 0), deadline.startAt())
        val weekday = QuickAddParser.parse("周三上午九点复查", today).single()
        assertEquals(today.plusDays(3).atTime(9, 0), weekday.startAt())
    }
}
