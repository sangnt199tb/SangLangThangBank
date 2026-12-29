package com.example.hydro.data.loan

import com.example.hydro.data.api.ApiClient
import com.example.hydro.data.api.ApiException
import com.example.hydro.data.api.LoanApi
import com.example.hydro.data.api.LoanInfo
import com.example.hydro.data.api.LoanListResponse
import com.example.hydro.data.api.LoanOfferListResponse
import com.example.hydro.data.api.LoanOrderCreateRequest
import com.example.hydro.data.api.LoanOrderResult
import com.example.hydro.data.api.LoanOrderStartResponse
import com.example.hydro.data.api.LoanQuoteRequest
import com.example.hydro.data.api.LoanQuoteResponse
import com.example.hydro.data.api.OrderConfirmRequest
import com.example.hydro.data.api.OrderStart
import com.example.hydro.data.api.apiCall
import com.example.hydro.data.biometric.biometricMessage
import com.example.hydro.data.transfer.BalanceUpdates
import java.util.UUID

/**
 * Gọi API khoản vay L1 – L7 (đặc tả BE: docs/design/khoan-vay.md). Ký vân tay làm ở màn hình, ở đây chỉ dựng nội dung
 * ký. Lỗi thì ném [com.example.hydro.data.api.ApiException]; lỗi trong [INLINE_CODES] hiện trên màn.
 */
class LoanAppService(
    private val api: LoanApi = ApiClient.loans,
    private val deviceId: () -> String = { ApiClient.deviceId },
    private val onBalanceChanged: () -> Unit = BalanceUpdates::notifyChanged,
) {

    suspend fun offers(): LoanOfferListResponse = apiCall(INLINE_CODES) { api.offers() }

    suspend fun quote(collateralAccount: String, amount: Long, termMonths: Int): LoanQuoteResponse =
        apiCall(INLINE_CODES) { api.quote(LoanQuoteRequest(collateralAccount, amount, termMonths)) }

    suspend fun loans(): LoanListResponse = apiCall(INLINE_CODES) { api.loans() }

    suspend fun loan(accountNumber: String): LoanInfo = apiCall(INLINE_CODES) { api.loan(accountNumber) }

    /** Mỗi lần khách bấm nút một Idempotency-Key mới. */
    suspend fun create(request: LoanOrderCreateRequest, idempotencyKey: String = UUID.randomUUID().toString()):
        LoanOrderStartResponse = apiCall(INLINE_CODES) { api.create(idempotencyKey, request) }

    /** Vay, trả nợ đều làm đổi số dư tài khoản thanh toán: báo màn chính tải lại. */
    suspend fun confirm(orderId: String, signature: String? = null, otp: String? = null): LoanOrderResult =
        apiCall(CONFIRM_INLINE_CODES) { api.confirm(orderId, OrderConfirmRequest(signature, otp)) }
            .also { if (it.status == STATUS_SUCCESS) onBalanceChanged() }

    suspend fun order(orderId: String): LoanOrderResult = apiCall(INLINE_CODES) { api.order(orderId) }

    /** Nội dung ký vân tay, trùng với BE: `HUSTBANK|LOAN|challengeId|challenge|deviceId|payloadHash`. */
    fun signingMessage(start: OrderStart): ByteArray = biometricMessage(
        purpose = PURPOSE,
        challengeId = start.challengeId.orEmpty(),
        challenge = start.challenge.orEmpty(),
        deviceId = deviceId(),
        payloadHash = start.payloadHash.orEmpty(),
    )

    companion object {
        const val PURPOSE = "LOAN"

        const val TYPE_OPEN = "OPEN"
        const val TYPE_REPAY = "REPAY"
        const val REPAY_INSTALLMENT = "INSTALLMENT"
        const val REPAY_PAYOFF = "PAYOFF"

        const val STATUS_SUCCESS = "SUCCESS"
        const val LOAN_ACTIVE = "ACTIVE"
        const val LOAN_OVERDUE = "OVERDUE"
        const val LOAN_CLOSED = "CLOSED"

        /** Lãi suất hoặc số tiền phải trả khác số khách đã xem: tải lại rồi để khách xem, bấm lại. */
        const val TERMS_CHANGED = "TERMS_CHANGED"

        /** Lý do BE từ chối làm số liệu trên màn không còn đúng: màn hình phải tải lại. */
        val STALE_CODES = setOf(TERMS_CHANGED, "TERMS_NOT_ACCEPTED", "COLLATERAL_INVALID", "LIMIT_EXCEEDED",
            "NOTHING_TO_PAY")

        /**
         * Xác nhận lệnh: thêm SERVER_ERROR (ESB / core không trả lời kịp). Lệnh vẫn ở trạng thái đang xử lý, BE tự gửi
         * lại, nên báo ngay trên màn chứ không đưa khách về màn đăng nhập.
         */
        val CONFIRM_INLINE_CODES: Set<String> get() = INLINE_CODES + ApiException.SERVER_ERROR

        /** Khách sửa được ngay trên màn: đổi sổ, số tiền, kỳ hạn, tài khoản, nhập lại OTP. Không popup, không đăng xuất. */
        val INLINE_CODES = STALE_CODES + setOf(
            "AMOUNT_INVALID", "ACCOUNT_INVALID", "INSUFFICIENT_BALANCE", "LOAN_NOT_FOUND", "ORDER_INVALID",
            "BIOMETRIC_INVALID", "OTP_INVALID", "OTP_EXPIRED", "OTP_LOCKED", "OTP_RESEND_TOO_SOON", "OTP_RESEND_LIMIT",
            "VALIDATION_ERROR",
        )
    }
}
