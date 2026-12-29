package com.example.hydro.ui.openaccount

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.hydro.data.account.AccountOpeningService
import com.example.hydro.data.account.BankAccount
import com.example.hydro.data.account.RemoteAccountService
import com.example.hydro.data.api.AccountOpenRequest
import com.example.hydro.data.api.AccountOpenStartResponse
import com.example.hydro.data.api.ApiException
import com.example.hydro.data.api.CustomerAccount
import com.example.hydro.data.api.VanityCheckResponse
import com.example.hydro.data.api.VanityNumberInfo
import com.example.hydro.data.biometric.BiometricKeyInvalidatedException
import com.example.hydro.data.biometric.BiometricKeys
import com.example.hydro.ui.components.FingerprintResult
import com.example.hydro.ui.otp.OTP_LENGTH
import com.example.hydro.ui.otp.RESEND_SECONDS
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.security.Signature

enum class NumberMode { VANITY, STANDARD }

enum class OpenStep { FORM, OTP, DONE }

/** Challenge chờ quét vân tay. */
class OpenFingerprintRequest(val signature: Signature, val message: ByteArray, val openingId: String)

data class OpenAccountUiState(
    val step: OpenStep = OpenStep.FORM,
    val mode: NumberMode = NumberMode.VANITY,
    val number: String = "",
    val check: VanityCheckResponse? = null,
    val isChecking: Boolean = false,
    val suggestions: List<VanityNumberInfo> = emptyList(),
    val isLoadingSuggestions: Boolean = false,
    val nickname: String = "",
    /** Tài khoản hiện có (để trích phí), tài khoản chính lên đầu. */
    val accounts: List<BankAccount> = emptyList(),
    val feeAccount: String? = null,
    val isSubmitting: Boolean = false,
    val error: String? = null,
    val info: String? = null,
    /** Vân tay bị huỷ hoặc lỗi: hiện nút "Xác nhận bằng OTP". */
    val canUseOtp: Boolean = false,
    // Bước OTP
    val recipient: String = "",
    val code: String = "",
    val resendCountdown: Int = 0,
    val fingerprintRequest: OpenFingerprintRequest? = null,
    val opened: CustomerAccount? = null,
    val openedFee: Long = 0,
) {
    /** Số đẹp đã kiểm tra là dùng được. */
    val vanityReady: Boolean get() = check?.available == true && check.number == number
    val canSubmit: Boolean get() = !isSubmitting && (mode == NumberMode.STANDARD || vanityReady)
    val fee: Long get() = if (mode == NumberMode.VANITY) check?.fee ?: 0 else 0
}

/**
 * Mở thêm tài khoản (đặc tả BE: docs/design/tai-khoan-so-dep.md): chọn số đẹp (gõ hoặc chọn gợi ý) hoặc số thường,
 * đặt tên gợi nhớ, rồi xác nhận bằng vân tay (máy đã bật) hoặc OTP email. Phí trừ vào tài khoản trích phí.
 */
class OpenAccountViewModel : ViewModel() {

    private val service = AccountOpeningService()
    private val accountService = RemoteAccountService()
    private var checkJob: Job? = null
    private var countdownJob: Job? = null
    private var openingId: String? = null

    var uiState by mutableStateOf(OpenAccountUiState())
        private set

    init {
        loadSuggestions()
        viewModelScope.launch {
            try {
                val accounts = accountService.loadHome().accounts
                uiState = uiState.copy(accounts = accounts, feeAccount = accounts.firstOrNull()?.number)
            } catch (e: ApiException) {
                // Không có danh sách thì BE tự dùng tài khoản chính để trích phí
            }
        }
    }

    // ---------- Chọn số ----------

    fun onModeChange(mode: NumberMode) {
        uiState = uiState.copy(mode = mode, error = null)
    }

    fun onNumberChange(value: String) {
        val digits = value.filter { it in '0'..'9' }.take(MAX_LENGTH)
        uiState = uiState.copy(number = digits, check = null, error = null)
        checkJob?.cancel()
        if (digits.length < MIN_LENGTH) return
        checkJob = viewModelScope.launch {
            delay(CHECK_DEBOUNCE_MILLIS)
            uiState = uiState.copy(isChecking = true)
            uiState = try {
                uiState.copy(isChecking = false, check = service.check(digits))
            } catch (e: ApiException) {
                uiState.copy(isChecking = false, error = e.displayMessage)
            }
        }
    }

    fun selectSuggestion(item: VanityNumberInfo) {
        val number = item.number ?: return
        uiState = uiState.copy(
            mode = NumberMode.VANITY,
            number = number,
            check = VanityCheckResponse(number, true, item.tier, item.fee, null),
            error = null,
        )
    }

    fun loadSuggestions() {
        if (uiState.isLoadingSuggestions) return
        uiState = uiState.copy(isLoadingSuggestions = true)
        viewModelScope.launch {
            uiState = try {
                uiState.copy(isLoadingSuggestions = false, suggestions = service.suggestions())
            } catch (e: ApiException) {
                uiState.copy(isLoadingSuggestions = false)
            }
        }
    }

    fun onNicknameChange(value: String) {
        uiState = uiState.copy(nickname = value.take(MAX_NICKNAME))
    }

    fun onFeeAccountChange(number: String) {
        uiState = uiState.copy(feeAccount = number)
    }

    // ---------- Mở tài khoản ----------

    fun submit() {
        if (!uiState.canSubmit) return
        start(preferOtp = false)
    }

    /** Vân tay bị huỷ, lỗi, hoặc khách muốn: bắt đầu lại phiên, xác nhận bằng OTP. */
    fun useOtp() {
        start(preferOtp = true)
    }

    private fun start(preferOtp: Boolean) {
        val state = uiState
        uiState = state.copy(isSubmitting = true, error = null, info = null, canUseOtp = false)
        viewModelScope.launch {
            try {
                val response = service.start(
                    AccountOpenRequest(
                        vanityNumber = if (state.mode == NumberMode.VANITY) state.number else null,
                        nickname = state.nickname.trim().ifEmpty { null },
                        feeAccountNumber = if (state.fee > 0) state.feeAccount else null,
                        preferOtp = preferOtp,
                    ),
                )
                openingId = response.openingId
                if (response.method == AccountOpeningService.METHOD_BIOMETRIC) {
                    startFingerprint(response)
                } else {
                    showOtp(response)
                }
            } catch (e: ApiException) {
                uiState = uiState.copy(isSubmitting = false, error = e.displayMessage)
            }
        }
    }

    /** Máy chưa có khoá vân tay (đã xoá, vân tay đổi): chuyển sang OTP. */
    private fun startFingerprint(response: AccountOpenStartResponse) {
        val signer = try {
            BiometricKeys.signer()
        } catch (e: BiometricKeyInvalidatedException) {
            null
        }
        if (signer == null) {
            start(preferOtp = true)
            return
        }
        uiState = uiState.copy(
            fingerprintRequest = OpenFingerprintRequest(signer, service.signingMessage(response), response.openingId.orEmpty()),
        )
    }

    fun onFingerprintResult(result: FingerprintResult) {
        val request = uiState.fingerprintRequest ?: return
        uiState = uiState.copy(fingerprintRequest = null)
        when (result) {
            FingerprintResult.Cancelled ->
                uiState = uiState.copy(isSubmitting = false, info = "Bạn đã huỷ quét vân tay.", canUseOtp = true)
            is FingerprintResult.Error ->
                uiState = uiState.copy(isSubmitting = false, error = result.message, canUseOtp = true)
            is FingerprintResult.Success -> viewModelScope.launch {
                confirm(request.openingId, signature = BiometricKeys.sign(result.signature, request.message))
            }
        }
    }

    private fun showOtp(response: AccountOpenStartResponse) {
        uiState = uiState.copy(
            isSubmitting = false,
            step = OpenStep.OTP,
            recipient = response.otp?.maskedRecipient.orEmpty(),
            code = "",
            info = null,
        )
        startCountdown(response.otp?.resendAfterSeconds ?: RESEND_SECONDS)
    }

    fun onCodeChange(value: String) {
        if (uiState.isSubmitting) return
        val digits = value.filter { it in '0'..'9' }.take(OTP_LENGTH)
        uiState = uiState.copy(code = digits, error = null)
        if (digits.length == OTP_LENGTH) verifyOtp()
    }

    fun verifyOtp() {
        val id = openingId ?: return
        if (uiState.code.length != OTP_LENGTH || uiState.isSubmitting) return
        uiState = uiState.copy(isSubmitting = true, error = null)
        viewModelScope.launch { confirm(id, otp = uiState.code) }
    }

    /** Gửi lại OTP: mở phiên mới. */
    fun resendOtp() {
        if (uiState.resendCountdown > 0 || uiState.isSubmitting) return
        uiState = uiState.copy(step = OpenStep.FORM)
        start(preferOtp = true)
    }

    fun backToForm() {
        countdownJob?.cancel()
        uiState = uiState.copy(step = OpenStep.FORM, code = "", error = null, isSubmitting = false)
    }

    private suspend fun confirm(id: String, signature: String? = null, otp: String? = null) {
        uiState = uiState.copy(isSubmitting = true)
        uiState = try {
            val account = service.confirm(id, signature, otp)
            countdownJob?.cancel()
            uiState.copy(isSubmitting = false, step = OpenStep.DONE, opened = account, openedFee = uiState.fee)
        } catch (e: ApiException) {
            if (e.code == "OTP_INVALID") {
                uiState.copy(isSubmitting = false, code = "", error = e.displayMessage)
            } else {
                // Phiên không dùng tiếp được: về màn chọn số, khách bấm mở lại
                countdownJob?.cancel()
                uiState.copy(isSubmitting = false, step = OpenStep.FORM, code = "", error = e.displayMessage)
            }
        }
    }

    private fun startCountdown(seconds: Int) {
        countdownJob?.cancel()
        uiState = uiState.copy(resendCountdown = seconds.coerceAtLeast(0))
        countdownJob = viewModelScope.launch {
            while (uiState.resendCountdown > 0) {
                delay(1000)
                uiState = uiState.copy(resendCountdown = uiState.resendCountdown - 1)
            }
        }
    }

    private companion object {
        const val MIN_LENGTH = 6
        const val MAX_LENGTH = 12
        const val MAX_NICKNAME = 50
        const val CHECK_DEBOUNCE_MILLIS = 400L
    }
}
