package com.example.hydro.ui.login

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.hydro.data.auth.AuthService
import com.example.hydro.data.auth.LoginResult
import com.example.hydro.data.auth.MockAuthService
import com.example.hydro.data.auth.UserSession
import com.example.hydro.ui.register.CredentialValidator
import kotlinx.coroutines.launch

/** Tên tham số tên đăng nhập điền sẵn trên đường dẫn điều hướng, ví dụ "login?username=nguyenvan.an". */
const val LOGIN_USERNAME_ARG = "username"

data class LoginUiState(
    val username: String = "",
    val password: String = "",
    val usernameError: String? = null,
    val passwordError: String? = null,
    /** Lỗi chung (sai tên đăng nhập hoặc mật khẩu), hiện phía trên nút đăng nhập. */
    val errorMessage: String? = null,
    val remainingAttempts: Int = MAX_LOGIN_ATTEMPTS,
    val isSubmitting: Boolean = false,
    val isLoggedIn: Boolean = false,
) {
    val isLocked: Boolean get() = remainingAttempts <= 0
}

/**
 * ViewModel màn đăng nhập. Tên đăng nhập điền sẵn (nếu có, ví dụ vừa đăng ký xong)
 * lấy từ đường dẫn điều hướng qua [SavedStateHandle].
 */
class LoginViewModel(savedStateHandle: SavedStateHandle) : ViewModel() {

    // TODO: thay bằng lớp gọi API đăng nhập của BE
    private val authService: AuthService = MockAuthService()

    var uiState by mutableStateOf(LoginUiState(username = savedStateHandle.get<String>(LOGIN_USERNAME_ARG).orEmpty()))
        private set

    fun onUsernameChange(value: String) {
        uiState = uiState.copy(username = CredentialValidator.cleanUsername(value), usernameError = null, errorMessage = null)
    }

    fun onPasswordChange(value: String) {
        uiState = uiState.copy(password = CredentialValidator.cleanPassword(value), passwordError = null, errorMessage = null)
    }

    fun login() {
        val state = uiState
        if (state.isSubmitting || state.isLocked) return

        val usernameError = LoginValidator.validateUsername(state.username)
        val passwordError = LoginValidator.validatePassword(state.password)
        if (usernameError != null || passwordError != null) {
            uiState = state.copy(usernameError = usernameError, passwordError = passwordError)
            return
        }

        uiState = state.copy(isSubmitting = true, errorMessage = null)
        viewModelScope.launch {
            when (val result = authService.login(state.username, state.password)) {
                is LoginResult.Success -> {
                    UserSession.currentUser = result.user
                    uiState = uiState.copy(isSubmitting = false, password = "", isLoggedIn = true)
                }

                LoginResult.InvalidCredentials -> {
                    // TODO: bản thật thì server đếm số lần sai và khóa tài khoản; ở đây thoát màn vào lại là về 0
                    val remaining = uiState.remainingAttempts - 1
                    uiState = uiState.copy(
                        isSubmitting = false,
                        password = "",
                        remainingAttempts = remaining,
                        errorMessage = LoginValidator.wrongCredentialsMessage(remaining),
                    )
                }
            }
        }
    }

    /** Gọi sau khi đã chuyển màn, để khi quay lại không tự chuyển đi lần nữa. */
    fun onLoggedInHandled() {
        uiState = uiState.copy(isLoggedIn = false)
    }
}
