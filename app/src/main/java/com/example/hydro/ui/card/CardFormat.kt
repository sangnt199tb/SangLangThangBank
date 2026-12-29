package com.example.hydro.ui.card

import com.example.hydro.data.api.CreditInfo

/** Các hàm thuần định dạng cho màn thẻ (có unit test). */

fun cardStatusLabel(status: String?): String = when (status) {
    "ACTIVE" -> "Đang hoạt động"
    "LOCKED" -> "Đang khoá tạm"
    "BLOCKED" -> "Đã báo mất"
    "CLOSED" -> "Đã đóng"
    else -> "Không rõ"
}

fun cardTypeLabel(cardType: String?): String = if (cardType == "CREDIT") "Thẻ tín dụng" else "Thẻ ghi nợ"

/** Lý do không được phát hành một sản phẩm thẻ. */
fun offerReasonLabel(reason: String?): String = when (reason) {
    "NO_PAYMENT_ACCOUNT" -> "Bạn cần một tài khoản thanh toán đang hoạt động"
    "KYC_NOT_ELIGIBLE" -> "Cần xác minh danh tính để mở thẻ tín dụng"
    "ALREADY_HAS_CREDIT_CARD" -> "Bạn đã có thẻ tín dụng"
    else -> "Chưa phát hành được"
}

/** Số thẻ chia nhóm 4: "9704 9912 3456 7890". Số che ("970499******7890") cũng chia như vậy. */
fun formatPan(pan: String?): String = pan.orEmpty().filter { !it.isWhitespace() }.chunked(4).joinToString(" ")

/** Loại giao dịch thẻ tín dụng hiện cho khách. */
fun cardEntryLabel(txnType: String?, direction: String?): String = when {
    txnType == "CARD_REPAY" -> "Trả nợ thẻ"
    txnType == "CARD_SPEND" -> "Chi tiêu thẻ"
    direction == "CR" -> "Ghi có"
    else -> "Chi tiêu"
}

/** Ba cách chọn số tiền trả nợ. */
enum class RepayOption { MINIMUM, FULL, CUSTOM }

/** Số tiền trả theo lựa chọn; tự nhập thì dùng [custom]. Tối thiểu bằng 0 (đã trả đủ kỳ) thì lấy toàn bộ dư nợ. */
fun repayAmount(option: RepayOption, credit: CreditInfo?, custom: Long): Long = when (option) {
    RepayOption.MINIMUM -> (credit?.minimumPayment ?: 0).takeIf { it > 0 } ?: (credit?.outstanding ?: 0)
    RepayOption.FULL -> credit?.outstanding ?: 0
    RepayOption.CUSTOM -> custom
}

/** Hạn mức ngày đọc từ ô nhập: chỉ chữ số, bỏ số 0 đầu, tối đa [CARD_DAILY_LIMIT_MAX]. */
fun parseDailyLimit(input: String): Long? = input.filter { it.isDigit() }.trimStart('0').take(12).toLongOrNull()
    ?.coerceAtMost(CARD_DAILY_LIMIT_MAX)

/** Hạn mức chi tiêu ngày tối đa (trùng spec BE). */
const val CARD_DAILY_LIMIT_MAX = 100_000_000L

/** Số tiền trả nợ tối thiểu (trùng `card.min-repayment` của BE). */
const val CARD_MIN_REPAYMENT = 10_000L
