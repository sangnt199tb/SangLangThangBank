package com.example.hydro.data.api

import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST
import retrofit2.http.Path

/**
 * Tiết kiệm có kỳ hạn (S1 – S7, đặc tả BE: docs/design/the-va-tiet-kiem.md). Cần access token, [AuthInterceptor] tự gắn.
 * Ngày (`startDate`, `maturityDate`) dạng yyyy-MM-dd; thời điểm (`openedAt`...) dạng dd/MM/yyyy HH:mm:ss.
 */
interface SavingApi {

    /** S1. Kỳ hạn và lãi suất đang mở bán. */
    @GET("saving-client/v1/products")
    suspend fun products(): DepositProductListResponse

    /** S2. Sổ tiết kiệm của khách, kèm tổng tiền gốc đang gửi. */
    @GET("saving-client/v1/deposits")
    suspend fun deposits(): DepositListResponse

    /** S3. Một sổ, kèm số tiền nhận nếu tất toán hôm nay. */
    @GET("saving-client/v1/deposits/{accountNumber}")
    suspend fun deposit(@Path("accountNumber") accountNumber: String): DepositInfo

    /** S4. Xem trước lãi khi đáo hạn. */
    @POST("saving-client/v1/deposits/quote")
    suspend fun quote(@Body body: DepositQuoteRequest): DepositQuoteResponse

    /** S5. Tạo lệnh mở sổ, tất toán, đổi chỉ thị đáo hạn. */
    @POST("saving-client/v1/orders")
    suspend fun create(
        @Header("Idempotency-Key") idempotencyKey: String,
        @Body body: SavingOrderCreateRequest,
    ): SavingOrderStartResponse

    /** S6. Xác nhận lệnh bằng chữ ký vân tay hoặc OTP. */
    @POST("saving-client/v1/orders/{orderId}/confirm")
    suspend fun confirm(@Path("orderId") orderId: String, @Body body: OrderConfirmRequest): SavingOrderResult

    /** S7. Trạng thái lệnh. */
    @GET("saving-client/v1/orders/{orderId}")
    suspend fun order(@Path("orderId") orderId: String): SavingOrderResult
}

/** Lãi suất tính theo %/năm, ví dụ 4.5. [earlyRate]: lãi khi rút trước hạn. */
data class DepositProduct(
    val productCode: String?,
    val name: String?,
    val termMonths: Int?,
    val interestRate: Double?,
    val earlyRate: Double?,
    val minAmount: Long?,
    val maxAmount: Long?,
)

data class DepositProductListResponse(val products: List<DepositProduct>?)

/**
 * `maturityInstruction`: ROLLOVER_PRINCIPAL_INTEREST, ROLLOVER_PRINCIPAL, CLOSE. `status`: ACTIVE, CLOSED.
 * [closeTodayAmount]: gốc + lãi không kỳ hạn nếu tất toán hôm nay. [pledged]: đang cầm cố cho khoản vay, không tất toán
 * được (BE từ chối DEPOSIT_PLEDGED).
 */
data class DepositInfo(
    val accountNumber: String?,
    val productCode: String?,
    val productName: String?,
    val principal: Long?,
    val interestRate: Double?,
    val termMonths: Int?,
    val startDate: String?,
    val maturityDate: String?,
    val maturityInstruction: String?,
    val settlementAccount: String?,
    val status: String?,
    val closeReason: String?,
    val rolloverCount: Int?,
    val openedAt: String?,
    val closedAt: String?,
    val expectedInterest: Long?,
    val closeTodayInterest: Long?,
    val closeTodayAmount: Long?,
    val pledged: Boolean? = null,
)

data class DepositListResponse(val totalPrincipal: Long?, val deposits: List<DepositInfo>?)

data class DepositQuoteRequest(val productCode: String, val amount: Long)

data class DepositQuoteResponse(
    val productCode: String?,
    val amount: Long?,
    val termMonths: Int?,
    val interestRate: Double?,
    val earlyRate: Double?,
    val startDate: String?,
    val maturityDate: String?,
    val days: Int?,
    val expectedInterest: Long?,
    val maturityAmount: Long?,
)

/** `type`: OPEN, CLOSE, INSTRUCTION. Trường nào không dùng cho loại lệnh đó thì để null. */
data class SavingOrderCreateRequest(
    val type: String,
    val productCode: String? = null,
    val amount: Long? = null,
    val sourceAccount: String? = null,
    val maturityInstruction: String? = null,
    val settlementAccount: String? = null,
    /** Số sổ (CLOSE, INSTRUCTION). */
    val accountNumber: String? = null,
    val preferOtp: Boolean? = null,
)

data class SavingOrderStartResponse(
    override val orderId: String?,
    val type: String?,
    val accountNumber: String?,
    val amount: Long?,
    override val authMethod: String?,
    override val challengeId: String?,
    override val challenge: String?,
    override val payloadHash: String?,
    override val otp: OrderOtpInfo?,
    val expiresInSeconds: Long?,
) : OrderStart

/** `status`: PENDING_AUTH, PROCESSING, SUCCESS, FAILED, EXPIRED. [amount]: tiền gửi (OPEN) hoặc tiền nhận (CLOSE). */
data class SavingOrderResult(
    val orderId: String?,
    val type: String?,
    val status: String?,
    val accountNumber: String?,
    val amount: Long?,
    val deposit: DepositInfo?,
    val txnRef: String?,
    val interestPaid: Long?,
    val failureReason: String?,
    val createdAt: String?,
    val completedAt: String?,
)
