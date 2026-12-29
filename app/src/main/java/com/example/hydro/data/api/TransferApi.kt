package com.example.hydro.data.api

import okhttp3.MultipartBody
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.Multipart
import retrofit2.http.POST
import retrofit2.http.Part
import retrofit2.http.Path

/**
 * Chuyển tiền nội bộ HUST Bank (T1 – T4, đặc tả BE: docs/design/chuyen-tien-noi-bo.md). Cần access token,
 * [AuthInterceptor] tự gắn.
 */
interface TransferApi {

    /** T1. Tra người nhận theo số tài khoản hoặc số điện thoại. */
    @POST("transfer-client/v1/recipients/lookup")
    suspend fun lookup(@Body body: RecipientLookupRequest): RecipientResponse

    /** T2. Tạo lệnh. [idempotencyKey]: mỗi lần bấm "Chuyển tiền" một giá trị, gửi lại (mất mạng) giữ nguyên. */
    @POST("transfer-client/v1/transfers")
    suspend fun create(
        @Header("Idempotency-Key") idempotencyKey: String,
        @Body body: TransferCreateRequest,
    ): TransferStartResponse

    /** T3. Xác nhận bằng chữ ký vân tay hoặc OTP. */
    @POST("transfer-client/v1/transfers/{transferId}/confirm")
    suspend fun confirm(@Path("transferId") transferId: String, @Body body: TransferConfirmRequest): TransferReceipt

    /** T3b. Xác nhận bằng ảnh khuôn mặt (giao dịch lớn). */
    @Multipart
    @POST("transfer-client/v1/transfers/{transferId}/confirm-face")
    suspend fun confirmFace(@Path("transferId") transferId: String, @Part selfie: MultipartBody.Part): TransferReceipt

    /** T4. Biên lai. */
    @GET("transfer-client/v1/transfers/{transferId}")
    suspend fun get(@Path("transferId") transferId: String): TransferReceipt

    /** T5. Hạn mức và số đã dùng (tài khoản mở bằng eKYC: 100 triệu/tháng). */
    @GET("transfer-client/v1/limits")
    suspend fun limits(): TransferLimits
}

/** `kycLevel` 2: mở trực tuyến (có hạn mức tháng), 3: đã xác minh tại quầy (`monthlyLimit` null). */
data class TransferLimits(
    val kycLevel: Int?,
    val minAmount: Long?,
    val perTransactionMax: Long?,
    val dailyLimit: Long?,
    val usedToday: Long?,
    val monthlyLimit: Long?,
    val usedThisMonth: Long?,
    val monthlyRemaining: Long?,
)

data class RecipientLookupRequest(val accountNumber: String? = null, val phoneNumber: String? = null)

data class RecipientResponse(
    val accountNumber: String?,
    val name: String?,
    val bankName: String?,
    /** Tài khoản của chính khách đang đăng nhập. */
    val ownAccount: Boolean?,
)

data class TransferCreateRequest(
    val debitAccount: String,
    val creditAccount: String,
    val amount: Long,
    val description: String? = null,
    /** true: xác nhận bằng OTP thay cho vân tay. */
    val preferOtp: Boolean? = null,
)

data class TransferOtpInfo(
    val maskedRecipient: String?,
    val length: Int?,
    val expiresInSeconds: Int?,
    val resendAfterSeconds: Int?,
    val maxAttempts: Int?,
)

/** `authMethod`: BIOMETRIC, OTP, FACE. */
data class TransferStartResponse(
    val transferId: String?,
    val amount: Long?,
    val debitAccount: String?,
    val creditAccount: String?,
    val creditName: String?,
    val description: String?,
    val authMethod: String?,
    val challengeId: String?,
    val challenge: String?,
    val payloadHash: String?,
    val otp: TransferOtpInfo?,
    val expiresInSeconds: Long?,
)

data class TransferConfirmRequest(val signature: String? = null, val otp: String? = null)

/** `status`: PENDING_AUTH, PROCESSING, SUCCESS, FAILED, EXPIRED. */
data class TransferReceipt(
    val transferId: String?,
    val status: String?,
    val amount: Long?,
    val debitAccount: String?,
    val creditAccount: String?,
    val creditName: String?,
    val description: String?,
    val debitBalanceAfter: Long?,
    val failureReason: String?,
    val createdAt: String?,
    val completedAt: String?,
)

/** Một dòng biến động số dư. `direction`: DEBIT (tiền ra), CREDIT (tiền vào). */
data class AccountEntryItem(
    val direction: String?,
    val amount: Long?,
    val balanceAfter: Long?,
    val entryType: String?,
    val description: String?,
    val counterpartyAccount: String?,
    val counterpartyName: String?,
    val refId: String?,
    val createdAt: String?,
)

data class AccountEntryPageResponse(val items: List<AccountEntryItem>?, val page: Int?, val hasMore: Boolean?)
