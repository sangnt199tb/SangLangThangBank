package com.example.hydro.data.auth

import android.graphics.Bitmap
import android.os.Build
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import com.example.hydro.BuildConfig
import com.example.hydro.data.api.ApiClient
import com.example.hydro.data.api.ApiException
import com.example.hydro.data.api.AuthApi
import com.example.hydro.data.api.DeviceBindingRequest
import com.example.hydro.data.api.DeviceInfo
import com.example.hydro.data.api.DeviceItem
import com.example.hydro.data.api.DeviceOtpVerifyRequest
import com.example.hydro.data.api.SessionApi
import com.example.hydro.data.api.SsoOtpInfo
import com.example.hydro.data.api.apiCall
import com.example.hydro.data.push.PushNotifications
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.ByteArrayOutputStream

/** Mã lỗi BE trả khi khách đăng nhập đúng nhưng trên máy khác máy đang dùng. */
const val DEVICE_VERIFICATION_REQUIRED = "DEVICE_VERIFICATION_REQUIRED"

/** Khách chưa có ảnh khuôn mặt mẫu: không xác thực máy mới được, phải ra chi nhánh. */
const val FACE_REFERENCE_NOT_FOUND = "FACE_REFERENCE_NOT_FOUND"

/** Thông tin máy gửi kèm đăng nhập. FCM token lấy không được thì bỏ trống (tối đa chờ 3 giây). */
object CurrentDevice {
    suspend fun info(): DeviceInfo = DeviceInfo(
        deviceName = deviceName(),
        osVersion = "Android ${Build.VERSION.RELEASE}",
        appVersion = BuildConfig.VERSION_NAME,
        pushToken = pushToken(),
    )

    /** FCM token. Firebase lỗi gì cũng bỏ qua: thông báo đẩy chỉ là kênh phụ. */
    private suspend fun pushToken(): String? = try {
        PushNotifications.currentToken()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        null
    }

    /** Ví dụ "Samsung SM-A546E". Model đã có tên hãng ở đầu thì không lặp lại. */
    private fun deviceName(): String {
        val manufacturer = Build.MANUFACTURER.orEmpty().replaceFirstChar { it.uppercase() }
        val model = Build.MODEL.orEmpty()
        return if (model.startsWith(manufacturer, ignoreCase = true)) model else "$manufacturer $model".trim()
    }
}

/**
 * Phiên xác thực thiết bị mới, chuyển từ màn đăng nhập sang màn xác thực. Chỉ nằm trong bộ nhớ.
 * Lấy từ `details` của lỗi DEVICE_VERIFICATION_REQUIRED: bindingId, email đã che, thông tin OTP.
 */
object NewDeviceBinding {
    @Volatile
    var bindingId: String? = null
        private set

    @Volatile
    var maskedEmail: String = ""
        private set

    @Volatile
    var otp: SsoOtpInfo? = null
        private set

    /** Tên đăng nhập (đăng nhập bằng mật khẩu), để điền màn đổi mật khẩu tạm nếu cần. VNeID: rỗng. */
    @Volatile
    var username: String = ""
        private set

    /** Đọc `details` của lỗi. Thiếu bindingId thì trả false (coi như lỗi hệ thống). */
    fun start(error: ApiException, username: String): Boolean {
        val id = error.stringDetail("bindingId")
        if (id.isNullOrEmpty()) return false
        val otpDetails = runCatching { error.details?.getAsJsonObject("otp") }.getOrNull()
        bindingId = id
        maskedEmail = error.stringDetail("maskedEmail").orEmpty()
        otp = SsoOtpInfo(
            channel = "EMAIL",
            maskedRecipient = maskedEmail,
            length = runCatching { otpDetails?.get("length")?.asInt }.getOrNull(),
            expiresInSeconds = runCatching { otpDetails?.get("expiresInSeconds")?.asInt }.getOrNull(),
            resendAfterSeconds = runCatching { otpDetails?.get("resendAfterSeconds")?.asInt }.getOrNull(),
            maxAttempts = runCatching { otpDetails?.get("maxAttempts")?.asInt }.getOrNull(),
        )
        this.username = username
        return true
    }

    fun clear() {
        bindingId = null
        maskedEmail = ""
        otp = null
        username = ""
    }
}

/** Kết quả bước chụp khuôn mặt (D3). */
sealed interface NewDeviceResult {
    data class LoggedIn(val user: UserProfile) : NewDeviceResult

    /** Đăng nhập bằng mật khẩu tạm: máy đã xác thực, giờ phải đổi mật khẩu ([FirstPasswordChange] đã có changeToken). */
    data object PasswordChangeRequired : NewDeviceResult
}

/**
 * Gọi API D1 – D4 của auth-service (thiết bị tin cậy, đặc tả BE: docs/design/thiet-bi-tin-cay.md).
 * Lỗi thì ném [ApiException]. Lỗi trong [OTP_INLINE_CODES], [FACE_INLINE_CODES] hiện ngay trên màn; lỗi BE khác
 * (phiên hết hạn, hết lượt thử khuôn mặt) hiện popup rồi về màn đăng nhập.
 */
class NewDeviceService(
    private val authApi: AuthApi = ApiClient.auth,
    private val sessionApi: SessionApi = ApiClient.session,
    private val tokens: TokenStore = UserSession.tokens,
) {

    /** D1. OTP đúng thì sang bước chụp khuôn mặt. */
    suspend fun verifyOtp(bindingId: String, otp: String) {
        apiCall(OTP_INLINE_CODES) { authApi.verifyDeviceOtp(DeviceOtpVerifyRequest(bindingId, otp)) }
    }

    /** D2. Gửi lại OTP, trả thông tin mã mới. */
    suspend fun resendOtp(bindingId: String): SsoOtpInfo? =
        apiCall(OTP_INLINE_CODES) { authApi.resendDeviceOtp(DeviceBindingRequest(bindingId)) }.otp

    /** D3. Khuôn mặt khớp: lưu token, lấy họ tên khách. */
    suspend fun verifyFace(bindingId: String, selfie: ImageBitmap, username: String): NewDeviceResult {
        val jpeg = selfie.toJpeg()
        return try {
            val response = apiCall(FACE_INLINE_CODES + PASSWORD_CHANGE_REQUIRED) {
                authApi.verifyDeviceFace(
                    bindingId = bindingId.toRequestBody("text/plain".toMediaType()),
                    selfie = MultipartBody.Part.createFormData(
                        "selfie", "selfie.jpg", jpeg.toRequestBody("image/jpeg".toMediaType()),
                    ),
                )
            }
            NewDeviceResult.LoggedIn(startSession(response, username, sessionApi, tokens))
        } catch (e: ApiException) {
            val changeToken = e.stringDetail("changeToken")
            if (e.code == PASSWORD_CHANGE_REQUIRED && !changeToken.isNullOrEmpty()) {
                FirstPasswordChange.start(changeToken, username)
                NewDeviceResult.PasswordChangeRequired
            } else {
                throw e
            }
        }
    }

    /** D4. Thiết bị của khách đang đăng nhập (máy đang dùng lên đầu). */
    suspend fun devices(): List<DeviceItem> = apiCall { sessionApi.devices() }.devices.orEmpty()

    private suspend fun ImageBitmap.toJpeg(): ByteArray = withContext(Dispatchers.Default) {
        val source = asAndroidBitmap()
        val scaled = if (source.width > FACE_MAX_WIDTH) {
            Bitmap.createScaledBitmap(source, FACE_MAX_WIDTH, source.height * FACE_MAX_WIDTH / source.width, true)
        } else {
            source
        }
        ByteArrayOutputStream().use { out ->
            scaled.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)
            out.toByteArray()
        }
    }

    companion object {
        private const val PASSWORD_CHANGE_REQUIRED = "PASSWORD_CHANGE_REQUIRED"
        private const val FACE_MAX_WIDTH = 720
        private const val JPEG_QUALITY = 90

        /** Khách xử lý được ngay trên màn OTP (nhập lại, chờ gửi lại). */
        val OTP_INLINE_CODES = setOf("OTP_INVALID", "OTP_EXPIRED", "OTP_RESEND_TOO_SOON", "OTP_RESEND_LIMIT")

        /** Khách chụp lại được. Hết lượt (FACE_LOCKED) thì popup, về màn đăng nhập. */
        val FACE_INLINE_CODES = setOf("FACE_NOT_MATCHED", "FACE_NOT_FOUND", "IMAGE_INVALID")
    }
}
