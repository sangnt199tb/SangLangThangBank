package com.example.hydro.ui.confirminfo

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.hydro.data.api.ApiException
import com.example.hydro.data.ekyc.CitizenInfo
import com.example.hydro.data.ekyc.EkycSession
import com.example.hydro.data.onboarding.OnboardingRepository
import kotlinx.coroutines.launch

/** Lỗi cho biết thông tin chip không khớp ảnh CCCD đã chụp: khách phải chụp lại CCCD. */
private val RETAKE_ID_CARD_CODES = setOf("ID_NUMBER_INCONSISTENT", "CHIP_OCR_MISMATCH")

data class ConfirmInfoUiState(
    /** null khi không còn dữ liệu (ví dụ Android đã tắt app chạy nền): phải quét chip lại. */
    val info: CitizenInfo? = null,
    val isConfirmed: Boolean = false,
    val isSubmitting: Boolean = false,
    val isSubmitted: Boolean = false,
    val error: String? = null,
    /** Hiện nút "Chụp lại CCCD" kèm lỗi. */
    val needsIdRetake: Boolean = false,
) {
    val canSubmit: Boolean get() = info != null && isConfirmed && !isSubmitting
}

/** ViewModel màn xác nhận thông tin đọc từ chip CCCD. Bấm "Xác nhận" thì gửi thông tin chip lên server (API 8). */
class ConfirmInfoViewModel : ViewModel() {

    var uiState by mutableStateOf(ConfirmInfoUiState(info = EkycSession.citizenInfo))
        private set

    fun onConfirmedChange(checked: Boolean) {
        if (uiState.isSubmitting) return
        uiState = uiState.copy(isConfirmed = checked)
    }

    fun submit() {
        val state = uiState
        if (!state.canSubmit) return
        val info = state.info ?: return

        uiState = state.copy(isSubmitting = true, error = null, needsIdRetake = false)
        viewModelScope.launch {
            try {
                EkycSession.suggestedUsername = OnboardingRepository.confirm(info)
                uiState = uiState.copy(isSubmitting = false, isSubmitted = true)
            } catch (e: ApiException) {
                uiState = uiState.copy(
                    isSubmitting = false,
                    error = e.displayMessage,
                    needsIdRetake = e.code in RETAKE_ID_CARD_CODES,
                )
            }
        }
    }

    /** Gọi sau khi đã chuyển màn, để khi quay lại không tự chuyển đi lần nữa. */
    fun onSubmittedHandled() {
        uiState = uiState.copy(isSubmitted = false)
    }
}
