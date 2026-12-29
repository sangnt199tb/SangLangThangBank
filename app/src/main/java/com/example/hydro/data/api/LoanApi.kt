package com.example.hydro.data.api

import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST
import retrofit2.http.Path

/**
 * Vay cầm cố sổ tiết kiệm (L1 – L7, đặc tả BE: docs/design/khoan-vay.md). Cần access token, [AuthInterceptor] tự gắn.
 * Hạn mức, lãi, lịch trả đều do BE tính, app chỉ hiển thị. Ngày dạng yyyy-MM-dd; thời điểm dạng dd/MM/yyyy HH:mm:ss.
 */
interface LoanApi {

    /** L1. Sổ tiết kiệm, hạn mức vay trên từng sổ, điều khoản hiện hành. */
    @GET("loan-client/v1/offers")
    suspend fun offers(): LoanOfferListResponse

    /** L2. Lịch trả dự kiến. */
    @POST("loan-client/v1/quote")
    suspend fun quote(@Body body: LoanQuoteRequest): LoanQuoteResponse

    /** L3. Khoản vay của khách, kèm tổng dư nợ (không có lịch trả). */
    @GET("loan-client/v1/loans")
    suspend fun loans(): LoanListResponse

    /** L4. Một khoản vay, kèm lịch trả và số tiền trả hết hôm nay. */
    @GET("loan-client/v1/loans/{accountNumber}")
    suspend fun loan(@Path("accountNumber") accountNumber: String): LoanInfo

    /** L5. Tạo lệnh vay hoặc trả nợ. */
    @POST("loan-client/v1/orders")
    suspend fun create(
        @Header("Idempotency-Key") idempotencyKey: String,
        @Body body: LoanOrderCreateRequest,
    ): LoanOrderStartResponse

    /** L6. Xác nhận lệnh bằng chữ ký vân tay hoặc OTP. */
    @POST("loan-client/v1/orders/{orderId}/confirm")
    suspend fun confirm(@Path("orderId") orderId: String, @Body body: OrderConfirmRequest): LoanOrderResult

    /** L7. Trạng thái lệnh. */
    @GET("loan-client/v1/orders/{orderId}")
    suspend fun order(@Path("orderId") orderId: String): LoanOrderResult
}

/** Hạn mức vay trên một sổ tiết kiệm. [eligible] = false thì [reason] cho biết vì sao không vay được. */
data class LoanOffer(
    val depositAccount: String?,
    val depositProductName: String?,
    val depositPrincipal: Long?,
    val depositRate: Double?,
    val depositMaturityDate: String?,
    val eligible: Boolean?,
    val reason: String?,
    val maxAmount: Long?,
    val maxTermMonths: Int?,
    val interestRate: Double?,
)

/** Điều khoản vay; [version] gửi lại khi tạo lệnh vay. */
data class LoanTerms(val version: String?, val items: List<String>?)

data class LoanOfferListResponse(
    val productName: String?,
    val minAmount: Long?,
    val maxOutstanding: Long?,
    val outstanding: Long?,
    val overdueRatePercent: Double?,
    val offers: List<LoanOffer>?,
    val terms: LoanTerms?,
)

data class LoanQuoteRequest(val collateralAccount: String, val amount: Long, val termMonths: Int)

/** Một kỳ trả nợ. `status`: PENDING, OVERDUE, PAID, CANCELLED; null khi xem trước. */
data class LoanInstallment(
    val installmentNo: Int?,
    val dueDate: String?,
    val principalDue: Long?,
    val interestDue: Long?,
    val overdueInterest: Long?,
    val total: Long?,
    val status: String?,
    val paidAt: String?,
)

data class LoanQuoteResponse(
    val amount: Long?,
    val termMonths: Int?,
    val interestRate: Double?,
    val overdueRatePercent: Double?,
    val startDate: String?,
    val maturityDate: String?,
    val totalInterest: Long?,
    val totalPayment: Long?,
    val installments: List<LoanInstallment>?,
)

/**
 * `status`: ACTIVE, OVERDUE, CLOSED. `closeReason`: MATURED, EARLY, COLLATERAL. [installmentPayable]: kỳ gần nhất đã tới
 * hạn, trả được ngay [nextDueAmount]. [payoffAmount]: số tiền trả hết hôm nay.
 */
data class LoanInfo(
    val accountNumber: String?,
    val productName: String?,
    val principal: Long?,
    val outstanding: Long?,
    val interestRate: Double?,
    val overdueRatePercent: Double?,
    val termMonths: Int?,
    val startDate: String?,
    val maturityDate: String?,
    val repaymentAccount: String?,
    val collateralAccount: String?,
    val status: String?,
    val closeReason: String?,
    val openedAt: String?,
    val closedAt: String?,
    val nextDueDate: String?,
    val nextDueAmount: Long?,
    val installmentPayable: Boolean?,
    val payoffAmount: Long?,
    val installments: List<LoanInstallment>?,
)

data class LoanListResponse(val totalOutstanding: Long?, val loans: List<LoanInfo>?)

/**
 * `type`: OPEN, REPAY. [amount], [interestRate] là số khách đã xem trên màn: BE từ chối TERMS_CHANGED nếu nay đã khác,
 * không bao giờ tự trừ số khác.
 */
data class LoanOrderCreateRequest(
    val type: String,
    val amount: Long,
    val collateralAccount: String? = null,
    val termMonths: Int? = null,
    val interestRate: Double? = null,
    val repaymentAccount: String? = null,
    val termsAccepted: Boolean? = null,
    val termsVersion: String? = null,
    /** Số khoản vay (REPAY). */
    val accountNumber: String? = null,
    /** INSTALLMENT, PAYOFF (REPAY). */
    val repaymentType: String? = null,
    val fromAccount: String? = null,
    val preferOtp: Boolean? = null,
)

data class LoanOrderStartResponse(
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

data class LoanRepayment(
    val type: String?,
    val paidAmount: Long?,
    val paidPrincipal: Long?,
    val paidInterest: Long?,
    val outstanding: Long?,
    val loanStatus: String?,
)

/** `status`: PENDING_AUTH, PROCESSING, SUCCESS, FAILED, EXPIRED. [loan] có khi OPEN, [repayment] có khi REPAY. */
data class LoanOrderResult(
    val orderId: String?,
    val type: String?,
    val status: String?,
    val accountNumber: String?,
    val amount: Long?,
    val loan: LoanInfo?,
    val repayment: LoanRepayment?,
    val txnRef: String?,
    val failureReason: String?,
    val createdAt: String?,
    val completedAt: String?,
)
