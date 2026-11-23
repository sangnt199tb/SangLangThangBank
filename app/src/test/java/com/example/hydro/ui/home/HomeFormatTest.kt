package com.example.hydro.ui.home

import org.junit.Assert.assertEquals
import org.junit.Test

class HomeFormatTest {

    @Test
    fun formatVnd_groupsThousandsWithDots() {
        assertEquals("25.750.000 ₫", formatVnd(25_750_000))
        assertEquals("999 ₫", formatVnd(999))
        assertEquals("1.000 ₫", formatVnd(1_000))
        assertEquals("0 ₫", formatVnd(0))
        assertEquals("-820.000 ₫", formatVnd(-820_000))
    }

    @Test
    fun formatSignedVnd_alwaysShowsSign() {
        assertEquals("+15.000.000 ₫", formatSignedVnd(15_000_000))
        assertEquals("-500.000 ₫", formatSignedVnd(-500_000))
    }

    @Test
    fun formatAccountNumber_groupsByFour() {
        assertEquals("1903 2026 8888", formatAccountNumber("190320268888"))
        assertEquals("1903 20", formatAccountNumber("190320"))
    }

    @Test
    fun greetingFor_dependsOnHour() {
        assertEquals("Chào buổi sáng", greetingFor(5))
        assertEquals("Chào buổi sáng", greetingFor(10))
        assertEquals("Chào buổi trưa", greetingFor(12))
        assertEquals("Chào buổi chiều", greetingFor(17))
        assertEquals("Chào buổi tối", greetingFor(18))
        assertEquals("Chào buổi tối", greetingFor(0))
    }

    @Test
    fun toDisplayName_capitalizesEachWord() {
        assertEquals("Nguyễn Văn An", toDisplayName("NGUYỄN VĂN AN"))
        assertEquals("Trần Thị Bình", toDisplayName("  trần   thị bình "))
    }

    @Test
    fun avatarInitial_usesFirstLetterOfGivenName() {
        assertEquals("A", avatarInitial("Nguyễn Văn An"))
        assertEquals("Đ", avatarInitial("lê văn đức"))
        assertEquals("?", avatarInitial(""))
    }

    @Test
    fun formatIsoDateTime_keepsServerLocalTime() {
        assertEquals("08:30 12/11/2026", formatIsoDateTime("2026-11-12T08:30:15.123+07:00"))
        assertEquals("—", formatIsoDateTime(null))
        assertEquals("hôm qua", formatIsoDateTime("hôm qua"))
    }
}
