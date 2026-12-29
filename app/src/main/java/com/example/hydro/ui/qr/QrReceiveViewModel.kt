package com.example.hydro.ui.qr

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.hydro.data.account.BankAccount
import com.example.hydro.data.account.RemoteAccountService
import com.example.hydro.data.api.ApiException
import com.example.hydro.data.auth.UserSession
import com.example.hydro.data.qr.VietQr
import com.example.hydro.data.qr.VietQrData
import kotlinx.coroutines.launch

data class QrReceiveUiState(
    val accounts: List<BankAccount> = emptyList(),
    val selectedAccount: String? = null,
    /** Họ tên viết hoa không dấu, như trên biên lai. */
    val holderName: String = "",
    /** Chỉ chữ số, rỗng = QR tĩnh (người chuyển tự nhập số tiền). */
    val amount: String = "",
    val note: String = "",
    val isLoading: Boolean = true,
    val error: String? = null,
    val message: String? = null,
) {
    val amountValue: Long? get() = amount.toLongOrNull()?.takeIf { it > 0 }

    /** Nội dung mã QR theo VietQR; null khi chưa có tài khoản. */
    val qrText: String?
        get() = selectedAccount?.let {
            VietQr.encode(
                VietQrData(
                    bin = VietQr.HUST_BANK_BIN,
                    accountNumber = it,
                    name = holderName.ifBlank { null },
                    amount = amountValue,
                    note = note.trim().ifEmpty { null },
                ),
            )
        }
}

/** Mã QR nhận tiền (docs/design/lich-su-va-qr.md mục 2): sinh ngay trên máy, không gọi BE (trừ lấy danh sách tài khoản). */
class QrReceiveViewModel : ViewModel() {

    private val service = RemoteAccountService()

    var uiState by mutableStateOf(
        QrReceiveUiState(holderName = VietQr.ascii(UserSession.currentUser?.fullName.orEmpty()).uppercase()),
    )
        private set

    init {
        viewModelScope.launch {
            uiState = try {
                val accounts = service.loadHome().accounts
                uiState.copy(accounts = accounts, selectedAccount = accounts.firstOrNull()?.number, isLoading = false)
            } catch (e: ApiException) {
                uiState.copy(isLoading = false, error = e.displayMessage)
            }
        }
    }

    fun selectAccount(number: String) {
        uiState = uiState.copy(selectedAccount = number)
    }

    fun onAmountChange(value: String) {
        uiState = uiState.copy(amount = value.filter { it.isDigit() }.trimStart('0').take(12))
    }

    fun onNoteChange(value: String) {
        // Nội dung trong QR chỉ giữ chữ không dấu, tối đa 50 ký tự
        uiState = uiState.copy(note = value.take(50))
    }

    fun showMessage(message: String) {
        uiState = uiState.copy(message = message)
    }

    fun onMessageShown() {
        uiState = uiState.copy(message = null)
    }
}
