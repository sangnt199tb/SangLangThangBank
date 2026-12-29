package com.example.hydro.ui.transfer

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.hydro.data.account.BankAccount
import com.example.hydro.data.account.RemoteAccountService
import com.example.hydro.data.api.ApiException
import com.example.hydro.data.api.RecipientResponse
import com.example.hydro.data.api.TransferCreateRequest
import com.example.hydro.data.api.TransferLimits
import com.example.hydro.data.api.TransferReceipt
import com.example.hydro.data.api.TransferStartResponse
import com.example.hydro.data.biometric.BiometricKeyInvalidatedException
import com.example.hydro.data.biometric.BiometricKeys
import com.example.hydro.data.transfer.TransferAppService
import com.example.hydro.ui.components.FingerprintResult
import com.example.hydro.ui.otp.OTP_LENGTH
import com.example.hydro.ui.otp.RESEND_SECONDS
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.security.Signature

enum class TransferStep { FORM, OTP, FACE, RESULT }

/** Tham số đường dẫn khi mở từ màn quét QR (docs/design/lich-su-va-qr.md mục 3). */
const val TRANSFER_ACCOUNT_ARG = "account"
const val TRANSFER_AMOUNT_ARG = "amount"
const val TRANSFER_NOTE_ARG = "note"

/** Challenge chờ quét vân tay. */
class TransferFingerprintRequest(val signature: Signature, val message: ByteArray, val transferId: String)

data class TransferUiState(
    val step: TransferStep = TransferStep.FORM,
    val accounts: List<BankAccount> = emptyList(),
    val debitAccount: String? = null,
    /** Số tài khoản hoặc số điện thoại người nhận. */
    val recipientInput: String = "",
    val recipient: RecipientResponse? = null,
    val isLookingUp: Boolean = false,
    val recipientError: String? = null,
    /** Chỉ chữ số. */
    val amount: String = "",
    val description: String = "",
    val isSubmitting: Boolean = false,
    val error: String? = null,
    val info: String? = null,
    val canUseOtp: Boolean = false,
    val start: TransferStartResponse? = null,
    // OTP
    val code: String = "",
    val resendCountdown: Int = 0,
    // Khuôn mặt
    val isCameraOpen: Boolean = false,
    val pendingPhoto: ImageBitmap? = null,
    val cameraError: String? = null,
    val fingerprintRequest: TransferFingerprintRequest? = null,
    val receipt: TransferReceipt? = null,
    /** Hạn mức (T5); null: chưa tải được, không hiện dòng hạn mức. */
    val limits: TransferLimits? = null,
    /** Số tiền lấy từ mã QR của người nhận: khách không sửa được. */
    val amountLocked: Boolean = false,
) {
    /** Còn được chuyển tới khách khác trong tháng; null: không giới hạn tháng hoặc chưa biết. */
    val monthlyRemaining: Long? get() = limits?.takeIf { it.monthlyLimit != null }?.monthlyRemaining

    val amountValue: Long get() = amount.toLongOrNull() ?: 0
    val sourceBalance: Long? get() = accounts.firstOrNull { it.number == debitAccount }?.balance
    val canSubmit: Boolean
        get() = !isSubmitting && recipient != null && debitAccount != null && amountValue >= MIN_AMOUNT

    companion object {
        const val MIN_AMOUNT = 10_000L
    }
}

/**
 * Chuyển tiền nội bộ: chọn tài khoản nguồn, tra người nhận (số tài khoản / số điện thoại), số tiền, nội dung → tạo lệnh
 * → xác thực theo số tiền (vân tay, OTP, hoặc khuôn mặt với giao dịch lớn) → biên lai. Hai bên nhận push biến động số dư.
 */
class TransferViewModel(savedStateHandle: SavedStateHandle) : ViewModel() {

    private val service = TransferAppService()
    private val accountService = RemoteAccountService()
    private var countdownJob: Job? = null

    var uiState by mutableStateOf(TransferUiState())
        private set

    init {
        // Mở từ màn quét QR: điền sẵn người nhận (tra tên ngay), số tiền (khoá), nội dung
        val qrAccount = savedStateHandle.get<String>(TRANSFER_ACCOUNT_ARG)?.takeIf { it.isNotBlank() }
        if (qrAccount != null) {
            val qrAmount = savedStateHandle.get<String>(TRANSFER_AMOUNT_ARG)?.toLongOrNull()?.takeIf { it > 0 }
            uiState = uiState.copy(
                recipientInput = qrAccount,
                amount = qrAmount?.toString().orEmpty(),
                amountLocked = qrAmount != null,
                description = savedStateHandle.get<String>(TRANSFER_NOTE_ARG).orEmpty().take(100),
            )
            lookupRecipient()
        }
        viewModelScope.launch {
            try {
                val accounts = accountService.loadHome().accounts
                uiState = uiState.copy(accounts = accounts, debitAccount = accounts.firstOrNull()?.number)
            } catch (e: ApiException) {
                uiState = uiState.copy(error = e.displayMessage)
            }
        }
        loadLimits()
    }

    private fun loadLimits() {
        viewModelScope.launch { uiState = uiState.copy(limits = service.limits()) }
    }

    // ---------- Nhập thông tin ----------

    fun onDebitAccountChange(number: String) {
        uiState = uiState.copy(debitAccount = number, error = null)
    }

    fun onRecipientInputChange(value: String) {
        uiState = uiState.copy(recipientInput = value.filter { it.isDigit() }.take(20), recipient = null,
            recipientError = null)
    }

    fun lookupRecipient() {
        val input = uiState.recipientInput
        if (input.length < 6 || uiState.isLookingUp) return
        uiState = uiState.copy(isLookingUp = true, recipientError = null)
        viewModelScope.launch {
            uiState = try {
                uiState.copy(isLookingUp = false, recipient = service.lookup(input))
            } catch (e: ApiException) {
                uiState.copy(isLookingUp = false, recipientError = e.displayMessage)
            }
        }
    }

    /** Chọn nhanh một tài khoản khác của chính mình làm tài khoản nhận. */
    fun pickOwnAccount(number: String) {
        uiState = uiState.copy(recipientInput = number, recipient = null, recipientError = null)
        lookupRecipient()
    }

    fun onAmountChange(value: String) {
        if (uiState.amountLocked) return
        uiState = uiState.copy(amount = value.filter { it.isDigit() }.trimStart('0').take(12), error = null)
    }

    fun onDescriptionChange(value: String) {
        uiState = uiState.copy(description = value.take(100))
    }

    // ---------- Tạo lệnh, xác thực ----------

    fun submit() {
        if (!uiState.canSubmit) return
        create(preferOtp = false)
    }

    /** Vân tay bị huỷ hoặc lỗi: tạo lệnh mới, xác nhận bằng OTP. */
    fun useOtp() {
        create(preferOtp = true)
    }

    private fun create(preferOtp: Boolean) {
        val state = uiState
        val recipient = state.recipient ?: return
        uiState = state.copy(isSubmitting = true, error = null, info = null, canUseOtp = false)
        viewModelScope.launch {
            try {
                val start = service.create(
                    TransferCreateRequest(
                        debitAccount = state.debitAccount.orEmpty(),
                        creditAccount = recipient.accountNumber.orEmpty(),
                        amount = state.amountValue,
                        description = state.description.trim().ifEmpty { null },
                        preferOtp = preferOtp,
                    ),
                )
                uiState = uiState.copy(start = start)
                when (start.authMethod) {
                    TransferAppService.AUTH_BIOMETRIC -> startFingerprint(start)
                    TransferAppService.AUTH_FACE -> uiState = uiState.copy(isSubmitting = false, step = TransferStep.FACE)
                    else -> {
                        uiState = uiState.copy(isSubmitting = false, step = TransferStep.OTP, code = "")
                        startCountdown(start.otp?.resendAfterSeconds ?: RESEND_SECONDS)
                    }
                }
            } catch (e: ApiException) {
                uiState = uiState.copy(isSubmitting = false, error = e.displayMessage)
            }
        }
    }

    /** Máy chưa có khoá vân tay (đã xoá, vân tay đổi): chuyển sang OTP. */
    private fun startFingerprint(start: TransferStartResponse) {
        val signer = try {
            BiometricKeys.signer()
        } catch (e: BiometricKeyInvalidatedException) {
            null
        }
        if (signer == null) {
            useOtp()
            return
        }
        uiState = uiState.copy(
            fingerprintRequest = TransferFingerprintRequest(signer, service.signingMessage(start), start.transferId.orEmpty()),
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
                finish { service.confirm(request.transferId, signature = BiometricKeys.sign(result.signature, request.message)) }
            }
        }
    }

    fun onCodeChange(value: String) {
        if (uiState.isSubmitting) return
        val digits = value.filter { it in '0'..'9' }.take(OTP_LENGTH)
        uiState = uiState.copy(code = digits, error = null)
        if (digits.length == OTP_LENGTH) verifyOtp()
    }

    fun verifyOtp() {
        val transferId = uiState.start?.transferId ?: return
        if (uiState.code.length != OTP_LENGTH || uiState.isSubmitting) return
        val code = uiState.code
        uiState = uiState.copy(isSubmitting = true, error = null)
        viewModelScope.launch { finish { service.confirm(transferId, otp = code) } }
    }

    /** Gửi lại OTP: tạo lệnh mới (lệnh cũ tự hết hạn). */
    fun resendOtp() {
        if (uiState.resendCountdown > 0 || uiState.isSubmitting) return
        uiState = uiState.copy(step = TransferStep.FORM)
        create(preferOtp = true)
    }

    fun openCamera() {
        uiState = uiState.copy(isCameraOpen = true, pendingPhoto = null, cameraError = null, error = null)
    }

    fun closeCamera() {
        uiState = uiState.copy(isCameraOpen = false, pendingPhoto = null, cameraError = null)
    }

    fun onPhotoTaken(photo: ImageBitmap) {
        uiState = uiState.copy(pendingPhoto = photo, cameraError = null)
    }

    fun onCaptureError(message: String) {
        uiState = uiState.copy(cameraError = message)
    }

    fun retake() {
        uiState = uiState.copy(pendingPhoto = null, cameraError = null)
    }

    /** Khách bấm "Dùng ảnh này". */
    fun confirmFace() {
        val photo = uiState.pendingPhoto ?: return
        val transferId = uiState.start?.transferId ?: return
        uiState = uiState.copy(isCameraOpen = false, isSubmitting = true, error = null)
        viewModelScope.launch { finish { service.confirmFace(transferId, photo) } }
    }

    /** Gọi T3 / T3b. Lỗi khách sửa được thì ở lại bước hiện tại; lệnh không dùng tiếp được thì về màn nhập. */
    private suspend fun finish(call: suspend () -> TransferReceipt) {
        uiState = uiState.copy(isSubmitting = true)
        uiState = try {
            val receipt = call()
            countdownJob?.cancel()
            uiState.copy(isSubmitting = false, step = TransferStep.RESULT, receipt = receipt, pendingPhoto = null)
        } catch (e: ApiException) {
            when (e.code) {
                "OTP_INVALID" -> uiState.copy(isSubmitting = false, code = "", error = e.displayMessage)
                "FACE_NOT_MATCHED", "FACE_NOT_FOUND", "IMAGE_INVALID" ->
                    uiState.copy(isSubmitting = false, pendingPhoto = null, error = e.displayMessage)
                else -> {
                    countdownJob?.cancel()
                    uiState.copy(isSubmitting = false, step = TransferStep.FORM, code = "", pendingPhoto = null,
                        error = e.displayMessage)
                }
            }
        }
    }

    fun backToForm() {
        countdownJob?.cancel()
        uiState = uiState.copy(step = TransferStep.FORM, code = "", isSubmitting = false, error = null)
    }

    /** Biên lai xong, chuyển tiếp lần nữa: giữ tài khoản nguồn, xoá phần còn lại. */
    fun newTransfer() {
        val state = uiState
        uiState = TransferUiState(accounts = state.accounts, debitAccount = state.debitAccount)
        loadLimits()
        viewModelScope.launch {
            try {
                val accounts = accountService.loadHome().accounts
                uiState = uiState.copy(accounts = accounts)
            } catch (e: ApiException) {
                // giữ danh sách cũ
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
}
