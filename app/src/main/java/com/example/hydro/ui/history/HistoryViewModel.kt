package com.example.hydro.ui.history

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.hydro.data.account.BankAccount
import com.example.hydro.data.account.RemoteAccountService
import com.example.hydro.data.api.ApiException
import com.example.hydro.data.transfer.BalanceUpdates
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.util.Calendar

/** Tham số đường dẫn: màn chính đang ẩn số dư thì màn lịch sử cũng ẩn cột số dư sau giao dịch. */
const val HISTORY_BALANCE_VISIBLE_ARG = "balanceVisible"

data class HistoryUiState(
    val accounts: List<BankAccount> = emptyList(),
    val selectedAccount: String? = null,
    val items: List<HistoryItem> = emptyList(),
    val page: Int = 0,
    val hasMore: Boolean = false,
    val isLoading: Boolean = true,
    val isLoadingMore: Boolean = false,
    val isRefreshing: Boolean = false,
    val error: String? = null,
    val isBalanceVisible: Boolean = false,
    /** Dòng đang mở bảng chi tiết. */
    val selected: HistoryItem? = null,
)

/**
 * Lịch sử biến động số dư (docs/design/lich-su-va-qr.md mục 1): chọn tài khoản, cuộn tới cuối thì tải trang tiếp, kéo
 * xuống tải lại. Chuyển tiền xong hoặc nhận push biến động số dư thì tự tải lại.
 */
class HistoryViewModel(savedStateHandle: SavedStateHandle) : ViewModel() {

    private val service = RemoteAccountService()
    private var loadJob: Job? = null

    var uiState by mutableStateOf(
        HistoryUiState(isBalanceVisible = savedStateHandle.get<Boolean>(HISTORY_BALANCE_VISIBLE_ARG) == true),
    )
        private set

    init {
        viewModelScope.launch {
            try {
                val accounts = service.loadHome().accounts
                uiState = uiState.copy(accounts = accounts, selectedAccount = accounts.firstOrNull()?.number)
                reload(refreshing = false)
            } catch (e: ApiException) {
                uiState = uiState.copy(isLoading = false, error = e.displayMessage)
            }
        }
        viewModelScope.launch { BalanceUpdates.changes.collect { reload(refreshing = false) } }
    }

    fun selectAccount(number: String) {
        if (number == uiState.selectedAccount) return
        uiState = uiState.copy(selectedAccount = number, items = emptyList(), page = 0, hasMore = false)
        reload(refreshing = false)
    }

    /** Kéo xuống để tải lại. */
    fun refresh() = reload(refreshing = true)

    fun retry() = reload(refreshing = false)

    private fun reload(refreshing: Boolean) {
        val account = uiState.selectedAccount ?: return
        loadJob?.cancel()
        uiState = uiState.copy(isLoading = !refreshing, isRefreshing = refreshing, error = null)
        loadJob = viewModelScope.launch {
            uiState = try {
                val (entries, hasMore) = service.entryPage(account, 0)
                val today = Calendar.getInstance()
                uiState.copy(
                    items = entries.map { it.toHistoryItem(today) }, page = 0, hasMore = hasMore,
                    isLoading = false, isRefreshing = false,
                )
            } catch (e: ApiException) {
                uiState.copy(isLoading = false, isRefreshing = false, error = e.displayMessage)
            }
        }
    }

    /** Gọi khi cuộn gần cuối danh sách. */
    fun loadMore() {
        val state = uiState
        val account = state.selectedAccount ?: return
        if (!state.hasMore || state.isLoadingMore || state.isLoading || state.isRefreshing) return
        uiState = state.copy(isLoadingMore = true)
        viewModelScope.launch {
            uiState = try {
                val next = state.page + 1
                val (entries, hasMore) = service.entryPage(account, next)
                val today = Calendar.getInstance()
                uiState.copy(
                    items = uiState.items + entries.map { it.toHistoryItem(today) }, page = next, hasMore = hasMore,
                    isLoadingMore = false,
                )
            } catch (e: ApiException) {
                uiState.copy(isLoadingMore = false, error = e.displayMessage)
            }
        }
    }

    fun toggleBalance() {
        uiState = uiState.copy(isBalanceVisible = !uiState.isBalanceVisible)
    }

    fun openDetail(item: HistoryItem) {
        uiState = uiState.copy(selected = item)
    }

    fun closeDetail() {
        uiState = uiState.copy(selected = null)
    }
}
