package com.example.hydro.ui.nfc

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.hydro.data.ekyc.CccdChipReader
import com.example.hydro.data.ekyc.ChipAccessKey
import com.example.hydro.data.ekyc.ChipReadException
import com.example.hydro.data.ekyc.ChipReadStep
import com.example.hydro.data.ekyc.EkycSession
import com.example.hydro.data.ekyc.XVerifyChipReader
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Các bước của màn quét chip. */
enum class NfcPhase {
    /** Chưa quét: hiện ô nhập thông tin mở chip, hướng dẫn và nút "Bắt đầu quét". */
    IDLE,

    /** Đang chờ khách áp thẻ vào lưng điện thoại. */
    WAITING,

    /** Đã nhận thẻ, đang đọc dữ liệu (có phần trăm). */
    READING,
    SUCCESS,
    ERROR,
}

data class NfcScanUiState(
    /** Thông tin mở chip, ngày giữ dạng 8 chữ số "ddMMyyyy". */
    val idNumber: String = "",
    val dateOfBirth: String = "",
    val expiryDate: String = "",
    val idNumberError: String? = null,
    val dateOfBirthError: String? = null,
    val expiryDateError: String? = null,
    val phase: NfcPhase = NfcPhase.IDLE,
    val progress: Int = 0,
    val step: ChipReadStep = ChipReadStep.CONNECTING,
    val error: String? = null,
    /** Đọc xong, chuyển sang màn tiếp theo. */
    val isCompleted: Boolean = false,
) {
    val isScanning: Boolean get() = phase == NfcPhase.WAITING || phase == NfcPhase.READING
}

/**
 * ViewModel màn quét chip CCCD. Việc đọc chip giao cho [reader] (SDK xVerify).
 * Muốn thử luồng khi không có thẻ thì đổi [reader] sang `MockCccdChipReader()`.
 */
class NfcScanViewModel(application: Application) : AndroidViewModel(application) {

    private val reader: CccdChipReader = XVerifyChipReader(application)

    var uiState by mutableStateOf(
        EkycSession.chipKey.let { key ->
            NfcScanUiState(
                idNumber = key?.idNumber.orEmpty(),
                dateOfBirth = key?.dateOfBirth.orEmpty(),
                expiryDate = key?.expiryDate.orEmpty(),
            )
        },
    )
        private set

    private var scanJob: Job? = null

    fun onIdNumberChange(value: String) {
        if (uiState.isScanning) return
        uiState = uiState.copy(
            idNumber = ChipKeyValidator.digitsOnly(value, ChipKeyValidator.ID_NUMBER_LENGTH),
            idNumberError = null,
        )
    }

    fun onDateOfBirthChange(value: String) {
        if (uiState.isScanning) return
        uiState = uiState.copy(
            dateOfBirth = ChipKeyValidator.digitsOnly(value, ChipKeyValidator.DATE_LENGTH),
            dateOfBirthError = null,
        )
    }

    fun onExpiryDateChange(value: String) {
        if (uiState.isScanning) return
        uiState = uiState.copy(
            expiryDate = ChipKeyValidator.digitsOnly(value, ChipKeyValidator.DATE_LENGTH),
            expiryDateError = null,
        )
    }

    fun startScan() {
        val state = uiState
        if (state.isScanning) return

        val idNumberError = ChipKeyValidator.validateIdNumber(state.idNumber)
        val dateOfBirthError = ChipKeyValidator.validateDate(state.dateOfBirth, "Ngày sinh")
        val expiryDateError = ChipKeyValidator.validateDate(state.expiryDate, "Ngày hết hạn")
        if (listOf(idNumberError, dateOfBirthError, expiryDateError).any { it != null }) {
            uiState = state.copy(
                idNumberError = idNumberError,
                dateOfBirthError = dateOfBirthError,
                expiryDateError = expiryDateError,
            )
            return
        }

        val key = ChipAccessKey(state.idNumber, state.dateOfBirth, state.expiryDate)
        EkycSession.chipKey = key
        uiState = state.copy(phase = NfcPhase.WAITING, progress = 0, step = ChipReadStep.CONNECTING, error = null)
        scanJob = viewModelScope.launch {
            try {
                val info = reader.read(
                    key = key,
                    onCardDetected = { uiState = uiState.copy(phase = NfcPhase.READING) },
                    onProgress = { percent, step -> uiState = uiState.copy(progress = percent, step = step) },
                )
                EkycSession.citizenInfo = info
                uiState = uiState.copy(phase = NfcPhase.SUCCESS, progress = 100)
                delay(800) // cho khách kịp thấy dấu tích thành công
                uiState = uiState.copy(isCompleted = true)
            } catch (e: ChipReadException) {
                uiState = uiState.copy(phase = NfcPhase.ERROR, error = e.message)
            } catch (e: CancellationException) {
                throw e // bị huỷ (bấm "Huỷ" hoặc rời màn): để coroutine dừng bình thường
            } catch (e: Exception) {
                uiState = uiState.copy(
                    phase = NfcPhase.ERROR,
                    error = "Không đọc được chip. Vui lòng giữ yên thẻ và thử lại.",
                )
            }
        }
    }

    fun cancelScan() {
        scanJob?.cancel()
        uiState = uiState.copy(phase = NfcPhase.IDLE, progress = 0, error = null)
    }

    /** Ở bước thành công, khách quay lại màn này rồi bấm "Tiếp tục". */
    fun continueNext() {
        if (uiState.phase == NfcPhase.SUCCESS) uiState = uiState.copy(isCompleted = true)
    }

    /** Gọi sau khi đã chuyển màn, để khi quay lại không tự chuyển đi lần nữa. */
    fun onCompletedHandled() {
        uiState = uiState.copy(isCompleted = false)
    }
}
