package com.example.hydro.data.card

import com.example.hydro.data.api.ApiClient
import com.example.hydro.data.api.ApiException
import com.example.hydro.data.api.CardApi
import com.example.hydro.data.api.CardEntry
import com.example.hydro.data.api.CardInfo
import com.example.hydro.data.api.CardOffersResponse
import com.example.hydro.data.api.CardOrderCreateRequest
import com.example.hydro.data.api.CardOrderResult
import com.example.hydro.data.api.CardOrderStartResponse
import com.example.hydro.data.api.OrderConfirmRequest
import com.example.hydro.data.api.OrderStart
import com.example.hydro.data.api.apiCall
import com.example.hydro.data.biometric.biometricMessage
import com.example.hydro.data.transfer.BalanceUpdates
import java.util.UUID

/**
 * Gọi API thẻ C1 – C9 (đặc tả BE: docs/design/the-va-tiet-kiem.md). Ký vân tay làm ở màn hình, ở đây chỉ dựng nội dung
 * ký. Lỗi thì ném [com.example.hydro.data.api.ApiException]; lỗi trong [INLINE_CODES] hiện trên màn.
 */
class CardAppService(
    private val api: CardApi = ApiClient.cards,
    private val deviceId: () -> String = { ApiClient.deviceId },
) {

    suspend fun list(): List<CardInfo> = apiCall(INLINE_CODES) { api.list() }.cards.orEmpty()

    suspend fun offers(): CardOffersResponse = apiCall(INLINE_CODES) { api.offers() }

    suspend fun get(cardRef: String): CardInfo = apiCall(INLINE_CODES) { api.get(cardRef) }

    /** Một trang lịch sử, mới nhất trước. Trả danh sách và còn trang sau không. */
    suspend fun history(cardRef: String, page: Int, size: Int = PAGE_SIZE): Pair<List<CardEntry>, Boolean> {
        val response = apiCall(INLINE_CODES) { api.history(cardRef, page, size) }
        val items = response.items.orEmpty()
        val total = response.totalElements ?: 0
        return items to ((page + 1).toLong() * size < total)
    }

    suspend fun lock(cardRef: String): CardInfo = apiCall(INLINE_CODES) { api.lock(cardRef) }

    suspend fun block(cardRef: String): CardInfo = apiCall(INLINE_CODES) { api.block(cardRef) }

    /** Mỗi lần khách bấm nút một Idempotency-Key mới. */
    suspend fun create(request: CardOrderCreateRequest, idempotencyKey: String = UUID.randomUUID().toString()):
        CardOrderStartResponse = apiCall(INLINE_CODES) { api.create(idempotencyKey, request) }

    suspend fun confirm(orderId: String, signature: String? = null, otp: String? = null): CardOrderResult =
        apiCall(CONFIRM_INLINE_CODES) { api.confirm(orderId, OrderConfirmRequest(signature, otp)) }
            .also { if (it.type == TYPE_REPAY && it.status == STATUS_SUCCESS) BalanceUpdates.notifyChanged() }

    suspend fun order(orderId: String): CardOrderResult = apiCall(INLINE_CODES) { api.order(orderId) }

    /** Nội dung ký vân tay, trùng với BE: `HUSTBANK|CARD|challengeId|challenge|deviceId|payloadHash`. */
    fun signingMessage(start: OrderStart): ByteArray = biometricMessage(
        purpose = PURPOSE,
        challengeId = start.challengeId.orEmpty(),
        challenge = start.challenge.orEmpty(),
        deviceId = deviceId(),
        payloadHash = start.payloadHash.orEmpty(),
    )

    companion object {
        const val PURPOSE = "CARD"
        const val PAGE_SIZE = 20

        const val TYPE_ISSUE = "ISSUE"
        const val TYPE_UNLOCK = "UNLOCK"
        const val TYPE_REVEAL = "REVEAL"
        const val TYPE_CONTROLS = "CONTROLS"
        const val TYPE_REPAY = "REPAY"

        const val STATUS_SUCCESS = "SUCCESS"
        const val STATUS_PROCESSING = "PROCESSING"

        const val CARD_DEBIT = "DEBIT"
        const val CARD_CREDIT = "CREDIT"
        const val CARD_ACTIVE = "ACTIVE"
        const val CARD_LOCKED = "LOCKED"
        const val CARD_BLOCKED = "BLOCKED"

        /**
         * Xác nhận lệnh: thêm SERVER_ERROR (ESB / core không trả lời kịp). Lệnh vẫn ở trạng thái đang xử lý, BE tự gửi
         * lại, nên báo ngay trên màn chứ không đưa khách về màn đăng nhập.
         */
        val CONFIRM_INLINE_CODES: Set<String> get() = INLINE_CODES + ApiException.SERVER_ERROR

        /** Khách sửa được ngay trên màn: chọn lại, nhập lại số tiền, nhập lại OTP. Không popup, không đăng xuất. */
        val INLINE_CODES = setOf(
            "CARD_STATUS_INVALID", "CARD_NOT_ALLOWED", "CARD_LIMIT_REACHED", "ACCOUNT_INVALID", "AMOUNT_INVALID",
            "INSUFFICIENT_BALANCE", "ORDER_INVALID", "BIOMETRIC_INVALID", "OTP_INVALID", "OTP_EXPIRED", "OTP_LOCKED",
            "OTP_RESEND_TOO_SOON", "OTP_RESEND_LIMIT", "VALIDATION_ERROR",
        )
    }
}
