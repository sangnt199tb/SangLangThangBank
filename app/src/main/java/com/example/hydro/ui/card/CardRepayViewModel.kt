package com.example.hydro.ui.card

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.hydro.data.account.BankAccount
import com.example.hydro.data.account.RemoteAccountService
import com.example.hydro.data.api.ApiException
import com.example.hydro.data.api.CardInfo
import com.example.hydro.data.api.CardOrderCreateRequest
import com.example.hydro.data.api.CardOrderResult
import com.example.hydro.data.api.CardOrderStartResponse
import com.example.hydro.data.api.CardRepaymentResult
import com.example.hydro.data.card.CardAppService
import com.example.hydro.ui.components.OrderAuth
import kotlinx.coroutines.launch

data class CardRepayUiState(
    val card: CardInfo? = null,
    val isLoading: Boolean = true,
    val loadError: String? = null,
    val accounts: List<BankAccount> = emptyList(),
    val fromAccount: String? = null,
    val option: RepayOption = RepayOption.MINIMUM,
    /** Số tiền tự nhập, chỉ chữ số. */
    val customAmount: String = "",
    val repayment: CardRepaymentResult? = null,
    val info: String? = null,
) {
    val outstanding: Long get() = card?.credit?.outstanding ?: 0
    val amount: Long get() = repayAmount(option, card?.credit, customAmount.toLongOrNull() ?: 0)
    val sourceBalance: Long? get() = accounts.firstOrNull { it.number == fromAccount }?.balance

    /** Lỗi số tiền hiện ngay dưới ô nhập; null: hợp lệ. Số dư chỉ kiểm tra khi biết số dư. */
    val amountError: String?
        get() {
            val balance = sourceBalance
            return when {
                amount <= 0 -> "Nhập số tiền cần trả"
                amount < CARD_MIN_REPAYMENT && amount != outstanding -> "Trả tối thiểu 10.000 ₫ mỗi lần"
                amount > outstanding -> "Số tiền lớn hơn dư nợ hiện tại"
                balance != null && amount > balance -> "Số dư tài khoản nguồn không đủ"
                else -> null
            }
        }

    val canSubmit: Boolean get() = card != null && fromAccount != null && amountError == null
}

/** Trả nợ thẻ tín dụng: chọn tài khoản nguồn, số tiền (tối thiểu / toàn bộ / tự nhập) rồi xác thực. */
class CardRepayViewModel(savedStateHandle: SavedStateHandle) : ViewModel() {

    private val cardRef: String = savedStateHandle.get<String>(CARD_REF_ARG).orEmpty()
    private val service = CardAppService()
    private val accountService = RemoteAccountService()

    val auth = OrderAuth<CardOrderStartResponse, CardOrderResult>(
        scope = viewModelScope,
        signingMessage = service::signingMessage,
        confirm = { id, signature, otp -> service.confirm(id, signature, otp) },
    )

    var uiState by mutableStateOf(CardRepayUiState())
        private set

    init {
        load()
    }

    fun load() {
        uiState = uiState.copy(isLoading = true, loadError = null)
        viewModelScope.launch {
            try {
                val card = service.get(cardRef)
                val accounts = accountService.loadHome().accounts
                uiState = uiState.copy(
                    isLoading = false,
                    card = card,
                    accounts = accounts,
                    fromAccount = uiState.fromAccount ?: accounts.firstOrNull()?.number,
                )
            } catch (e: ApiException) {
                uiState = uiState.copy(isLoading = false, loadError = e.displayMessage)
            }
        }
    }

    fun onOptionChange(option: RepayOption) {
        uiState = uiState.copy(option = option)
    }

    fun onCustomAmountChange(value: String) {
        uiState = uiState.copy(option = RepayOption.CUSTOM,
            customAmount = value.filter { it.isDigit() }.trimStart('0').take(12))
    }

    fun onFromAccountChange(number: String) {
        uiState = uiState.copy(fromAccount = number)
    }

    fun submit() {
        val state = uiState
        if (!state.canSubmit) return
        val request = CardOrderCreateRequest(
            type = CardAppService.TYPE_REPAY,
            cardRef = cardRef,
            amount = state.amount,
            fromAccount = state.fromAccount,
        )
        uiState = uiState.copy(info = null)
        auth.start(
            create = { preferOtp -> service.create(request.copy(preferOtp = preferOtp)) },
            onSuccess = { result ->
                uiState = if (result.status == CardAppService.STATUS_SUCCESS && result.repayment != null) {
                    uiState.copy(repayment = result.repayment)
                } else {
                    uiState.copy(info = "Giao dịch trả nợ đang được xử lý, vui lòng kiểm tra lại sau ít phút.")
                }
            },
        )
    }
}
