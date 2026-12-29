package com.example.hydro.data.api

import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query

/**
 * Thẻ ghi nợ, thẻ tín dụng (C1 – C9, đặc tả BE: docs/design/the-va-tiet-kiem.md). Cần access token, [AuthInterceptor]
 * tự gắn. Số thẻ đầy đủ và CVV chỉ có trong [CardReveal], app không lưu, không ghi log.
 */
interface CardApi {

    /** C1. Mọi thẻ của khách. */
    @GET("card-client/v1/cards")
    suspend fun list(): CardListResponse

    /** C2. Sản phẩm thẻ được phát hành, tên in trên thẻ, hạn mức tín dụng theo hạng eKYC. */
    @GET("card-client/v1/cards/offers")
    suspend fun offers(): CardOffersResponse

    /** C3. Một thẻ (thẻ tín dụng kèm dư nợ, tối thiểu, hạn trả). */
    @GET("card-client/v1/cards/{cardRef}")
    suspend fun get(@Path("cardRef") cardRef: String): CardInfo

    /** C4. Lịch sử giao dịch thẻ tín dụng, mới nhất trước. */
    @GET("card-client/v1/cards/{cardRef}/history")
    suspend fun history(
        @Path("cardRef") cardRef: String,
        @Query("page") page: Int,
        @Query("size") size: Int,
    ): CardHistoryResponse

    /** C5. Khoá tạm (bảo vệ khách, không cần xác thực). */
    @POST("card-client/v1/cards/{cardRef}/lock")
    suspend fun lock(@Path("cardRef") cardRef: String): CardInfo

    /** C6. Báo mất: khoá vĩnh viễn, không mở lại được. */
    @POST("card-client/v1/cards/{cardRef}/block")
    suspend fun block(@Path("cardRef") cardRef: String): CardInfo

    /** C7. Tạo lệnh (phát hành, mở khoá, xem số thẻ, đổi hạn mức, trả nợ). Bấm lại khi mất mạng thì giữ [idempotencyKey]. */
    @POST("card-client/v1/orders")
    suspend fun create(
        @Header("Idempotency-Key") idempotencyKey: String,
        @Body body: CardOrderCreateRequest,
    ): CardOrderStartResponse

    /** C8. Xác nhận lệnh bằng chữ ký vân tay hoặc OTP. */
    @POST("card-client/v1/orders/{orderId}/confirm")
    suspend fun confirm(@Path("orderId") orderId: String, @Body body: OrderConfirmRequest): CardOrderResult

    /** C9. Trạng thái lệnh (lệnh đang xử lý). */
    @GET("card-client/v1/orders/{orderId}")
    suspend fun order(@Path("orderId") orderId: String): CardOrderResult
}

/** Thông tin OTP gửi qua email (dùng chung cho lệnh thẻ và tiết kiệm). */
data class OrderOtpInfo(
    val maskedRecipient: String?,
    val length: Int?,
    val expiresInSeconds: Int?,
    val resendAfterSeconds: Int?,
    val maxAttempts: Int?,
)

/** Phần chung của kết quả tạo lệnh cần xác thực (thẻ, tiết kiệm). `authMethod`: BIOMETRIC, OTP, NONE. */
interface OrderStart {
    val orderId: String?
    val authMethod: String?
    val challengeId: String?
    val challenge: String?
    val payloadHash: String?
    val otp: OrderOtpInfo?
}

data class OrderConfirmRequest(val signature: String? = null, val otp: String? = null)

/** `cardType`: DEBIT, CREDIT. `status`: ACTIVE, LOCKED, BLOCKED, CLOSED. `expiry`: MM/YY. */
data class CardInfo(
    val cardRef: String?,
    val cardType: String?,
    val productCode: String?,
    val productName: String?,
    val panMasked: String?,
    val embossName: String?,
    val expiry: String?,
    val accountNumber: String?,
    val status: String?,
    val onlineEnabled: Boolean?,
    val dailyLimit: Long?,
    val issuedAt: String?,
    val credit: CreditInfo?,
    /** Đường dẫn ảnh thẻ mẫu (C10), xem [cardTemplateUrl]. null: chưa có ảnh, app tự vẽ mặt thẻ. */
    val templatePath: String? = null,
)

data class CreditInfo(
    val creditLimit: Long?,
    val outstanding: Long?,
    val availableLimit: Long?,
    val statementDay: Int?,
    val lastStatementDate: String?,
    val statementBalance: Long?,
    val statementRemaining: Long?,
    val minimumPayment: Long?,
    val dueDate: String?,
)

/**
 * URL ảnh thẻ mẫu. Ảnh tải bằng client có access token nên chỉ nhận đường dẫn của API thẻ trên chính [baseUrl]; giá trị
 * khác thì bỏ qua (null) để token không bị gửi đi nơi khác.
 */
fun cardTemplateUrl(baseUrl: String, templatePath: String?): String? =
    templatePath?.takeIf { it.startsWith("/card-client/v1/card-templates/") && ".." !in it }
        ?.let { baseUrl.trimEnd('/') + it }

data class CardListResponse(val cards: List<CardInfo>?)

/** `reason` khi không được phát hành: NO_PAYMENT_ACCOUNT, KYC_NOT_ELIGIBLE, ALREADY_HAS_CREDIT_CARD. */
data class CardOffer(
    val productCode: String?,
    val cardType: String?,
    val name: String?,
    val allowed: Boolean?,
    val reason: String?,
    val creditLimit: Long?,
    /** Tài khoản thanh toán gắn được (thẻ ghi nợ). */
    val accounts: List<String>?,
    val templatePath: String? = null,
)

data class CardOffersResponse(val embossName: String?, val offers: List<CardOffer>?)

/** `direction`: DR (chi tiêu, tăng dư nợ), CR (trả nợ). */
data class CardEntry(
    val txnRef: String?,
    val txnType: String?,
    val direction: String?,
    val amount: Long?,
    val balanceAfter: Long?,
    val narrative: String?,
    val postedAt: String?,
)

data class CardHistoryResponse(val page: Int?, val size: Int?, val totalElements: Long?, val items: List<CardEntry>?)

/** `type`: ISSUE, UNLOCK, REVEAL, CONTROLS, REPAY. Trường nào không dùng cho loại lệnh đó thì để null. */
data class CardOrderCreateRequest(
    val type: String,
    val cardRef: String? = null,
    val productCode: String? = null,
    val accountNumber: String? = null,
    val dailyLimit: Long? = null,
    val onlineEnabled: Boolean? = null,
    val amount: Long? = null,
    val fromAccount: String? = null,
    val preferOtp: Boolean? = null,
)

/** Số thẻ đầy đủ: chỉ hiện [hideAfterSeconds] giây rồi xoá khỏi bộ nhớ. */
data class CardReveal(
    val cardRef: String?,
    val pan: String?,
    val expiry: String?,
    val cvv: String?,
    val embossName: String?,
    val hideAfterSeconds: Int?,
) {
    /** Không in số thẻ, CVV ra log. */
    override fun toString(): String = "CardReveal(cardRef=$cardRef)"
}

data class CardRepaymentResult(
    val txnRef: String?,
    val amount: Long?,
    val fromAccount: String?,
    val fromBalanceAfter: Long?,
    val outstandingAfter: Long?,
    val postedAt: String?,
)

/** `status`: PENDING_AUTH, PROCESSING, SUCCESS, FAILED, EXPIRED. */
data class CardOrderResult(
    val orderId: String?,
    val type: String?,
    val status: String?,
    val cardRef: String?,
    val failureReason: String?,
    val card: CardInfo?,
    val reveal: CardReveal?,
    val repayment: CardRepaymentResult?,
    val createdAt: String?,
    val completedAt: String?,
)

/** `authMethod` NONE (chỉ giảm hạn mức): lệnh đã chạy xong, kết quả ở [result]. */
data class CardOrderStartResponse(
    override val orderId: String?,
    val type: String?,
    val cardRef: String?,
    val amount: Long?,
    override val authMethod: String?,
    override val challengeId: String?,
    override val challenge: String?,
    override val payloadHash: String?,
    override val otp: OrderOtpInfo?,
    val expiresInSeconds: Long?,
    val result: CardOrderResult?,
) : OrderStart
