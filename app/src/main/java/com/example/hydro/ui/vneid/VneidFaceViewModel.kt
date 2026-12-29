package com.example.hydro.ui.vneid

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.hydro.data.api.ApiException
import com.example.hydro.data.ekyc.EkycSession
import com.example.hydro.data.ekyc.VneidCard
import com.example.hydro.data.onboarding.OnboardingRepository
import kotlinx.coroutines.launch

data class VneidFaceUiState(
    val card: VneidCard? = null,
    val termsAccepted: Boolean = false,
    val isCameraOpen: Boolean = false,
    /** Ảnh vừa chụp, chờ khách bấm "Dùng ảnh này". */
    val pendingPhoto: ImageBitmap? = null,
    val cameraError: String? = null,
    val isUploading: Boolean = false,
    val errorMessage: String? = null,
    val isDone: Boolean = false,
)

/** V2: khách đồng ý điều khoản dữ liệu sinh trắc học, chụp khuôn mặt, gửi server. Chưa so khớp ở bước này. */
class VneidFaceViewModel : ViewModel() {

    var uiState by mutableStateOf(VneidFaceUiState(card = EkycSession.vneidCard))
        private set

    fun onTermsChange(accepted: Boolean) {
        uiState = uiState.copy(termsAccepted = accepted, errorMessage = null)
    }

    fun openCamera() {
        if (!uiState.termsAccepted) {
            uiState = uiState.copy(errorMessage = "Vui lòng đồng ý điều khoản trước khi chụp ảnh.")
            return
        }
        uiState = uiState.copy(isCameraOpen = true, pendingPhoto = null, cameraError = null, errorMessage = null)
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

    /** Khách bấm "Dùng ảnh này": đóng camera, gửi ảnh. */
    fun upload() {
        val photo = uiState.pendingPhoto ?: return
        if (uiState.isUploading) return
        uiState = uiState.copy(isCameraOpen = false, isUploading = true, errorMessage = null)
        viewModelScope.launch {
            uiState = try {
                OnboardingRepository.uploadVneidFace(photo)
                uiState.copy(isUploading = false, pendingPhoto = null, isDone = true)
            } catch (e: ApiException) {
                uiState.copy(isUploading = false, pendingPhoto = null, errorMessage = e.displayMessage)
            }
        }
    }

    fun onDoneHandled() {
        uiState = uiState.copy(isDone = false)
    }
}
