package com.example.hydro.ui.components

import com.example.hydro.data.api.ApiException
import com.example.hydro.data.api.OrderOtpInfo
import com.example.hydro.data.api.SavingOrderStartResponse
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.Signature

class OrderAuthTest {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
    private val signature: Signature = Signature.getInstance("SHA256withECDSA")
    private val createdWith = mutableListOf<Boolean>()
    private val confirmed = mutableListOf<Triple<String, String?, String?>>()
    private var results = mutableListOf<String>()

    @After
    fun tearDown() {
        scope.cancel()
    }

    @Test
    fun biometricOrderSignsAndConfirms() {
        val auth = auth()
        auth.start(create = create(start("BIOMETRIC")), onSuccess = { results += it })

        val request = auth.state.fingerprintRequest
        assertNotNull(request)
        assertEquals("HUSTBANK|SAVING|ch-1", String(request!!.message, Charsets.UTF_8))
        auth.onFingerprintResult(FingerprintResult.Success(signature))

        assertEquals(listOf(Triple("SV1", "sig", null)), confirmed)
        assertEquals(listOf("done"), results)
        assertEquals(OrderAuthState(), auth.state)
    }

    @Test
    fun noFingerprintKeyFallsBackToOtp() {
        val auth = auth(signer = { null })
        var call = 0
        auth.start(create = { preferOtp ->
            createdWith += preferOtp
            if (call++ == 0) start("BIOMETRIC") else start("OTP")
        }, onSuccess = { results += it })

        assertEquals(listOf(false, true), createdWith)
        assertTrue(auth.state.isOtpStep)
        assertEquals("s***@gmail.com", auth.state.recipient)
    }

    @Test
    fun cancelledFingerprintOffersOtp() {
        val auth = auth()
        auth.start(create = create(start("BIOMETRIC")), onSuccess = { results += it })
        auth.onFingerprintResult(FingerprintResult.Cancelled)

        assertTrue(auth.state.canUseOtp)
        assertFalse(auth.state.isSubmitting)
        auth.useOtp()
        assertEquals(listOf(false, true), createdWith)
    }

    @Test
    fun wrongOtpStaysOnOtpStep() {
        val auth = auth(confirm = { _, _, otp ->
            if (otp == "111111") throw ApiException("OTP_INVALID", "Mã OTP không đúng") else "done"
        })
        auth.start(create = create(start("OTP")), onSuccess = { results += it })

        auth.onCodeChange("111111")
        assertTrue(auth.state.isOtpStep)
        assertEquals("", auth.state.code)
        assertEquals("Mã OTP không đúng", auth.state.error)

        auth.onCodeChange("123456")
        assertEquals(listOf("done"), results)
        assertFalse(auth.state.isOtpStep)
    }

    @Test
    fun serverErrorOnConfirmSaysOrderMayStillRun() {
        val auth = auth(confirm = { _, _, _ -> throw ApiException(ApiException.SERVER_ERROR, "Hệ thống đang bận") })
        auth.start(create = create(start("OTP")), onSuccess = { results += it })
        auth.onCodeChange("123456")

        assertFalse(auth.state.isOtpStep)
        assertEquals("Hệ thống đang bận", auth.state.error)
        assertEquals(OrderAuth.STILL_PROCESSING, auth.state.info)
        assertTrue(results.isEmpty())
    }

    @Test
    fun noAuthOrderUsesImmediateResult() {
        val auth = auth()
        auth.start(create = create(start("NONE")), immediate = { "now" }, onSuccess = { results += it })

        assertEquals(listOf("now"), results)
        assertTrue(confirmed.isEmpty())
    }

    @Test
    fun createErrorIsShown() {
        val auth = auth()
        auth.start(
            create = { throw ApiException("INSUFFICIENT_BALANCE", "Số dư không đủ", errorCode = "HYD-41-008") },
            onSuccess = { results += it },
        )

        assertEquals("Số dư không đủ\nMã lỗi: HYD-41-008", auth.state.error)
        assertFalse(auth.state.isSubmitting)
        assertNull(auth.state.fingerprintRequest)
    }

    private fun auth(
        signer: () -> Signature? = { signature },
        confirm: suspend (String, String?, String?) -> String = { id, sig, otp ->
            confirmed += Triple(id, sig, otp)
            "done"
        },
    ) = OrderAuth<SavingOrderStartResponse, String>(
        scope = scope,
        signingMessage = { "HUSTBANK|SAVING|${it.challengeId}".toByteArray(Charsets.UTF_8) },
        confirm = confirm,
        signer = signer,
        sign = { _, _ -> "sig" },
    )

    private fun create(response: SavingOrderStartResponse): suspend (Boolean) -> SavingOrderStartResponse = {
        createdWith += it
        response
    }

    private fun start(method: String) = SavingOrderStartResponse(
        orderId = "SV1", type = "OPEN", accountNumber = null, amount = 1_000_000, authMethod = method,
        challengeId = "ch-1", challenge = "abc", payloadHash = "hash",
        otp = if (method == "OTP") OrderOtpInfo("s***@gmail.com", 6, 300, 60, 5) else null, expiresInSeconds = 300,
    )
}
