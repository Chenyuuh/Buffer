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
        assertEquals("准备洗被子", draft.title)
    }

    @Test
    fun `过一个星期`() {
        val draft = QuickAddParser.parse("过一个星期准备洗被子", today).single()
        assertEquals(LocalDate.of(2026, 12, 13), draft.date)
        assertEquals("准备洗被子", draft.title)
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
}
