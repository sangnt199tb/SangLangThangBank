package com.example.hydro.data.api

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ApiExceptionTest {

    @Test
    fun parseApiError_readsCodeMessageAndDetails() {
        val error = parseApiError(
            """
            { "code": "OTP_INVALID", "errorCode": "HYD-35-016",
              "message": { "vi": "Mã OTP không đúng. Bạn còn 4 lần thử.", "en": "Incorrect OTP." },
              "details": { "remainingAttempts": 4 }, "requestId": "7f3c1e2a" }
            """.trimIndent(),
        )
        assertEquals("OTP_INVALID", error.code)
        assertEquals("Mã OTP không đúng. Bạn còn 4 lần thử.", error.message)
        assertEquals("Mã OTP không đúng. Bạn còn 4 lần thử.\nMã lỗi: HYD-35-016", error.displayMessage)
        assertEquals(4, error.intDetail("remainingAttempts"))
        assertEquals("7f3c1e2a", error.requestId)
        assertNull(error.intDetail("khongCo"))
    }

    @Test
    fun popupMessage_followsPhoneLanguage() {
        val error = parseApiError(
            """
            { "code": "OTP_INVALID", "errorCode": "HYD-35-016",
              "message": { "vi": "Mã OTP không đúng.", "en": "Incorrect OTP." } }
            """.trimIndent(),
        )
        assertEquals("Mã OTP không đúng.\nMã lỗi: HYD-35-016", error.popupMessage(vietnamese = true))
        assertEquals("Incorrect OTP.\nError code: HYD-35-016", error.popupMessage(vietnamese = false))
    }

    @Test
    fun popupMessage_withoutEnglishUsesVietnamese() {
        val error = parseApiError("""{ "code": "SERVER_ERROR", "errorCode": "HYD-00-500", "message": { "vi": "Lỗi hệ thống." } }""")
        assertEquals("Lỗi hệ thống.\nError code: HYD-00-500", error.popupMessage(vietnamese = false))
    }

    @Test
    fun parseApiError_readsFieldErrors() {
        val error = parseApiError(
            """
            { "code": "VALIDATION_ERROR", "errorCode": "HYD-35-001",
              "message": { "vi": "Thông tin chưa hợp lệ.", "en": "Invalid input." },
              "details": { "fields": { "email": { "vi": "Email không đúng định dạng.", "en": "Invalid email." } } } }
            """.trimIndent(),
        )
        assertEquals("Email không đúng định dạng.", error.fieldError("email"))
        assertNull(error.fieldError("phone"))
    }

    @Test
    fun parseApiError_fieldsAsListDoesNotCrash() {
        // CHIP_OCR_MISMATCH trả details.fields là danh sách tên trường, không phải câu báo lỗi
        val error = parseApiError(
            """{ "code": "CHIP_OCR_MISMATCH", "message": { "vi": "Không khớp." }, "details": { "fields": ["idNumber"] } }""",
        )
        assertNull(error.fieldError("idNumber"))
        assertEquals("Không khớp.", error.displayMessage)
    }

    @Test
    fun parseApiError_unknownBodyIsServerError() {
        assertEquals(ApiException.SERVER_ERROR, parseApiError("<html>502 Bad Gateway</html>").code)
        assertEquals(ApiException.SERVER_ERROR, parseApiError(null).code)
        assertEquals(ApiException.SERVER_ERROR, parseApiError("{}").code)
    }

    @Test
    fun readTimeoutSeconds_followsBackendTable() {
        assertEquals(120, readTimeoutSeconds("/onboard-client/v1/onboarding/id-card/ocr"))
        assertEquals(120, readTimeoutSeconds("/onboard-client/v1/onboarding/face/compare"))
        assertEquals(60, readTimeoutSeconds("/onboard-client/v1/onboarding/id-card"))
        assertEquals(60, readTimeoutSeconds("/onboard-client/v1/onboarding/register"))
        assertEquals(30, readTimeoutSeconds("/onboard-client/v1/captcha"))
        assertEquals(30, readTimeoutSeconds("/onboard-client/v1/onboarding/confirm"))
        assertEquals(60, readTimeoutSeconds("/transfer-client/v1/transfers"))
        assertEquals(60, readTimeoutSeconds("/transfer-client/v1/transfers/TF1/confirm"))
        assertEquals(120, readTimeoutSeconds("/transfer-client/v1/transfers/TF1/confirm-face"))
    }
}
