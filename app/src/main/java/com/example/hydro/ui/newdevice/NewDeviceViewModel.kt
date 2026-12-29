package com.example.hydro.ui.newdevice

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.hydro.data.api.ApiException
import com.example.hydro.data.auth.NewDeviceBinding
import com.example.hydro.data.auth.NewDeviceResult
import com.example.hydro.data.auth.NewDeviceService
import com.example.hydro.data.auth.UserSession
import com.example.hydro.ui.otp.OTP_LENGTH
import com.example.hydro.ui.otp.RESEND_SECONDS
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Bước của màn: nhập OTP email rồi chụp khuôn mặt. */
enum class NewDeviceStep { OTP, FACE }

data class NewDeviceUiState(
    val step: NewDeviceStep = NewDeviceStep.OTP,
    /** Thông báo "bạn đang đăng nhập trên thiết bị mới" hiện khi vừa vào màn. */
    val showNotice: Boolean = true,
    /** Email đã che bớt, nơi OTP được gửi tới. */
    val recipient: String = "",
    val code: String = "",
    val isVerifying: Boolean = false,
    val isResending: Boolean = false,
    val resendCountdown: Int = 0,
    val error: String? = null,
    val info: String? = null,
    val isCameraOpen: Boolean = false,
    /** Ảnh vừa chụp, chờ khách bấm "Dùng ảnh này". */
    val pendingPhoto: ImageBitmap? = null,
    val cameraError: String? = null,
    val isUploading: Boolean = false,
    /** Không còn phiên xác thực (Android đã tắt app giữa chừng): phải đăng nhập lại. */
    val isExpired: Boolean = false,
    val isLoggedIn: Boolean = false,
    val needsPasswordChange: Boolean = false,
) {
    val canVerify: Boolean get() = code.length == OTP_LENGTH && !isVerifying && !isExpired
    val canResend: Boolean get() = resendCountdown == 0 && !isResending && !isVerifying && !isExpired
}

/**
 * Xác thực thiết bị mới (đặc tả BE: docs/design/thiet-bi-tin-cay.md). Khách đăng nhập đúng nhưng trên máy khác máy
 * đang dùng: nhập OTP gửi qua email (D1, D2), rồi chụp khuôn mặt đối chiếu với ảnh mẫu (D3). Xong thì máy này thành
 * máy đang dùng, máy cũ bị đăng xuất. Số lần sai, hết hạn, khoá do server quyết định.
 */
class NewDeviceViewModel : ViewModel() {

    private val service = NewDeviceService()
    private val bindingId = NewDeviceBinding.bindingId
    private val username = NewDeviceBinding.username

    var uiState by mutableStateOf(
        NewDeviceUiState(
            recipient = NewDeviceBinding.maskedEmail,
            isExpired = bindingId == null,
            showNotice = bindingId != null,
        ),
    )
        private set

    private var countdownJob: Job? = null

    init {
        if (bindingId != null) startCountdown(NewDeviceBinding.otp?.resendAfterSeconds ?: RESEND_SECONDS)
    }

    fun dismissNotice() {
        uiState = uiState.copy(showNotice = false)
    }

    // ---------- Bước 1: OTP ----------

    fun onCodeChange(value: String) {
        if (uiState.isVerifying) return
        val digits = value.filter { it in '0'..'9' }.take(OTP_LENGTH)
        uiState = uiState.copy(code = digits, error = null)
        if (digits.length == OTP_LENGTH) verifyOtp()
    }

    fun verifyOtp() {
        val state = uiState
        val id = bindingId ?: return
        if (!state.canVerify) return

        uiState = state.copy(isVerifying = true, error = null, info = null)
        viewModelScope.launch {
            uiState = try {
                service.verifyOtp(id, state.code)
                countdownJob?.cancel()
                uiState.copy(isVerifying = false, step = NewDeviceStep.FACE, code = "")
            } catch (e: ApiException) {
                uiState.copy(isVerifying = false, code = "", error = e.displayMessage)
            }
        }
    }

    fun resend() {
        val id = bindingId ?: return
        if (!uiState.canResend) return

        uiState = uiState.copy(isResending = true, error = null, info = null)
        viewModelScope.launch {
            try {
                val otp = service.resendOtp(id)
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

    // ---------- Bước 2: khuôn mặt ----------

    fun openCamera() {
        uiState = uiState.copy(isCameraOpen = true, pendingPhoto = null, cameraError = null, error = null)
    }

    fun closeCamera() {
        uiState = uiState.copy(isCameraOpen = false, pendingPhoto = null, cameraError = null)
    }

    fun onPhotoTaken(photo: ImageBitmap) {
        uiState = uiState.copy(pendingPhoto = photo, cameraError = null)
    }

    fun onCaptureError(message: String) {
        uiState = uiState.copy(cameraError = message)
    }

    fun retake() {
        uiState = uiState.copy(pendingPhoto = null, cameraError = null)
    }

    /** Khách bấm "Dùng ảnh này": đóng camera, gửi ảnh để so khớp. */
    fun uploadFace() {
        val photo = uiState.pendingPhoto ?: return
        val id = bindingId ?: return
        if (uiState.isUploading) return
        uiState = uiState.copy(isCameraOpen = false, isUploading = true, error = null)
        viewModelScope.launch {
            uiState = try {
                when (val result = service.verifyFace(id, photo, username)) {
                    is NewDeviceResult.LoggedIn -> {
                        UserSession.currentUser = result.user
                        NewDeviceBinding.clear()
                        uiState.copy(isUploading = false, pendingPhoto = null, isLoggedIn = true)
                    }
                    NewDeviceResult.PasswordChangeRequired -> {
                        NewDeviceBinding.clear()
                        uiState.copy(isUploading = false, pendingPhoto = null, needsPasswordChange = true)
                    }
                }
            } catch (e: ApiException) {
                uiState.copy(isUploading = false, pendingPhoto = null, error = e.displayMessage)
            }
        }
    }

    fun onNavigated() {
        uiState = uiState.copy(isLoggedIn = false, needsPasswordChange = false)
    }

    override fun onCleared() {
        // Rời màn (Back, popup lỗi): phiên ở server tự hết hạn, đăng nhập lại sẽ tạo phiên mới
        if (!uiState.isLoggedIn && !uiState.needsPasswordChange) NewDeviceBinding.clear()
    }
}
