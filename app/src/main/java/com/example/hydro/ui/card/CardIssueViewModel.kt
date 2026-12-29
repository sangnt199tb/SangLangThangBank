package com.example.hydro.ui.card

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.hydro.data.account.BankAccount
import com.example.hydro.data.account.RemoteAccountService
import com.example.hydro.data.api.ApiException
import com.example.hydro.data.api.CardInfo
import com.example.hydro.data.api.CardOffer
import com.example.hydro.data.api.CardOrderCreateRequest
import com.example.hydro.data.api.CardOrderResult
import com.example.hydro.data.api.CardOrderStartResponse
import com.example.hydro.data.card.CardAppService
import com.example.hydro.ui.components.OrderAuth
import kotlinx.coroutines.launch

data class CardIssueUiState(
    val isLoading: Boolean = true,
    val loadError: String? = null,
    val embossName: String = "",
    val offers: List<CardOffer> = emptyList(),
    /** DEBIT hoặc CREDIT. */
    val cardType: String = CardAppService.CARD_DEBIT,
    val productCode: String? = null,
    /** Tài khoản gắn thẻ ghi nợ. */
    val accountNumber: String? = null,
    /** Tài khoản thanh toán của khách (tên, số dư) để hiện cạnh số tài khoản. */
    val accounts: List<BankAccount> = emptyList(),
    val issued: CardInfo? = null,
    val info: String? = null,
) {
    val typeOffers: List<CardOffer> get() = offers.filter { it.cardType == cardType }
    val selectedOffer: CardOffer? get() = offers.firstOrNull { it.productCode == productCode }

    /** Tài khoản gắn được với sản phẩm đang chọn; thiếu tên thì hiện số. */
    val linkableAccounts: List<BankAccount>
        get() = selectedOffer?.accounts.orEmpty().map { number ->
            accounts.firstOrNull { it.number == number } ?: BankAccount(number, "Tài khoản thanh toán", 0)
        }

    val canSubmit: Boolean
        get() {
            val offer = selectedOffer ?: return false
            if (offer.allowed != true) return false
            return offer.cardType == CardAppService.CARD_CREDIT || accountNumber != null
        }
}

/** Phát hành thẻ: chọn ghi nợ / tín dụng, sản phẩm, tài khoản gắn (ghi nợ), xem hạn mức (tín dụng) rồi xác thực. */
class CardIssueViewModel : ViewModel() {

    private val service = CardAppService()
    private val accountService = RemoteAccountService()

    val auth = OrderAuth<CardOrderStartResponse, CardOrderResult>(
        scope = viewModelScope,
        signingMessage = service::signingMessage,
        confirm = { id, signature, otp -> service.confirm(id, signature, otp) },
    )

    var uiState by mutableStateOf(CardIssueUiState())
        private set

    init {
        load()
    }

    fun load() {
        uiState = uiState.copy(isLoading = true, loadError = null)
        viewModelScope.launch {
            try {
                val offers = service.offers()
                uiState = uiState.copy(isLoading = false, embossName = offers.embossName.orEmpty(),
                    offers = offers.offers.orEmpty())
                selectType(uiState.cardType)
            } catch (e: ApiException) {
                uiState = uiState.copy(isLoading = false, loadError = e.displayMessage)
            }
            try {
                uiState = uiState.copy(accounts = accountService.loadHome().accounts)
            } catch (e: ApiException) {
                // Không có tên tài khoản thì chỉ hiện số tài khoản
            }
        }
    }

    /** Đổi loại thẻ: chọn sẵn sản phẩm đầu tiên được phép phát hành. */
    fun selectType(cardType: String) {
        val offers = uiState.offers.filter { it.cardType == cardType }
        val offer = offers.firstOrNull { it.allowed == true } ?: offers.firstOrNull()
        uiState = uiState.copy(cardType = cardType, info = null)
        selectProduct(offer?.productCode)
    }

    fun selectProduct(productCode: String?) {
        val offer = uiState.offers.firstOrNull { it.productCode == productCode }
        val accounts = offer?.accounts.orEmpty()
        val account = uiState.accountNumber?.takeIf { it in accounts } ?: accounts.firstOrNull()
        uiState = uiState.copy(productCode = productCode, accountNumber = account)
    }

    fun selectAccount(number: String) {
        uiState = uiState.copy(accountNumber = number)
    }

    fun submit() {
        val state = uiState
        if (!state.canSubmit) return
        val offer = state.selectedOffer ?: return
        val debit = offer.cardType == CardAppService.CARD_DEBIT
        auth.start(
            create = { preferOtp ->
                service.create(
                    CardOrderCreateRequest(
                        type = CardAppService.TYPE_ISSUE,
                        productCode = offer.productCode,
                        accountNumber = if (debit) state.accountNumber else null,
                        preferOtp = preferOtp,
                    ),
                )
            },
            onSuccess = { result ->
                uiState = if (result.status == CardAppService.STATUS_SUCCESS && result.card != null) {
                    uiState.copy(issued = result.card)
                } else {
                    uiState.copy(info = "Yêu cầu phát hành đang được xử lý, thẻ sẽ hiện trong danh sách sau ít phút.")
                }
            },
        )
    }
}
