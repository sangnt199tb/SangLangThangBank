package com.example.hydro.ui.nfc

/** Kiểm tra thông tin mở chip khách nhập. Ngày nhập dạng 8 chữ số "ddMMyyyy". */
object ChipKeyValidator {
    const val ID_NUMBER_LENGTH = 12
    const val DATE_LENGTH = 8

    fun validateIdNumber(idNumber: String): String? = when {
        idNumber.isEmpty() -> "Vui lòng nhập số CCCD."
        idNumber.length != ID_NUMBER_LENGTH || !idNumber.all { it in '0'..'9' } -> "Số CCCD gồm 12 chữ số."
        else -> null
    }

    /** [label] viết hoa chữ đầu, ví dụ "Ngày sinh". */
    fun validateDate(date: String, label: String): String? = when {
        date.isEmpty() -> "Vui lòng nhập ${label.lowercase()}."
        !isValidDate(date) -> "$label không hợp lệ."
        else -> null
    }

    /** "15051995" là ngày có thật trên lịch. Tự tính vì java.time cần Android 8 trở lên. */
    fun isValidDate(date: String): Boolean {
        if (date.length != DATE_LENGTH || !date.all { it in '0'..'9' }) return false
        val day = date.substring(0, 2).toInt()
        val month = date.substring(2, 4).toInt()
        val year = date.substring(4, 8).toInt()
        if (year !in 1900..2199 || month !in 1..12) return false
        val isLeapYear = (year % 4 == 0 && year % 100 != 0) || year % 400 == 0
        val daysInMonth = when (month) {
            2 -> if (isLeapYear) 29 else 28
            4, 6, 9, 11 -> 30
            else -> 31
        }
        return day in 1..daysInMonth
    }

    /** Chỉ giữ chữ số, tối đa [maxLength] ký tự. */
    fun digitsOnly(input: String, maxLength: Int): String = input.filter { it in '0'..'9' }.take(maxLength)

    /** Hiện ngày đang gõ có dấu "/": "150519" thành "15/05/19". */
    fun formatDateInput(digits: String): String = buildString {
        digits.forEachIndexed { index, char ->
            if (index == 2 || index == 4) append('/')
            append(char)
        }
    }
}
