package com.example.hydro.ui.home

import kotlin.math.absoluteValue

/** Định dạng số tiền kiểu Việt Nam, ví dụ 25750000 → "25.750.000 ₫". */
fun formatVnd(amount: Long): String {
    val digits = amount.absoluteValue.toString()
    val grouped = digits.reversed().chunked(3).joinToString(".").reversed()
    return (if (amount < 0) "-" else "") + "$grouped ₫"
}

/** Số tiền giao dịch luôn có dấu: tiền vào "+500.000 ₫", tiền ra "-500.000 ₫". */
fun formatSignedVnd(amount: Long): String =
    if (amount > 0) "+" + formatVnd(amount) else formatVnd(amount)

/** Chia số tài khoản thành nhóm 4 số cho dễ đọc, ví dụ "190320268888" → "1903 2026 8888". */
/**
 * Giờ BE trả dạng ISO ("2026-11-12T08:30:15.123+07:00") thành "08:30 12/11/2026" (giờ của server, không đổi múi giờ).
 * Không đọc được thì trả nguyên chuỗi. Không dùng java.time vì app chạy từ Android 7.
 */
fun formatIsoDateTime(value: String?): String {
    if (value.isNullOrBlank()) return "—"
    val match = Regex("""^(\d{4})-(\d{2})-(\d{2})T(\d{2}):(\d{2})""").find(value) ?: return value
    val (year, month, day, hour, minute) = match.destructured
    return "$hour:$minute $day/$month/$year"
}

fun formatAccountNumber(number: String): String = number.chunked(4).joinToString(" ")

/** Lời chào theo giờ trong ngày (0-23). */
fun greetingFor(hour: Int): String = when (hour) {
    in 5..10 -> "Chào buổi sáng"
    in 11..13 -> "Chào buổi trưa"
    in 14..17 -> "Chào buổi chiều"
    else -> "Chào buổi tối"
}

/** Họ tên viết hoa từ chip ("NGUYỄN VĂN AN") đổi thành "Nguyễn Văn An". */
fun toDisplayName(fullName: String): String =
    fullName.trim()
        .split(Regex("\\s+"))
        .filter { it.isNotEmpty() }
        .joinToString(" ") { word -> word.lowercase().replaceFirstChar { it.uppercase() } }

/** Chữ cái hiện trên ảnh đại diện: chữ đầu của tên (từ cuối cùng), ví dụ "Nguyễn Văn An" → "A". */
fun avatarInitial(fullName: String): String =
    fullName.trim().split(Regex("\\s+")).lastOrNull()?.firstOrNull()?.uppercase() ?: "?"

/** Ngày yyyy-MM-dd thành dd/MM/yyyy; định dạng khác thì giữ nguyên. */
fun formatIsoDate(value: String?): String {
    val text = value.orEmpty()
    val match = Regex("""(\d{4})-(\d{2})-(\d{2}).*""").matchEntire(text) ?: return text
    val (year, month, day) = match.destructured
    return "$day/$month/$year"
}
