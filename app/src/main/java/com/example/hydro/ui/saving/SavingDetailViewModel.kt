package com.example.hydro.ui.saving

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.hydro.data.account.BankAccount
import com.example.hydro.data.account.RemoteAccountService
import com.example.hydro.data.api.ApiException
import com.example.hydro.data.api.DepositInfo
import com.example.hydro.data.api.SavingOrderCreateRequest
import com.example.hydro.data.api.SavingOrderResult
import com.example.hydro.data.api.SavingOrderStartResponse
import com.example.hydro.data.saving.SavingAppService
import com.example.hydro.ui.components.OrderAuth
import kotlinx.coroutines.launch

/** Tham số đường dẫn: số sổ tiết kiệm. */
const val DEPOSIT_ACCOUNT_ARG = "accountNumber"

data class SavingDetailUiState(
    val deposit: DepositInfo? = null,
    val isLoading: Boolean = true,
    val loadError: String? = null,
    val accounts: List<BankAccount> = emptyList(),
    /** Chỉ thị, tài khoản nhận đang sửa. */
    val instruction: String? = null,
    val settlementAccount: String? = null,
    /** Loại lệnh vừa bấm (CLOSE, INSTRUCTION): nút đó hiện vòng quay khi lệnh đang chạy. */
    val pendingType: String? = null,
    val showCloseDialog: Boolean = false,
    /** Tất toán xong: số tiền nhận về và tiền lãi. */
    val closed: SavingOrderResult? = null,
    val info: String? = null,
) {
    val isActive: Boolean get() = deposit?.status == SavingAppService.DEPOSIT_ACTIVE

    val instructionChanged: Boolean
        get() {
            val deposit = deposit ?: return false
            if (instruction != deposit.maturityInstruction) return true
            return instructionPaysOut(instruction) && settlementAccount != null &&
                settlementAccount != deposit.settlementAccount
        }
}

/** Chi tiết sổ: gốc, lãi suất, ngày mở / đến hạn, lãi dự kiến; đổi chỉ thị khi đến hạn; tất toán trước hạn. */
class SavingDetailViewModel(savedStateHandle: SavedStateHandle) : ViewModel() {

    private val accountNumber: String = savedStateHandle.get<String>(DEPOSIT_ACCOUNT_ARG).orEmpty()
    private val service = SavingAppService()
    private val accountService = RemoteAccountService()

    val auth = OrderAuth<SavingOrderStartResponse, SavingOrderResult>(
        scope = viewModelScope,
        signingMessage = service::signingMessage,
        confirm = { id, signature, otp -> service.confirm(id, signature, otp) },
    )

    var uiState by mutableStateOf(SavingDetailUiState())
        private set

    init {
        load()
    }

    fun load() {
        uiState = uiState.copy(isLoading = true, loadError = null)
        viewModelScope.launch {
            try {
                showDeposit(service.deposit(accountNumber))
                uiState = uiState.copy(isLoading = false)
            } catch (e: ApiException) {
                uiState = uiState.copy(isLoading = false, loadError = e.displayMessage)
            }
            try {
                uiState = uiState.copy(accounts = accountService.loadHome().accounts)
            } catch (e: ApiException) {
                // Không có danh sách tài khoản thì không cho đổi tài khoản nhận
            }
        }
    }

    private fun showDeposit(deposit: DepositInfo) {
        uiState = uiState.copy(
            deposit = deposit,
            instruction = deposit.maturityInstruction,
            settlementAccount = deposit.settlementAccount,
        )
    }

    fun selectInstruction(instruction: String) {
        uiState = uiState.copy(instruction = instruction, info = null)
    }

    fun selectSettlement(number: String) {
        uiState = uiState.copy(settlementAccount = number)
    }

    fun saveInstruction() {
        val state = uiState
        if (!state.instructionChanged || !state.isActive) return
        val paysOut = instructionPaysOut(state.instruction)
        order(
            SavingOrderCreateRequest(
                type = SavingAppService.TYPE_INSTRUCTION,
                accountNumber = accountNumber,
                maturityInstruction = state.instruction,
                settlementAccount = if (paysOut) state.settlementAccount ?: state.accounts.firstOrNull()?.number else null,
            ),
        )
    }

    fun requestClose() {
        uiState = uiState.copy(showCloseDialog = true)
    }

    fun dismissClose() {
        uiState = uiState.copy(showCloseDialog = false)
    }

    /** Tất toán trước hạn: tiền về tài khoản nhận của sổ (BE quyết định). */
    fun close() {
        uiState = uiState.copy(showCloseDialog = false)
        if (!uiState.isActive) return
        order(SavingOrderCreateRequest(type = SavingAppService.TYPE_CLOSE, accountNumber = accountNumber))
    }

    private fun order(request: SavingOrderCreateRequest) {
        uiState = uiState.copy(pendingType = request.type, info = null)
        auth.start(
            create = { preferOtp -> service.create(request.copy(preferOtp = preferOtp)) },
            onSuccess = ::onOrderDone,
        )
    }

    private fun onOrderDone(result: SavingOrderResult) {
        if (result.status != SavingAppService.STATUS_SUCCESS) {
            uiState = uiState.copy(info = "Yêu cầu đang được xử lý, vui lòng kiểm tra lại sau ít phút.")
            return
        }
        result.deposit?.let(::showDeposit)
        uiState = when (result.type) {
            SavingAppService.TYPE_CLOSE -> uiState.copy(closed = result)
            else -> uiState.copy(info = "Đã lưu chỉ thị khi đến hạn.")
        }
    }
}
