package com.example.hydro.data.saving

import com.example.hydro.data.api.ApiClient
import com.example.hydro.data.api.ApiException
import com.example.hydro.data.api.DepositInfo
import com.example.hydro.data.api.DepositListResponse
import com.example.hydro.data.api.DepositProduct
import com.example.hydro.data.api.DepositQuoteRequest
import com.example.hydro.data.api.DepositQuoteResponse
import com.example.hydro.data.api.OrderConfirmRequest
import com.example.hydro.data.api.OrderStart
import com.example.hydro.data.api.SavingApi
import com.example.hydro.data.api.SavingOrderCreateRequest
import com.example.hydro.data.api.SavingOrderResult
import com.example.hydro.data.api.SavingOrderStartResponse
import com.example.hydro.data.api.apiCall
import com.example.hydro.data.biometric.biometricMessage
import com.example.hydro.data.transfer.BalanceUpdates
import java.util.UUID

/**
 * Gọi API tiết kiệm S1 – S7 (đặc tả BE: docs/design/the-va-tiet-kiem.md). Ký vân tay làm ở màn hình, ở đây chỉ dựng
 * nội dung ký. Lỗi thì ném [com.example.hydro.data.api.ApiException]; lỗi trong [INLINE_CODES] hiện trên màn.
 */
class SavingAppService(
    private val api: SavingApi = ApiClient.savings,
    private val deviceId: () -> String = { ApiClient.deviceId },
) {

    /** Kỳ hạn ngắn trước. */
    suspend fun products(): List<DepositProduct> =
        apiCall(INLINE_CODES) { api.products() }.products.orEmpty().sortedBy { it.termMonths ?: 0 }

    suspend fun deposits(): DepositListResponse = apiCall(INLINE_CODES) { api.deposits() }

    suspend fun deposit(accountNumber: String): DepositInfo = apiCall(INLINE_CODES) { api.deposit(accountNumber) }

    suspend fun quote(productCode: String, amount: Long): DepositQuoteResponse =
        apiCall(INLINE_CODES) { api.quote(DepositQuoteRequest(productCode, amount)) }

    /** Mỗi lần khách bấm nút một Idempotency-Key mới. */
    suspend fun create(request: SavingOrderCreateRequest, idempotencyKey: String = UUID.randomUUID().toString()):
        SavingOrderStartResponse = apiCall(INLINE_CODES) { api.create(idempotencyKey, request) }

    /** Mở sổ, tất toán làm đổi số dư tài khoản thanh toán: báo màn chính tải lại. */
    suspend fun confirm(orderId: String, signature: String? = null, otp: String? = null): SavingOrderResult =
        apiCall(CONFIRM_INLINE_CODES) { api.confirm(orderId, OrderConfirmRequest(signature, otp)) }
            .also { if (it.type != TYPE_INSTRUCTION && it.status == STATUS_SUCCESS) BalanceUpdates.notifyChanged() }

    suspend fun order(orderId: String): SavingOrderResult = apiCall(INLINE_CODES) { api.order(orderId) }

    /** Nội dung ký vân tay, trùng với BE: `HUSTBANK|SAVING|challengeId|challenge|deviceId|payloadHash`. */
    fun signingMessage(start: OrderStart): ByteArray = biometricMessage(
        purpose = PURPOSE,
        challengeId = start.challengeId.orEmpty(),
        challenge = start.challenge.orEmpty(),
        deviceId = deviceId(),
        payloadHash = start.payloadHash.orEmpty(),
    )

    companion object {
        const val PURPOSE = "SAVING"

        const val TYPE_OPEN = "OPEN"
        const val TYPE_CLOSE = "CLOSE"
        const val TYPE_INSTRUCTION = "INSTRUCTION"

        const val STATUS_SUCCESS = "SUCCESS"
        const val STATUS_PROCESSING = "PROCESSING"
        const val DEPOSIT_ACTIVE = "ACTIVE"

        const val ROLLOVER_PRINCIPAL_INTEREST = "ROLLOVER_PRINCIPAL_INTEREST"
        const val ROLLOVER_PRINCIPAL = "ROLLOVER_PRINCIPAL"
        const val CLOSE_AT_MATURITY = "CLOSE"

        /**
         * Xác nhận lệnh: thêm SERVER_ERROR (ESB / core không trả lời kịp). Lệnh vẫn ở trạng thái đang xử lý, BE tự gửi
         * lại, nên báo ngay trên màn chứ không đưa khách về màn đăng nhập.
         */
        val CONFIRM_INLINE_CODES: Set<String> get() = INLINE_CODES + ApiException.SERVER_ERROR

        /** Khách sửa được ngay trên màn: đổi kỳ hạn, số tiền, tài khoản, nhập lại OTP. Không popup, không đăng xuất. */
        val INLINE_CODES = setOf(
            "PRODUCT_INVALID", "AMOUNT_INVALID", "ACCOUNT_INVALID", "INSUFFICIENT_BALANCE", "DEPOSIT_CLOSED",
            "DEPOSIT_PLEDGED", "ORDER_INVALID", "BIOMETRIC_INVALID", "OTP_INVALID", "OTP_EXPIRED", "OTP_LOCKED", "OTP_RESEND_TOO_SOON",
            "OTP_RESEND_LIMIT", "VALIDATION_ERROR",
        )
    }
}
