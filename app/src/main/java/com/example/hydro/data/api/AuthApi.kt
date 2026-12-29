package com.example.hydro.data.api

import okhttp3.MultipartBody
import okhttp3.RequestBody
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.Multipart
import retrofit2.http.POST
import retrofit2.http.Part
import java.math.BigDecimal

/**
 * API không cần access token. Đặc tả: D:\code\ebank-system\docs\api\auth-api.md.
 * API refresh gọi riêng trong [AuthInterceptor] vì phải chạy đồng bộ.
 */
interface AuthApi {

    /** API 1. Đăng nhập bằng tên đăng nhập và mật khẩu. */
    @POST("auth-client/v1/auth/login")
    suspend fun login(@Body body: LoginRequest): TokenResponse

    /** API S1. Đăng nhập bằng `code` VNeID vừa trả về. */
    /** Đổi mật khẩu tạm (tài khoản mở qua VNeID) bằng changeToken nhận ở lỗi PASSWORD_CHANGE_REQUIRED. */
    @POST("auth-client/v1/auth/password/first-change")
    suspend fun changeFirstPassword(@Body body: FirstPasswordChangeRequest): TokenResponse

    @POST("auth-client/v1/auth/sso/vneid")
    suspend fun loginWithVneid(@Body body: VneidLoginRequest): SsoLoginResponse

    /** API S2. Nhập OTP để liên kết VNeID lần đầu. */
    @POST("auth-client/v1/auth/sso/vneid/link/verify")
    suspend fun verifyVneidLink(@Body body: VneidLinkVerifyRequest): TokenResponse

    /** API S3. Gửi lại OTP liên kết. */
    @POST("auth-client/v1/auth/sso/vneid/link/resend")
    suspend fun resendVneidLinkOtp(@Body body: VneidLinkResendRequest): SsoLoginResponse

    /** API D1. Nhập OTP xác thực thiết bị mới (đăng nhập trên máy khác máy đang dùng). */
    @POST("auth-client/v1/auth/device/otp/verify")
    suspend fun verifyDeviceOtp(@Body body: DeviceOtpVerifyRequest): DeviceBindingStepResponse

    /** API D2. Gửi lại OTP xác thực thiết bị mới. */
    @POST("auth-client/v1/auth/device/otp/resend")
    suspend fun resendDeviceOtp(@Body body: DeviceBindingRequest): DeviceBindingStepResponse

    /** API D3. Chụp khuôn mặt: khớp thì máy này thành thiết bị đang dùng, máy cũ bị đăng xuất, trả token. */
    @Multipart
    @POST("auth-client/v1/auth/device/face")
    suspend fun verifyDeviceFace(
        @Part("bindingId") bindingId: RequestBody,
        @Part selfie: MultipartBody.Part,
    ): TokenResponse

    /** API B4. Lấy challenge để đăng nhập bằng vân tay. */
    @POST("auth-client/v1/auth/biometric/challenge")
    suspend fun biometricChallenge(@Body body: BiometricChallengeRequest): BiometricChallengeResponse

    /** API B5. Gửi chữ ký challenge, nhận token. */
    @POST("auth-client/v1/auth/biometric/login")
    suspend fun biometricLogin(@Body body: BiometricLoginRequest): TokenResponse
}

/** API cần access token, [AuthInterceptor] tự gắn token và tự refresh. */
interface SessionApi {

    /** API 3. Thu hồi mọi phiên của khách. Thành công trả 204, không có body. */
    @POST("auth-client/v1/auth/logout")
    suspend fun logout(): Response<Unit>

    /** Thông tin của khách đang đăng nhập. Đặc tả: D:\code\ebank-system\docs\api\customer-api.md. */
    @GET("customer-client/v1/customers/me")
    suspend fun me(): CustomerMeResponse

    /** API D4. Thiết bị đang dùng và các máy đã gỡ gần nhất. */
    @GET("auth-client/v1/devices")
    suspend fun devices(): DeviceListResponse

    /** API B1. Bắt đầu bật vân tay: gửi OTP email, nhận challenge. */
    @POST("auth-client/v1/biometric/enroll")
    suspend fun startBiometricEnroll(): BiometricEnrollResponse

    /** API B2. OTP, khoá công khai, chữ ký. Thành công trả 204. */
    @POST("auth-client/v1/biometric/enroll/complete")
    suspend fun completeBiometricEnroll(@Body body: BiometricEnrollCompleteRequest)

    /** API B3. Tắt vân tay. Thành công trả 204. */
    @DELETE("auth-client/v1/biometric")
    suspend fun disableBiometric()
}

/** Thông tin máy gửi kèm khi đăng nhập: BE lưu để báo khách (email, thông báo đẩy) và gửi thông báo tới máy này. */
data class DeviceInfo(
    val deviceName: String?,
    val osVersion: String?,
    val appVersion: String?,
    /** FCM token. Không lấy được thì null. */
    val pushToken: String?,
)

data class LoginRequest(val username: String, val password: String, val device: DeviceInfo? = null)

data class FirstPasswordChangeRequest(val changeToken: String, val newPassword: String)

data class RefreshRequest(val refreshToken: String)

data class VneidLoginRequest(
    val code: String,
    val codeVerifier: String,
    val nonce: String,
    val device: DeviceInfo? = null,
)

data class DeviceOtpVerifyRequest(val bindingId: String, val otp: String)

data class DeviceBindingRequest(val bindingId: String)

/** `step`: OTP_SENT (gửi lại OTP, có `otp`) hoặc OTP_VERIFIED (sang bước chụp khuôn mặt). */
data class DeviceBindingStepResponse(val bindingId: String?, val step: String?, val otp: SsoOtpInfo?)

data class DeviceListResponse(val devices: List<DeviceItem>?)

data class BiometricChallengeRequest(val username: String)

data class BiometricLoginRequest(val challengeId: String, val signature: String)

data class BiometricChallengeResponse(val challengeId: String?, val challenge: String?, val expiresInSeconds: Long?)

data class BiometricEnrollResponse(
    val enrollId: String?,
    val challengeId: String?,
    val challenge: String?,
    val expiresInSeconds: Long?,
    val otp: SsoOtpInfo?,
)

data class BiometricEnrollCompleteRequest(
    val enrollId: String,
    val otp: String,
    /** Khoá công khai X.509, base64. */
    val publicKey: String,
    val signature: String,
)

/** `status`: TRUSTED (máy đang dùng), REVOKED (đã gỡ, lý do `revokeReason`: REPLACED, STAFF_LOCK). */
data class DeviceItem(
    val deviceName: String?,
    val osVersion: String?,
    val appVersion: String?,
    val status: String?,
    /** Là máy đang cầm. */
    val current: Boolean?,
    val boundAt: String?,
    val lastSeenAt: String?,
    val revokedAt: String?,
    val revokeReason: String?,
    /** Máy đang dùng đã bật đăng nhập bằng vân tay. */
    val biometricEnabled: Boolean? = null,
)

data class VneidLinkVerifyRequest(val linkId: String, val otp: String)

data class VneidLinkResendRequest(val linkId: String)

/** `status`: LOGGED_IN (có `token`) hoặc LINK_REQUIRED (có `linkId`, `otp`). */
data class SsoLoginResponse(
    val status: String?,
    val token: TokenResponse?,
    val linkId: String?,
    val expiresInSeconds: Long?,
    val otp: SsoOtpInfo?,
)

/** Thông tin OTP đã gửi (liên kết VNeID, xác thực thiết bị mới). */
data class SsoOtpInfo(
    val channel: String?,
    val maskedRecipient: String?,
    val length: Int?,
    val expiresInSeconds: Int?,
    val resendAfterSeconds: Int?,
    val maxAttempts: Int?,
)

data class TokenResponse(
    val accessToken: String?,
    val refreshToken: String?,
    val tokenType: String?,
    /** Thời hạn của access token (giây). */
    val expiresInSeconds: Long?,
    val refreshExpiresInSeconds: Long?,
)

/** Chỉ khai các trường app đang dùng. Trường không có dữ liệu thì server không trả. */
data class CustomerMeResponse(
    val username: String?,
    val customer: CustomerInfo?,
    val accounts: List<CustomerAccount>?,
    /** Đang nhận sao kê qua email hằng tháng (null: BE cũ, coi như bật). */
    val statementEmailEnabled: Boolean? = null,
)

data class CustomerInfo(val cif: String?, val fullName: String?)

data class CustomerAccount(
    val accountNumber: String?,
    val accountType: String?,
    val currency: String?,
    val balance: BigDecimal?,
    val availableBalance: BigDecimal?,
    val status: String?,
    /** Tên gợi nhớ khách đặt khi mở thêm tài khoản. */
    val nickname: String? = null,
    /** Hạng số đẹp: STANDARD, NICE, VERY_NICE, VIP. Tài khoản mở lúc onboard: null. */
    val numberTier: String? = null,
)
