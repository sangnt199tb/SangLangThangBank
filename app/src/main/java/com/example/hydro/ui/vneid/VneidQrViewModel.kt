package com.example.hydro.ui.vneid

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.hydro.data.api.ApiException
import com.example.hydro.data.ekyc.VneidCard
import com.example.hydro.data.onboarding.OnboardingRepository
import kotlinx.coroutines.launch

data class VneidQrUiState(
    val isSubmitting: Boolean = false,
    /** Server đã đọc được QR: hiện thẻ để khách kiểm tra, camera dừng quét. */
    val card: VneidCard? = null,
    val errorMessage: String? = null,
) {
    /** Camera chỉ quét khi chưa có kết quả và không đang gửi. */
    val isScanning: Boolean get() = !isSubmitting && card == null
}

/** Màn quét QR trên CCCD (V1). Bắt được QR thì gửi server, server trả số CCCD đã che và họ tên. */
class VneidQrViewModel : ViewModel() {

    var uiState by mutableStateOf(VneidQrUiState())
        private set

    /** Lần gửi gần nhất: camera bắt lại đúng QR đã báo lỗi thì không gửi lại liên tục. */
    private var lastRejected: String? = null

    fun onQrDetected(raw: String) {
        if (!uiState.isScanning) return
        val qrData = fixQrEncoding(raw).trim()
        // QR khác của CCCD (ví dụ mã QR thanh toán): báo ngay, không gửi server
        if (!qrData.contains('|')) {
            if (lastRejected != qrData) {
                lastRejected = qrData
                uiState = uiState.copy(errorMessage = "Đây không phải mã QR trên CCCD. Vui lòng quét mã QR ở mặt trước thẻ.")
            }
            return
        }
        if (qrData == lastRejected) return

        uiState = uiState.copy(isSubmitting = true, errorMessage = null)
        viewModelScope.launch {
            uiState = try {
                val card = OnboardingRepository.scanIdQr(qrData)
                uiState.copy(isSubmitting = false, card = card)
            } catch (e: ApiException) {
                lastRejected = qrData
                uiState.copy(isSubmitting = false, errorMessage = e.displayMessage)
            }
        }
    }

    /** Quét lại (khách thấy không đúng thẻ, hoặc muốn thử lại sau lỗi). */
    fun rescan() {
        lastRejected = null
        uiState = VneidQrUiState()
    }
}

/**
 * QR trên CCCD mã hoá UTF-8 nhưng một số máy đọc ra theo ISO-8859-1 (họ tên thành "NguyÃ¡»…n"). Gặp dấu hiệu đó thì
 * đọc lại các byte theo UTF-8. Họ tên sai dấu làm dữ liệu VNeID không khớp QR.
 */
internal fun fixQrEncoding(raw: String): String {
    val looksMisDecoded = raw.any { it in 'À'..'ÿ' } && raw.none { it.code > 0xFF }
    if (!looksMisDecoded) return raw
    val decoded = String(raw.toByteArray(Charsets.ISO_8859_1), Charsets.UTF_8)
    return if (decoded.contains('�')) raw else decoded
}
