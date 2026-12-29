package com.example.hydro.ui.vneid

import org.junit.Assert.assertEquals
import org.junit.Test

class VneidQrViewModelTest {

    @Test
    fun keepsCorrectlyDecodedQr() {
        val qr = "001095012345|123456789|Nguyễn Văn An|15051995|Nam|Hà Nội|10082021"
        assertEquals(qr, fixQrEncoding(qr))
    }

    @Test
    fun repairsUtf8ReadAsLatin1() {
        val qr = "001095012345||Nguyễn Văn An|15051995|Nam|Hà Nội|10082021"
        val misDecoded = String(qr.toByteArray(Charsets.UTF_8), Charsets.ISO_8859_1)

        assertEquals(qr, fixQrEncoding(misDecoded))
    }

    @Test
    fun formatsCountdown() {
        assertEquals("15:00", formatCountdown(900))
        assertEquals("00:05", formatCountdown(5))
        assertEquals("00:00", formatCountdown(-3))
    }
}
