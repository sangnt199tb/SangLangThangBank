package com.example.hydro.ui.statement

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/** Quy tắc kỳ sao kê trên ứng dụng (docs/design/sao-ke-tai-khoan.md mục 5.1). */
class StatementRangeTest {

    private val today = Day(2026, 11, 23)

    @Test
    fun quickRanges() {
        assertEquals(Day(2026, 11, 1) to today, StatementRange.thisMonth(today))
        assertEquals(Day(2026, 10, 1) to Day(2026, 10, 31), StatementRange.lastMonth(today))
        assertEquals(Day(2026, 9, 1) to today, StatementRange.lastThreeMonths(today))
        // Qua năm, tháng 2
        assertEquals(Day(2026, 12, 1) to Day(2026, 12, 31), StatementRange.lastMonth(Day(2027, 1, 5)))
        assertEquals(Day(2027, 2, 1) to Day(2027, 2, 28), StatementRange.lastMonth(Day(2027, 3, 10)))
        assertEquals(Day(2026, 11, 1) to Day(2027, 1, 15), StatementRange.lastThreeMonths(Day(2027, 1, 15)))
    }

    @Test
    fun lastThreeMonthsNeverExceedsMaxDays() {
        // 31/12: 01/10 – 31/12 = 92 ngày, đúng mức tối đa
        val (from, to) = StatementRange.lastThreeMonths(Day(2026, 12, 31))
        assertEquals(92L, StatementRange.daysInclusive(from, to))
        assertNull(StatementRange.validate(from, to, Day(2026, 12, 31)))
    }

    @Test
    fun validation() {
        assertNull(StatementRange.validate(Day(2026, 10, 1), Day(2026, 10, 31), today))
        assertNotNull(StatementRange.validate(null, today, today))
        assertNotNull(StatementRange.validate(Day(2026, 11, 2), Day(2026, 11, 1), today))
        assertNotNull(StatementRange.validate(Day(2026, 11, 1), Day(2026, 11, 24), today))
        assertNotNull(StatementRange.validate(Day(2025, 12, 31), Day(2026, 1, 10), today))
        assertNotNull(StatementRange.validate(Day(2026, 8, 1), Day(2026, 11, 1), today))
    }

    @Test
    fun formatsAndFileName() {
        val day = Day(2026, 3, 7)
        assertEquals("2026-03-07", day.iso())
        assertEquals("07/03/2026", day.display())
        assertEquals(day, Day.fromUtcMillis(day.utcMillis()))
        assertEquals("SaoKe_19030000000001_2026-10-01_2026-10-31.pdf",
            StatementRange.fileName("19030000000001", Day(2026, 10, 1), Day(2026, 10, 31)))
    }
}
