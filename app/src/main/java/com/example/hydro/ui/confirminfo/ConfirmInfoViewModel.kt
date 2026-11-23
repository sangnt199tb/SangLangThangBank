package com.example.hydro.ui.confirminfo

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.hydro.data.api.ApiException
import com.example.hydro.data.ekyc.CitizenInfo
import com.example.hydro.data.ekyc.EkycSession
import com.example.hydro.data.onboarding.ContractPdf
import com.example.hydro.data.onboarding.OnboardingRepository
import kotlinx.coroutines.launch

data class ConfirmInfoUiState(
    /** null khi không còn dữ liệu (ví dụ Android đã tắt app chạy nền): phải quét chip lại. */
    val info: CitizenInfo? = null,
    val isConfirmed: Boolean = false,
    /** Hợp đồng có thông tin khách (API 7a). null khi chưa tải. */
    val contract: ContractPdf? = null,
    val isContractLoading: Boolean = false,
    val isContractOpen: Boolean = false,
    /** Khách đã đọc tới trang cuối và bấm đồng ý hợp đồng. */
    val contractAccepted: Boolean = false,
    val isSubmitting: Boolean = false,
    val isSubmitted: Boolean = false,
    val error: String? = null,
) {
    val canSubmit: Boolean get() = info != null && isConfirmed && contractAccepted && contract != null && !isSubmitting
}

/** ViewModel màn xác nhận thông tin đọc từ chip CCCD. Bấm "Xác nhận" thì gửi thông tin chip lên server (API 8). */
class ConfirmInfoViewModel : ViewModel() {

    var uiState by mutableStateOf(ConfirmInfoUiState(info = EkycSession.citizenInfo))
        private set

    fun onConfirmedChange(checked: Boolean) {
        if (uiState.isSubmitting) return
        uiState = uiState.copy(isConfirmed = checked)
    }

    /** Mở hợp đồng: lần đầu gọi API 7a (server sinh PDF có thông tin đã xác minh), sau đó mở lại tệp đã tải. */
    fun openContract() {
        val state = uiState
        if (state.isContractLoading || state.isSubmitting) return
        if (state.contract != null) {
            uiState = state.copy(isContractOpen = true)
            return
        }
        uiState = state.copy(isContractLoading = true, error = null)
        viewModelScope.launch {
            uiState = try {
                val contract = OnboardingRepository.contract()
                uiState.copy(contract = contract, isContractLoading = false, isContractOpen = true)
            } catch (e: ApiException) {
                uiState.copy(isContractLoading = false, error = e.displayMessage)
            }
        }
    }

    fun onContractAccepted() {
        uiState = uiState.copy(contractAccepted = true, isContractOpen = false)
    }

    fun onContractClosed() {
        uiState = uiState.copy(isContractOpen = false)
    }

    fun submit() {
        val state = uiState
        val contract = state.contract
        if (!state.canSubmit || contract == null) return

        uiState = state.copy(isSubmitting = true, error = null)
        viewModelScope.launch {
            try {
                EkycSession.suggestedUsername = OnboardingRepository.confirm(contract.sha256)
                uiState = uiState.copy(isSubmitting = false, isSubmitted = true)
            } catch (e: ApiException) {
                uiState = if (e.code == "CONTRACT_MISMATCH" || e.code == "CONTRACT_NOT_VIEWED") {
                    // Hợp đồng vừa đổi phiên bản: bỏ tệp cũ, khách phải xem và đồng ý lại
                    uiState.copy(isSubmitting = false, contract = null, contractAccepted = false, error = e.displayMessage)
                } else {
                    uiState.copy(isSubmitting = false, error = e.displayMessage)
                }
            }
        }
    }

    /** Gọi sau khi đã chuyển màn, để khi quay lại không tự chuyển đi lần nữa. */
    fun onSubmittedHandled() {
        uiState = uiState.copy(isSubmitted = false)
    }
}
