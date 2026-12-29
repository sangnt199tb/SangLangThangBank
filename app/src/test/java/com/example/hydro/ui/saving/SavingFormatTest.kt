package com.example.hydro.ui.saving

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SavingFormatTest {

    @Test
    fun formatsRate() {
        assertEquals("4,5%/năm", formatRate(4.5))
        assertEquals("5%/năm", formatRate(5.0))
        assertEquals("0,1%/năm", formatRate(0.1))
        assertEquals("4,75%/năm", formatRate(4.75))
    }

    @Test
    fun instructionPayout() {
        assertFalse(instructionPaysOut("ROLLOVER_PRINCIPAL_INTEREST"))
        assertTrue(instructionPaysOut("ROLLOVER_PRINCIPAL"))
        assertTrue(instructionPaysOut("CLOSE"))
    }

    @Test
    fun labels() {
        assertEquals("6 tháng", termLabel(6))
        assertEquals("Đang gửi", depositStatusLabel("ACTIVE", null))
        assertEquals("Đang cầm cố", depositStatusLabel("ACTIVE", null, pledged = true))
        assertEquals("Đã tất toán khi đến hạn", depositStatusLabel("CLOSED", "MATURED", pledged = false))
        assertEquals("Đã tất toán trước hạn", depositStatusLabel("CLOSED", "EARLY"))
        assertEquals("Tái tục cả gốc và lãi", instructionLabel("ROLLOVER_PRINCIPAL_INTEREST"))
    }

    @Test
    fun parsesAmount() {
        assertEquals("10000000", parseAmount("010.000.000 đ"))
        assertEquals("", parseAmount("000"))
    }
}
