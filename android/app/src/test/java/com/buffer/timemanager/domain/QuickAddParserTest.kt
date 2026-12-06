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
}
