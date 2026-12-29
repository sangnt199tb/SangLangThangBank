package com.example.hydro.ui.components

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.example.hydro.data.api.ApiException
import com.example.hydro.data.api.OrderStart
import com.example.hydro.data.biometric.BiometricKeyInvalidatedException
import com.example.hydro.data.biometric.BiometricKeys
import com.example.hydro.ui.otp.OTP_LENGTH
import com.example.hydro.ui.otp.RESEND_SECONDS
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.security.Signature

/** Challenge chờ quét vân tay. */
class OrderFingerprintRequest(val signature: Signature, val message: ByteArray, val orderId: String)

data class OrderAuthState(
    val isSubmitting: Boolean = false,
    /** Đang ở bước nhập OTP. */
    val isOtpStep: Boolean = false,
    val recipient: String = "",
    val code: String = "",
    val resendCountdown: Int = 0,
    val error: String? = null,
    val info: String? = null,
    /** Vân tay bị huỷ hoặc lỗi: hiện nút "Xác nhận bằng OTP". */
    val canUseOtp: Boolean = false,
    val fingerprintRequest: OrderFingerprintRequest? = null,
)

/**
 * Xác thực một lệnh thẻ / tiết kiệm, giống chuyển tiền: tạo lệnh → BE chọn vân tay (máy đã bật) hoặc OTP email →
 * xác nhận. Không có khoá vân tay hoặc khách huỷ quét thì tạo lại lệnh với `preferOtp`. Lệnh không cần xác thực
 * (`authMethod` NONE, ví dụ chỉ giảm hạn mức thẻ) lấy kết quả ngay từ response tạo lệnh.
 *
 * Màn hình nối [state] với [OrderFingerprintEffect] và [OrderOtpCard]; ViewModel gọi [start].
 */
class OrderAuth<S : OrderStart, R>(
    private val scope: CoroutineScope,
    private val signingMessage: (OrderStart) -> ByteArray,
    private val confirm: suspend (orderId: String, signature: String?, otp: String?) -> R,
    private val signer: () -> Signature? = ::biometricSigner,
    private val sign: (Signature, ByteArray) -> String = BiometricKeys::sign,
) {
    var state by mutableStateOf(OrderAuthState())
        private set

    private var create: (suspend (preferOtp: Boolean) -> S)? = null
    private var immediate: (S) -> R? = { null }
    private var onSuccess: (R) -> Unit = {}
    private var orderId: String? = null
    private var countdownJob: Job? = null

    /**
     * Bắt đầu một lệnh. [create] gọi API tạo lệnh (mỗi lần gọi một Idempotency-Key mới), [immediate] lấy kết quả khi
     * lệnh không cần xác thực, [onSuccess] nhận kết quả xác nhận.
     */
    fun start(create: suspend (preferOtp: Boolean) -> S, immediate: (S) -> R? = { null }, onSuccess: (R) -> Unit) {
        if (state.isSubmitting) return
        this.create = create
        this.immediate = immediate
        this.onSuccess = onSuccess
        run(preferOtp = false)
    }

    /** Khách bấm "Xác nhận bằng OTP" sau khi huỷ quét vân tay. */
    fun useOtp() {
        if (state.isSubmitting) return
        run(preferOtp = true)
    }

    private fun run(preferOtp: Boolean) {
        val create = create ?: return
        countdownJob?.cancel()
        state = OrderAuthState(isSubmitting = true)
        scope.launch {
            try {
                val start = create(preferOtp)
                orderId = start.orderId
                when (start.authMethod) {
                    METHOD_BIOMETRIC -> startFingerprint(start)
                    METHOD_OTP -> showOtp(start)
                    else -> {
                        val result = immediate(start)
                        if (result == null) {
                            state = OrderAuthState(error = SERVER_BUSY)
                        } else {
                            done(result)
                        }
                    }
                }
            } catch (e: ApiException) {
                state = OrderAuthState(error = e.displayMessage)
            }
        }
    }

    /** Máy chưa có khoá vân tay (đã xoá, vân tay đổi): chuyển sang OTP. */
    private fun startFingerprint(start: S) {
        val signature = signer()
        if (signature == null) {
            run(preferOtp = true)
            return
        }
        state = state.copy(
            fingerprintRequest = OrderFingerprintRequest(signature, signingMessage(start), start.orderId.orEmpty()),
        )
    }

    fun onFingerprintResult(result: FingerprintResult) {
        val request = state.fingerprintRequest ?: return
        state = state.copy(fingerprintRequest = null)
        when (result) {
            FingerprintResult.Cancelled ->
                state = state.copy(isSubmitting = false, info = "Bạn đã huỷ quét vân tay.", canUseOtp = true)
            is FingerprintResult.Error ->
                state = state.copy(isSubmitting = false, error = result.message, canUseOtp = true)
            is FingerprintResult.Success -> scope.launch {
                finish(request.orderId, signature = sign(result.signature, request.message), otp = null)
            }
        }
    }

    private fun showOtp(start: S) {
        state = state.copy(
            isSubmitting = false,
            isOtpStep = true,
            recipient = start.otp?.maskedRecipient.orEmpty(),
            code = "",
        )
        startCountdown(start.otp?.resendAfterSeconds ?: RESEND_SECONDS)
    }

    fun onCodeChange(value: String) {
        if (state.isSubmitting) return
        val digits = value.filter { it in '0'..'9' }.take(OTP_LENGTH)
        state = state.copy(code = digits, error = null)
        if (digits.length == OTP_LENGTH) verifyOtp()
    }

    fun verifyOtp() {
        val id = orderId ?: return
        if (state.code.length != OTP_LENGTH || state.isSubmitting) return
        val code = state.code
        state = state.copy(isSubmitting = true, error = null)
        scope.launch { finish(id, signature = null, otp = code) }
    }

    /** Gửi lại OTP: tạo lệnh mới (lệnh cũ tự hết hạn). */
    fun resendOtp() {
        if (state.resendCountdown > 0 || state.isSubmitting) return
        run(preferOtp = true)
    }

    /** Khách thoát bước OTP, lệnh cũ tự hết hạn. */
    fun cancel() {
        countdownJob?.cancel()
        state = OrderAuthState()
    }

    /** Sai OTP còn lượt thì nhập lại; lỗi khác thì lệnh không dùng tiếp được, về form với câu báo lỗi. */
    private suspend fun finish(orderId: String, signature: String?, otp: String?) {
        state = state.copy(isSubmitting = true)
        try {
            done(confirm(orderId, signature, otp))
        } catch (e: ApiException) {
            state = when (e.code) {
                "OTP_INVALID" -> state.copy(isSubmitting = false, code = "", error = e.displayMessage)
                ApiException.SERVER_ERROR -> {
                    countdownJob?.cancel()
                    OrderAuthState(error = e.displayMessage, info = STILL_PROCESSING)
                }
                else -> {
                    countdownJob?.cancel()
                    OrderAuthState(error = e.displayMessage)
                }
            }
        }
    }

    private fun done(result: R) {
        countdownJob?.cancel()
        state = OrderAuthState()
        onSuccess(result)
    }

    private fun startCountdown(seconds: Int) {
        countdownJob?.cancel()
        state = state.copy(resendCountdown = seconds.coerceAtLeast(0))
        countdownJob = scope.launch {
            while (state.resendCountdown > 0) {
                delay(1000)
                state = state.copy(resendCountdown = state.resendCountdown - 1)
            }
        }
    }

    companion object {
        const val METHOD_BIOMETRIC = "BIOMETRIC"
        const val METHOD_OTP = "OTP"
        const val SERVER_BUSY = "Hệ thống đang bận, vui lòng thử lại sau."
        const val STILL_PROCESSING = "Lệnh có thể vẫn đang được xử lý. Vui lòng kiểm tra lại sau ít phút."
    }
}

/** Khoá ký vân tay của máy; chưa bật hoặc khoá hỏng thì null (dùng OTP). */
private fun biometricSigner(): Signature? = try {
    BiometricKeys.signer()
} catch (e: BiometricKeyInvalidatedException) {
    null
}
