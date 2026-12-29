package com.example.hydro.ui.qr

import com.example.hydro.data.qr.VietQr
import com.example.hydro.data.qr.VietQrData
import com.example.hydro.ui.qr.QrScanViewModel.Companion.ScanResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class QrScanClassifyTest {

    @Test
    fun hustBankQrGoesToTransfer() {
        val qr = VietQr.encode(VietQrData(VietQr.HUST_BANK_BIN, "1508196868", amount = 200_000, note = "Tien nha"))

        val result = QrScanViewModel.classify(qr)

        assertTrue(result is ScanResult.Ok)
        val data = (result as ScanResult.Ok).data
        assertEquals("1508196868", data.accountNumber)
        assertEquals(200_000L, data.amount)
        assertEquals("Tien nha", data.note)
    }

    @Test
    fun otherBankIsNotSupportedYet() {
        val qr = VietQr.encode(VietQrData("970436", "0012345678"))

        assertEquals(
            ScanResult.Rejected("HUST Bank hiện chỉ hỗ trợ chuyển tiền trong hệ thống."),
            QrScanViewModel.classify(qr),
        )
    }

    @Test
    fun randomTextIsInvalid() {
        assertEquals(ScanResult.Rejected("Mã QR không hợp lệ."), QrScanViewModel.classify("hello"))
    }
}
