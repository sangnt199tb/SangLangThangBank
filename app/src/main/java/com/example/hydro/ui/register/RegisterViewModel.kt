package com.example.hydro.ui.register

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.hydro.data.api.ApiException
import com.example.hydro.data.auth.DemoAccounts
import com.example.hydro.data.ekyc.EkycSession
import com.example.hydro.data.onboarding.OnboardingRepository
import com.example.hydro.data.onboarding.STEP_PENDING_REVIEW
import com.example.hydro.data.onboarding.reviewMessage
import com.example.hydro.ui.home.toDisplayName
import kotlinx.coroutines.launch

data class RegisterUiState(
    /** Số điện thoại đã xác thực, cũng là tên đăng nhập mặc định. */
    val phone: String = "",
    val username: String = "",
    val password: String = "",
    val confirmPassword: String = "",
    val usernameError: String? = null,
    val passwordError: String? = null,
    val confirmPasswordError: String? = null,
    /** Lỗi chung từ server, hiện phía trên nút "Đăng ký". */
    val errorMessage: String? = null,
    val isSubmitting: Boolean = false,
    val isRegistered: Boolean = false,
    /** Khác null khi API 9 trả `PENDING_REVIEW`: hồ sơ chờ ngân hàng duyệt, đây là câu hiện cho khách. */
    val reviewMessage: String? = null,
) {
    /** Khách đã đổi tên đăng nhập khác số điện thoại: hiện nút "Dùng số điện thoại" để quay lại. */
    val canResetToPhone: Boolean get() = phone.isNotEmpty() && username != phone
}

/** ViewModel màn tạo tên đăng nhập và mật khẩu. Bấm "Đăng ký" thì gọi API 9 để mở tài khoản. */
class RegisterViewModel : ViewModel() {

    var uiState by mutableStateOf(
        EkycSession.phone.orEmpty().let { phone ->
            // Tên đăng nhập mặc định: tên server gợi ý (hiện là số điện thoại)
            RegisterUiState(phone = phone, username = EkycSession.suggestedUsername ?: phone)
        },
    )
        private set

    fun onUsernameChange(value: String) {
        uiState = uiState.copy(username = CredentialValidator.cleanUsername(value), usernameError = null)
    }

    fun useUsernameFromPhone() {
        uiState = uiState.copy(username = uiState.phone, usernameError = null)
    }

    fun onPasswordChange(value: String) {
        uiState = uiState.copy(password = CredentialValidator.cleanPassword(value), passwordError = null)
    }

    fun onConfirmPasswordChange(value: String) {
        uiState = uiState.copy(
            confirmPassword = CredentialValidator.cleanPassword(value),
            confirmPasswordError = null,
        )
    }

    fun register() {
        val state = uiState
        if (state.isSubmitting) return

        val usernameError = CredentialValidator.validateUsername(state.username)
        val passwordError = CredentialValidator.validatePassword(state.password, state.username)
        val confirmPasswordError = CredentialValidator.validateConfirmPassword(state.password, state.confirmPassword)
        if (listOf(usernameError, passwordError, confirmPasswordError).any { it != null }) {
            uiState = state.copy(
                usernameError = usernameError,
                passwordError = passwordError,
                confirmPasswordError = confirmPasswordError,
            )
            return
        }

        uiState = state.copy(isSubmitting = true, errorMessage = null)
        viewModelScope.launch {
            try {
                val result = OnboardingRepository.register(state.username, state.password)
                val isPendingReview = result.step == STEP_PENDING_REVIEW
                // Hồ sơ chờ duyệt thì chưa đăng nhập được, nên không thêm vào tài khoản giả lập
                if (!isPendingReview) {
                    // TODO: bỏ khi ghép API đăng nhập (auth-api). Lưu tạm để màn đăng nhập giả lập
                    // đăng nhập được bằng tài khoản vừa tạo (mất khi tắt app)
                    DemoAccounts.add(
                        username = state.username,
                        password = state.password,
                        fullName = (result.fullName ?: EkycSession.citizenInfo?.fullName)?.let(::toDisplayName)
                            ?: state.username,
                    )
                }
                // Luồng mở tài khoản đã kết thúc (cả khi chờ duyệt): xoá dữ liệu khỏi bộ nhớ
                EkycSession.clear()
                uiState = uiState.copy(
                    isSubmitting = false,
                    isRegistered = true,
                    reviewMessage = if (isPendingReview) reviewMessage(result.message) else null,
                )
            } catch (e: ApiException) {
                uiState = when (e.code) {
                    "USERNAME_INVALID", "USERNAME_TAKEN" -> uiState.copy(isSubmitting = false, usernameError = e.message)
                    "PASSWORD_WEAK" -> uiState.copy(isSubmitting = false, passwordError = e.message)
                    else -> uiState.copy(isSubmitting = false, errorMessage = e.displayMessage)
                }
            }
        }
    }

    /** Gọi sau khi đã chuyển màn, để khi quay lại không tự chuyển đi lần nữa. */
    fun onRegisteredHandled() {
        uiState = uiState.copy(isRegistered = false)
    }
}
