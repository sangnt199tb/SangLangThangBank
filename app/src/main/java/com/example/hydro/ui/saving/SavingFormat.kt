package com.example.hydro.ui.saving

import com.example.hydro.data.saving.SavingAppService

/** Các hàm thuần định dạng cho màn tiết kiệm (có unit test). */

/** Chỉ thị khi đến hạn, thứ tự hiện trên màn. */
val MATURITY_INSTRUCTIONS = listOf(
    SavingAppService.ROLLOVER_PRINCIPAL_INTEREST,
    SavingAppService.ROLLOVER_PRINCIPAL,
    SavingAppService.CLOSE_AT_MATURITY,
)

fun instructionLabel(instruction: String?): String = when (instruction) {
    SavingAppService.ROLLOVER_PRINCIPAL_INTEREST -> "Tái tục cả gốc và lãi"
    SavingAppService.ROLLOVER_PRINCIPAL -> "Tái tục gốc, lãi trả về tài khoản"
    SavingAppService.CLOSE_AT_MATURITY -> "Tất toán, trả gốc và lãi về tài khoản"
    else -> "Không rõ"
}

/** Chỉ thị này trả tiền về tài khoản thanh toán (cần tài khoản nhận). */
fun instructionPaysOut(instruction: String?): Boolean = instruction != SavingAppService.ROLLOVER_PRINCIPAL_INTEREST

/** Lãi suất %/năm: 4.5 → "4,5%/năm", 5.0 → "5%/năm". */
fun formatRate(rate: Double?): String {
    val value = rate ?: 0.0
    val text = if (value == Math.floor(value)) value.toLong().toString()
    else "%.2f".format(java.util.Locale.ROOT, value).trimEnd('0').trimEnd('.')
    return text.replace('.', ',') + "%/năm"
}

/** Kỳ hạn: 1 → "1 tháng", 12 → "12 tháng". */
fun termLabel(months: Int?): String = "${months ?: 0} tháng"

fun depositStatusLabel(status: String?, closeReason: String?, pledged: Boolean? = null): String = when {
    status == SavingAppService.DEPOSIT_ACTIVE && pledged == true -> "Đang cầm cố"
    status == SavingAppService.DEPOSIT_ACTIVE -> "Đang gửi"
    closeReason == "EARLY" -> "Đã tất toán trước hạn"
    closeReason == "MATURED" -> "Đã tất toán khi đến hạn"
    else -> "Đã tất toán"
}

/** Số tiền đọc từ ô nhập: chỉ chữ số, bỏ số 0 đầu. */
fun parseAmount(input: String): String = input.filter { it.isDigit() }.trimStart('0').take(13)
