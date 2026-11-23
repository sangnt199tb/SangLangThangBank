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
import com.example.hydro.data.api.ChipSaveRequest
import com.example.hydro.data.api.ConfirmRequest
import com.example.hydro.data.api.DocumentInfo
import com.example.hydro.data.api.IdCardOcr
import com.example.hydro.data.api.OtpInfo
import com.example.hydro.data.api.OtpVerifyRequest
import com.example.hydro.data.api.RegisterRequest
import com.example.hydro.data.api.RegisterResponse
import com.example.hydro.data.api.TransactionRequest
import com.example.hydro.data.api.VneidQrRequest
import com.example.hydro.data.api.VneidSubmitRequest
import com.example.hydro.data.ekyc.VneidCard
import com.example.hydro.data.ekyc.VneidSubmitted
import com.example.hydro.data.api.apiCall
import com.example.hydro.data.api.toPdfFile
import com.example.hydro.data.ekyc.ChipReadResult
import com.example.hydro.data.ekyc.CitizenInfo
import com.example.hydro.data.ekyc.EkycSession
import com.example.hydro.data.ekyc.toCitizenInfo
import com.example.hydro.data.push.PushNotifications
import kotlinx.coroutines.CancellationException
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

    /** D0. Phiên bản đang hiệu lực của các văn bản khách phải đồng ý. Lỗi hiện trên màn, không popup. */
    suspend fun documents(): OnboardingDocuments = call(inlineCodes = DOCUMENT_INLINE_CODES) {
        OnboardingDocuments.from(api.documents().documents.orEmpty()) ?: throw serverError()
    }

    /** D1. Tệp PDF của một văn bản không có thông tin khách. */
    suspend fun document(document: DocumentInfo): ByteArray = call(inlineCodes = DOCUMENT_INLINE_CODES) {
        api.document(document.type.orEmpty(), document.version.orEmpty()).toPdfFile().bytes
    }

    /** 7a. Hợp đồng có thông tin khách. Lỗi hiện trên màn xác nhận, không popup. */
    suspend fun contract(): ContractPdf = call(inlineCodes = DOCUMENT_INLINE_CODES) {
        val file = api.contract(TransactionRequest(transactionId())).toPdfFile()
        ContractPdf(
            bytes = file.bytes,
            sha256 = file.header("X-Contract-Hash") ?: throw serverError(),
            version = file.header("X-Contract-Version").orEmpty(),
        )
    }

    /**
     * API 2. Thành công thì bắt đầu giao dịch mới (bỏ dữ liệu của giao dịch cũ, nếu có).
     * [termsVersion], [privacyVersion]: phiên bản (D0) của hai văn bản khách đã tích đồng ý.
     */
    suspend fun check(
        email: String,
        phone: String,
        misCode: String?,
        captchaId: String,
        captchaAnswer: String,
        termsVersion: String,
        privacyVersion: String,
    ) {
        // Token để nhận thông báo kết quả; không lấy được thì bỏ qua (vẫn có email)
        val pushToken = PushNotifications.currentToken()
        val response = call {
            api.check(
                CheckRequest(email, phone, misCode, captchaId, captchaAnswer, termsVersion, privacyVersion, pushToken),
            )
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

    /**
     * API 6a. Gửi dữ liệu gốc của chip, trả thông tin đã xác minh để hiển thị.
     * Lỗi về dữ liệu chip hiện ngay trên màn quét để khách quét lại hoặc chụp lại CCCD, không hiện popup.
     */
    suspend fun saveChip(result: ChipReadResult): CitizenInfo = call(inlineCodes = CHIP_RETRYABLE_CODES) {
        val raw = result.raw
        val response = api.saveChip(ChipSaveRequest(transactionId(), raw.sod, raw.dg2, raw.dg13))
        (response.citizen ?: throw serverError()).toCitizenInfo(result.portrait)
    }

    /**
     * API 8. Trả tên đăng nhập server gợi ý (nếu có). [contractHash]: mã băm tệp hợp đồng khách vừa xem ở 7a.
     * Hợp đồng đổi hoặc chưa xem: lỗi hiện trên màn để khách xem lại, không popup.
     */
    suspend fun confirm(contractHash: String): String? = call(inlineCodes = CONTRACT_INLINE_CODES) {
        api.confirm(ConfirmRequest(transactionId(), confirmed = true, contractHash = contractHash)).suggestedUsername
    }

    /** API 9. */
    suspend fun register(username: String, password: String): RegisterResponse = call {
        api.register(RegisterRequest(transactionId(), username, password))
    }

    /**
     * V1. Lỗi do QR (đọc sai, quét nhầm thẻ) hiện ngay trên màn quét để khách quét lại, không hiện popup.
     */
    suspend fun scanIdQr(qrData: String): VneidCard = call(inlineCodes = VNEID_QR_RETRYABLE_CODES) {
        val response = api.scanIdQr(VneidQrRequest(transactionId(), qrData))
        VneidCard(response.maskedIdNumber.orEmpty(), response.fullName.orEmpty()).also { EkycSession.vneidCard = it }
    }

    /** V2. Ảnh lỗi hiện trên màn để chụp lại. */
    suspend fun uploadVneidFace(selfie: ImageBitmap) {
        val selfieJpeg = selfie.toJpeg(FACE_MAX_WIDTH)
        call(inlineCodes = VNEID_FACE_RETRYABLE_CODES) {
            api.uploadVneidFace(
                transactionId = textPart(transactionId()),
                selfie = jpegPart("selfie", selfieJpeg),
                termsAccepted = textPart("true"),
            )
        }
    }

    /** V3. Tên đăng nhập sai hoặc đã có người dùng, VNeID bận: hiện trên màn để khách sửa hoặc thử lại. */
    suspend fun submitVneid(username: String, contractVersion: String): VneidSubmitted =
        call(inlineCodes = VNEID_SUBMIT_RETRYABLE_CODES) {
        val response = api.submitVneid(VneidSubmitRequest(transactionId(), username, contractVersion))
        VneidSubmitted(
            username = username,
            expiresInSeconds = response.expiresInSeconds ?: DEFAULT_VNEID_CONSENT_SECONDS,
            message = response.message?.vi ?: DEFAULT_VNEID_MESSAGE,
        ).also { EkycSession.vneidSubmitted = it }
    }

    /**
     * V4. Trạng thái hồ sơ VNeID. Không hiện popup, không đổi phiên: lỗi gì (mất mạng, giao dịch đã quá 24 giờ) cũng trả
     * null để màn chờ giữ trạng thái cũ và hỏi lại sau.
     */
    suspend fun vneidStatus(): VneidStatus? {
        val id = EkycSession.transactionId ?: return null
        return try {
            val response = api.getVneidStatus(TransactionRequest(id))
            response.state?.let { VneidStatus(it, response.message?.vi) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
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
