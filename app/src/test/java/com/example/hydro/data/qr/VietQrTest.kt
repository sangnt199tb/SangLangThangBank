package com.example.hydro.data.qr

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VietQrTest {

    @Test
    fun crcMatchesStandardCheckValue() {
        // Giá trị kiểm tra chuẩn của CRC-16/CCITT-FALSE
        assertEquals("29B1", VietQr.crc16("123456789"))
    }

    @Test
    fun staticQrRoundTrip() {
        val qr = VietQr.encode(VietQrData(VietQr.HUST_BANK_BIN, "1508196868", name = "Trần Thị Đào"))

        assertTrue(qr.startsWith("000201010211"))
        assertTrue(qr.contains("0010A000000727"))
        val parsed = VietQr.parse(qr)!!
        assertEquals("970499", parsed.bin)
        assertEquals("1508196868", parsed.accountNumber)
        assertEquals("TRAN THI DAO", parsed.name!!.uppercase())
        assertNull(parsed.amount)
        assertNull(parsed.note)
    }

    @Test
    fun dynamicQrCarriesAmountAndAsciiNote() {
        val qr = VietQr.encode(
            VietQrData(VietQr.HUST_BANK_BIN, "19030000000001", amount = 150_000, note = "Trả tiền ăn trưa"),
        )

        assertTrue(qr.startsWith("000201010212"))
        val parsed = VietQr.parse(qr)!!
        assertEquals(150_000L, parsed.amount)
        assertEquals("Tra tien an trua", parsed.note)
    }

    @Test
    fun readsQrOfAnotherBank() {
        // QR VietQR của ngân hàng khác (BIN 970436), số tiền có phần thập phân
        val body = "00020101021238540010A00000072701240006970436011000123456780208QRIBFTTA530370454" +
            "0750000.0" + "5802VN6304"
        val parsed = VietQr.parse(body + VietQr.crc16(body))!!

        assertEquals("970436", parsed.bin)
        assertEquals("0012345678", parsed.accountNumber)
        assertEquals(50_000L, parsed.amount)
    }

    @Test
    fun rejectsTamperedOrForeignCodes() {
        val qr = VietQr.encode(VietQrData(VietQr.HUST_BANK_BIN, "1508196868", amount = 10_000))

        assertNull(VietQr.parse(qr.replace("1508196868", "1508196869")))
        assertNull(VietQr.parse("https://example.com"))
        assertNull(VietQr.parse("001095012345|012345678|Nguyễn Văn An|15031995|Nam|Hà Nội|10082021"))
    }
}
