package com.example.hydro.data.auth

import kotlinx.coroutines.delay

/** Thông tin khách đã đăng nhập. */
data class UserProfile(
    val username: String,
    /** Họ tên viết hoa chữ cái đầu, ví dụ "Nguyễn Văn An". */
    val fullName: String,
)

/** Kết quả đăng nhập. */
sealed interface LoginResult {
    data class Success(val user: UserProfile) : LoginResult

    /** Sai tên đăng nhập hoặc mật khẩu. Không nói rõ sai cái nào để kẻ gian khó dò tài khoản. */
    data object InvalidCredentials : LoginResult
}

/**
 * Đăng nhập. Màn đăng nhập chỉ biết đến interface này, nên khi có API của BE chỉ cần viết thêm
 * một lớp gọi API rồi truyền vào thay cho [MockAuthService].
 */
interface AuthService {
    suspend fun login(username: String, password: String): LoginResult
}

/** Tài khoản demo luôn đăng nhập được (có hiện gợi ý trên màn đăng nhập). */
const val DEMO_USERNAME = "hustbank"
const val DEMO_PASSWORD = "Hust@2026"

/**
 * Danh sách tài khoản giả, chỉ nằm trong bộ nhớ: gồm tài khoản demo và các tài khoản vừa đăng ký
 * trong lần mở app này (tắt app là mất).
 * TODO: bỏ khi có API đăng ký, đăng nhập thật. Bản thật không bao giờ giữ mật khẩu trong app.
 */
object DemoAccounts {
    private data class Account(val password: String, val user: UserProfile)

    private val accounts = mutableMapOf(
        DEMO_USERNAME to Account(DEMO_PASSWORD, UserProfile(DEMO_USERNAME, "Nguyễn Văn An")),
    )

    fun add(username: String, password: String, fullName: String) {
        accounts[username] = Account(password, UserProfile(username, fullName))
    }

    fun find(username: String, password: String): UserProfile? =
        accounts[username]?.takeIf { it.password == password }?.user

    fun isDemo(username: String): Boolean = username == DEMO_USERNAME
}

/** Bản giả lập: chờ 1,2 giây rồi kiểm tra trong [DemoAccounts]. */
class MockAuthService : AuthService {

    override suspend fun login(username: String, password: String): LoginResult {
        delay(1200)
        val user = DemoAccounts.find(username, password) ?: return LoginResult.InvalidCredentials
        return LoginResult.Success(user)
    }
}

/**
 * Khách đang đăng nhập, dùng chung giữa các màn. Chỉ nằm trong bộ nhớ: tắt app là phải đăng nhập lại.
 * TODO: khi có BE thì giữ thêm token đăng nhập ở đây.
 */
object UserSession {
    var currentUser: UserProfile? = null

    fun clear() {
        currentUser = null
    }
}
