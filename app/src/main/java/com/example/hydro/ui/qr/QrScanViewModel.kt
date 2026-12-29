package com.example.hydro.ui.qr

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import com.example.hydro.data.qr.VietQr
import com.example.hydro.data.qr.VietQrData

data class QrScanUiState(
    val isScanning: Boolean = true,
    val isReadingImage: Boolean = false,
    val error: String? = null,
    /** Đọc được QR HUST Bank: màn hình chuyển sang chuyển tiền rồi gọi [QrScanViewModel.onNavigated]. */
    val target: VietQrData? = null,
)

/** Quét QR chuyển tiền (docs/design/lich-su-va-qr.md mục 3). Chỉ nhận VietQR của HUST Bank. */
class QrScanViewModel : ViewModel() {

    var uiState by mutableStateOf(QrScanUiState())
        private set

    /** Camera hoặc ảnh trong thư viện đọc được một mã. */
    fun onQrDetected(raw: String) {
        if (!uiState.isScanning && !uiState.isReadingImage) return
        uiState = when (val result = classify(raw)) {
            is ScanResult.Ok -> uiState.copy(isScanning = false, isReadingImage = false, error = null, target = result.data)
            is ScanResult.Rejected -> uiState.copy(isScanning = false, isReadingImage = false, error = result.message)
        }
    }

    fun onImagePicking() {
        uiState = uiState.copy(isScanning = false, isReadingImage = true, error = null)
    }

    /** Ảnh không có mã QR hoặc không đọc được ảnh. */
    fun onImageWithoutQr() {
        uiState = uiState.copy(isReadingImage = false, error = "Không tìm thấy mã QR trong ảnh.")
    }

    fun onImagePickCancelled() {
        uiState = uiState.copy(isScanning = true, isReadingImage = false)
    }

    fun rescan() {
        uiState = QrScanUiState()
    }

    fun onNavigated() {
        uiState = QrScanUiState(isScanning = false)
    }

    companion object {
        sealed interface ScanResult {
            data class Ok(val data: VietQrData) : ScanResult
            data class Rejected(val message: String) : ScanResult
        }

        /** Tách khỏi ViewModel để test. */
        fun classify(raw: String): ScanResult {
            val data = VietQr.parse(raw) ?: return ScanResult.Rejected("Mã QR không hợp lệ.")
            if (data.bin != VietQr.HUST_BANK_BIN) {
                return ScanResult.Rejected("HUST Bank hiện chỉ hỗ trợ chuyển tiền trong hệ thống.")
            }
            return ScanResult.Ok(data)
        }
    }
}
