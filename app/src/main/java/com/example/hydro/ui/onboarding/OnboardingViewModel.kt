package com.example.hydro.ui.onboarding

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.hydro.data.api.ApiException
import com.example.hydro.data.ekyc.EkycSession
import com.example.hydro.data.onboarding.OnboardingRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

const val CAPTCHA_LENGTH = 5

/** Toàn bộ dữ liệu mà màn hình cần để hiển thị. */
data class OnboardingUiState(
    val email: String = "",
    val phone: String = "",
    val misCode: String = "",
    val captchaInput: String = "",
    /** Mã và ảnh captcha do server cấp (API 1). null khi đang tải hoặc tải lỗi. */
    val captchaId: String? = null,
    val captchaImage: ImageBitmap? = null,
    val isCaptchaLoading: Boolean = false,
    val acceptedTerms: Boolean = false,
    val emailError: String? = null,
    val phoneError: String? = null,
    val misCodeError: String? = null,
    val captchaError: String? = null,
    /** Lỗi chung từ server (mất mạng, gọi quá nhiều lần, giao dịch hết hạn...), hiện phía trên nút "Tiếp tục". */
    val errorMessage: String? = null,
    val isSubmitting: Boolean = false,
    val isSubmitted: Boolean = false,
)

/**
 * ViewModel giữ trạng thái màn hình onboarding. Dữ liệu không bị mất khi xoay màn hình.
 * Bấm "Tiếp tục" thì gọi API 2 (kiểm tra thông tin, tạo giao dịch) rồi API 3 (gửi OTP qua email).
 */
class OnboardingViewModel : ViewModel() {

    // Bị đưa về đây vì giao dịch cũ hết hạn/bị huỷ thì hiện lý do cho khách
    var uiState by mutableStateOf(OnboardingUiState(errorMessage = EkycSession.consumeRestartMessage()))
        private set

    private var captchaJob: Job? = null

    init {
        loadCaptcha()
    }

    fun onEmailChange(value: String) {
        uiState = uiState.copy(email = value.filterNot { it.isWhitespace() }, emailError = null)
    }

    fun onPhoneChange(value: String) {
        uiState = uiState.copy(phone = value.filter { it in '0'..'9' }.take(10), phoneError = null)
    }

    fun onMisCodeChange(value: String) {
        val cleaned = value.uppercase().filter { it in 'A'..'Z' || it in '0'..'9' }.take(10)
        uiState = uiState.copy(misCode = cleaned, misCodeError = null)
    }

    fun onCaptchaInputChange(value: String) {
        uiState = uiState.copy(captchaInput = value.trim().take(CAPTCHA_LENGTH), captchaError = null)
    }

    /** Gọi sau khi đã chuyển sang màn tiếp theo, để sự kiện "gửi thành công" chỉ xử lý một lần. */
    fun onSubmittedHandled() {
        uiState = uiState.copy(isSubmitted = false)
    }

    fun onAcceptedTermsChange(accepted: Boolean) {
        uiState = uiState.copy(acceptedTerms = accepted)
    }

    fun refreshCaptcha() {
        if (uiState.isSubmitting) return
        uiState = uiState.copy(captchaError = null)
        loadCaptcha()
    }

    fun submit() {
        val state = uiState
        // Nút đã bị khoá khi chưa đồng ý điều khoản, kiểm tra lại cho chắc
        if (state.isSubmitting || !state.acceptedTerms) return

        // Kiểm tra nhanh ở app để báo lỗi sớm, server sẽ kiểm tra lại
        val emailError = OnboardingValidator.validateEmail(state.email)
        val phoneError = OnboardingValidator.validatePhone(state.phone)
        val misCodeError = OnboardingValidator.validateMisCode(state.misCode)
        val captchaError = OnboardingValidator.validateCaptcha(state.captchaInput)
        if (listOf(emailError, phoneError, misCodeError, captchaError).any { it != null }) {
            uiState = state.copy(
                emailError = emailError,
                phoneError = phoneError,
                misCodeError = misCodeError,
                captchaError = captchaError,
            )
            return
        }
        val captchaId = state.captchaId
        if (captchaId == null) {
            uiState = state.copy(captchaError = "Chưa tải được mã captcha. Bấm nút bên cạnh để tải lại.")
            return
        }

        uiState = state.copy(isSubmitting = true, errorMessage = null)
        viewModelScope.launch {
            try {
                OnboardingRepository.check(
                    email = state.email,
                    phone = state.phone,
                    misCode = state.misCode.ifEmpty { null },
                    captchaId = captchaId,
                    captchaAnswer = state.captchaInput,
                )
                OnboardingRepository.sendOtp()
                uiState = uiState.copy(isSubmitting = false, isSubmitted = true)
            } catch (e: ApiException) {
                uiState = uiState.copy(isSubmitting = false).withError(e)
            }
            // Captcha chỉ dùng được một lần: gọi API 2 xong (dù thành công hay lỗi) thì lấy mã mới,
            // để khách quay lại màn này vẫn gửi lại được
            loadCaptcha()
        }
    }

    private fun loadCaptcha() {
        captchaJob?.cancel()
        uiState = uiState.copy(isCaptchaLoading = true, captchaId = null, captchaImage = null, captchaInput = "")
        captchaJob = viewModelScope.launch {
            uiState = try {
                val captcha = OnboardingRepository.getCaptcha()
                uiState.copy(isCaptchaLoading = false, captchaId = captcha.id, captchaImage = captcha.image)
            } catch (e: ApiException) {
                uiState.copy(isCaptchaLoading = false, errorMessage = e.displayMessage)
            }
        }
    }

    /** Hiện lỗi server trả về: lỗi của ô nào thì hiện dưới ô đó, còn lại hiện lỗi chung. */
    private fun OnboardingUiState.withError(e: ApiException): OnboardingUiState = when (e.code) {
        "VALIDATION_ERROR" -> copy(
            emailError = e.fieldError("email"),
            phoneError = e.fieldError("phone"),
            misCodeError = e.fieldError("misCode"),
            captchaError = e.fieldError("captchaAnswer"),
            errorMessage = e.displayMessage,
        )
        "CAPTCHA_INVALID" -> copy(captchaError = e.message)
        "MIS_CODE_NOT_FOUND" -> copy(misCodeError = e.message)
        else -> copy(errorMessage = e.displayMessage)
    }
}
