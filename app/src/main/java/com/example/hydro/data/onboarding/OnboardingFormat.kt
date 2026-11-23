package com.example.hydro.data.onboarding

import com.example.hydro.data.api.LocalizedText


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

/** Lỗi về dữ liệu chip khách tự xử lý được ngay trên màn quét (quét lại, chụp lại CCCD). */
val CHIP_RETRYABLE_CODES = setOf(
    "CHIP_INTEGRITY_FAILED", "CHIP_DATA_INVALID", "CHIP_OCR_MISMATCH", "ID_NUMBER_INCONSISTENT",
)

/**
 * Đổi ngày OCR ("dd/MM/yyyy") sang dạng 8 chữ số "ddMMyyyy" mà màn quét chip dùng.
 * Không đọc được (null, sai dạng) thì trả chuỗi rỗng để khách tự nhập.
 */
fun toChipKeyDate(date: String?): String {
    val digits = date.orEmpty().filter { it in '0'..'9' }
    return if (digits.length == 8) digits else ""
}

/** V1: QR đọc sai hoặc không khớp: quét lại. */
internal val VNEID_QR_RETRYABLE_CODES = setOf("QR_INVALID", "ID_NUMBER_INCONSISTENT")

/** V2: ảnh không đạt: chụp lại. */
internal val VNEID_FACE_RETRYABLE_CODES = setOf("IMAGE_INVALID", "TERMS_NOT_ACCEPTED")

/** V3: sửa tên đăng nhập, hoặc VNeID bận thì thử lại. */
internal val VNEID_SUBMIT_RETRYABLE_CODES = setOf("USERNAME_INVALID", "USERNAME_TAKEN", "VNEID_UNAVAILABLE")

internal const val DEFAULT_VNEID_CONSENT_SECONDS = 900L

internal const val DEFAULT_VNEID_MESSAGE =
    "Vui lòng mở ứng dụng VNeID và đồng ý chia sẻ thông tin. Kết quả mở tài khoản sẽ được gửi qua email."

/** Lỗi khi tải văn bản (D0, D1, 7a): hiện trên màn, không popup. */
internal val DOCUMENT_INLINE_CODES = setOf("DOCUMENT_NOT_FOUND", "SERVER_ERROR", "NETWORK_ERROR")

/** API 8: hợp đồng chưa xem hoặc đã đổi phiên bản, khách phải xem lại. */
internal val CONTRACT_INLINE_CODES = setOf("CONTRACT_NOT_VIEWED", "CONTRACT_MISMATCH")
