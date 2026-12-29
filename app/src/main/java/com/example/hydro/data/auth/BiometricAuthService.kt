package com.example.hydro.data.auth

import com.example.hydro.data.api.ApiClient
import com.example.hydro.data.api.ApiException
import com.example.hydro.data.api.AuthApi
import com.example.hydro.data.api.BiometricChallengeRequest
import com.example.hydro.data.api.BiometricEnrollCompleteRequest
import com.example.hydro.data.api.BiometricEnrollResponse
import com.example.hydro.data.api.BiometricLoginRequest
import com.example.hydro.data.api.SessionApi
import com.example.hydro.data.api.apiCall

/** Challenge đã nhận, kèm nội dung app phải ký. */
data class BiometricChallenge(val challengeId: String, val message: ByteArray)

/**
 * Gọi API B1 – B5 của auth-service (đăng nhập bằng vân tay, đặc tả BE: docs/design/sinh-trac-hoc-thiet-bi.md).
 * Ký bằng khoá Keystore làm ở màn hình (cần hộp quét vân tay), ở đây chỉ gọi API. Lỗi thì ném [ApiException].
 */
class BiometricAuthService(
    private val authApi: AuthApi = ApiClient.auth,
    private val sessionApi: SessionApi = ApiClient.session,
    private val tokens: TokenStore = UserSession.tokens,
    private val deviceId: () -> String = { ApiClient.deviceId },
) {

    /** B1. Gửi OTP email, trả phiên bật (enrollId, challenge, thông tin OTP). */
    suspend fun startEnroll(): BiometricEnrollResponse {
        val response = apiCall(ENROLL_INLINE_CODES) { sessionApi.startBiometricEnroll() }
        if (response.enrollId.isNullOrEmpty() || response.challengeId.isNullOrEmpty() || response.challenge == null) {
            throw serverError()
        }
        return response
    }

    /** Nội dung ký của phiên bật (purpose ENROLL). */
    fun enrollMessage(enroll: BiometricEnrollResponse): ByteArray =
        com.example.hydro.data.biometric.biometricMessage(
            "ENROLL", enroll.challengeId.orEmpty(), enroll.challenge.orEmpty(), deviceId(),
        )

    /** B2. */
    suspend fun completeEnroll(enrollId: String, otp: String, publicKey: String, signature: String) {
        apiCall(ENROLL_INLINE_CODES) {
            sessionApi.completeBiometricEnroll(BiometricEnrollCompleteRequest(enrollId, otp, publicKey, signature))
        }
    }

    /** B3. */
    suspend fun disable() {
        apiCall { sessionApi.disableBiometric() }
    }

    /** B4. Challenge đăng nhập (purpose LOGIN). */
    suspend fun loginChallenge(username: String): BiometricChallenge {
        val response = apiCall(LOGIN_INLINE_CODES) { authApi.biometricChallenge(BiometricChallengeRequest(username)) }
        val challengeId = response.challengeId ?: throw serverError()
        val challenge = response.challenge ?: throw serverError()
        return BiometricChallenge(
            challengeId,
            com.example.hydro.data.biometric.biometricMessage("LOGIN", challengeId, challenge, deviceId()),
        )
    }

    /** B5. Chữ ký đúng: lưu token, lấy họ tên khách. */
    suspend fun login(challengeId: String, signature: String, username: String): UserProfile {
        val response = apiCall(LOGIN_INLINE_CODES) { authApi.biometricLogin(BiometricLoginRequest(challengeId, signature)) }
        return startSession(response, username, sessionApi, tokens)
    }

    companion object {
        const val BIOMETRIC_NOT_ENABLED = "BIOMETRIC_NOT_ENABLED"

        /** Hiện ngay trên màn đăng nhập, khách dùng mật khẩu hoặc thử lại. */
        val LOGIN_INLINE_CODES = setOf(
            BIOMETRIC_NOT_ENABLED, "BIOMETRIC_INVALID", "INVALID_CREDENTIALS", "ACCOUNT_LOCKED",
        )

        /** Hiện ngay trên màn bật vân tay: khách nhập lại OTP hoặc bật lại từ đầu, không bị đăng xuất. */
        val ENROLL_INLINE_CODES = setOf(
            "OTP_INVALID", "OTP_EXPIRED", "OTP_LOCKED", "OTP_RESEND_TOO_SOON", "OTP_RESEND_LIMIT",
            "BIOMETRIC_ENROLL_INVALID", "DEVICE_NOT_TRUSTED",
        )

        private fun serverError() = ApiException(ApiException.SERVER_ERROR, "Hệ thống đang bận, vui lòng thử lại sau.")
    }
}
