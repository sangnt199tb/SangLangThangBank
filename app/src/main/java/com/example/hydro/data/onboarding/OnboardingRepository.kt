package com.example.hydro.data.onboarding

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.example.hydro.data.api.ApiClient
import com.example.hydro.data.api.ApiException
import com.example.hydro.data.api.CheckRequest
import com.example.hydro.data.api.CitizenRequest
import com.example.hydro.data.api.ConfirmRequest
import com.example.hydro.data.api.IdCardOcr
import com.example.hydro.data.api.OtpInfo
import com.example.hydro.data.api.OtpVerifyRequest
import com.example.hydro.data.api.RegisterRequest
import com.example.hydro.data.api.RegisterResponse
import com.example.hydro.data.api.TransactionRequest
import com.example.hydro.data.api.apiCall
import com.example.hydro.data.ekyc.CitizenInfo
import com.example.hydro.data.ekyc.EkycSession
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.ByteArrayOutputStream

/** Chiều rộng tối đa của ảnh gửi lên (BE giới hạn mỗi ảnh tối đa 5MB). */
private const val ID_CARD_MAX_WIDTH = 1600
private const val FACE_MAX_WIDTH = 720
private const val JPEG_QUALITY = 90

/** Captcha đã giải mã thành ảnh. */
class Captcha(val id: String, val image: ImageBitmap)

/**
 * Gọi 9 API mở tài khoản. Các màn chỉ gọi qua đây, không gọi [ApiClient] trực tiếp.
 * Mã giao dịch giữ ở [EkycSession.transactionId]. Lỗi gì cũng ném [ApiException]; riêng lỗi
 * giao dịch không dùng được nữa ([TRANSACTION_ENDED_CODES]) thì còn báo app về màn nhập thông tin.
 */
object OnboardingRepository {

    private val api get() = ApiClient.onboarding

    /** API 1. */
    suspend fun getCaptcha(): Captcha = call {
        val response = api.captcha()
        Captcha(response.captchaId, decodeBase64Image(response.imageBase64))
    }

    /** API 2. Thành công thì bắt đầu giao dịch mới (bỏ dữ liệu của giao dịch cũ, nếu có). */
    suspend fun check(email: String, phone: String, misCode: String?, captchaId: String, captchaAnswer: String) {
        val response = call {
            api.check(CheckRequest(email, phone, misCode, captchaId, captchaAnswer, TERMS_VERSION))
        }
        EkycSession.startTransaction(response.transactionId)
    }

    /** API 3. Gửi (hoặc gửi lại) mã OTP. */
    suspend fun sendOtp(): OtpInfo = call {
        val otp = api.sendOtp(TransactionRequest(transactionId())).otp ?: throw serverError()
        EkycSession.otp = otp
        otp
    }

    /**
     * API 4. Theo đặc tả: nhập sai còn lượt (`OTP_INVALID`) hoặc mã hết hạn (`OTP_EXPIRED`) thì màn OTP
     * tự hiện lỗi để khách nhập lại hoặc gửi lại mã. Sai quá số lần (`OTP_LOCKED`) và lỗi khác thì hiện popup.
     */
    suspend fun verifyOtp(code: String) {
        call(inlineCodes = OTP_RETRYABLE_CODES) { api.verifyOtp(OtpVerifyRequest(transactionId(), code)) }
    }

    /** API 5. Chụp lại CCCD thì phải làm lại quét chip và chụp khuôn mặt, nên bỏ dữ liệu cũ của các bước đó. */
    suspend fun uploadIdCard(front: ImageBitmap, back: ImageBitmap) {
        val frontJpeg = front.toJpeg(ID_CARD_MAX_WIDTH)
        val backJpeg = back.toJpeg(ID_CARD_MAX_WIDTH)
        call {
            api.uploadIdCard(
                transactionId = textPart(transactionId()),
                front = jpegPart("front", frontJpeg),
                back = jpegPart("back", backJpeg),
            )
        }
        EkycSession.citizenInfo = null
        EkycSession.selfie = null
    }

    /** API 6. Có thể mất đến 2 phút. */
    suspend fun readIdCard(): IdCardOcr = call {
        api.readIdCard(TransactionRequest(transactionId())).idCard ?: throw serverError()
    }

    /** API 7. [chipPortrait] là ảnh chân dung đọc từ chip (chip không gửi lên server). */
    suspend fun compareFace(selfie: ImageBitmap, chipPortrait: ImageBitmap) {
        val selfieJpeg = selfie.toJpeg(FACE_MAX_WIDTH)
        val portraitJpeg = chipPortrait.toJpeg(FACE_MAX_WIDTH)
        call {
            api.compareFace(
                transactionId = textPart(transactionId()),
                selfie = jpegPart("selfie", selfieJpeg),
                chipPortrait = jpegPart("chipPortrait", portraitJpeg),
            )
        }
    }

    /** API 8. Trả tên đăng nhập server gợi ý (nếu có). */
    suspend fun confirm(info: CitizenInfo): String? = call {
        val citizen = CitizenRequest(
            idNumber = info.idNumber,
            oldIdNumber = info.oldIdNumber,
            fullName = info.fullName,
            dateOfBirth = info.dateOfBirth,
            gender = toApiGender(info.gender),
            nationality = info.nationality,
            ethnicity = info.ethnicity.ifBlank { null },
            religion = info.religion,
            placeOfOrigin = info.placeOfOrigin,
            placeOfResidence = info.placeOfResidence,
            personalIdentification = info.personalIdentification,
            issueDate = info.issueDate,
            expiryDate = info.expiryDate.ifBlank { null },
            fatherName = info.fatherName,
            motherName = info.motherName,
        )
        api.confirm(ConfirmRequest(transactionId(), confirmed = true, citizen = citizen)).suggestedUsername
    }

    /** API 9. */
    suspend fun register(username: String, password: String): RegisterResponse = call {
        api.register(RegisterRequest(transactionId(), username, password))
    }

    /**
     * Gọi API. Lỗi BE có mã lỗi thì đã hiện popup và về màn đăng nhập ([com.example.hydro.data.api.BackendErrors]).
     * Còn lại, nếu giao dịch không dùng được nữa (app mất mã giao dịch) thì đưa khách về màn nhập thông tin.
     */
    private suspend fun <T> call(inlineCodes: Set<String> = emptySet(), block: suspend () -> T): T = try {
        apiCall(inlineCodes, block)
    } catch (e: ApiException) {
        if (e.code in TRANSACTION_ENDED_CODES && e.errorCode.isNullOrEmpty()) EkycSession.endTransaction(e.displayMessage)
        throw e
    }

    private fun transactionId(): String = EkycSession.transactionId
        ?: throw ApiException("TRANSACTION_INVALID", "Phiên mở tài khoản đã kết thúc. Vui lòng bắt đầu lại.")

    private fun serverError() = ApiException(ApiException.SERVER_ERROR, "Hệ thống đang bận, vui lòng thử lại sau.")

    private fun decodeBase64Image(base64: String): ImageBitmap {
        val bytes = runCatching { Base64.decode(base64, Base64.DEFAULT) }.getOrNull() ?: throw serverError()
        val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: throw serverError()
        return bitmap.asImageBitmap()
    }

    /** Thu nhỏ ảnh về chiều rộng tối đa [maxWidth] rồi nén JPEG. Làm ở luồng nền vì khá nặng. */
    private suspend fun ImageBitmap.toJpeg(maxWidth: Int): ByteArray = withContext(Dispatchers.Default) {
        val source = asAndroidBitmap()
        val scaled = if (source.width > maxWidth) {
            Bitmap.createScaledBitmap(source, maxWidth, source.height * maxWidth / source.width, true)
        } else {
            source
        }
        ByteArrayOutputStream().use { out ->
            scaled.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)
            out.toByteArray()
        }
    }

    private fun textPart(value: String): RequestBody = value.toRequestBody("text/plain".toMediaType())

    private fun jpegPart(name: String, jpeg: ByteArray): MultipartBody.Part =
        MultipartBody.Part.createFormData(name, "$name.jpg", jpeg.toRequestBody("image/jpeg".toMediaType()))
}
