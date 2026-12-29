package com.example.hydro.ui.vneid

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.hydro.data.ekyc.EkycSession
import com.example.hydro.data.ekyc.VneidSubmitted
import com.example.hydro.data.onboarding.DEFAULT_VNEID_CONSENT_SECONDS
import com.example.hydro.data.onboarding.DEFAULT_VNEID_MESSAGE
import com.example.hydro.data.onboarding.OnboardingRepository
import com.example.hydro.data.onboarding.VneidStatus
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Khoảng cách giữa 2 lần hỏi trạng thái (V4). */
private const val POLL_INTERVAL_MILLIS = 5_000L

/**
 * Màn "Đã gửi yêu cầu tới VNeID": đếm ngược thời hạn đồng ý, hỏi server trạng thái hồ sơ 5 giây một lần tới khi có kết
 * quả (mở xong, chờ hậu kiểm, không thành công). Lỗi mạng khi hỏi thì giữ trạng thái cũ, hỏi tiếp lần sau.
 */
class VneidSentViewModel : ViewModel() {

    val submitted: VneidSubmitted =
        EkycSession.vneidSubmitted ?: VneidSubmitted("", DEFAULT_VNEID_CONSENT_SECONDS, DEFAULT_VNEID_MESSAGE)

    var remainingSeconds by mutableLongStateOf(submitted.expiresInSeconds)
        private set

    var status by mutableStateOf<VneidStatus?>(null)
        private set

    init {
        viewModelScope.launch {
            while (remainingSeconds > 0 && status?.isFinal != true) {
                delay(1_000)
                remainingSeconds -= 1
            }
        }
        viewModelScope.launch {
            while (status?.isFinal != true && EkycSession.transactionId != null) {
                OnboardingRepository.vneidStatus()?.let { status = it }
                if (status?.isFinal == true) break
                delay(POLL_INTERVAL_MILLIS)
            }
        }
    }
}
