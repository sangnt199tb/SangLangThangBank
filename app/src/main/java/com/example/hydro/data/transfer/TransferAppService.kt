package com.example.hydro.data.transfer

import android.graphics.Bitmap
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import com.example.hydro.data.api.ApiClient
import com.example.hydro.data.api.ApiException
import com.example.hydro.data.api.RecipientLookupRequest
import com.example.hydro.data.api.RecipientResponse
import com.example.hydro.data.api.TransferApi
import com.example.hydro.data.api.TransferConfirmRequest
import com.example.hydro.data.api.TransferCreateRequest
import com.example.hydro.data.api.TransferLimits
import com.example.hydro.data.api.TransferReceipt
import com.example.hydro.data.api.TransferStartResponse
import com.example.hydro.data.api.apiCall
import com.example.hydro.data.biometric.biometricMessage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.ByteArrayOutputStream
import java.util.UUID

/**
 * Gọi API chuyển tiền T1 – T4 (đặc tả BE: docs/design/chuyen-tien-noi-bo.md). Ký vân tay, chụp mặt làm ở màn hình,
 * ở đây chỉ dựng nội dung ký, nén ảnh, gọi API. Lỗi thì ném [ApiException]; lỗi trong [INLINE_CODES] hiện trên màn.
 */
class TransferAppService(
    private val api: TransferApi = ApiClient.transfers,
    private val deviceId: () -> String = { ApiClient.deviceId },
) {

    /** T1: [input] toàn chữ số dài 10 số, bắt đầu bằng 0 thì coi là số điện thoại, còn lại là số tài khoản. */
    suspend fun lookup(input: String): RecipientResponse {
        val value = input.filter { it.isDigit() }
        val request = if (isPhone(value)) RecipientLookupRequest(phoneNumber = value)
        else RecipientLookupRequest(accountNumber = value)
        return apiCall(INLINE_CODES) { api.lookup(request) }
    }

    /** T2. Mỗi lần bấm "Chuyển tiền" một Idempotency-Key mới. */
    suspend fun create(request: TransferCreateRequest, idempotencyKey: String = UUID.randomUUID().toString()) =
        apiCall(INLINE_CODES) { api.create(idempotencyKey, request) }

    /** Nội dung ký vân tay, trùng với BE: `HUSTBANK|TRANSFER|challengeId|challenge|deviceId|payloadHash`. */
    fun signingMessage(start: TransferStartResponse): ByteArray = biometricMessage(
        purpose = PURPOSE,
        challengeId = start.challengeId.orEmpty(),
        challenge = start.challenge.orEmpty(),
        deviceId = deviceId(),
        payloadHash = start.payloadHash.orEmpty(),
    )

    /** T5. Lỗi (kể cả BE trả mã lỗi) thì null, không hiện popup: dòng hạn mức chỉ là thông tin phụ. */
    suspend fun limits(): TransferLimits? = try {
        api.limits()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        null
    }

    suspend fun confirm(transferId: String, signature: String? = null, otp: String? = null): TransferReceipt =
        apiCall(INLINE_CODES) { api.confirm(transferId, TransferConfirmRequest(signature, otp)) }
            .also { BalanceUpdates.notifyChanged() }

    suspend fun confirmFace(transferId: String, selfie: ImageBitmap): TransferReceipt {
        val jpeg = selfie.toJpeg()
        val part = MultipartBody.Part.createFormData("selfie", "selfie.jpg", jpeg.toRequestBody("image/jpeg".toMediaType()))
        return apiCall(INLINE_CODES) { api.confirmFace(transferId, part) }.also { BalanceUpdates.notifyChanged() }
    }

    private suspend fun ImageBitmap.toJpeg(): ByteArray = withContext(Dispatchers.Default) {
        val source = asAndroidBitmap()
        val scaled = if (source.width > FACE_MAX_WIDTH) {
            Bitmap.createScaledBitmap(source, FACE_MAX_WIDTH, source.height * FACE_MAX_WIDTH / source.width, true)
        } else {
            source
        }
        ByteArrayOutputStream().use { out ->
            scaled.compress(Bitmap.CompressFormat.JPEG, 90, out)
            out.toByteArray()
        }
    }

    companion object {
        const val PURPOSE = "TRANSFER"
        const val AUTH_BIOMETRIC = "BIOMETRIC"
        const val AUTH_OTP = "OTP"
        const val AUTH_FACE = "FACE"
        private const val FACE_MAX_WIDTH = 720

        /** Khách sửa được ngay trên màn: nhập lại, chụp lại, đổi số tiền. Không popup, không đăng xuất. */
        val INLINE_CODES = setOf(
            "RECIPIENT_NOT_FOUND", "AMOUNT_INVALID", "DAILY_LIMIT_EXCEEDED", "INSUFFICIENT_BALANCE", "ACCOUNT_INVALID",
            "SAME_ACCOUNT", "FACE_REFERENCE_NOT_FOUND", "TRANSFER_INVALID", "BIOMETRIC_INVALID", "OTP_INVALID",
            "OTP_EXPIRED", "OTP_LOCKED", "OTP_RESEND_TOO_SOON", "OTP_RESEND_LIMIT", "IMAGE_INVALID", "FACE_NOT_FOUND",
            "FACE_NOT_MATCHED", "FACE_LOCKED", "VALIDATION_ERROR", "MONTHLY_LIMIT_EXCEEDED",
        )

        /** Số điện thoại Việt Nam: 10 số, bắt đầu bằng 0. */
        fun isPhone(value: String): Boolean = value.length == 10 && value.startsWith("0")
    }
}

/**
 * Số dư vừa đổi (chuyển tiền xong, hoặc nhận push biến động số dư khi app đang mở): màn chính nghe để tải lại.
 */
object BalanceUpdates {
    private val events = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val changes: SharedFlow<Unit> = events

    fun notifyChanged() {
        events.tryEmit(Unit)
    }
}
