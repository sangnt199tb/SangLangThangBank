package com.example.hydro.data.onboarding

import com.example.hydro.data.api.LocalizedText

/** Phiên bản điều khoản để sẵn trong app mà khách tích đồng ý (gửi ở API 2). */
const val TERMS_VERSION = "2026.09"

/**
 * Các mã lỗi cho biết giao dịch không dùng được nữa: hết hạn, không hợp lệ, hoặc server đã huỷ
 * (số điện thoại/email đã là khách hàng). Gặp các lỗi này thì phải làm lại từ màn nhập thông tin.
 */
val TRANSACTION_ENDED_CODES = setOf(
    "TRANSACTION_INVALID",
    "TRANSACTION_EXPIRED",
    "PHONE_ALREADY_REGISTERED",
    "EMAIL_ALREADY_REGISTERED",
)

/** `step` API 9 trả khi hồ sơ cần nhân viên ngân hàng duyệt tay. Tài khoản chưa dùng được cho tới khi duyệt. */
const val STEP_PENDING_REVIEW = "PENDING_REVIEW"

/** Câu hiện khi server không gửi `message` kèm `PENDING_REVIEW`. */
const val DEFAULT_REVIEW_MESSAGE =
    "Hồ sơ của bạn đang được ngân hàng xem xét. Kết quả sẽ được gửi qua email trong 1–2 ngày làm việc."

/** Câu hiện ở màn "Hồ sơ đang được xem xét": lấy `message.vi` của API 9, không có thì dùng câu mặc định. */
fun reviewMessage(message: LocalizedText?): String =
    message?.vi?.takeIf { it.isNotBlank() } ?: DEFAULT_REVIEW_MESSAGE

/** Lỗi xác thực OTP khách tự xử lý được ngay trên màn OTP (nhập lại, gửi lại mã), không hiện popup. */
val OTP_RETRYABLE_CODES = setOf("OTP_INVALID", "OTP_EXPIRED")

/**
 * Đổi ngày OCR ("dd/MM/yyyy") sang dạng 8 chữ số "ddMMyyyy" mà màn quét chip dùng.
 * Không đọc được (null, sai dạng) thì trả chuỗi rỗng để khách tự nhập.
 */
fun toChipKeyDate(date: String?): String {
    val digits = date.orEmpty().filter { it in '0'..'9' }
    return if (digits.length == 8) digits else ""
}

/** Đổi giới tính đọc từ chip ("Nam", "Nữ"...) sang dạng BE nhận: "MALE" hoặc "FEMALE". */
fun toApiGender(gender: String): String = when (gender.trim().lowercase()) {
    "nam", "male", "m" -> "MALE"
    "nữ", "nu", "female", "f" -> "FEMALE"
    // Dạng lạ thì gửi nguyên, server sẽ báo VALIDATION_ERROR
    else -> gender.trim().uppercase()
}
