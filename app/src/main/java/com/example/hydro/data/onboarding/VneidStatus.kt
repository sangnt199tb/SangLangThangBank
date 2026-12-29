package com.example.hydro.data.onboarding

/** Trạng thái hồ sơ mở tài khoản qua VNeID (API V4). [message] là câu tiếng Việt server gửi. */
data class VneidStatus(val state: String, val message: String?) {

    /** Đã có kết quả: không cần hỏi tiếp. */
    val isFinal: Boolean get() = state in FINAL_STATES

    val isFailure: Boolean get() = state == FAILED || state == REJECTED

    companion object {
        const val WAITING_CONSENT = "WAITING_CONSENT"
        const val PROCESSING = "PROCESSING"
        const val REGISTERED = "REGISTERED"
        const val PENDING_REVIEW = "PENDING_REVIEW"
        const val FAILED = "FAILED"
        const val REJECTED = "REJECTED"

        private val FINAL_STATES = setOf(REGISTERED, PENDING_REVIEW, FAILED, REJECTED)
    }
}
