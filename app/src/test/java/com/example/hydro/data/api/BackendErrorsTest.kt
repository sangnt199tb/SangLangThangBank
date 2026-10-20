package com.example.hydro.data.api

import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response

class BackendErrorsTest {

    @After
    fun tearDown() = BackendErrors.dismiss()

    @Test
    fun report_errorWithoutCodeIsIgnored() {
        // Lỗi mạng không có mã lỗi: vẫn hiện trên màn như cũ, không hiện popup
        BackendErrors.report(ApiException(ApiException.NETWORK_ERROR, "Không kết nối được tới máy chủ."))
        assertNull(BackendErrors.pending.value)
    }

    @Test
    fun report_keepsFirstErrorUntilDismissed() {
        val first = ApiException("OTP_INVALID", "Mã OTP không đúng.", errorCode = "HYD-35-016")
        val second = ApiException("CAPTCHA_INVALID", "Mã xác thực không đúng.", errorCode = "HYD-35-003")
        BackendErrors.report(first)
        BackendErrors.report(second)
        assertSame(first, BackendErrors.pending.value)

        BackendErrors.dismiss()
        assertNull(BackendErrors.pending.value)
    }

    @Test
    fun apiCall_backendErrorShowsPopup() {
        val error = callFailing("OTP_LOCKED", "HYD-35-018", inlineCodes = setOf("OTP_INVALID"))
        assertSame(error, BackendErrors.pending.value)
    }

    @Test
    fun apiCall_inlineCodeDoesNotShowPopup() {
        val error = callFailing("OTP_INVALID", "HYD-35-016", inlineCodes = setOf("OTP_INVALID"))
        assertEquals("OTP_INVALID", error.code)
        assertNull(BackendErrors.pending.value)
    }

    /** Gọi [apiCall] với một request bị BE trả lỗi 400, trả về lỗi app nhận được. */
    private fun callFailing(code: String, errorCode: String, inlineCodes: Set<String>): ApiException {
        val body = """{ "code": "$code", "errorCode": "$errorCode", "message": { "vi": "Lỗi", "en": "Error" } }"""
        return try {
            runBlocking {
                apiCall(inlineCodes) {
                    throw HttpException(Response.error<Unit>(400, body.toResponseBody("application/json".toMediaType())))
                }
            }
            throw AssertionError("apiCall phải ném ApiException")
        } catch (e: ApiException) {
            e
        }
    }
}
