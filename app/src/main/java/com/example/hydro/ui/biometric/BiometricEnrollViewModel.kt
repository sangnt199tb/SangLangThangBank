package com.example.hydro.ui.biometric

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.hydro.data.api.ApiException
import com.example.hydro.data.api.BiometricEnrollResponse
import com.example.hydro.data.auth.BiometricAuthService
import com.example.hydro.data.auth.UserSession
import com.example.hydro.data.biometric.BiometricKeys
import com.example.hydro.data.biometric.BiometricLogin
import com.example.hydro.ui.components.FingerprintResult
import com.example.hydro.ui.otp.OTP_LENGTH
import com.example.hydro.ui.otp.RESEND_SECONDS
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.security.Signature

/** Khoá vừa tạo, chờ quét vân tay để ký challenge ENROLL. */
class EnrollFingerprintRequest(val signature: Signature, val publicKey: String, val message: ByteArray, val otp: String)

data class BiometricEnrollUiState(
    /** Đang gửi OTP (B1). */
    val isStarting: Boolean = true,
    /** Email đã che bớt, nơi OTP được gửi tới. */
    val recipient: String = "",
    val code: String = "",
    val isVerifying: Boolean = false,
    val resendCountdown: Int = 0,
    val error: String? = null,
    val info: String? = null,
    /** Phiên bật không dùng tiếp được (OTP hết lượt, hết hạn, khoá sai): khách bấm "Gửi mã mới". */
    val needsRestart: Boolean = false,
    val fingerprintRequest: EnrollFingerprintRequest? = null,
    val isDone: Boolean = false,
) {
    val canVerify: Boolean get() = code.length == OTP_LENGTH && !isVerifying && !isStarting && !needsRestart
    val canResend: Boolean get() = (resendCountdown == 0 || needsRestart) && !isStarting && !isVerifying
}

/**
 * Bật đăng nhập bằng vân tay (đặc tả BE: docs/design/sinh-trac-hoc-thiet-bi.md, mục 4): B1 gửi OTP email → khách nhập
 * OTP → app tạo khoá Keystore → quét vân tay để ký challenge → B2 gửi OTP, khoá công khai, chữ ký.
 */
class BiometricEnrollViewModel : ViewModel() {

    private val service = BiometricAuthService()
    private var enroll: BiometricEnrollResponse? = null
    private var countdownJob: Job? = null

    var uiState by mutableStateOf(BiometricEnrollUiState())
        private set

    init {
        start()
    }

    /** B1. Gọi lại khi khách bấm "Gửi lại mã" / "Gửi mã mới": tạo phiên mới. */
    fun start() {
        uiState = uiState.copy(isStarting = true, error = null, info = null, code = "")
        viewModelScope.launch {
            try {
                val started = service.startEnroll()
                val firstTime = enroll == null
                enroll = started
                val recipient = started.otp?.maskedRecipient.orEmpty()
                uiState = uiState.copy(
                    isStarting = false,
                    needsRestart = false,
                    recipient = recipient,
                    info = if (firstTime) null else "Đã gửi mã OTP mới tới $recipient.",
                )
                startCountdown(started.otp?.resendAfterSeconds ?: RESEND_SECONDS)
            } catch (e: ApiException) {
                uiState = uiState.copy(isStarting = false, needsRestart = enroll == null, error = e.displayMessage)
                if (e.code == "OTP_RESEND_TOO_SOON") startCountdown(e.intDetail("retryAfterSeconds") ?: RESEND_SECONDS)
            }
        }
    }

    fun onCodeChange(value: String) {
        if (uiState.isVerifying) return
        val digits = value.filter { it in '0'..'9' }.take(OTP_LENGTH)
        uiState = uiState.copy(code = digits, error = null)
        if (digits.length == OTP_LENGTH) verify()
    }

    /** OTP đủ 6 số: tạo khoá, màn hình mở hộp quét vân tay. */
    fun verify() {
        val state = uiState
        val session = enroll ?: return
        if (!state.canVerify) return
        uiState = try {
            val publicKey = BiometricKeys.create()
            val signer = BiometricKeys.signer() ?: error("Key not found right after creation")
            state.copy(
                isVerifying = true,
                error = null,
                info = null,
                fingerprintRequest = EnrollFingerprintRequest(signer, publicKey, service.enrollMessage(session), state.code),
            )
        } catch (e: Exception) {
            BiometricKeys.delete()
            state.copy(error = "Không tạo được khoá vân tay trên máy này. Vui lòng thử lại.")
        }
    }

    fun onFingerprintResult(result: FingerprintResult) {
        val request = uiState.fingerprintRequest ?: return
        val session = enroll ?: return
        uiState = uiState.copy(fingerprintRequest = null)
        when (result) {
            FingerprintResult.Cancelled -> {
                BiometricKeys.delete()
                uiState = uiState.copy(isVerifying = false, code = "", info = "Bạn đã huỷ quét vân tay.")
            }
            is FingerprintResult.Error -> {
                BiometricKeys.delete()
                uiState = uiState.copy(isVerifying = false, code = "", error = result.message)
            }
            is FingerprintResult.Success -> viewModelScope.launch {
                uiState = try {
                    val signature = BiometricKeys.sign(result.signature, request.message)
                    service.completeEnroll(session.enrollId.orEmpty(), request.otp, request.publicKey, signature)
                    BiometricLogin.save(UserSession.currentUser?.username.orEmpty())
                    countdownJob?.cancel()
                    uiState.copy(isVerifying = false, isDone = true)
                } catch (e: ApiException) {
                    BiometricKeys.delete()
                    // Sai OTP: nhập lại trong cùng phiên. Lỗi khác: phiên đã dùng hết, phải gửi mã mới
                    uiState.copy(
                        isVerifying = false,
                        code = "",
                        error = e.displayMessage,
                        needsRestart = e.code != "OTP_INVALID",
                    )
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
