package com.example.hydro.data.auth

import com.example.hydro.data.api.ApiException
import com.example.hydro.data.api.AuthApi
import com.example.hydro.data.api.BiometricChallengeRequest
import com.example.hydro.data.api.BiometricChallengeResponse
import com.example.hydro.data.api.BiometricEnrollCompleteRequest
import com.example.hydro.data.api.BiometricEnrollResponse
import com.example.hydro.data.api.BiometricLoginRequest
import com.example.hydro.data.api.CustomerInfo
import com.example.hydro.data.api.CustomerMeResponse
import com.example.hydro.data.api.DeviceBindingRequest
import com.example.hydro.data.api.DeviceBindingStepResponse
import com.example.hydro.data.api.DeviceListResponse
import com.example.hydro.data.api.DeviceOtpVerifyRequest
import com.example.hydro.data.api.FirstPasswordChangeRequest
import com.example.hydro.data.api.LoginRequest
import com.example.hydro.data.api.SessionApi
import com.example.hydro.data.api.TokenResponse
import com.example.hydro.data.api.VneidLinkResendRequest
import com.example.hydro.data.api.VneidLinkVerifyRequest
import com.example.hydro.data.api.VneidLoginRequest
import com.example.hydro.data.biometric.biometricMessage
import kotlinx.coroutines.runBlocking
import okhttp3.MultipartBody
import okhttp3.RequestBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test
import retrofit2.Response

class BiometricAuthServiceTest {

    private val store = TokenStore { 1_000L }
    private val tokens = TokenResponse("access", "refresh", "Bearer", 900, 1800)
    private val me = CustomerMeResponse("nguyenvanan95", CustomerInfo("CIF1", "NGUYỄN VĂN AN"), emptyList())

    @Test
    fun message_matchesBackendFormat() {
        assertEquals(
            "HUSTBANK|LOGIN|c-1|xyz|android-1|",
            String(biometricMessage("LOGIN", "c-1", "xyz", "android-1"), Charsets.UTF_8),
        )
    }

    @Test
    fun loginChallenge_buildsMessageWithDeviceId() = runBlocking {
        var sent: BiometricChallengeRequest? = null
        val service = service(challenge = { sent = it; BiometricChallengeResponse("c-1", "xyz", 120) })

        val challenge = service.loginChallenge("nguyenvanan95")

        assertEquals(BiometricChallengeRequest("nguyenvanan95"), sent)
        assertEquals("c-1", challenge.challengeId)
        assertEquals("HUSTBANK|LOGIN|c-1|xyz|android-1|", String(challenge.message, Charsets.UTF_8))
    }

    @Test
    fun login_savesTokens() = runBlocking {
        var sent: BiometricLoginRequest? = null
        val service = service(login = { sent = it; tokens })

        val user = service.login("c-1", "sig", "nguyenvanan95")

        assertEquals(BiometricLoginRequest("c-1", "sig"), sent)
        assertEquals("Nguyễn Văn An", user.fullName)
        assertEquals("access", store.get()?.accessToken)
    }

    @Test
    fun login_wrongSignatureKeepsNoSession() {
        val service = service(login = { throw ApiException("INVALID_CREDENTIALS", "Sai") })

        assertThrows(ApiException::class.java) { runBlocking { service.login("c-1", "bad", "nguyenvanan95") } }
        assertNull(store.get())
    }

    @Test
    fun enrollMessage_usesEnrollPurpose() = runBlocking {
        val service = service(start = { BiometricEnrollResponse("e-1", "c-2", "abc", 600, null) })

        val enroll = service.startEnroll()

        assertEquals("HUSTBANK|ENROLL|c-2|abc|android-1|", String(service.enrollMessage(enroll), Charsets.UTF_8))
    }

    @Test
    fun completeEnroll_sendsOtpKeyAndSignature() = runBlocking {
        var sent: BiometricEnrollCompleteRequest? = null
        val service = service(complete = { sent = it })

        service.completeEnroll("e-1", "123456", "pub", "sig")

        assertEquals(BiometricEnrollCompleteRequest("e-1", "123456", "pub", "sig"), sent)
    }

    private fun service(
        challenge: suspend (BiometricChallengeRequest) -> BiometricChallengeResponse = { error("không dùng") },
        login: suspend (BiometricLoginRequest) -> TokenResponse = { error("không dùng") },
        start: suspend () -> BiometricEnrollResponse = { error("không dùng") },
        complete: suspend (BiometricEnrollCompleteRequest) -> Unit = { error("không dùng") },
    ) = BiometricAuthService(
        authApi = object : AuthApi {
            override suspend fun login(body: LoginRequest): TokenResponse = error("không dùng")
            override suspend fun changeFirstPassword(body: FirstPasswordChangeRequest): TokenResponse =
                error("không dùng")
            override suspend fun loginWithVneid(body: VneidLoginRequest) = error("không dùng")
            override suspend fun verifyVneidLink(body: VneidLinkVerifyRequest): TokenResponse = error("không dùng")
            override suspend fun resendVneidLinkOtp(body: VneidLinkResendRequest) = error("không dùng")
            override suspend fun verifyDeviceOtp(body: DeviceOtpVerifyRequest): DeviceBindingStepResponse =
                error("không dùng")
            override suspend fun resendDeviceOtp(body: DeviceBindingRequest): DeviceBindingStepResponse =
                error("không dùng")
            override suspend fun verifyDeviceFace(bindingId: RequestBody, selfie: MultipartBody.Part): TokenResponse =
                error("không dùng")
            override suspend fun biometricChallenge(body: BiometricChallengeRequest) = challenge(body)
            override suspend fun biometricLogin(body: BiometricLoginRequest) = login(body)
        },
        sessionApi = object : SessionApi {
            override suspend fun logout(): Response<Unit> = Response.success(Unit)
            override suspend fun me() = me
            override suspend fun devices(): DeviceListResponse = error("không dùng")
            override suspend fun startBiometricEnroll() = start()
            override suspend fun completeBiometricEnroll(body: BiometricEnrollCompleteRequest) = complete(body)
            override suspend fun disableBiometric() = error("không dùng")
        },
        tokens = store,
        deviceId = { "android-1" },
    )
}
