package com.example.hydro.ui.statement

import java.util.Calendar
import java.util.TimeZone

/**
 * Một ngày (không có giờ) cho sao kê. Không dùng java.time vì app chạy từ Android 7.
 * [month] từ 1 đến 12.
 */
data class Day(val year: Int, val month: Int, val day: Int) : Comparable<Day> {

    /** Dạng gửi API: yyyy-MM-dd. */
    fun iso(): String = "%04d-%02d-%02d".format(year, month, day)

    /** Dạng hiển thị: dd/MM/yyyy. */
    fun display(): String = "%02d/%02d/%04d".format(day, month, year)

    /** Nửa đêm UTC của ngày này (DatePicker của Material 3 dùng mốc UTC). */
    fun utcMillis(): Long = utc().apply {
        clear()
        set(year, month - 1, day)
    }.timeInMillis

    override fun compareTo(other: Day): Int = compareValuesBy(this, other, Day::year, Day::month, Day::day)

    companion object {
        fun of(calendar: Calendar): Day = Day(
            calendar.get(Calendar.YEAR),
            calendar.get(Calendar.MONTH) + 1,
            calendar.get(Calendar.DAY_OF_MONTH),
        )

        fun fromUtcMillis(millis: Long): Day = of(utc().apply { timeInMillis = millis })

        private fun utc(): Calendar = Calendar.getInstance(TimeZone.getTimeZone("UTC"))
    }
}

/** Quy tắc kỳ sao kê trên ứng dụng (docs/design/sao-ke-tai-khoan.md mục 5.1). */
object StatementRange {

    /** Khoảng tối đa (khoảng 3 tháng), khớp BE. */
    const val MAX_DAYS = 92

    /** Ngày sớm nhất có sổ cái. */
    val EARLIEST = Day(2026, 1, 1)

    fun today(now: Calendar = Calendar.getInstance()): Day = Day.of(now)

    fun thisMonth(today: Day): Pair<Day, Day> = Day(today.year, today.month, 1) to today

    fun lastMonth(today: Day): Pair<Day, Day> {
        val first = shiftMonth(today.year, today.month, -1)
        return first to Day(first.year, first.month, daysInMonth(first.year, first.month))
    }

    /** Từ ngày 1 của hai tháng trước đến hôm nay: luôn không quá [MAX_DAYS] ngày. */
    fun lastThreeMonths(today: Day): Pair<Day, Day> = shiftMonth(today.year, today.month, -2) to today

    /** Số ngày tính cả hai đầu. */
    fun daysInclusive(from: Day, to: Day): Long = (to.utcMillis() - from.utcMillis()) / DAY_MILLIS + 1

    /** null nếu hợp lệ, ngược lại là câu báo lỗi cho khách. */
    fun validate(from: Day?, to: Day?, today: Day): String? = when {
        from == null || to == null -> "Vui lòng chọn từ ngày và đến ngày."
        from > to -> "Từ ngày phải trước hoặc bằng đến ngày."
        to > today -> "Đến ngày không được sau hôm nay."
        from < EARLIEST -> "Chỉ tải được sao kê từ ngày ${EARLIEST.display()}."
        daysInclusive(from, to) > MAX_DAYS -> "Mỗi lần tải tối đa 3 tháng ($MAX_DAYS ngày)."
        else -> null
    }

    /** Tên tệp khi lưu: SaoKe_<số TK>_<từ>_<đến>.pdf. */
    fun fileName(accountNumber: String, from: Day, to: Day): String =
        "SaoKe_${accountNumber}_${from.iso()}_${to.iso()}.pdf"

    private fun shiftMonth(year: Int, month: Int, delta: Int): Day {
        val index = year * 12 + (month - 1) + delta
        return Day(index / 12, index % 12 + 1, 1)
    }

    private fun daysInMonth(year: Int, month: Int): Int = Calendar.getInstance().apply {
        clear()
        set(year, month - 1, 1)
    }.getActualMaximum(Calendar.DAY_OF_MONTH)

    private const val DAY_MILLIS = 24L * 60 * 60 * 1000
}
