package com.example.hydro.data.api

import okhttp3.MultipartBody
import okhttp3.RequestBody
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Multipart
import retrofit2.http.POST
import retrofit2.http.Part

/**
 * 9 API mở tài khoản trực tuyến của BE (onboard-client v1), gọi theo đúng thứ tự.
 * Đặc tả: D:\code\ebank-system\docs\api\onboarding-api.md. Từ API 3 trở đi phải gửi `transactionId`
 * (API 2 trả về) trong body; với API multipart là một part dạng chữ tên `transactionId`.
 */
interface OnboardingApi {

    /** API 1. Lấy captcha. Mỗi captcha chỉ dùng được một lần, kể cả khi nhập sai. */
    @GET("onboard-client/v1/captcha")
    suspend fun captcha(): CaptchaResponse

    /** API 2. Kiểm tra thông tin khách nhập, tạo giao dịch. */
    @POST("onboard-client/v1/onboarding/check")
    suspend fun check(@Body body: CheckRequest): StepResponse

    /** API 3. Gửi OTP qua email (cả lần đầu và khi bấm "Gửi lại mã"). */
    @POST("onboard-client/v1/onboarding/otp/send")
    suspend fun sendOtp(@Body body: TransactionRequest): OtpSendResponse

    /** API 4. Xác thực OTP. */
    @POST("onboard-client/v1/onboarding/otp/verify")
    suspend fun verifyOtp(@Body body: OtpVerifyRequest): StepResponse

    /** API 5. Tải ảnh CCCD 2 mặt (JPEG). */
    @Multipart
    @POST("onboard-client/v1/onboarding/id-card")
    suspend fun uploadIdCard(
        @Part("transactionId") transactionId: RequestBody,
        @Part front: MultipartBody.Part,
        @Part back: MultipartBody.Part,
    ): StepResponse

    /** API 6. Server đọc chữ trên 2 ảnh vừa tải (OCR). */
    @POST("onboard-client/v1/onboarding/id-card/ocr")
    suspend fun readIdCard(@Body body: TransactionRequest): OcrResponse

    /** API 7. So ảnh khuôn mặt khách vừa chụp với ảnh chân dung đọc từ chip. */
    @Multipart
    @POST("onboard-client/v1/onboarding/face/compare")
    suspend fun compareFace(
        @Part("transactionId") transactionId: RequestBody,
        @Part selfie: MultipartBody.Part,
        @Part chipPortrait: MultipartBody.Part,
    ): StepResponse

    /** API 8. Gửi thông tin đọc từ chip mà khách đã xác nhận. */
    @POST("onboard-client/v1/onboarding/confirm")
    suspend fun confirm(@Body body: ConfirmRequest): ConfirmResponse

    /** API 9. Tạo tài khoản đăng nhập. Không trả token: xong thì app chuyển sang màn đăng nhập. */
    @POST("onboard-client/v1/onboarding/register")
    suspend fun register(@Body body: RegisterRequest): RegisterResponse
}

// Dữ liệu gửi đi và nhận về. Trường nào server có thể trả null thì khai báo kiểu có dấu "?".

data class CaptchaResponse(
    val captchaId: String,
    /** Ảnh PNG dạng base64, không có tiền tố "data:". */
    val imageBase64: String,
    val expiresInSeconds: Int,
)

data class CheckRequest(
    val email: String,
    val phone: String,
    val misCode: String?,
    val captchaId: String,
    val captchaAnswer: String,
    val termsVersion: String,
)

data class TransactionRequest(val transactionId: String)

/** Response chung: bước hiện tại của giao dịch (ví dụ "OTP_VERIFIED") và mã giao dịch. */
data class StepResponse(val step: String?, val transactionId: String)

data class OtpSendResponse(val step: String?, val transactionId: String?, val otp: OtpInfo?)

data class OtpInfo(
    /** Kênh nhận mã, hiện chỉ có "EMAIL". */
    val channel: String?,
    /** Nơi nhận mã đã che bớt, ví dụ "ng***@example.com". */
    val maskedRecipient: String?,
    val length: Int,
    val expiresInSeconds: Int,
    /** Số giây phải chờ trước khi cho gửi lại mã. */
    val resendAfterSeconds: Int,
    /** Số lần nhập sai tối đa cho mỗi mã. */
    val maxAttempts: Int,
)

data class OtpVerifyRequest(val transactionId: String, val otp: String)

data class OcrResponse(val step: String?, val transactionId: String?, val idCard: IdCardOcr?)

/** Thông tin server đọc được trên ảnh CCCD. Ngày dạng "dd/MM/yyyy". Trường nào không đọc được thì null. */
data class IdCardOcr(
    val cardType: String?,
    val idNumber: String?,
    val oldIdNumber: String?,
    val fullName: String?,
    val dateOfBirth: String?,
    val gender: String?,
    val nationality: String?,
    val placeOfOrigin: String?,
    val placeOfResidence: String?,
    val placeOfBirth: String?,
    /** null nếu thẻ không thời hạn. */
    val expiryDate: String?,
    val issueDate: String?,
    val issuePlace: String?,
    val personalIdentification: String?,
)

data class ConfirmRequest(
    val transactionId: String,
    val confirmed: Boolean,
    val citizen: CitizenRequest,
)

/** Thông tin công dân đọc từ chip gửi ở API 8. Ngày dạng "dd/MM/yyyy", giới tính "MALE" hoặc "FEMALE". */
data class CitizenRequest(
    val idNumber: String,
    val oldIdNumber: String?,
    val fullName: String,
    val dateOfBirth: String,
    val gender: String,
    val nationality: String,
    val ethnicity: String?,
    val religion: String?,
    val placeOfOrigin: String,
    val placeOfResidence: String,
    val personalIdentification: String?,
    val issueDate: String,
    val expiryDate: String?,
    val fatherName: String?,
    val motherName: String?,
)

data class ConfirmResponse(
    val step: String?,
    val transactionId: String?,
    /** Tên đăng nhập gợi ý (hiện là số điện thoại). */
    val suggestedUsername: String?,
)

data class RegisterRequest(val transactionId: String, val username: String, val password: String)

data class RegisterResponse(
    /**
     * "REGISTERED", hoặc "PENDING_REVIEW" nếu hồ sơ cần nhân viên duyệt tay (CCCD trúng danh sách đen,
     * khuôn mặt khớp sát ngưỡng). Chờ duyệt thì chưa đăng nhập được, kết quả gửi qua email.
     */
    val step: String?,
    val transactionId: String?,
    val username: String?,
    val fullName: String?,
    /** Chỉ có khi "REGISTERED". */
    val accountNumber: String?,
    /** Chỉ có khi "PENDING_REVIEW": câu báo hồ sơ đang được xem xét. */
    val message: LocalizedText?,
)
