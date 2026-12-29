package com.example.hydro.data.auth

import com.example.hydro.data.api.ApiException
import com.example.hydro.data.api.AuthApi
import com.example.hydro.data.api.CustomerMeResponse
import com.example.hydro.data.api.DeviceBindingRequest
import com.example.hydro.data.api.DeviceBindingStepResponse
import com.example.hydro.data.api.DeviceItem
import com.example.hydro.data.api.DeviceListResponse
import com.example.hydro.data.api.DeviceOtpVerifyRequest
import com.example.hydro.data.api.FirstPasswordChangeRequest
import com.example.hydro.data.api.LoginRequest
import com.example.hydro.data.api.SessionApi
import com.example.hydro.data.api.SsoOtpInfo
import com.example.hydro.data.api.TokenResponse
import com.example.hydro.data.api.VneidLinkResendRequest
import com.example.hydro.data.api.VneidLinkVerifyRequest
import com.example.hydro.data.api.VneidLoginRequest
import kotlinx.coroutines.runBlocking
import okhttp3.MultipartBody
import okhttp3.RequestBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import retrofit2.Response

class NewDeviceServiceTest {

    private val otp = SsoOtpInfo("EMAIL", "ng***@gmail.com", 6, 300, 60, 5)

    @Test
    fun verifyOtp_sendsBindingIdAndCode() = runBlocking {
        var sent: DeviceOtpVerifyRequest? = null
        val service = service(verify = { sent = it; DeviceBindingStepResponse("b-1", "OTP_VERIFIED", null) })

        service.verifyOtp("b-1", "123456")

        assertEquals(DeviceOtpVerifyRequest("b-1", "123456"), sent)
    }

    @Test
    fun verifyOtp_wrongCodeIsThrown() {
        val service = service(verify = { throw ApiException("OTP_INVALID", "Sai mã") })

        val error = assertThrows(ApiException::class.java) { runBlocking { service.verifyOtp("b-1", "000000") } }

        assertEquals("OTP_INVALID", error.code)
    }

    @Test
    fun resend_returnsNewOtpInfo() = runBlocking {
        var sent: DeviceBindingRequest? = null
        val service = service(resend = { sent = it; DeviceBindingStepResponse("b-1", "OTP_SENT", otp) })

        assertEquals(otp, service.resendOtp("b-1"))
        assertEquals(DeviceBindingRequest("b-1"), sent)
    }

    @Test
    fun devices_emptyWhenServerReturnsNoList() = runBlocking {
        assertEquals(emptyList<DeviceItem>(), service(devices = { DeviceListResponse(null) }).devices())
    }

    private fun service(
        verify: suspend (DeviceOtpVerifyRequest) -> DeviceBindingStepResponse = { error("không dùng") },
        resend: suspend (DeviceBindingRequest) -> DeviceBindingStepResponse = { error("không dùng") },
        devices: suspend () -> DeviceListResponse = { error("không dùng") },
    ) = NewDeviceService(
        authApi = object : AuthApi {
            override suspend fun login(body: LoginRequest): TokenResponse = error("không dùng")
            override suspend fun changeFirstPassword(body: FirstPasswordChangeRequest): TokenResponse =
                error("không dùng")
            override suspend fun loginWithVneid(body: VneidLoginRequest) = error("không dùng")
            override suspend fun verifyVneidLink(body: VneidLinkVerifyRequest): TokenResponse = error("không dùng")
            override suspend fun resendVneidLinkOtp(body: VneidLinkResendRequest) = error("không dùng")
            override suspend fun verifyDeviceOtp(body: DeviceOtpVerifyRequest) = verify(body)
            override suspend fun resendDeviceOtp(body: DeviceBindingRequest) = resend(body)
            override suspend fun verifyDeviceFace(bindingId: RequestBody, selfie: MultipartBody.Part): TokenResponse =
                error("không dùng")
            override suspend fun biometricChallenge(body: com.example.hydro.data.api.BiometricChallengeRequest):
                com.example.hydro.data.api.BiometricChallengeResponse = error("không dùng")
            override suspend fun biometricLogin(body: com.example.hydro.data.api.BiometricLoginRequest): TokenResponse =
                error("không dùng")
        },
        sessionApi = object : SessionApi {
            override suspend fun logout(): Response<Unit> = Response.success(Unit)
            override suspend fun me(): CustomerMeResponse = error("không dùng")
            override suspend fun devices() = devices()
            override suspend fun startBiometricEnroll(): com.example.hydro.data.api.BiometricEnrollResponse =
                error("không dùng")
            override suspend fun completeBiometricEnroll(body: com.example.hydro.data.api.BiometricEnrollCompleteRequest) =
                error("không dùng")
            override suspend fun disableBiometric() = error("không dùng")
        },
        tokens = TokenStore { 1_000L },
    )
}
