package com.example.hydro.ui.card

import com.example.hydro.data.api.CreditInfo
import com.example.hydro.ui.home.formatIsoDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import com.example.hydro.data.api.cardTemplateUrl
import org.junit.Test

class CardFormatTest {

    private val credit = CreditInfo(10_000_000, 2_000_000, 8_000_000, 25, null, 2_000_000, 2_000_000, 100_000, null)

    @Test
    fun formatsPanInGroupsOfFour() {
        assertEquals("9704 99** **** 1234", formatPan("970499******1234"))
        assertEquals("9704 9912 3456 7890", formatPan("9704991234567890"))
        assertEquals("", formatPan(null))
    }

    @Test
    fun repayAmountByOption() {
        assertEquals(100_000L, repayAmount(RepayOption.MINIMUM, credit, 0))
        assertEquals(2_000_000L, repayAmount(RepayOption.FULL, credit, 0))
        assertEquals(500_000L, repayAmount(RepayOption.CUSTOM, credit, 500_000))
        // Đã trả đủ tối thiểu của kỳ: nút "Tối thiểu" trả toàn bộ dư nợ còn lại
        assertEquals(2_000_000L, repayAmount(RepayOption.MINIMUM, credit.copy(minimumPayment = 0), 0))
    }

    @Test
    fun parsesDailyLimit() {
        assertEquals(5_000_000L, parseDailyLimit("005.000.000"))
        assertEquals(CARD_DAILY_LIMIT_MAX, parseDailyLimit("999999999999"))
        assertNull(parseDailyLimit(""))
    }

    @Test
    fun templateUrlOnlyForCardApi() {
        val base = "https://api.example.com/"
        assertEquals("https://api.example.com/card-client/v1/card-templates/DEBIT_NAPAS?v=a1",
            cardTemplateUrl(base, "/card-client/v1/card-templates/DEBIT_NAPAS?v=a1"))
        assertNull(cardTemplateUrl(base, null))
        // Không gửi access token ra ngoài API ảnh thẻ
        assertNull(cardTemplateUrl(base, "https://evil.example/x.png"))
        assertNull(cardTemplateUrl(base, "//evil.example/x.png"))
        assertNull(cardTemplateUrl(base, "/card-client/v1/card-templates/../orders"))
    }

    @Test
    fun labels() {
        assertEquals("Đang khoá tạm", cardStatusLabel("LOCKED"))
        assertEquals("Thẻ tín dụng", cardTypeLabel("CREDIT"))
        assertEquals("Bạn đã có thẻ tín dụng", offerReasonLabel("ALREADY_HAS_CREDIT_CARD"))
        assertEquals("Trả nợ thẻ", cardEntryLabel("CARD_REPAY", "CR"))
    }

    @Test
    fun formatsIsoDate() {
        assertEquals("10/01/2027", formatIsoDate("2027-01-10"))
        assertEquals("29/12/2026 10:00:00", formatIsoDate("29/12/2026 10:00:00"))
        assertEquals("", formatIsoDate(null))
    }
}
