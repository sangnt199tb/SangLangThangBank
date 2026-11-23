package com.example.hydro.ui.nfc

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.hydro.data.api.ApiException
import com.example.hydro.data.ekyc.CccdChipReader
import com.example.hydro.data.ekyc.ChipAccessKey
import com.example.hydro.data.ekyc.ChipReadException
import com.example.hydro.data.ekyc.ChipReadStep
import com.example.hydro.data.ekyc.EkycSession
import com.example.hydro.data.ekyc.XVerifyChipReader
import com.example.hydro.data.onboarding.OnboardingRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Lỗi cho biết thông tin chip không khớp ảnh CCCD đã chụp: khách phải chụp lại CCCD. */
private val RETAKE_ID_CARD_CODES = setOf("ID_NUMBER_INCONSISTENT", "CHIP_OCR_MISMATCH")

/** Các bước của màn quét chip. */
enum class NfcPhase {
    /** Chưa quét: hiện hướng dẫn và nút "Bắt đầu quét". */
    IDLE,

    /** Đang chờ khách áp thẻ vào lưng điện thoại. */
    WAITING,

    /** Đã nhận thẻ, đang đọc dữ liệu (có phần trăm). */
    READING,
    SUCCESS,
    ERROR,
}

data class NfcScanUiState(
    val phase: NfcPhase = NfcPhase.IDLE,
    val progress: Int = 0,
    val step: ChipReadStep = ChipReadStep.CONNECTING,
    val error: String? = null,
    /** Thông tin chip không khớp ảnh CCCD, hoặc thiếu thông tin mở chip: hiện nút "Chụp lại CCCD" kèm lỗi. */
    val needsIdRetake: Boolean = false,
    /** Đọc xong, chuyển sang màn tiếp theo. */
    val isCompleted: Boolean = false,
) {
    val isScanning: Boolean get() = phase == NfcPhase.WAITING || phase == NfcPhase.READING
}

/** Thông tin mở chip (số CCCD, ngày sinh, ngày hết hạn) lấy từ OCR thiếu hoặc sai: khách phải chụp lại CCCD. */
internal const val CHIP_KEY_MISSING_MESSAGE =
    "Chưa đọc được đủ thông tin trên ảnh CCCD để mở chip. Vui lòng chụp lại CCCD."

/** Số CCCD 12 số, ngày sinh và ngày hết hạn hợp lệ: đủ để mở chip. */
internal fun ChipAccessKey?.isUsable(): Boolean = this != null &&
    ChipKeyValidator.validateIdNumber(idNumber) == null &&
    ChipKeyValidator.isValidDate(dateOfBirth) &&
    ChipKeyValidator.isValidDate(expiryDate)

/**
 * ViewModel màn quét chip CCCD. Việc đọc chip giao cho [reader] (SDK xVerify).
 * Thông tin mở chip lấy từ kết quả OCR ([EkycSession.chipKey]), không hiện cho khách xem hay sửa: dữ liệu chip phải
 * khớp đúng thẻ đã chụp. Muốn thử luồng khi không có thẻ thì đổi [reader] sang `MockCccdChipReader()`.
 */
class NfcScanViewModel(application: Application) : AndroidViewModel(application) {

    private val reader: CccdChipReader = XVerifyChipReader(application)

    var uiState by mutableStateOf(
        if (EkycSession.chipKey.isUsable()) NfcScanUiState()
        else NfcScanUiState(phase = NfcPhase.ERROR, error = CHIP_KEY_MISSING_MESSAGE, needsIdRetake = true),
    )
        private set

    private var scanJob: Job? = null

    fun startScan() {
        val state = uiState
        if (state.isScanning) return

        val key = EkycSession.chipKey
        if (key == null || !key.isUsable()) {
            uiState = state.copy(phase = NfcPhase.ERROR, error = CHIP_KEY_MISSING_MESSAGE, needsIdRetake = true)
            return
        }

        uiState = state.copy(
            phase = NfcPhase.WAITING,
            progress = 0,
            step = ChipReadStep.CONNECTING,
            error = null,
            needsIdRetake = false,
        )
        scanJob = viewModelScope.launch {
            try {
                val result = reader.read(
                    key = key,
                    onCardDetected = { uiState = uiState.copy(phase = NfcPhase.READING) },
                    onProgress = { percent, step -> uiState = uiState.copy(progress = percent, step = step) },
                )
                // Server xác minh dữ liệu chip, so với OCR, rồi trả thông tin để hiển thị
                EkycSession.citizenInfo = OnboardingRepository.saveChip(result)
                uiState = uiState.copy(phase = NfcPhase.SUCCESS, progress = 100)
                delay(800) // cho khách kịp thấy dấu tích thành công
                uiState = uiState.copy(isCompleted = true)
            } catch (e: ChipReadException) {
                uiState = uiState.copy(phase = NfcPhase.ERROR, error = e.message)
            } catch (e: ApiException) {
                uiState = uiState.copy(
                    phase = NfcPhase.ERROR,
                    error = e.displayMessage,
                    needsIdRetake = e.code in RETAKE_ID_CARD_CODES,
                )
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
