package com.example.hydro.ui.loan

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.hydro.data.api.ApiException
import com.example.hydro.data.api.LoanInfo
import com.example.hydro.data.loan.LoanAppService
import kotlinx.coroutines.launch

data class LoanListUiState(
    /** null: chưa tải xong lần đầu. */
    val loans: List<LoanInfo>? = null,
    val totalOutstanding: Long = 0,
    val isLoading: Boolean = false,
    val error: String? = null,
    /** Hiện cả khoản vay đã trả hết. */
    val showClosed: Boolean = false,
) {
    val open: List<LoanInfo> get() = loans.orEmpty().filter { it.status != LoanAppService.LOAN_CLOSED }
    val closed: List<LoanInfo> get() = loans.orEmpty().filter { it.status == LoanAppService.LOAN_CLOSED }

    /** Khoản vay có kỳ phải trả sớm nhất (ngày yyyy-MM-dd nên so sánh chuỗi được). */
    val nextDue: LoanInfo? get() = open.filter { it.nextDueDate != null }.minByOrNull { it.nextDueDate.orEmpty() }
}

/** Tổng dư nợ, kỳ sắp tới và danh sách khoản vay. Tải lại mỗi lần màn hiện lên. */
class LoanListViewModel : ViewModel() {

    private val service = LoanAppService()

    var uiState by mutableStateOf(LoanListUiState())
        private set

    fun refresh() {
        if (uiState.isLoading) return
        uiState = uiState.copy(isLoading = true, error = null)
        viewModelScope.launch {
            uiState = try {
                val response = service.loans()
                uiState.copy(
                    isLoading = false,
                    loans = response.loans.orEmpty(),
                    totalOutstanding = response.totalOutstanding ?: 0,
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
