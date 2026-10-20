package com.example.hydro.data.api

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Lỗi BE (có mã lỗi `HYD-...`) đang chờ hiện popup. `AppNavHost` theo dõi [pending]:
 * có lỗi thì hiện popup, khách bấm "Tôi đã hiểu" thì [dismiss] và về màn đăng nhập.
 * Lỗi mạng (không tới được server) không có mã lỗi nên vẫn hiện ngay trên màn như cũ.
 */
object BackendErrors {
    private val state = MutableStateFlow<ApiException?>(null)

    val pending: StateFlow<ApiException?> = state

    /** Ghi nhận lỗi để hiện popup. Đang có popup thì giữ lỗi đầu tiên, bỏ các lỗi đến sau. */
    fun report(error: ApiException) {
        if (error.errorCode.isNullOrEmpty()) return
        state.compareAndSet(null, error)
    }

    fun dismiss() {
        state.value = null
    }
}
