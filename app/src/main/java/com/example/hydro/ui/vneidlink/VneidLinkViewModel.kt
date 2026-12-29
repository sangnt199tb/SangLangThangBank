package com.example.hydro.ui.vneidlink

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.hydro.data.api.ApiException
import com.example.hydro.data.auth.UserSession
import com.example.hydro.data.auth.VneidLink
import com.example.hydro.data.auth.VneidLoginService
import com.example.hydro.ui.otp.OTP_LENGTH
import com.example.hydro.ui.otp.RESEND_SECONDS
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

data class VneidLinkUiState(
    /** Email đã che bớt, nơi OTP được gửi tới. */
    val recipient: String = "",
    val code: String = "",
    val isVerifying: Boolean = false,
    val isResending: Boolean = false,
    /** Số giây còn phải chờ trước khi được gửi lại mã. */
    val resendCountdown: Int = 0,
    val error: String? = null,
    val info: String? = null,
    /** Không còn phiên liên kết (Android đã tắt app giữa chừng): phải đăng nhập VNeID lại. */
    val isExpired: Boolean = false,
    val isLinked: Boolean = false,
    /** Liên kết xong nhưng đang ở máy mới: sang màn xác thực thiết bị. */
    val needsDeviceVerification: Boolean = false,
) {
    val canVerify: Boolean get() = code.length == OTP_LENGTH && !isVerifying && !isExpired
    val canResend: Boolean get() = resendCountdown == 0 && !isResending && !isVerifying && !isExpired
}

/**
 * Màn nhập OTP để liên kết VNeID với tài khoản eBank (lần đầu đăng nhập bằng VNeID).
 * OTP gửi tới email khách đã đăng ký với ngân hàng: chứng minh người đăng nhập VNeID là chủ tài khoản eBank.
 * Số lần sai do server đếm. Hết lượt hoặc phiên hết hạn thì server báo lỗi, popup đưa khách về màn đăng nhập.
 */
class VneidLinkViewModel : ViewModel() {

    private val service = VneidLoginService()
    private val linkId = VneidLink.linkId

    var uiState by mutableStateOf(
        VneidLinkUiState(
            recipient = VneidLink.otp?.maskedRecipient.orEmpty(),
            isExpired = linkId == null,
        ),
    )
        private set

    private var countdownJob: Job? = null

    init {
        if (linkId != null) startCountdown(VneidLink.otp?.resendAfterSeconds ?: RESEND_SECONDS)
    }

    fun onCodeChange(value: String) {
        if (uiState.isVerifying) return
        val digits = value.filter { it in '0'..'9' }.take(OTP_LENGTH)
        uiState = uiState.copy(code = digits, error = null)
        // Nhập đủ 6 số thì tự xác nhận
        if (digits.length == OTP_LENGTH) verify()
    }

    fun verify() {
        val state = uiState
        val id = linkId ?: return
        if (!state.canVerify) return

        uiState = state.copy(isVerifying = true, error = null, info = null)
        viewModelScope.launch {
            uiState = try {
                val user = service.verifyLink(id, state.code)
                VneidLink.clear()
                countdownJob?.cancel()
                if (user == null) {
                    uiState.copy(isVerifying = false, needsDeviceVerification = true)
                } else {
                    UserSession.currentUser = user
                    uiState.copy(isVerifying = false, isLinked = true)
                }
            } catch (e: ApiException) {
                uiState.copy(isVerifying = false, code = "", error = e.displayMessage)
            }
        }
    }

    fun resend() {
        val id = linkId ?: return
        if (!uiState.canResend) return

        uiState = uiState.copy(isResending = true, error = null, info = null)
        viewModelScope.launch {
            try {
                val otp = service.resendLinkOtp(id)
                val recipient = otp?.maskedRecipient ?: uiState.recipient
                uiState = uiState.copy(
                    isResending = false,
                    code = "",
                    recipient = recipient,
                    info = "Đã gửi mã OTP mới tới $recipient.",
                )
                startCountdown(otp?.resendAfterSeconds ?: RESEND_SECONDS)
            } catch (e: ApiException) {
                uiState = uiState.copy(isResending = false, error = e.displayMessage)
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
