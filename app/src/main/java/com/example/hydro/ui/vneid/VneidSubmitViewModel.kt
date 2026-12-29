package com.example.hydro.ui.vneid

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.hydro.data.api.ApiException
import com.example.hydro.data.api.DocumentInfo
import com.example.hydro.data.ekyc.EkycSession
import com.example.hydro.data.onboarding.OnboardingRepository
import com.example.hydro.ui.register.CredentialValidator
import kotlinx.coroutines.launch

data class VneidSubmitUiState(
    val username: String = "",
    val usernameError: String? = null,
    val errorMessage: String? = null,
    val isSubmitting: Boolean = false,
    val isSubmitted: Boolean = false,
    /** Bản mẫu thoả thuận mở tài khoản (D0, D1): luồng VNeID chưa có dữ liệu công dân nên khách đồng ý bản mẫu. */
    val contractSample: DocumentInfo? = null,
    val contractPdf: ByteArray? = null,
    val isContractLoading: Boolean = false,
    val isContractOpen: Boolean = false,
    val contractAccepted: Boolean = false,
)

/**
 * V3: chọn tên đăng nhập (mặc định số điện thoại). Mật khẩu không đặt ở đây: ngân hàng gửi mật khẩu tạm qua email khi
 * mở tài khoản xong, khách đổi ở lần đăng nhập đầu.
 */
class VneidSubmitViewModel : ViewModel() {

    var uiState by mutableStateOf(VneidSubmitUiState(username = EkycSession.phone.orEmpty()))
        private set

    fun onUsernameChange(value: String) {
        uiState = uiState.copy(username = CredentialValidator.cleanUsername(value), usernameError = null)
    }

    /** Mở bản mẫu thoả thuận: lần đầu tải phiên bản (D0) và tệp (D1). */
    fun openContract() {
        val state = uiState
        if (state.isContractLoading || state.isSubmitting) return
        if (state.contractPdf != null) {
            uiState = state.copy(isContractOpen = true)
            return
        }
        uiState = state.copy(isContractLoading = true, errorMessage = null)
        viewModelScope.launch {
            uiState = try {
                val sample = OnboardingRepository.documents().contractSample
                val pdf = OnboardingRepository.document(sample)
                uiState.copy(contractSample = sample, contractPdf = pdf, isContractLoading = false, isContractOpen = true)
            } catch (e: ApiException) {
                uiState.copy(isContractLoading = false, errorMessage = e.displayMessage)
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
        if (state.isSubmitting) return
        val contractVersion = state.contractSample?.version
        if (!state.contractAccepted || contractVersion == null) {
            uiState = state.copy(errorMessage = "Vui lòng đọc và đồng ý thoả thuận mở tài khoản.")
            return
        }
        val usernameError = CredentialValidator.validateUsername(state.username)
        if (usernameError != null) {
            uiState = state.copy(usernameError = usernameError)
            return
        }
        uiState = state.copy(isSubmitting = true, errorMessage = null)
        viewModelScope.launch {
            uiState = try {
                OnboardingRepository.submitVneid(state.username, contractVersion)
                uiState.copy(isSubmitting = false, isSubmitted = true)
            } catch (e: ApiException) {
                when (e.code) {
                    "USERNAME_INVALID", "USERNAME_TAKEN" -> uiState.copy(isSubmitting = false, usernameError = e.message)
                    // Thoả thuận vừa có phiên bản mới: bỏ tệp cũ, khách đọc và đồng ý lại
                    "TERMS_VERSION_OUTDATED" -> uiState.copy(
                        isSubmitting = false,
                        contractSample = null,
                        contractPdf = null,
                        contractAccepted = false,
                        errorMessage = e.displayMessage,
                    )
                    else -> uiState.copy(isSubmitting = false, errorMessage = e.displayMessage)
                }
            }
        }
    }

    fun onSubmittedHandled() {
        uiState = uiState.copy(isSubmitted = false)
    }
}
