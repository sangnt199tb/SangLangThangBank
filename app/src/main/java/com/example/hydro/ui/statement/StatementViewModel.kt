package com.example.hydro.ui.statement

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.hydro.data.account.AccountService
import com.example.hydro.data.account.BankAccount
import com.example.hydro.data.account.RemoteAccountService
import com.example.hydro.data.api.ApiException
import kotlinx.coroutines.launch

/** Cách chọn kỳ nhanh. */
enum class QuickRange(val label: String) { THIS_MONTH("Tháng này"), LAST_MONTH("Tháng trước"), LAST_3_MONTHS("3 tháng") }

data class StatementUiState(
    val accounts: List<BankAccount> = emptyList(),
    val accountNumber: String? = null,
    val from: Day? = null,
    val to: Day? = null,
    val quick: QuickRange? = QuickRange.LAST_MONTH,
    val error: String? = null,
    val isLoading: Boolean = false,
    /** Sao kê đã tải, đang mở trong trình xem PDF. */
    val pdf: ByteArray? = null,
    val fileName: String = "SaoKe.pdf",
)

/**
 * Khách chủ động tải sao kê (C8): chọn tài khoản, kỳ (tối đa 3 tháng), xem trong ứng dụng, lưu về máy hoặc chia sẻ.
 * Đặc tả: docs/design/sao-ke-tai-khoan.md (repo ebank-system).
 */
class StatementViewModel(
    private val accountService: AccountService = RemoteAccountService(),
    private val today: () -> Day = { StatementRange.today() },
) : ViewModel() {

    var uiState by mutableStateOf(StatementUiState())
        private set

    /** Gọi mỗi lần mở hộp chọn: mặc định tháng trước, tài khoản đang xem (nếu có). */
    fun start(accounts: List<BankAccount>, selected: String?) {
        val (from, to) = StatementRange.lastMonth(today())
        uiState = StatementUiState(
            accounts = accounts,
            accountNumber = selected?.takeIf { s -> accounts.any { it.number == s } } ?: accounts.firstOrNull()?.number,
            from = from,
            to = to,
            quick = QuickRange.LAST_MONTH,
        )
    }

    fun selectAccount(number: String) {
        uiState = uiState.copy(accountNumber = number, error = null)
    }

    fun selectQuick(range: QuickRange) {
        val now = today()
        val (from, to) = when (range) {
            QuickRange.THIS_MONTH -> StatementRange.thisMonth(now)
            QuickRange.LAST_MONTH -> StatementRange.lastMonth(now)
            QuickRange.LAST_3_MONTHS -> StatementRange.lastThreeMonths(now)
        }
        uiState = uiState.copy(from = from, to = to, quick = range, error = null)
    }

    fun setFrom(day: Day) {
        uiState = uiState.copy(from = day, quick = null, error = null)
    }

    fun setTo(day: Day) {
        uiState = uiState.copy(to = day, quick = null, error = null)
    }

    fun load() {
        val state = uiState
        if (state.isLoading) return
        val account = state.accountNumber
        val error = if (account == null) "Vui lòng chọn tài khoản." else StatementRange.validate(state.from, state.to, today())
        if (error != null || account == null || state.from == null || state.to == null) {
            uiState = state.copy(error = error)
            return
        }
        val from = state.from
        val to = state.to
        uiState = state.copy(isLoading = true, error = null)
        viewModelScope.launch {
            uiState = try {
                val pdf = accountService.statement(account, from.iso(), to.iso())
                uiState.copy(isLoading = false, pdf = pdf, fileName = StatementRange.fileName(account, from, to))
            } catch (e: ApiException) {
                uiState.copy(isLoading = false, error = e.displayMessage)
            }
        }
    }

    fun closeViewer() {
        uiState = uiState.copy(pdf = null)
    }
}
