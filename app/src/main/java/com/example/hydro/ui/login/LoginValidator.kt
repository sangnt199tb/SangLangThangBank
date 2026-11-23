package com.example.hydro.ui.login

/**
 * Kiểm tra ô nhập ở màn đăng nhập. Hàm validate trả về câu báo lỗi, hoặc null nếu hợp lệ.
 * Chỉ kiểm tra đã nhập hay chưa: đúng sai là việc của server.
 */
object LoginValidator {

    fun validateUsername(username: String): String? =
        if (username.isBlank()) "Vui lòng nhập tên đăng nhập" else null

    fun validatePassword(password: String): String? =
        if (password.isEmpty()) "Vui lòng nhập mật khẩu" else null
}
