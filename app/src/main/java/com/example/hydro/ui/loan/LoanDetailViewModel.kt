package com.example.hydro.ui.loan

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.hydro.data.account.BankAccount
import com.example.hydro.data.account.RemoteAccountService
import com.example.hydro.data.api.ApiException
import com.example.hydro.data.api.LoanInfo
import com.example.hydro.data.api.LoanOrderCreateRequest
import com.example.hydro.data.api.LoanOrderResult
import com.example.hydro.data.api.LoanOrderStartResponse
import com.example.hydro.data.loan.LoanAppService
import com.example.hydro.ui.components.OrderAuth
import kotlinx.coroutines.launch

/** Tham số đường dẫn: số khoản vay. */
const val LOAN_ACCOUNT_ARG = "accountNumber"

data class LoanDetailUiState(
    val loan: LoanInfo? = null,
    val isLoading: Boolean = true,
    val loadError: String? = null,
    val accounts: List<BankAccount> = emptyList(),
    /** Tài khoản trích tiền trả nợ. */
    val fromAccount: String? = null,
    /** INSTALLMENT hoặc PAYOFF vừa bấm: nút đó hiện vòng quay khi lệnh đang chạy. */
    val pendingType: String? = null,
    /** Hỏi lại trước khi trả hết. */
    val showPayoffDialog: Boolean = false,
    /** Trả nợ xong. */
    val paid: LoanOrderResult? = null,
    val info: String? = null,
) {
    val isOpen: Boolean get() = loan != null && loan.status != LoanAppService.LOAN_CLOSED

    /** Số tiền kỳ tới hạn; null: chưa có kỳ nào trả được. */
    val installmentAmount: Long? get() = loan?.nextDueAmount?.takeIf { isOpen && loan.installmentPayable == true }
    val payoffAmount: Long? get() = loan?.payoffAmount?.takeIf { isOpen }

    /** Số dư không đủ thì khoá nút, không để khách xác thực rồi mới báo lỗi. */
    fun canPay(amount: Long?): Boolean {
        val balance = accounts.firstOrNull { it.number == fromAccount }?.balance ?: return false
        return amount != null && balance >= amount
    }
}

/** Chi tiết khoản vay: dư nợ, lịch trả; trả kỳ tới hạn, trả hết trước hạn. */
class LoanDetailViewModel(savedStateHandle: SavedStateHandle) : ViewModel() {

    private val accountNumber: String = savedStateHandle.get<String>(LOAN_ACCOUNT_ARG).orEmpty()
    private val service = LoanAppService()
    private val accountService = RemoteAccountService()

    val auth = OrderAuth<LoanOrderStartResponse, LoanOrderResult>(
        scope = viewModelScope,
        signingMessage = service::signingMessage,
        confirm = { id, signature, otp -> reloadIfStale { service.confirm(id, signature, otp) } },
    )

    var uiState by mutableStateOf(LoanDetailUiState())
        private set

    init {
        load()
    }

    fun load() {
        uiState = uiState.copy(isLoading = true, loadError = null)
        viewModelScope.launch {
            try {
                uiState = uiState.copy(loan = service.loan(accountNumber), isLoading = false)
            } catch (e: ApiException) {
                uiState = uiState.copy(isLoading = false, loadError = e.displayMessage)
            }
            try {
                val accounts = accountService.loadHome().accounts
                val preferred = accounts.firstOrNull { it.number == uiState.loan?.repaymentAccount }
                uiState = uiState.copy(accounts = accounts,
                    fromAccount = uiState.fromAccount ?: (preferred ?: accounts.firstOrNull())?.number)
            } catch (e: ApiException) {
                // Không có danh sách tài khoản thì chỉ xem được, chưa trả nợ được
            }
        }
    }

    /** Số tiền phải trả đã đổi (qua ngày, ngân hàng vừa tự thu): tải lại số mới để khách xem rồi bấm lại. */
    private suspend fun <T> reloadIfStale(call: suspend () -> T): T = try {
        call()
    } catch (e: ApiException) {
        if (e.code in LoanAppService.STALE_CODES) {
            try {
                uiState = uiState.copy(loan = service.loan(accountNumber))
            } catch (ignored: ApiException) {
                // Giữ lỗi gốc
            }
        }
        throw e
    }

    fun selectAccount(number: String) {
        uiState = uiState.copy(fromAccount = number)
    }

    fun payInstallment() = repay(LoanAppService.REPAY_INSTALLMENT, uiState.installmentAmount)

    fun requestPayoff() {
        uiState = uiState.copy(showPayoffDialog = true)
    }

    fun dismissPayoff() {
        uiState = uiState.copy(showPayoffDialog = false)
    }

    fun payOff() {
        uiState = uiState.copy(showPayoffDialog = false)
        repay(LoanAppService.REPAY_PAYOFF, uiState.payoffAmount)
    }

    private fun repay(type: String, amount: Long?) {
        if (amount == null || !uiState.canPay(amount)) return
        val request = LoanOrderCreateRequest(
            type = LoanAppService.TYPE_REPAY,
            amount = amount,
            accountNumber = accountNumber,
            repaymentType = type,
            fromAccount = uiState.fromAccount,
        )
        uiState = uiState.copy(pendingType = type, info = null)
        auth.start(
            create = { preferOtp -> reloadIfStale { service.create(request.copy(preferOtp = preferOtp)) } },
            onSuccess = { result ->
                uiState = if (result.status == LoanAppService.STATUS_SUCCESS) {
                    uiState.copy(paid = result)
                } else {
                    uiState.copy(info = "Yêu cầu đang được xử lý, vui lòng kiểm tra lại sau ít phút.")
                }
            },
        )
    }

    /** Trả một kỳ xong, khách xem tiếp khoản vay với số mới. */
    fun continueAfterPaid() {
        uiState = uiState.copy(paid = null, loan = null)
        load()
    }
}
