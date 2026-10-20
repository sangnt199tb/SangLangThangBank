package com.example.hydro.data.onboarding

import com.example.hydro.data.api.LocalizedText
import org.junit.Assert.assertEquals
import org.junit.Test

class OnboardingFormatTest {

    @Test
    fun toChipKeyDate_convertsOcrDate() {
        assertEquals("15051995", toChipKeyDate("15/05/1995"))
        assertEquals("", toChipKeyDate(null)) // thẻ không thời hạn
        assertEquals("", toChipKeyDate("5/5/1995")) // không đủ 8 chữ số thì để khách tự nhập
    }

    @Test
    fun toApiGender_mapsChipValues() {
        assertEquals("MALE", toApiGender("Nam"))
        assertEquals("FEMALE", toApiGender("Nữ"))
        assertEquals("FEMALE", toApiGender(" nu "))
        assertEquals("MALE", toApiGender("M"))
        assertEquals("FEMALE", toApiGender("FEMALE"))
    }

    @Test
    fun reviewMessage_usesServerTextOrDefault() {
        assertEquals("Đang xem xét", reviewMessage(LocalizedText(vi = "Đang xem xét", en = "Reviewing")))
        assertEquals(DEFAULT_REVIEW_MESSAGE, reviewMessage(null))
        assertEquals(DEFAULT_REVIEW_MESSAGE, reviewMessage(LocalizedText(vi = " ", en = "Reviewing")))
    }
}
