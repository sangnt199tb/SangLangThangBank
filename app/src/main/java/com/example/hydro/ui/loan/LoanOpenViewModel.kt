package com.example.hydro.ui.loan

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.hydro.data.account.BankAccount
import com.example.hydro.data.account.RemoteAccountService
import com.example.hydro.data.api.ApiException
import com.example.hydro.data.api.LoanInfo
import com.example.hydro.data.api.LoanOffer
import com.example.hydro.data.api.LoanOrderCreateRequest
import com.example.hydro.data.api.LoanOrderResult
import com.example.hydro.data.api.LoanOrderStartResponse
import com.example.hydro.data.api.LoanQuoteResponse
import com.example.hydro.data.api.LoanTerms
import com.example.hydro.data.loan.LoanAppService
import com.example.hydro.ui.components.OrderAuth
import com.example.hydro.ui.saving.parseAmount
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

data class LoanOpenUiState(
    val isLoading: Boolean = true,
    val loadError: String? = null,
    /** Sổ vay được đứng trước. */
    val offers: List<LoanOffer> = emptyList(),
    val minAmount: Long = 0,
    val terms: LoanTerms? = null,
    val collateral: String? = null,
    /** Chỉ chữ số. */
    val amount: String = "",
    val termMonths: Int? = null,
    val accounts: List<BankAccount> = emptyList(),
    val repaymentAccount: String? = null,
    val termsAccepted: Boolean = false,
    /** Lịch trả của đúng sổ, số tiền, kỳ hạn đang chọn; đổi một trong ba thì về null. */
    val quote: LoanQuoteResponse? = null,
    val isQuoting: Boolean = false,
    val quoteError: String? = null,
    val opened: LoanInfo? = null,
    val info: String? = null,
) {
    val offer: LoanOffer? get() = offers.firstOrNull { it.depositAccount == collateral }
    val amountValue: Long get() = amount.toLongOrNull() ?: 0
    val amountError: String? get() = loanAmountError(amountValue, offer, minAmount)

    /** Phải có lịch trả: khách xem lãi suất, tổng lãi rồi mới đồng ý vay. */
    val canSubmit: Boolean
        get() = offer != null && quote != null && amountError == null && repaymentAccount != null && termsAccepted &&
            terms?.version != null
}

/**
 * Vay mới: chọn sổ tiết kiệm cầm cố, số tiền, kỳ hạn, tài khoản nhận; xem lịch trả (L2), đồng ý điều khoản rồi xác thực.
 * Tiền về tài khoản ngay.
 */
class LoanOpenViewModel : ViewModel() {

    private val service = LoanAppService()
    private val accountService = RemoteAccountService()
    private var quoteJob: Job? = null

    val auth = OrderAuth<LoanOrderStartResponse, LoanOrderResult>(
        scope = viewModelScope,
        signingMessage = service::signingMessage,
        confirm = { id, signature, otp -> reloadIfStale { service.confirm(id, signature, otp) } },
    )

    var uiState by mutableStateOf(LoanOpenUiState())
        private set

    init {
        load()
    }

    fun load() {
        uiState = uiState.copy(isLoading = true, loadError = null)
        viewModelScope.launch {
            try {
                val accounts = accountService.loadHome().accounts
                uiState = uiState.copy(accounts = accounts,
                    repaymentAccount = uiState.repaymentAccount ?: accounts.firstOrNull()?.number)
                refreshOffers()
                uiState = uiState.copy(isLoading = false)
            } catch (e: ApiException) {
                uiState = uiState.copy(isLoading = false, loadError = e.displayMessage)
            }
        }
    }

    /** Hạn mức, lãi suất, điều khoản hiện hành. Điều khoản đổi phiên bản thì khách phải tích lại. */
    private suspend fun refreshOffers() {
        val response = service.offers()
        val offers = response.offers.orEmpty().sortedByDescending { it.eligible == true }
        val eligible = offers.filter { it.eligible == true }
        val offer = eligible.firstOrNull { it.depositAccount == uiState.collateral } ?: eligible.firstOrNull()
        uiState = uiState.copy(
            offers = offers,
            minAmount = response.minAmount ?: 0,
            terms = response.terms,
            termsAccepted = uiState.termsAccepted && response.terms?.version == uiState.terms?.version,
            collateral = offer?.depositAccount,
            termMonths = clampTerm(uiState.termMonths, offer?.maxTermMonths),
        )
        requestQuote()
    }

    /** BE báo số liệu trên màn đã cũ: tải lại hạn mức, lịch trả, vẫn hiện câu lỗi để khách xem lại rồi bấm lại. */
    private suspend fun <T> reloadIfStale(call: suspend () -> T): T = try {
        call()
    } catch (e: ApiException) {
        if (e.code in LoanAppService.STALE_CODES) {
            try {
                refreshOffers()
            } catch (ignored: ApiException) {
                // Giữ lỗi gốc; lần bấm sau BE kiểm tra lại
            }
        }
        throw e
    }

    fun selectCollateral(account: String) {
        val offer = uiState.offers.firstOrNull { it.depositAccount == account && it.eligible == true } ?: return
        uiState = uiState.copy(collateral = account, termMonths = clampTerm(uiState.termMonths, offer.maxTermMonths))
        requestQuote()
    }

    fun onAmountChange(value: String) {
        uiState = uiState.copy(amount = parseAmount(value), info = null)
        requestQuote()
    }

    fun useMaxAmount() {
        uiState.offer?.maxAmount?.let { onAmountChange(it.toString()) }
    }

    fun selectTerm(months: Int) {
        uiState = uiState.copy(termMonths = months)
        requestQuote()
    }

    fun selectRepaymentAccount(number: String) {
        uiState = uiState.copy(repaymentAccount = number)
    }

    fun setTermsAccepted(accepted: Boolean) {
        uiState = uiState.copy(termsAccepted = accepted)
    }

    /** Hỏi lịch trả sau khi khách ngừng gõ. Lịch trả cũ bỏ ngay, để khách không ký theo số của lựa chọn trước. */
    private fun requestQuote() {
        quoteJob?.cancel()
        uiState = uiState.copy(quote = null, quoteError = null, isQuoting = false)
        val state = uiState
        val collateral = state.offer?.depositAccount ?: return
        val term = state.termMonths ?: return
        if (state.amountValue <= 0 || state.amountError != null) return
        quoteJob = viewModelScope.launch {
            delay(QUOTE_DEBOUNCE_MILLIS)
            uiState = uiState.copy(isQuoting = true)
            uiState = try {
                val quote = service.quote(collateral, state.amountValue, term)
                uiState.copy(isQuoting = false, quote = quote)
            } catch (e: ApiException) {
                uiState.copy(isQuoting = false, quoteError = e.displayMessage)
            }
        }
    }

    fun submit() {
        val state = uiState
        val quote = state.quote
        if (!state.canSubmit || quote == null) return
        val request = LoanOrderCreateRequest(
            type = LoanAppService.TYPE_OPEN,
            amount = state.amountValue,
            collateralAccount = state.collateral,
            termMonths = state.termMonths,
            interestRate = quote.interestRate,
            repaymentAccount = state.repaymentAccount,
            termsAccepted = true,
            termsVersion = state.terms?.version,
        )
        uiState = uiState.copy(info = null)
        auth.start(
            create = { preferOtp -> reloadIfStale { service.create(request.copy(preferOtp = preferOtp)) } },
            onSuccess = { result ->
                uiState = if (result.status == LoanAppService.STATUS_SUCCESS && result.loan != null) {
                    uiState.copy(opened = result.loan)
                } else {
                    uiState.copy(info = "Yêu cầu vay đang được xử lý, khoản vay sẽ hiện trong danh sách sau ít phút.")
                }
            },
        )
    }

    private companion object {
        const val QUOTE_DEBOUNCE_MILLIS = 500L
    }
}
