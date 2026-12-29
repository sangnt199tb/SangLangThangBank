package com.example.hydro.data.account

import com.example.hydro.data.api.AccountApi
import com.example.hydro.data.api.AccountOpenConfirmRequest
import com.example.hydro.data.api.AccountOpenRequest
import com.example.hydro.data.api.AccountOpenStartResponse
import com.example.hydro.data.api.ApiClient
import com.example.hydro.data.api.ApiException
import com.example.hydro.data.api.CustomerAccount
import com.example.hydro.data.api.VanityCheckRequest
import com.example.hydro.data.api.VanityCheckResponse
import com.example.hydro.data.api.VanityNumberInfo
import com.example.hydro.data.api.apiCall
import com.example.hydro.data.biometric.biometricMessage

/**
 * Gọi API A1 – A4 mở thêm tài khoản (đặc tả BE: docs/design/tai-khoan-so-dep.md). Ký vân tay làm ở màn hình (cần hộp
 * quét), ở đây chỉ dựng nội dung ký. Lỗi thì ném [ApiException]; các lỗi trong [INLINE_CODES] hiện ngay trên màn.
 */
class AccountOpeningService(
    private val api: AccountApi = ApiClient.accounts,
    private val deviceId: () -> String = { ApiClient.deviceId },
) {

    suspend fun suggestions(contains: String? = null): List<VanityNumberInfo> =
        apiCall(INLINE_CODES) { api.suggestions(contains?.takeIf { it.isNotBlank() }) }.items.orEmpty()

    suspend fun check(number: String): VanityCheckResponse = apiCall(INLINE_CODES) { api.check(VanityCheckRequest(number)) }

    suspend fun start(request: AccountOpenRequest): AccountOpenStartResponse {
        val response = apiCall(INLINE_CODES) { api.startOpening(request) }
        if (response.openingId.isNullOrEmpty()) throw serverError()
        return response
    }

    /** Nội dung ký vân tay, trùng với BE: `HUSTBANK|OPEN_ACCOUNT|challengeId|challenge|deviceId|payloadHash`. */
    fun signingMessage(start: AccountOpenStartResponse): ByteArray = biometricMessage(
        purpose = PURPOSE,
        challengeId = start.challengeId.orEmpty(),
        challenge = start.challenge.orEmpty(),
        deviceId = deviceId(),
        payloadHash = start.payloadHash.orEmpty(),
    )

    suspend fun confirm(openingId: String, signature: String? = null, otp: String? = null): CustomerAccount =
        apiCall(INLINE_CODES) { api.confirmOpening(AccountOpenConfirmRequest(openingId, signature, otp)) }.account
            ?: throw serverError()

    companion object {
        const val METHOD_BIOMETRIC = "BIOMETRIC"
        const val PURPOSE = "OPEN_ACCOUNT"

        /** Khách sửa được ngay trên màn: chọn số khác, nhập lại OTP, nạp thêm tiền, làm lại. Không popup, không đăng xuất. */
        val INLINE_CODES = setOf(
            "ACCOUNT_LIMIT_REACHED", "ACCOUNT_NUMBER_INVALID", "ACCOUNT_NUMBER_TAKEN", "ACCOUNT_NUMBER_RESERVED",
            "INSUFFICIENT_BALANCE", "ACCOUNT_OPENING_INVALID", "BIOMETRIC_INVALID", "OTP_INVALID", "OTP_EXPIRED",
            "OTP_LOCKED", "OTP_RESEND_TOO_SOON", "OTP_RESEND_LIMIT", "FEE_ACCOUNT_INVALID",
        )

        private fun serverError() = ApiException(ApiException.SERVER_ERROR, "Hệ thống đang bận, vui lòng thử lại sau.")
    }
}

/** Tên hạng số hiện cho khách. */
fun tierLabel(tier: String?): String = when (tier) {
    "NICE" -> "Số đẹp"
    "VERY_NICE" -> "Số rất đẹp"
    "VIP" -> "Số VIP"
    else -> "Số thường"
}
