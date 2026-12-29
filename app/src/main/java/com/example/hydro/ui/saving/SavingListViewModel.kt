package com.example.hydro.ui.saving

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.hydro.data.api.ApiException
import com.example.hydro.data.api.DepositInfo
import com.example.hydro.data.saving.SavingAppService
import kotlinx.coroutines.launch

data class SavingListUiState(
    /** null: chưa tải xong lần đầu. */
    val deposits: List<DepositInfo>? = null,
    val totalPrincipal: Long = 0,
    val isLoading: Boolean = false,
    val error: String? = null,
    /** Hiện cả sổ đã tất toán. */
    val showClosed: Boolean = false,
) {
    val active: List<DepositInfo> get() = deposits.orEmpty().filter { it.status == SavingAppService.DEPOSIT_ACTIVE }
    val closed: List<DepositInfo> get() = deposits.orEmpty().filter { it.status != SavingAppService.DEPOSIT_ACTIVE }
}

/** Tổng tiền gửi và danh sách sổ. Tải lại mỗi lần màn hiện lên. */
class SavingListViewModel : ViewModel() {

    private val service = SavingAppService()

    var uiState by mutableStateOf(SavingListUiState())
        private set

    fun refresh() {
        if (uiState.isLoading) return
        uiState = uiState.copy(isLoading = true, error = null)
        viewModelScope.launch {
            uiState = try {
                val response = service.deposits()
                uiState.copy(
                    isLoading = false,
                    deposits = response.deposits.orEmpty(),
                    totalPrincipal = response.totalPrincipal ?: 0,
                )
            } catch (e: ApiException) {
                uiState.copy(isLoading = false, error = e.displayMessage)
            }
        }
    }

    fun toggleClosed() {
        uiState = uiState.copy(showClosed = !uiState.showClosed)
    }
}
