package com.example.hydro.data.api

import okhttp3.MultipartBody
import okhttp3.RequestBody
import okhttp3.ResponseBody
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Headers
import retrofit2.http.Multipart
import retrofit2.http.POST
import retrofit2.http.Part
import retrofit2.http.Path

/**
 * 9 API mở tài khoản trực tuyến của BE (onboard-client v1), gọi theo đúng thứ tự.
 * Đặc tả: D:\code\ebank-system\docs\api\onboarding-api.md. Từ API 3 trở đi phải gửi `transactionId`
 * (API 2 trả về) trong body; với API multipart là một part dạng chữ tên `transactionId`.
 */
interface OnboardingApi {

    /** API 1. Lấy captcha. Mỗi captcha chỉ dùng được một lần, kể cả khi nhập sai. */
    @GET("onboard-client/v1/captcha")
    suspend fun captcha(): CaptchaResponse

    /** D0. Phiên bản đang hiệu lực của điều khoản, đồng ý xử lý dữ liệu cá nhân, bản mẫu hợp đồng. */
    @GET("onboard-client/v1/documents")
    suspend fun documents(): DocumentListResponse

    /** D1. Tệp PDF văn bản không có thông tin khách. Lỗi: body JSON như mọi API. */
    @Headers("Accept: application/pdf, application/json")
    @GET("onboard-client/v1/documents/{type}/{version}")
    suspend fun document(@Path("type") type: String, @Path("version") version: String): Response<ResponseBody>

    /**
     * 7a. Hợp đồng mở tài khoản có thông tin khách (PDF). Header `X-Contract-Hash` gửi lại ở API 8.
     * Đặc tả: D:\code\ebank-system\docs\design\hop-dong-mo-tai-khoan.md
     */
    @Headers("Accept: application/pdf, application/json")
    @POST("onboard-client/v1/onboarding/contract")
    suspend fun contract(@Body body: TransactionRequest): Response<ResponseBody>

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

    /** API 6a. Gửi dữ liệu gốc của chip vừa quét, server xác minh, so với OCR rồi trả thông tin để hiển thị. */
    @POST("onboard-client/v1/onboarding/chip")
    suspend fun saveChip(@Body body: ChipSaveRequest): ChipSaveResponse

    /** API 8. Khách xác nhận thông tin. Server dùng dữ liệu đã xác minh ở API 6a. */
    @POST("onboard-client/v1/onboarding/confirm")
    suspend fun confirm(@Body body: ConfirmRequest): ConfirmResponse

    /** API 9. Tạo tài khoản đăng nhập. Không trả token: xong thì app chuyển sang màn đăng nhập. */
    @POST("onboard-client/v1/onboarding/register")
    suspend fun register(@Body body: RegisterRequest): RegisterResponse

    // Xác thực qua VNeID (thay cho chụp CCCD, quét chip, so khuôn mặt): D:\code\ebank-system\docs\design\onboard-vneid.md

    /** V1. Gửi nội dung QR trên mặt trước CCCD. Server trả số CCCD đã che và họ tên để khách kiểm tra. */
    @POST("onboard-client/v1/onboarding/vneid/id-qr")
    suspend fun scanIdQr(@Body body: VneidQrRequest): VneidQrResponse

    /** V2. Đồng ý điều khoản dữ liệu sinh trắc học và gửi ảnh khuôn mặt. */
    @Multipart
    @POST("onboard-client/v1/onboarding/vneid/face")
    suspend fun uploadVneidFace(
        @Part("transactionId") transactionId: RequestBody,
        @Part selfie: MultipartBody.Part,
        @Part("termsAccepted") termsAccepted: RequestBody,
    ): StepResponse

    /** V3. Chọn tên đăng nhập, server tạo yêu cầu chia sẻ trên VNeID. Kết quả mở tài khoản gửi qua email. */
    @POST("onboard-client/v1/onboarding/vneid/submit")
    suspend fun submitVneid(@Body body: VneidSubmitRequest): VneidSubmitResponse

    /** V4. Trạng thái hồ sơ (chờ đồng ý, đang xử lý, kết quả). App hỏi định kỳ ở màn chờ. */
    @POST("onboard-client/v1/onboarding/vneid/status")
    suspend fun getVneidStatus(@Body body: TransactionRequest): VneidStatusResponse
}

data class VneidQrRequest(val transactionId: String, val qrData: String)

data class VneidQrResponse(
    val step: String?,
    val transactionId: String?,
    /** Ví dụ "001******345". */
    val maskedIdNumber: String?,
    val fullName: String?,
)

data class VneidStatusResponse(val state: String?, val message: LocalizedText?)

data class VneidSubmitRequest(
    val transactionId: String,
    val username: String,
    /** Phiên bản bản mẫu hợp đồng (CONTRACT_SAMPLE) khách đã xem và tích đồng ý. */
    val contractVersion: String,
)

data class VneidSubmitResponse(
    val step: String?,
    val transactionId: String?,
    /** Thời gian khách còn để đồng ý trên VNeID. */
    val expiresInSeconds: Long?,
    val message: LocalizedText?,
)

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
    /** Phiên bản điều khoản dịch vụ khách đã tích đồng ý (lấy ở D0). */
    val termsVersion: String,
    /** Phiên bản văn bản đồng ý xử lý dữ liệu cá nhân khách đã tích đồng ý (lấy ở D0). */
    val privacyVersion: String,
    /** FCM token để nhận thông báo kết quả. null: máy không có Google Play Services. */
    val pushToken: String? = null,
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

data class ChipSaveRequest(
    val transactionId: String,
    val sod: String,
    val dg2: String,
    val dg13: String,
)

data class ChipSaveResponse(
    val step: String?,
    val transactionId: String?,
    val citizen: ChipCitizen?,
    /** Các trường chip không có, server lấy từ OCR. */
    val filledFromOcr: List<String>?,
)

/** Thông tin công dân server trả ở API 6a. Ngày dạng "dd/MM/yyyy", giới tính "MALE" hoặc "FEMALE". */
data class ChipCitizen(
    val idNumber: String?,
    val oldIdNumber: String?,
    val fullName: String?,
    val dateOfBirth: String?,
    val gender: String?,
    val nationality: String?,
    val ethnicity: String?,
    val religion: String?,
    val placeOfOrigin: String?,
    val placeOfResidence: String?,
    val personalIdentification: String?,
    val issueDate: String?,
    val expiryDate: String?,
    val fatherName: String?,
    val motherName: String?,
)

data class ConfirmRequest(
    val transactionId: String,
    val confirmed: Boolean,
    /** Header `X-Contract-Hash` của API 7a: khách đồng ý đúng tệp hợp đồng đã xem. */
    val contractHash: String,
)

data class DocumentListResponse(val documents: List<DocumentInfo>?)

/** Một văn bản: loại (TERMS, PRIVACY, CONTRACT_SAMPLE), phiên bản đang hiệu lực, tên hiển thị. */
data class DocumentInfo(
    val type: String?,
    val version: String?,
    val title: String?,
    val sha256: String?,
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
