package com.example.hydro.ui.login

/** Số lần nhập sai mật khẩu tối đa, quá thì tạm khóa nút đăng nhập. */
const val MAX_LOGIN_ATTEMPTS = 5

/**
 * Kiểm tra ô nhập ở màn đăng nhập. Hàm validate trả về câu báo lỗi, hoặc null nếu hợp lệ.
 * Chỉ kiểm tra đã nhập hay chưa: đúng sai là việc của server.
 */
object LoginValidator {

    fun validateUsername(username: String): String? =
        if (username.isBlank()) "Vui lòng nhập tên đăng nhập" else null

    fun validatePassword(password: String): String? =
        if (password.isEmpty()) "Vui lòng nhập mật khẩu" else null

    /** Câu báo sai tên đăng nhập hoặc mật khẩu, kèm số lần còn được thử. */
    fun wrongCredentialsMessage(remainingAttempts: Int): String =
        if (remainingAttempts > 0) {
            "Tên đăng nhập hoặc mật khẩu không đúng. Bạn còn $remainingAttempts lần thử."
        } else {
            "Bạn đã nhập sai quá $MAX_LOGIN_ATTEMPTS lần. Vui lòng thử lại sau hoặc liên hệ tổng đài để được hỗ trợ."
        }
}
