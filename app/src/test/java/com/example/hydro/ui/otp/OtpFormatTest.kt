package com.example.hydro.ui.otp

import org.junit.Assert.assertEquals
import org.junit.Test

class OtpFormatTest {

    @Test
    fun formatCountdown_showsMinutesAndSeconds() {
        assertEquals("01:00", formatCountdown(60))
        assertEquals("00:05", formatCountdown(5))
        assertEquals("00:00", formatCountdown(0))
    }
}
