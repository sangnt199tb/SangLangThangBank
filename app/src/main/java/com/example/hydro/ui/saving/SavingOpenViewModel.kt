package com.example.hydro.ui.saving

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.hydro.data.account.BankAccount
import com.example.hydro.data.account.RemoteAccountService
import com.example.hydro.data.api.ApiException
import com.example.hydro.data.api.DepositInfo
import com.example.hydro.data.api.DepositProduct
import com.example.hydro.data.api.DepositQuoteResponse
import com.example.hydro.data.api.SavingOrderCreateRequest
import com.example.hydro.data.api.SavingOrderResult
import com.example.hydro.data.api.SavingOrderStartResponse
import com.example.hydro.data.saving.SavingAppService
import com.example.hydro.ui.components.OrderAuth
import com.example.hydro.ui.home.formatVnd
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

data class SavingOpenUiState(
    val isLoading: Boolean = true,
    val loadError: String? = null,
    val products: List<DepositProduct> = emptyList(),
    val productCode: String? = null,
    /** Chỉ chữ số. */
    val amount: String = "",
    val accounts: List<BankAccount> = emptyList(),
    val sourceAccount: String? = null,
    val instruction: String = SavingAppService.ROLLOVER_PRINCIPAL_INTEREST,
    /** Tài khoản nhận lãi / gốc khi đến hạn; null: tài khoản nguồn. */
    val settlementAccount: String? = null,
    val quote: DepositQuoteResponse? = null,
    val isQuoting: Boolean = false,
    val opened: DepositInfo? = null,
    val info: String? = null,
) {
    val product: DepositProduct? get() = products.firstOrNull { it.productCode == productCode }
    val amountValue: Long get() = amount.toLongOrNull() ?: 0
    val sourceBalance: Long? get() = accounts.firstOrNull { it.number == sourceAccount }?.balance

    /** Lỗi số tiền hiện dưới ô nhập; null: hợp lệ hoặc chưa nhập. */
    val amountError: String?
        get() {
            val product = product ?: return null
            if (amount.isEmpty()) return null
            val min = product.minAmount ?: 0
            val max = product.maxAmount ?: Long.MAX_VALUE
            val balance = sourceBalance
            return when {
                amountValue < min -> "Số tiền gửi tối thiểu ${formatVnd(min)}"
                amountValue > max -> "Số tiền gửi tối đa ${formatVnd(max)}"
                balance != null && amountValue > balance -> "Số dư tài khoản nguồn không đủ"
                else -> null
            }
        }

    val canSubmit: Boolean
        get() = product != null && sourceAccount != null && amount.isNotEmpty() && amountError == null
}

/**
 * Mở sổ tiết kiệm: chọn kỳ hạn (kèm lãi suất), số tiền, tài khoản nguồn, chỉ thị khi đến hạn; xem trước lãi (S4) rồi
 * xác thực. Tiền trừ ngay từ tài khoản nguồn.
 */
class SavingOpenViewModel : ViewModel() {

    private val service = SavingAppService()
    private val accountService = RemoteAccountService()
    private var quoteJob: Job? = null

    val auth = OrderAuth<SavingOrderStartResponse, SavingOrderResult>(
        scope = viewModelScope,
        signingMessage = service::signingMessage,
        confirm = { id, signature, otp -> service.confirm(id, signature, otp) },
    )

    var uiState by mutableStateOf(SavingOpenUiState())
        private set

    init {
        load()
    }

    fun load() {
        uiState = uiState.copy(isLoading = true, loadError = null)
        viewModelScope.launch {
            try {
                val products = service.products()
                val accounts = accountService.loadHome().accounts
                uiState = uiState.copy(
                    isLoading = false,
                    products = products,
                    // Chọn sẵn kỳ hạn 6 tháng nếu có (phổ biến nhất), không thì kỳ hạn đầu
                    productCode = (products.firstOrNull { it.termMonths == 6 } ?: products.firstOrNull())?.productCode,
                    accounts = accounts,
                    sourceAccount = accounts.firstOrNull()?.number,
                )
            } catch (e: ApiException) {
                uiState = uiState.copy(isLoading = false, loadError = e.displayMessage)
            }
        }
    }

    fun selectProduct(productCode: String) {
        uiState = uiState.copy(productCode = productCode)
        requestQuote()
    }

    fun onAmountChange(value: String) {
        uiState = uiState.copy(amount = parseAmount(value), info = null)
        requestQuote()
    }

    fun selectSource(number: String) {
        uiState = uiState.copy(sourceAccount = number)
    }

    fun selectInstruction(instruction: String) {
        uiState = uiState.copy(instruction = instruction)
    }

    fun selectSettlement(number: String) {
        uiState = uiState.copy(settlementAccount = number)
    }

    /** Xem trước lãi sau khi khách ngừng gõ; số tiền ngoài khoảng cho phép thì không hỏi BE. */
    private fun requestQuote() {
        quoteJob?.cancel()
        val state = uiState
        val product = state.product
        val min = product?.minAmount ?: 0
        val max = product?.maxAmount ?: Long.MAX_VALUE
        if (product?.productCode == null || state.amountValue < min || state.amountValue > max || state.amountValue <= 0) {
            uiState = uiState.copy(quote = null, isQuoting = false)
            return
        }
        quoteJob = viewModelScope.launch {
            delay(QUOTE_DEBOUNCE_MILLIS)
            uiState = uiState.copy(isQuoting = true)
            uiState = try {
                uiState.copy(isQuoting = false, quote = service.quote(product.productCode, state.amountValue))
            } catch (e: ApiException) {
                uiState.copy(isQuoting = false, quote = null)
            }
        }
    }

    fun submit() {
        val state = uiState
        if (!state.canSubmit) return
        val request = SavingOrderCreateRequest(
            type = SavingAppService.TYPE_OPEN,
            productCode = state.productCode,
            amount = state.amountValue,
            sourceAccount = state.sourceAccount,
            maturityInstruction = state.instruction,
            settlementAccount = if (instructionPaysOut(state.instruction)) {
                state.settlementAccount ?: state.sourceAccount
            } else {
                null
            },
        )
        uiState = uiState.copy(info = null)
        auth.start(
            create = { preferOtp -> service.create(request.copy(preferOtp = preferOtp)) },
            onSuccess = { result ->
                uiState = if (result.status == SavingAppService.STATUS_SUCCESS && result.deposit != null) {
                    uiState.copy(opened = result.deposit)
                } else {
                    uiState.copy(info = "Yêu cầu mở sổ đang được xử lý, sổ sẽ hiện trong danh sách sau ít phút.")
                }
            },
        )
    }

    private companion object {
        const val QUOTE_DEBOUNCE_MILLIS = 500L
    }
}
