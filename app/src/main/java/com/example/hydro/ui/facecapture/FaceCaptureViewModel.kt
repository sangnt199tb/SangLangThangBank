package com.example.hydro.ui.facecapture

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.hydro.data.api.ApiException
import com.example.hydro.data.ekyc.EkycSession
import com.example.hydro.data.onboarding.OnboardingRepository
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

data class FaceCaptureUiState(
    /** false khi không còn dữ liệu chip (ví dụ Android đã tắt app chạy nền): phải quét chip lại. */
    val hasChipData: Boolean = true,
    /** Ảnh chân dung đọc từ chip. Bản giả lập chưa có ảnh. */
    val portrait: ImageBitmap? = null,
    /** Ảnh khuôn mặt khách đã chọn dùng. */
    val selfie: ImageBitmap? = null,
    val isCameraOpen: Boolean = false,
    /** Ảnh vừa chụp, chờ khách xem lại rồi bấm "Dùng ảnh này" hoặc "Chụp lại". */
    val pendingPhoto: ImageBitmap? = null,
    val cameraError: String? = null,
    val isMatching: Boolean = false,
    val isMatched: Boolean = false,
    /** Câu báo khi so khớp không đạt hoặc bị lỗi. */
    val error: String? = null,
    /** Hết số lần thử (server báo FACE_LOCKED): khoá nút chụp. */
    val isLocked: Boolean = false,
    /** So khớp xong, chuyển sang màn xác nhận thông tin. */
    val isCompleted: Boolean = false,
) {
    val canCapture: Boolean get() = hasChipData && !isMatching && !isMatched && !isLocked
}

/**
 * ViewModel màn chụp ảnh khuôn mặt. Server so ảnh vừa chụp với ảnh chân dung trong chip (API 7)
 * và tự đếm số lần thử (tối đa 5 lần cho cả giao dịch).
 * Ảnh chỉ giữ trong bộ nhớ (không ghi ra file) vì là dữ liệu sinh trắc học nhạy cảm.
 */
class FaceCaptureViewModel : ViewModel() {

    var uiState by mutableStateOf(
        FaceCaptureUiState(
            hasChipData = EkycSession.citizenInfo != null,
            portrait = EkycSession.citizenInfo?.portrait,
        ),
    )
        private set

    fun openCamera() {
        if (!uiState.canCapture) return
        uiState = uiState.copy(isCameraOpen = true, pendingPhoto = null, cameraError = null)
    }

    fun closeCamera() {
        uiState = uiState.copy(isCameraOpen = false, pendingPhoto = null, cameraError = null)
    }

    fun onPhotoTaken(photo: ImageBitmap) {
        if (!uiState.isCameraOpen) return
        uiState = uiState.copy(pendingPhoto = photo, cameraError = null)
    }

    fun onCaptureError(message: String) {
        uiState = uiState.copy(cameraError = message)
    }

    fun retake() {
        uiState = uiState.copy(pendingPhoto = null, cameraError = null)
    }

    /** Khách chọn "Dùng ảnh này": đóng camera và so khớp luôn. */
    fun confirmPhoto() {
        val photo = uiState.pendingPhoto ?: return
        uiState = uiState.copy(selfie = photo, isCameraOpen = false, pendingPhoto = null, error = null)

        val portrait = uiState.portrait
        if (portrait == null) {
            // Server bắt buộc có ảnh chip để so khớp
            uiState = uiState.copy(error = "Chưa có ảnh chân dung đọc từ chip. Vui lòng quay lại quét chip.")
            return
        }

        uiState = uiState.copy(isMatching = true)
        viewModelScope.launch {
            try {
                OnboardingRepository.compareFace(photo, portrait)
                onMatched(photo)
            } catch (e: ApiException) {
                if (e.code == "INVALID_STEP" && e.stringDetail("currentStep") == "FACE_MATCHED") {
                    // Lần gửi trước đã khớp nhưng app không nhận được kết quả (ví dụ hết thời gian chờ)
                    onMatched(photo)
                } else {
                    uiState = uiState.copy(
                        isMatching = false,
                        isLocked = uiState.isLocked || e.code == "FACE_LOCKED",
                        error = e.displayMessage,
                    )
                }
            }
        }
    }

    private suspend fun onMatched(photo: ImageBitmap) {
        EkycSession.selfie = photo
        uiState = uiState.copy(isMatching = false, isMatched = true)
        delay(800) // cho khách kịp thấy dấu tích thành công
        uiState = uiState.copy(isCompleted = true)
    }

    /** Ở bước thành công, khách quay lại màn này rồi bấm "Tiếp tục". */
    fun continueNext() {
        if (uiState.isMatched) uiState = uiState.copy(isCompleted = true)
    }

    /** Gọi sau khi đã chuyển màn, để khi quay lại không tự chuyển đi lần nữa. */
    fun onCompletedHandled() {
        uiState = uiState.copy(isCompleted = false)
    }
}
