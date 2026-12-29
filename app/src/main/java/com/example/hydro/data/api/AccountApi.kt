package com.example.hydro.data.api

import retrofit2.http.PUT
import okhttp3.ResponseBody
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Headers
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query

/**
 * Mở thêm tài khoản, chọn số đẹp (A1 – A4, đặc tả BE: docs/design/tai-khoan-so-dep.md). Cần access token,
 * [AuthInterceptor] tự gắn.
 */
interface AccountApi {

    /**
     * C8. Sao kê tài khoản (PDF) theo khoảng ngày yyyy-MM-dd, tối đa 92 ngày.
     * Đặc tả: docs/design/sao-ke-tai-khoan.md (repo ebank-system).
     */
    @Headers("Accept: application/pdf, application/json")
    @GET("customer-client/v1/accounts/{accountNumber}/statement")
    suspend fun statement(
        @Path("accountNumber") accountNumber: String,
        @Query("from") from: String,
        @Query("to") to: String,
    ): Response<ResponseBody>

    /** C9. Bật, tắt email sao kê hằng tháng. */
    @PUT("customer-client/v1/customers/me/statement-email")
    suspend fun updateStatementEmail(@Body body: StatementEmailRequest): StatementEmailResponse

    /** C7. Hợp đồng mở tài khoản khách đã đồng ý (PDF), đúng tệp lưu trong kho hồ sơ. */
    @Headers("Accept: application/pdf, application/json")
    @GET("customer-client/v1/documents/contract")
    suspend fun contract(): Response<ResponseBody>

    /** Lịch sử biến động số dư của một tài khoản, mới nhất trước. */
    @GET("customer-client/v1/accounts/{accountNumber}/entries")
    suspend fun entries(
        @Path("accountNumber") accountNumber: String,
        @Query("page") page: Int = 0,
        @Query("size") size: Int = 20,
    ): AccountEntryPageResponse

    /** A1. Tối đa 10 số đẹp còn trống, sinh theo ngày sinh + đuôi lộc phát. */
    @GET("customer-client/v1/accounts/vanity/suggestions")
    suspend fun suggestions(@Query("contains") contains: String?): VanitySuggestionResponse

    /** A2. Kiểm tra một số. */
    @POST("customer-client/v1/accounts/vanity/check")
    suspend fun check(@Body body: VanityCheckRequest): VanityCheckResponse

    /** A3. Bắt đầu mở tài khoản: trả cách xác nhận (vân tay hoặc OTP). */
    @POST("customer-client/v1/accounts/open")
    suspend fun startOpening(@Body body: AccountOpenRequest): AccountOpenStartResponse

    /** A4. Xác nhận bằng chữ ký vân tay hoặc OTP, mở tài khoản. */
    @POST("customer-client/v1/accounts/open/confirm")
    suspend fun confirmOpening(@Body body: AccountOpenConfirmRequest): AccountOpenedResponse
}

/** `tier`: STANDARD, NICE, VERY_NICE, VIP. `fee` tính bằng đồng. */
data class VanityNumberInfo(val number: String?, val tier: String?, val fee: Long?)

data class VanitySuggestionResponse(val items: List<VanityNumberInfo>?)

data class VanityCheckRequest(val number: String)

/** `reason` khi không dùng được: INVALID, TAKEN, RESERVED. */
data class VanityCheckResponse(
    val number: String?,
    val available: Boolean?,
    val tier: String?,
    val fee: Long?,
    val reason: String?,
)

data class AccountOpenRequest(
    /** Số đẹp; null = số thường do hệ thống cấp. */
    val vanityNumber: String? = null,
    val nickname: String? = null,
    val feeAccountNumber: String? = null,
    /** true: xác nhận bằng OTP dù máy đã bật vân tay. */
    val preferOtp: Boolean? = null,
)

data class OpenOtpInfo(
    val maskedRecipient: String?,
    val length: Int?,
    val expiresInSeconds: Int?,
    val resendAfterSeconds: Int?,
    val maxAttempts: Int?,
)

/** `method`: BIOMETRIC (ký `challenge` bằng vân tay) hoặc OTP (OTP đã gửi qua email). */
data class AccountOpenStartResponse(
    val openingId: String?,
    val accountNumber: String?,
    val tier: String?,
    val fee: Long?,
    val feeAccountNumber: String?,
    val method: String?,
    val challengeId: String?,
    val challenge: String?,
    val payloadHash: String?,
    val otp: OpenOtpInfo?,
    val expiresInSeconds: Long?,
)

data class AccountOpenConfirmRequest(val openingId: String, val signature: String? = null, val otp: String? = null)

data class AccountOpenedResponse(val account: CustomerAccount?)

data class StatementEmailRequest(val enabled: Boolean)

data class StatementEmailResponse(val enabled: Boolean?)
