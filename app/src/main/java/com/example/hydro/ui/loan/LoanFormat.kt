package com.example.hydro.ui.loan

import com.example.hydro.data.api.LoanInfo
import com.example.hydro.data.api.LoanInstallment
import com.example.hydro.data.api.LoanOffer
import com.example.hydro.data.loan.LoanAppService
import com.example.hydro.ui.home.formatVnd

/** Các hàm thuần định dạng, kiểm tra cho màn khoản vay (có unit test). */

fun loanStatusLabel(status: String?, closeReason: String?): String = when {
    status == LoanAppService.LOAN_ACTIVE -> "Đang vay"
    status == LoanAppService.LOAN_OVERDUE -> "Quá hạn"
    closeReason == "EARLY" -> "Đã trả hết trước hạn"
    closeReason == "COLLATERAL" -> "Đã thu từ sổ tiết kiệm"
    else -> "Đã trả hết"
}

fun installmentStatusLabel(status: String?): String = when (status) {
    "PAID" -> "Đã trả"
    "OVERDUE" -> "Quá hạn"
    "CANCELLED" -> "Không phải trả"
    else -> "Chưa trả"
}

/** Vì sao sổ này không vay được. Giá trị lạ (BE thêm sau) thì nói chung chung. */
fun offerReasonLabel(reason: String?): String = when (reason) {
    "PLEDGED" -> "Đang cầm cố cho khoản vay khác"
    "MATURITY_TOO_CLOSE" -> "Sổ sắp đáo hạn"
    "AMOUNT_TOO_LOW" -> "Tiền gửi chưa đủ mức vay tối thiểu"
    "OUTSTANDING_LIMIT" -> "Đã hết hạn mức vay trực tuyến"
    "PRODUCT_INACTIVE" -> "Tạm ngừng cho vay"
    else -> "Hiện không vay được trên sổ này"
}

/** Lỗi số tiền vay hiện dưới ô nhập; null: hợp lệ hoặc chưa nhập. */
fun loanAmountError(amount: Long, offer: LoanOffer?, minAmount: Long): String? {
    if (offer == null || amount <= 0) return null
    val max = offer.maxAmount ?: 0
    return when {
        amount < minAmount -> "Số tiền vay tối thiểu ${formatVnd(minAmount)}"
        amount > max -> "Sổ này vay được tối đa ${formatVnd(max)}"
        else -> null
    }
}

/** Kỳ hạn sau khi đổi sổ: giữ kỳ hạn đang chọn nếu sổ mới cho phép, không thì lùi về kỳ hạn dài nhất của sổ đó. */
fun clampTerm(term: Int?, maxTermMonths: Int?): Int? {
    val max = maxTermMonths ?: 0
    if (max < 1) return null
    return (term ?: max).coerceIn(1, max)
}

/** Kỳ gồm những gì, bỏ phần bằng 0: "Lãi 49.684 ₫", "Gốc 9.000.000 ₫ + lãi 48.082 ₫ + lãi quá hạn 2.404 ₫". */
fun installmentDetail(item: LoanInstallment): String {
    val parts = listOf("gốc" to item.principalDue, "lãi" to item.interestDue, "lãi quá hạn" to item.overdueInterest)
        .filter { (it.second ?: 0) > 0 }
        .joinToString(" + ") { (label, amount) -> "$label ${formatVnd(amount ?: 0)}" }
    return parts.replaceFirstChar { it.uppercase() }
}

/** Lãi suất quá hạn %/năm, ví dụ 6,5 × 150% = 9,75. */
fun overdueRate(loan: LoanInfo): Double = (loan.interestRate ?: 0.0) * (loan.overdueRatePercent ?: 100.0) / 100
