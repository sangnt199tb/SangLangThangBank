package com.example.hydro.ui.idcapture

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.hydro.data.api.ApiException
import com.example.hydro.data.ekyc.ChipAccessKey
import com.example.hydro.ui.nfc.CHIP_KEY_MISSING_MESSAGE
import com.example.hydro.ui.nfc.isUsable
import com.example.hydro.data.ekyc.EkycSession
import com.example.hydro.data.onboarding.OnboardingRepository
import com.example.hydro.data.onboarding.toChipKeyDate
import kotlinx.coroutines.launch

/** Hai mặt của thẻ CCCD, chụp theo đúng thứ tự này. */
enum class IdSide(val label: String) {
    FRONT("Mặt trước"),
    BACK("Mặt sau"),
}

data class IdCaptureUiState(
    val front: ImageBitmap? = null,
    val back: ImageBitmap? = null,
    /** Đang mở camera để chụp mặt nào. null là đang ở màn tổng quan. */
    val cameraSide: IdSide? = null,
    /** Ảnh vừa chụp, chờ khách xem lại rồi bấm "Dùng ảnh này" hoặc "Chụp lại". */
    val pendingPhoto: ImageBitmap? = null,
    val cameraError: String? = null,
    /** Lỗi khi gửi ảnh hoặc đọc thông tin thẻ, hiện phía trên nút "Tiếp tục". */
    val error: String? = null,
    val isSubmitting: Boolean = false,
    val isSubmitted: Boolean = false,
) {
    fun photoOf(side: IdSide): ImageBitmap? = when (side) {
        IdSide.FRONT -> front
        IdSide.BACK -> back
    }

    val canSubmit: Boolean get() = front != null && back != null && !isSubmitting
}

/**
 * ViewModel màn chụp ảnh CCCD hai mặt.
 * Ảnh chỉ giữ trong bộ nhớ (không ghi ra file) vì là dữ liệu cá nhân nhạy cảm.
 */
class IdCaptureViewModel : ViewModel() {

    var uiState by mutableStateOf(IdCaptureUiState())
        private set

    fun openCamera(side: IdSide) {
        if (uiState.isSubmitting) return
        uiState = uiState.copy(cameraSide = side, pendingPhoto = null, cameraError = null)
    }

    fun closeCamera() {
        uiState = uiState.copy(cameraSide = null, pendingPhoto = null, cameraError = null)
    }

    fun onPhotoTaken(photo: ImageBitmap) {
        if (uiState.cameraSide == null) return
        uiState = uiState.copy(pendingPhoto = photo, cameraError = null)
    }

    fun onCaptureError(message: String) {
        uiState = uiState.copy(cameraError = message)
    }

    fun retake() {
        uiState = uiState.copy(pendingPhoto = null, cameraError = null)
    }

    fun confirmPhoto() {
        val state = uiState
        val side = state.cameraSide ?: return
        val photo = state.pendingPhoto ?: return

        val updated = when (side) {
            IdSide.FRONT -> state.copy(front = photo)
            IdSide.BACK -> state.copy(back = photo)
        }
        // Còn mặt nào chưa chụp thì chuyển luôn sang chụp mặt đó, đủ rồi thì đóng camera
        val nextSide = IdSide.entries.firstOrNull { updated.photoOf(it) == null }
        uiState = updated.copy(cameraSide = nextSide, pendingPhoto = null, error = null)
    }

    /** Gửi ảnh 2 mặt (API 5) rồi để server đọc thông tin trên thẻ (API 6, có thể mất 1-2 phút). */
    fun submit() {
        val state = uiState
        if (!state.canSubmit) return
        val front = state.front ?: return
        val back = state.back ?: return

        uiState = state.copy(isSubmitting = true, error = null)
        viewModelScope.launch {
            try {
                OnboardingRepository.uploadIdCard(front, back)
                val idCard = OnboardingRepository.readIdCard()
                // Số CCCD, ngày sinh, ngày hết hạn dùng để mở chip: lưu lại cho màn quét chip, không hiện cho khách
                // xem hay sửa (dữ liệu chip phải đúng thẻ đã chụp)
                val key = ChipAccessKey(
                    idNumber = idCard.idNumber.orEmpty(),
                    dateOfBirth = toChipKeyDate(idCard.dateOfBirth),
                    expiryDate = toChipKeyDate(idCard.expiryDate),
                )
                if (!key.isUsable()) {
                    // Ba thông tin đều ở mặt trước: bỏ ảnh mặt trước để khách chụp lại
                    EkycSession.chipKey = null
                    uiState = uiState.copy(isSubmitting = false, error = CHIP_KEY_MISSING_MESSAGE, front = null)
                    return@launch
                }
                EkycSession.chipKey = key
                uiState = uiState.copy(isSubmitting = false, isSubmitted = true)
            } catch (e: ApiException) {
                // Server báo ảnh mặt nào bị lỗi thì bỏ ảnh đó để khách chụp lại
                val badSide = when (e.stringDetail("side")) {
                    "FRONT" -> IdSide.FRONT
                    "BACK" -> IdSide.BACK
                    else -> null
                }
                uiState = uiState.copy(
                    isSubmitting = false,
                    error = e.displayMessage,
                    front = if (badSide == IdSide.FRONT) null else uiState.front,
                    back = if (badSide == IdSide.BACK) null else uiState.back,
                )
            }
        }
    }

    /** Gọi sau khi đã chuyển màn, để khi quay lại không tự chuyển đi lần nữa. */
    fun onSubmittedHandled() {
        uiState = uiState.copy(isSubmitted = false)
    }
}
