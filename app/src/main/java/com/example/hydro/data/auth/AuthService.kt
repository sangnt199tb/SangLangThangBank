package com.example.hydro.data.auth

import com.example.hydro.data.api.ApiClient
import com.example.hydro.data.api.ApiException
import com.example.hydro.data.api.AuthApi
import com.example.hydro.data.api.DeviceInfo
import com.example.hydro.data.api.FirstPasswordChangeRequest
import com.example.hydro.data.api.LoginRequest
import com.example.hydro.data.api.SessionApi
import com.example.hydro.data.api.TokenResponse
import com.example.hydro.data.api.apiCall
import com.example.hydro.ui.home.toDisplayName
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeoutOrNull

/** Thông tin khách đã đăng nhập. */
data class UserProfile(
    val username: String,
    /** Họ tên viết hoa chữ cái đầu, ví dụ "Nguyễn Văn An". */
    val fullName: String,
)

/** Kết quả đăng nhập. */
sealed interface LoginResult {
    data class Success(val user: UserProfile) : LoginResult

    /** Đăng nhập không được, [message] hiện cho khách. */
    data class Failed(val message: String) : LoginResult

    /** Đúng mật khẩu tạm (tài khoản mở qua VNeID): phải đổi mật khẩu, [changeToken] giữ ở [FirstPasswordChange]. */
    data object PasswordChangeRequired : LoginResult

    /** Đúng mật khẩu nhưng trên máy khác máy đang dùng: phải xác thực OTP và khuôn mặt ([NewDeviceBinding]). */
    data object DeviceVerificationRequired : LoginResult
}

/**
 * Đổi mật khẩu lần đầu: changeToken và tên đăng nhập giữ trong bộ nhớ (không qua đường dẫn điều hướng),
 * dùng một lần.
 */
object FirstPasswordChange {
    var changeToken: String? = null
        private set
    var username: String = ""
        private set

    fun start(token: String, username: String) {
        changeToken = token
        this.username = username
    }

    fun clear() {
        changeToken = null
        username = ""
    }
}

/** Màn đăng nhập và màn chính chỉ biết đến interface này. */
interface AuthService {
    suspend fun login(username: String, password: String): LoginResult

    /** Đổi mật khẩu tạm rồi đăng nhập luôn. Lỗi: [LoginResult.Failed]. */
    suspend fun changeFirstPassword(newPassword: String): LoginResult

    /** Thu hồi phiên ở server. Lỗi thì bỏ qua: token trên máy vẫn bị xoá. */
    suspend fun logout()
}

/** Gọi API đăng nhập của BE (auth-api.md), rồi lấy họ tên khách bằng `customers/me`. */
class RemoteAuthService(
    private val authApi: AuthApi = ApiClient.auth,
    private val sessionApi: SessionApi = ApiClient.session,
    private val tokens: TokenStore = UserSession.tokens,
    /** Thông tin máy gửi kèm đăng nhập. Test truyền `{ null }` để không gọi Firebase. */
    private val currentDevice: suspend () -> DeviceInfo? = { CurrentDevice.info() },
) : AuthService {

    override suspend fun login(username: String, password: String): LoginResult = try {
        val device = currentDevice()
        val response = apiCall(INLINE_CODES) { authApi.login(LoginRequest(username, password, device)) }
        LoginResult.Success(startSession(response, username, sessionApi, tokens))
    } catch (e: ApiException) {
        val changeToken = e.stringDetail("changeToken")
        if (e.code == PASSWORD_CHANGE_REQUIRED && !changeToken.isNullOrEmpty()) {
            FirstPasswordChange.start(changeToken, username)
            LoginResult.PasswordChangeRequired
        } else if (e.code == DEVICE_VERIFICATION_REQUIRED && NewDeviceBinding.start(e, username)) {
            LoginResult.DeviceVerificationRequired
        } else {
            LoginResult.Failed(e.displayMessage)
        }
    }

    override suspend fun changeFirstPassword(newPassword: String): LoginResult = try {
        val token = FirstPasswordChange.changeToken
            ?: throw ApiException("CHANGE_TOKEN_INVALID", "Phiên đổi mật khẩu đã hết hạn. Vui lòng đăng nhập lại.")
        val response = apiCall(FIRST_CHANGE_INLINE_CODES) {
            authApi.changeFirstPassword(FirstPasswordChangeRequest(token, newPassword))
        }
        val username = FirstPasswordChange.username
        FirstPasswordChange.clear()
        LoginResult.Success(startSession(response, username, sessionApi, tokens))
    } catch (e: ApiException) {
        LoginResult.Failed(e.displayMessage)
    }

    override suspend fun logout() {
        try {
            withTimeoutOrNull(LOGOUT_TIMEOUT_MILLIS) { sessionApi.logout() }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Mất mạng hoặc server lỗi: khách vẫn đăng xuất được trên máy này
        }
    }

    private companion object {
        /** Sai mật khẩu thì hiện ngay trên màn để khách nhập lại, không hiện popup. */
        const val PASSWORD_CHANGE_REQUIRED = "PASSWORD_CHANGE_REQUIRED"

        /**
         * Mật khẩu tạm đúng: chuyển sang màn đổi mật khẩu. Máy mới: sang màn xác thực thiết bị. Chưa có ảnh khuôn mặt
         * mẫu: hiện ngay trên màn (ra chi nhánh). Không hiện popup.
         */
        val INLINE_CODES = setOf(
            "INVALID_CREDENTIALS", PASSWORD_CHANGE_REQUIRED, DEVICE_VERIFICATION_REQUIRED, FACE_REFERENCE_NOT_FOUND,
        )

        /** Mật khẩu mới chưa đạt, trùng mật khẩu tạm: khách sửa ngay trên màn. */
        val FIRST_CHANGE_INLINE_CODES = setOf("PASSWORD_WEAK", "PASSWORD_REUSED")
        const val LOGOUT_TIMEOUT_MILLIS = 5_000L
    }
}

/**
 * Lưu token vừa nhận (đăng nhập bằng mật khẩu hoặc VNeID) rồi lấy họ tên khách bằng `customers/me`.
 * Lỗi thì xoá token và ném [ApiException].
 */
internal suspend fun startSession(
    response: TokenResponse?,
    fallbackUsername: String,
    sessionApi: SessionApi,
    tokens: TokenStore,
): UserProfile = try {
    tokens.save(
        tokens.toTokens(response)
            ?: throw ApiException(ApiException.SERVER_ERROR, "Hệ thống đang bận, vui lòng thử lại sau."),
    )
    val me = apiCall { sessionApi.me() }
    val username = me.username ?: fallbackUsername
    val name = me.customer?.fullName?.takeIf { it.isNotBlank() }?.let(::toDisplayName) ?: username
    UserProfile(username, name)
} catch (e: ApiException) {
    tokens.clear()
    throw e
}

/**
 * Khách đang đăng nhập, dùng chung giữa các màn. Chỉ nằm trong bộ nhớ: tắt app là phải đăng nhập lại.
 */
object UserSession {
    var currentUser: UserProfile? = null
    val tokens = TokenStore()

    fun clear() {
        currentUser = null
        tokens.clear()
    }
}
