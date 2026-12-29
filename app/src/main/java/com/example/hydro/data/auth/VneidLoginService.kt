package com.example.hydro.data.auth

import com.example.hydro.data.api.ApiClient
import com.example.hydro.data.api.ApiException
import com.example.hydro.data.api.AuthApi
import com.example.hydro.data.api.DeviceInfo
import com.example.hydro.data.api.SessionApi
import com.example.hydro.data.api.SsoOtpInfo
import com.example.hydro.data.api.VneidLinkResendRequest
import com.example.hydro.data.api.VneidLinkVerifyRequest
import com.example.hydro.data.api.VneidLoginRequest
import com.example.hydro.data.api.apiCall

/** Kết quả đăng nhập bằng VNeID (API S1). */
sealed interface VneidLoginResult {
    data class LoggedIn(val user: UserProfile) : VneidLoginResult

    /** Lần đầu: phải nhập OTP gửi tới email đã đăng ký với ngân hàng để liên kết. */
    data class LinkRequired(val linkId: String, val otp: SsoOtpInfo?) : VneidLoginResult

    /** Đăng nhập trên máy khác máy đang dùng: phải xác thực OTP và khuôn mặt ([NewDeviceBinding]). */
    data object DeviceVerificationRequired : VneidLoginResult
}

/** Phiên liên kết VNeID đang chờ nhập OTP, chuyển từ màn đăng nhập sang màn OTP. Chỉ nằm trong bộ nhớ. */
object VneidLink {
    @Volatile
    var linkId: String? = null
        private set

    @Volatile
    var otp: SsoOtpInfo? = null
        private set

    fun start(linkId: String, otp: SsoOtpInfo?) {
        this.linkId = linkId
        this.otp = otp
    }

    fun clear() {
        linkId = null
        otp = null
    }
}

/**
 * Gọi API S1 – S3 của auth-service (đăng nhập bằng VNeID). Lỗi thì ném [ApiException].
 * Lỗi trong [LOGIN_INLINE_CODES], [OTP_INLINE_CODES] hiện ngay trên màn; lỗi BE khác hiện popup rồi về màn đăng nhập.
 */
class VneidLoginService(
    private val authApi: AuthApi = ApiClient.auth,
    private val sessionApi: SessionApi = ApiClient.session,
    private val tokens: TokenStore = UserSession.tokens,
    /** Thông tin máy gửi kèm đăng nhập. Test truyền `{ null }` để không gọi Firebase. */
    private val currentDevice: suspend () -> DeviceInfo? = { CurrentDevice.info() },
) {

    /** API S1: gửi `code` VNeID vừa trả về. */
    suspend fun login(code: String, codeVerifier: String, nonce: String): VneidLoginResult {
        val device = currentDevice()
        val response = try {
            apiCall(LOGIN_INLINE_CODES) { authApi.loginWithVneid(VneidLoginRequest(code, codeVerifier, nonce, device)) }
        } catch (e: ApiException) {
            if (e.code == DEVICE_VERIFICATION_REQUIRED && NewDeviceBinding.start(e, username = "")) {
                return VneidLoginResult.DeviceVerificationRequired
            }
            throw e
        }
        return when (response.status) {
            STATUS_LOGGED_IN -> VneidLoginResult.LoggedIn(
                startSession(response.token, fallbackUsername = "", sessionApi, tokens),
            )
            STATUS_LINK_REQUIRED -> VneidLoginResult.LinkRequired(
                linkId = response.linkId ?: throw serverError(),
                otp = response.otp,
            )
            else -> throw serverError()
        }
    }

    /**
     * API S2: OTP đúng thì liên kết xong và đăng nhập luôn. Liên kết xong nhưng đang ở máy mới: trả null,
     * [NewDeviceBinding] đã có phiên xác thực thiết bị.
     */
    suspend fun verifyLink(linkId: String, otp: String): UserProfile? {
        val response = try {
            apiCall(OTP_INLINE_CODES + DEVICE_VERIFICATION_REQUIRED) {
                authApi.verifyVneidLink(VneidLinkVerifyRequest(linkId, otp))
            }
        } catch (e: ApiException) {
            if (e.code == DEVICE_VERIFICATION_REQUIRED) {
                if (NewDeviceBinding.start(e, username = "")) return null
                throw serverError()
            }
            throw e
        }
        return startSession(response, fallbackUsername = "", sessionApi, tokens)
    }

    /** API S3: gửi lại OTP liên kết. */
    suspend fun resendLinkOtp(linkId: String): SsoOtpInfo? =
        apiCall(OTP_INLINE_CODES) { authApi.resendVneidLinkOtp(VneidLinkResendRequest(linkId)) }.otp

    companion object {
        const val STATUS_LOGGED_IN = "LOGGED_IN"
        const val STATUS_LINK_REQUIRED = "LINK_REQUIRED"

        /** Khách xử lý được ngay trên màn đăng nhập (dùng tài khoản khác, mở tài khoản, thử lại). */
        val LOGIN_INLINE_CODES = setOf(
            "SSO_ACCOUNT_NOT_FOUND", "SSO_ALREADY_LINKED", "SSO_INVALID", "SSO_PROVIDER_UNAVAILABLE",
            DEVICE_VERIFICATION_REQUIRED, FACE_REFERENCE_NOT_FOUND,
        )

        /** Khách xử lý được ngay trên màn OTP (nhập lại, chờ gửi lại). */
        val OTP_INLINE_CODES = setOf("OTP_INVALID", "OTP_EXPIRED", "OTP_RESEND_TOO_SOON", "OTP_RESEND_LIMIT")

        private fun serverError() = ApiException(ApiException.SERVER_ERROR, "Hệ thống đang bận, vui lòng thử lại sau.")
    }
}
