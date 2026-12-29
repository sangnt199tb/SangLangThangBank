package com.example.hydro.data.auth

import com.example.hydro.data.api.ApiException
import com.example.hydro.data.api.AuthApi
import com.example.hydro.data.api.CustomerInfo
import com.example.hydro.data.api.CustomerMeResponse
import com.example.hydro.data.api.DeviceBindingRequest
import com.example.hydro.data.api.DeviceBindingStepResponse
import com.example.hydro.data.api.DeviceListResponse
import com.example.hydro.data.api.DeviceOtpVerifyRequest
import com.example.hydro.data.api.LoginRequest
import com.example.hydro.data.api.SessionApi
import com.example.hydro.data.api.SsoLoginResponse
import com.example.hydro.data.api.SsoOtpInfo
import com.example.hydro.data.api.TokenResponse
import com.example.hydro.data.api.VneidLinkResendRequest
import com.example.hydro.data.api.VneidLinkVerifyRequest
import com.example.hydro.data.api.VneidLoginRequest
import com.google.gson.JsonObject
import kotlinx.coroutines.runBlocking
import okhttp3.MultipartBody
import okhttp3.RequestBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test
import retrofit2.Response

class VneidLoginServiceTest {

    private val store = TokenStore { 1_000L }
    private val tokens = TokenResponse("access", "refresh", "Bearer", 900, 1800)
    private val otp = SsoOtpInfo("EMAIL", "ng***@gmail.com", 6, 300, 60, 5)
    private val me = CustomerMeResponse("nguyenvanan", CustomerInfo("CIF1", "NGUYỄN VĂN AN"), emptyList())

    @Test
    fun loggedIn_savesTokensAndReturnsProfile() = runBlocking {
        var sent: VneidLoginRequest? = null
        val service = service(login = { sent = it; SsoLoginResponse("LOGGED_IN", tokens, null, null, null) })

        val result = service.login("code-1", "verifier-1", "nonce-1")

        assertEquals(VneidLoginRequest("code-1", "verifier-1", "nonce-1"), sent)
        assertEquals(VneidLoginResult.LoggedIn(UserProfile("nguyenvanan", "Nguyễn Văn An")), result)
        assertEquals("access", store.get()?.accessToken)
    }

    @Test
    fun linkRequired_returnsLinkWithoutTokens() = runBlocking {
        val service = service(login = { SsoLoginResponse("LINK_REQUIRED", null, "link-1", 600, otp) })

        val result = service.login("code", "verifier", "nonce")

        assertEquals(VneidLoginResult.LinkRequired("link-1", otp), result)
        assertNull(store.get())
    }

    @Test
    fun unknownStatusIsServerError() {
        val service = service(login = { SsoLoginResponse("KHAC", null, null, null, null) })

        val error = assertThrows(ApiException::class.java) { runBlocking { service.login("c", "v", "n") } }

        assertEquals(ApiException.SERVER_ERROR, error.code)
    }

    @Test
    fun linkRequiredWithoutLinkIdIsServerError() {
        val service = service(login = { SsoLoginResponse("LINK_REQUIRED", null, null, null, otp) })

        assertThrows(ApiException::class.java) { runBlocking { service.login("c", "v", "n") } }
    }

    @Test
    fun loggedInButCustomerLookupFailsLeavesNoTokens() {
        val service = service(
            login = { SsoLoginResponse("LOGGED_IN", tokens, null, null, null) },
            me = { throw ApiException("CUSTOMER_NOT_FOUND", "Không có khách") },
        )

        assertThrows(ApiException::class.java) { runBlocking { service.login("c", "v", "n") } }
        assertNull(store.get())
    }

    @Test
    fun verifyLink_savesTokens() = runBlocking {
        var sent: VneidLinkVerifyRequest? = null
        val service = service(verify = { sent = it; tokens })

        val user = service.verifyLink("link-1", "123456")

        assertEquals(VneidLinkVerifyRequest("link-1", "123456"), sent)
        assertEquals("Nguyễn Văn An", user?.fullName)
        assertEquals("refresh", store.get()?.refreshToken)
    }

    @Test
    fun login_newDeviceStartsVerification() = runBlocking {
        NewDeviceBinding.clear()
        val details = JsonObject().apply { addProperty("bindingId", "b-2") }
        val service = service(login = { throw ApiException(DEVICE_VERIFICATION_REQUIRED, "Thiết bị mới", details = details) })

        assertEquals(VneidLoginResult.DeviceVerificationRequired, service.login("code-1", "verifier-1", "nonce-1"))
        assertEquals("b-2", NewDeviceBinding.bindingId)
        assertEquals("", NewDeviceBinding.username)
        NewDeviceBinding.clear()
    }

    @Test
    fun verifyLink_onNewDeviceReturnsNullAndStartsVerification() = runBlocking {
        NewDeviceBinding.clear()
        val details = JsonObject().apply { addProperty("bindingId", "b-3") }
        val service = service(verify = { throw ApiException(DEVICE_VERIFICATION_REQUIRED, "Thiết bị mới", details = details) })

        assertNull(service.verifyLink("link-1", "123456"))
        assertEquals("b-3", NewDeviceBinding.bindingId)
        assertNull(store.get())
        NewDeviceBinding.clear()
    }

    @Test
    fun wrongOtpKeepsNoSession() {
        val service = service(verify = { throw ApiException("OTP_INVALID", "Sai mã", "HYD-36-015") })

        val error = assertThrows(ApiException::class.java) { runBlocking { service.verifyLink("link-1", "000000") } }

        assertEquals("OTP_INVALID", error.code)
        assertNull(store.get())
    }

    @Test
    fun resend_returnsNewOtpInfo() = runBlocking {
        var sent: VneidLinkResendRequest? = null
        val service = service(resend = { sent = it; SsoLoginResponse("LINK_REQUIRED", null, "link-1", 600, otp) })

        assertEquals(otp, service.resendLinkOtp("link-1"))
        assertEquals(VneidLinkResendRequest("link-1"), sent)
    }

    private fun service(
        login: suspend (VneidLoginRequest) -> SsoLoginResponse = { error("không dùng") },
        verify: suspend (VneidLinkVerifyRequest) -> TokenResponse = { error("không dùng") },
        resend: suspend (VneidLinkResendRequest) -> SsoLoginResponse = { error("không dùng") },
        me: suspend () -> CustomerMeResponse = { this.me },
    ) = VneidLoginService(
        authApi = object : AuthApi {
            override suspend fun login(body: LoginRequest): TokenResponse = error("không dùng")
            override suspend fun changeFirstPassword(body: com.example.hydro.data.api.FirstPasswordChangeRequest):
                TokenResponse = error("không dùng")
            override suspend fun loginWithVneid(body: VneidLoginRequest) = login(body)
            override suspend fun verifyVneidLink(body: VneidLinkVerifyRequest) = verify(body)
            override suspend fun resendVneidLinkOtp(body: VneidLinkResendRequest) = resend(body)
            override suspend fun verifyDeviceOtp(body: DeviceOtpVerifyRequest): DeviceBindingStepResponse =
                error("không dùng")
            override suspend fun resendDeviceOtp(body: DeviceBindingRequest): DeviceBindingStepResponse =
                error("không dùng")
            override suspend fun verifyDeviceFace(bindingId: RequestBody, selfie: MultipartBody.Part): TokenResponse =
                error("không dùng")
            override suspend fun biometricChallenge(body: com.example.hydro.data.api.BiometricChallengeRequest):
                com.example.hydro.data.api.BiometricChallengeResponse = error("không dùng")
            override suspend fun biometricLogin(body: com.example.hydro.data.api.BiometricLoginRequest): TokenResponse =
                error("không dùng")
        },
        sessionApi = object : SessionApi {
            override suspend fun logout(): Response<Unit> = Response.success(Unit)
            override suspend fun me() = me()
            override suspend fun devices(): DeviceListResponse = error("không dùng")
            override suspend fun startBiometricEnroll(): com.example.hydro.data.api.BiometricEnrollResponse =
                error("không dùng")
            override suspend fun completeBiometricEnroll(body: com.example.hydro.data.api.BiometricEnrollCompleteRequest) =
                error("không dùng")
            override suspend fun disableBiometric() = error("không dùng")
        },
        tokens = store,
        currentDevice = { null },
    )
}
