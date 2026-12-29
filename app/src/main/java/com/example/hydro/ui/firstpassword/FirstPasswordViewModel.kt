package com.example.hydro.ui.firstpassword

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.hydro.data.auth.AuthService
import com.example.hydro.data.auth.FirstPasswordChange
import com.example.hydro.data.auth.LoginResult
import com.example.hydro.data.auth.RemoteAuthService
import com.example.hydro.data.auth.UserSession
import com.example.hydro.ui.register.CredentialValidator
import kotlinx.coroutines.launch

data class FirstPasswordUiState(
    val username: String = "",
    val password: String = "",
    val confirmPassword: String = "",
    val passwordError: String? = null,
    val confirmPasswordError: String? = null,
    val errorMessage: String? = null,
    val isSubmitting: Boolean = false,
    val isDone: Boolean = false,
)

/**
 * Đổi mật khẩu tạm ở lần đăng nhập đầu (tài khoản mở qua VNeID). Thành công thì đã đăng nhập, sang màn chính.
 */
class FirstPasswordViewModel(
    private val authService: AuthService = RemoteAuthService(),
) : ViewModel() {

    var uiState by mutableStateOf(FirstPasswordUiState(username = FirstPasswordChange.username))
        private set

    fun onPasswordChange(value: String) {
        uiState = uiState.copy(password = CredentialValidator.cleanPassword(value), passwordError = null)
    }

    fun onConfirmPasswordChange(value: String) {
        uiState = uiState.copy(confirmPassword = CredentialValidator.cleanPassword(value), confirmPasswordError = null)
    }

    fun submit() {
        val state = uiState
        if (state.isSubmitting) return
        val passwordError = CredentialValidator.validatePassword(state.password, state.username)
        val confirmError = CredentialValidator.validateConfirmPassword(state.password, state.confirmPassword)
        if (passwordError != null || confirmError != null) {
            uiState = state.copy(passwordError = passwordError, confirmPasswordError = confirmError)
            return
        }
        uiState = state.copy(isSubmitting = true, errorMessage = null)
        viewModelScope.launch {
            uiState = when (val result = authService.changeFirstPassword(state.password)) {
                is LoginResult.Success -> {
                    UserSession.currentUser = result.user
                    uiState.copy(isSubmitting = false, password = "", confirmPassword = "", isDone = true)
                }
                is LoginResult.Failed -> uiState.copy(isSubmitting = false, errorMessage = result.message)
                // Không xảy ra ở đổi mật khẩu lần đầu (máy đã xác thực trước bước này)
                LoginResult.PasswordChangeRequired, LoginResult.DeviceVerificationRequired ->
                    uiState.copy(isSubmitting = false)
            }
        }
    }

    fun onDoneHandled() {
        uiState = uiState.copy(isDone = false)
    }
}
