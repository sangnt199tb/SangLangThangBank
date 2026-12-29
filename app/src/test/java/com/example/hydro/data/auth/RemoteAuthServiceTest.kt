package com.example.hydro.data.auth

import com.example.hydro.data.api.ApiException
import com.example.hydro.data.api.AuthApi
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
import com.google.gson.JsonObject
import kotlinx.coroutines.runBlocking
import okhttp3.MultipartBody
import okhttp3.RequestBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.Response
import java.io.IOException

class RemoteAuthServiceTest {

    private val store = TokenStore { 1_000L }
    private val okTokens = TokenResponse("access", "refresh", "Bearer", 900, 1800)
    private val me = CustomerMeResponse("nguyenvanan", CustomerInfo("CIF1", "NGUYỄN VĂN AN"), emptyList())

    @Test
    fun login_savesTokensAndReturnsDisplayName() = runBlocking {
        var sent: LoginRequest? = null
        val service = service(login = { sent = it; okTokens })

        val result = service.login("nguyenvanan", "Matkhau@2026")

        assertEquals(LoginRequest("nguyenvanan", "Matkhau@2026"), sent)
        assertEquals(LoginResult.Success(UserProfile("nguyenvanan", "Nguyễn Văn An")), result)
        assertEquals("access", store.get()?.accessToken)
        assertEquals(901_000L, store.get()?.expiresAtMillis)
    }

    @Test
    fun login_newDeviceStartsVerification() = runBlocking {
        NewDeviceBinding.clear()
        val details = JsonObject().apply {
            addProperty("bindingId", "b-1")
            addProperty("maskedEmail", "ng***@gmail.com")
            add("otp", JsonObject().apply {
                addProperty("length", 6)
                addProperty("resendAfterSeconds", 60)
            })
        }
        val service = service(login = {
            throw ApiException(DEVICE_VERIFICATION_REQUIRED, "Thiết bị mới", details = details)
        })

        val result = service.login("nguyenvanan", "Matkhau@2026")

        assertEquals(LoginResult.DeviceVerificationRequired, result)
        assertEquals("b-1", NewDeviceBinding.bindingId)
        assertEquals("ng***@gmail.com", NewDeviceBinding.maskedEmail)
        assertEquals(60, NewDeviceBinding.otp?.resendAfterSeconds)
        assertEquals("nguyenvanan", NewDeviceBinding.username)
        assertNull(store.get())
        NewDeviceBinding.clear()
    }

    @Test
    fun login_newDeviceWithoutBindingIdFails() = runBlocking {
        NewDeviceBinding.clear()
        val service = service(login = { throw ApiException(DEVICE_VERIFICATION_REQUIRED, "Thiết bị mới") })

        assertTrue(service.login("a", "b") is LoginResult.Failed)
        assertNull(NewDeviceBinding.bindingId)
    }

    @Test
    fun login_wrongPasswordShowsServerMessage() = runBlocking {
        val service = service(login = { throw ApiException("INVALID_CREDENTIALS", "Sai thông tin", "HYD-36-005") })

        val result = service.login("a", "b") as LoginResult.Failed

        assertEquals("Sai thông tin\nMã lỗi: HYD-36-005", result.message)
        assertNull(store.get())
    }

    @Test
    fun login_customerLookupFailedLeavesNoTokens() = runBlocking {
        val service = service(me = { throw ApiException("CUSTOMER_NOT_FOUND", "Không có khách") })

        assertTrue(service.login("a", "b") is LoginResult.Failed)
        assertNull(store.get())
    }

    @Test
    fun login_responseWithoutTokensFails() = runBlocking {
        val service = service(login = { TokenResponse(null, null, null, null, null) })

        assertTrue(service.login("a", "b") is LoginResult.Failed)
        assertNull(store.get())
    }

    @Test
    fun login_usesUsernameWhenCustomerHasNoName() = runBlocking {
        val service = service(me = { CustomerMeResponse(null, null, null) })

        assertEquals(LoginResult.Success(UserProfile("abc", "abc")), service.login("abc", "b"))
    }

    @Test
    fun logout_ignoresErrorsAndLeavesClearingToCaller() = runBlocking {
        store.save(AuthTokens("a", "r", 9_000))
        val service = service(logout = { throw IOException("mất mạng") })

        service.logout()

        assertNotNull(store.get())
    }

    @Test
    fun login_tempPasswordAsksForNewPasswordThenLogsIn() = runBlocking {
        val details = com.google.gson.JsonObject().apply { addProperty("changeToken", "tok-1") }
        var sent: FirstPasswordChangeRequest? = null
        val service = service(
            login = { throw ApiException("PASSWORD_CHANGE_REQUIRED", "Đổi mật khẩu", "HYD-36-031", details) },
            firstChange = { sent = it; okTokens },
        )

        assertEquals(LoginResult.PasswordChangeRequired, service.login("nguyenvanan", "Tam@2026abcdXYZ1"))
        assertNull(store.get())
        assertEquals("nguyenvanan", FirstPasswordChange.username)

        val result = service.changeFirstPassword("Moi@2026pass")

        assertEquals(FirstPasswordChangeRequest("tok-1", "Moi@2026pass"), sent)
        assertEquals(LoginResult.Success(UserProfile("nguyenvanan", "Nguyễn Văn An")), result)
        assertNull(FirstPasswordChange.changeToken)
        assertEquals("access", store.get()?.accessToken)
    }

    @Test
    fun changeFirstPassword_withoutTokenFails() = runBlocking {
        FirstPasswordChange.clear()
        assertTrue(service().changeFirstPassword("Moi@2026pass") is LoginResult.Failed)
    }

    private fun service(
        login: suspend (LoginRequest) -> TokenResponse = { okTokens },
        firstChange: suspend (FirstPasswordChangeRequest) -> TokenResponse = { error("không dùng") },
        me: suspend () -> CustomerMeResponse = { this.me },
        logout: suspend () -> Response<Unit> = { Response.success(Unit) },
    ) = RemoteAuthService(
        authApi = object : AuthApi {
            override suspend fun login(body: LoginRequest) = login(body)
            override suspend fun changeFirstPassword(body: FirstPasswordChangeRequest) = firstChange(body)
            override suspend fun loginWithVneid(body: VneidLoginRequest) = error("không dùng")
            override suspend fun verifyVneidLink(body: VneidLinkVerifyRequest) = error("không dùng")
            override suspend fun resendVneidLinkOtp(body: VneidLinkResendRequest) = error("không dùng")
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
            override suspend fun logout() = logout()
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
