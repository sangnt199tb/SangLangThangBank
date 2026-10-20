package com.example.hydro.ui.otp

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.hydro.data.api.ApiException
import com.example.hydro.data.ekyc.EkycSession
import com.example.hydro.data.onboarding.OnboardingRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

const val OTP_LENGTH = 6

// Giá trị mặc định khi chưa có thông tin từ server (server trả cùng giá trị này ở API 3)
const val RESEND_SECONDS = 60
const val MAX_ATTEMPTS = 5

/** Tên tham số số điện thoại trên đường dẫn điều hướng, ví dụ "otp/0912345678". */
const val PHONE_ARG = "phone"

data class OtpUiState(
    val phone: String = "",
    /** Nơi nhận mã đã che bớt, ví dụ "ng***@example.com". */
    val recipient: String = "",
    val code: String = "",
    val error: String? = null,
    val info: String? = null,
    val remainingAttempts: Int = MAX_ATTEMPTS,
    val resendCountdown: Int = RESEND_SECONDS,
    val isVerifying: Boolean = false,
    val isResending: Boolean = false,
    val isVerified: Boolean = false,
) {
    /** Nhập sai quá số lần cho phép: khoá ô nhập, phải gửi lại mã mới. */
    val isLocked: Boolean get() = remainingAttempts <= 0
    val canVerify: Boolean get() = code.length == OTP_LENGTH && !isVerifying && !isLocked
    val canResend: Boolean get() = resendCountdown == 0 && !isResending && !isVerifying
}

/**
 * ViewModel màn xác thực OTP. Mã đã được gửi ở màn trước (API 3), thông tin mã lấy từ [EkycSession.otp].
 * Số lần sai do server đếm. Số điện thoại được lấy từ đường dẫn điều hướng qua [SavedStateHandle].
 */
class OtpViewModel(savedStateHandle: SavedStateHandle) : ViewModel() {

    var uiState by mutableStateOf(
        OtpUiState(
            phone = savedStateHandle.get<String>(PHONE_ARG).orEmpty(),
            recipient = EkycSession.otp?.maskedRecipient.orEmpty(),
            remainingAttempts = EkycSession.otp?.maxAttempts ?: MAX_ATTEMPTS,
        ),
    )
        private set

    private var countdownJob: Job? = null

    init {
        startCountdown(EkycSession.otp?.resendAfterSeconds ?: RESEND_SECONDS)
    }

    fun onCodeChange(value: String) {
        if (uiState.isVerifying || uiState.isLocked) return
        val digits = value.filter { it in '0'..'9' }.take(OTP_LENGTH)
        uiState = uiState.copy(code = digits, error = null)
        // Nhập đủ 6 số thì tự xác nhận, khách không cần bấm nút
        if (digits.length == OTP_LENGTH) verify()
    }

    fun verify() {
        val state = uiState
        if (!state.canVerify) return

        uiState = state.copy(isVerifying = true, error = null, info = null)
        viewModelScope.launch {
            try {
                OnboardingRepository.verifyOtp(state.code)
                countdownJob?.cancel()
                EkycSession.phone = uiState.phone
                uiState = uiState.copy(isVerifying = false, isVerified = true)
            } catch (e: ApiException) {
                val remaining = when (e.code) {
                    "OTP_INVALID" -> e.intDetail("remainingAttempts") ?: (uiState.remainingAttempts - 1)
                    "OTP_LOCKED" -> 0
                    else -> uiState.remainingAttempts
                }
                uiState = uiState.copy(
                    isVerifying = false,
                    code = "",
                    remainingAttempts = remaining,
                    error = e.displayMessage,
                )
            }
        }
    }

    fun resend() {
        if (!uiState.canResend) return

        uiState = uiState.copy(isResending = true, error = null, info = null)
        viewModelScope.launch {
            try {
                val otp = OnboardingRepository.sendOtp()
                val recipient = otp.maskedRecipient ?: uiState.recipient
                uiState = uiState.copy(
                    isResending = false,
                    code = "",
                    recipient = recipient,
                    remainingAttempts = otp.maxAttempts,
                    info = "Đã gửi mã OTP mới tới $recipient.",
                )
                startCountdown(otp.resendAfterSeconds)
            } catch (e: ApiException) {
                uiState = uiState.copy(isResending = false, error = e.displayMessage)
                // Gửi lại sớm quá: server báo phải chờ thêm bao lâu
                if (e.code == "OTP_RESEND_TOO_SOON") {
                    startCountdown(e.intDetail("retryAfterSeconds") ?: RESEND_SECONDS)
                }
            }
        }
    }

    private fun startCountdown(seconds: Int) {
        countdownJob?.cancel()
        uiState = uiState.copy(resendCountdown = seconds.coerceAtLeast(0))
        countdownJob = viewModelScope.launch {
            while (uiState.resendCountdown > 0) {
                delay(1000)
                uiState = uiState.copy(resendCountdown = uiState.resendCountdown - 1)
            }
        }
    }
}

/** Đổi số giây thành dạng "mm:ss", ví dụ 65 thành "01:05". */
fun formatCountdown(seconds: Int): String = "%02d:%02d".format(seconds / 60, seconds % 60)
