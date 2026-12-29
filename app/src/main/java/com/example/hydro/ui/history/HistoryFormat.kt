package com.example.hydro.ui.history

import com.example.hydro.data.account.toTransaction
import com.example.hydro.data.api.AccountEntryItem
import java.util.Calendar

/** Một dòng trên màn lịch sử: [dayLabel] dùng để nhóm theo ngày. Tiền ra là số âm. */
data class HistoryItem(
    val entry: AccountEntryItem,
    val title: String,
    val note: String?,
    val amount: Long,
    val dayLabel: String,
    val time: String,
)

/**
 * BE trả thời gian dạng "dd/MM/yyyy HH:mm" (giờ Việt Nam). [today]: ngày hôm nay của máy, để ghi "Hôm nay" / "Hôm qua".
 * Không dùng java.time vì app chạy từ Android 7.
 */
internal fun AccountEntryItem.toHistoryItem(today: Calendar): HistoryItem {
    val transaction = toTransaction()
    val createdAt = createdAt.orEmpty()
    val date = createdAt.substringBefore(' ')
    return HistoryItem(
        entry = this,
        title = transaction.title,
        note = description,
        amount = transaction.amount,
        dayLabel = dayLabel(date, today),
        time = createdAt.substringAfter(' ', ""),
    )
}

/** "18/11/2026" → "Hôm nay" / "Hôm qua" / giữ nguyên. Chuỗi lạ thì giữ nguyên. */
internal fun dayLabel(date: String, today: Calendar): String {
    fun format(calendar: Calendar) = "%02d/%02d/%04d".format(
        calendar.get(Calendar.DAY_OF_MONTH), calendar.get(Calendar.MONTH) + 1, calendar.get(Calendar.YEAR),
    )
    val yesterday = (today.clone() as Calendar).apply { add(Calendar.DAY_OF_MONTH, -1) }
    return when (date) {
        format(today) -> "Hôm nay"
        format(yesterday) -> "Hôm qua"
        else -> date.ifBlank { "—" }
    }
}

/** Tên loại dòng sổ cái cho bảng chi tiết. */
internal fun entryTypeLabel(type: String?): String = when (type) {
    "TRANSFER" -> "Chuyển tiền"
    "FEE" -> "Phí dịch vụ"
    "TOPUP" -> "Nạp tiền"
    else -> type ?: "—"
}
