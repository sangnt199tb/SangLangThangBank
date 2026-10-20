package com.example.hydro.data.api

import com.google.gson.Gson
import com.google.gson.JsonObject
import com.google.gson.JsonParseException
import kotlinx.coroutines.CancellationException
import retrofit2.HttpException
import java.io.IOException
import java.net.SocketTimeoutException

private const val SERVER_ERROR_MESSAGE = "Hệ thống đang bận, vui lòng thử lại sau."

/**
 * Lỗi khi gọi API. Mọi lỗi của BE có cùng một dạng body:
 * `{ "code", "errorCode", "message": { "vi", "en" }, "details", "requestId" }`.
 * App xử lý theo [code], hiện [displayMessage] cho khách.
 * Lỗi mạng (không gọi tới được server) có [code] là [NETWORK_ERROR].
 */
class ApiException(
    /** Mã lỗi cố định, ví dụ "OTP_INVALID". */
    val code: String,
    /** Câu báo lỗi tiếng Việt do server gửi, hiện thẳng cho khách. */
    message: String,
    /** Mã lỗi dạng số, ví dụ "HYD-35-016", để khách đọc cho tổng đài. */
    val errorCode: String? = null,
    val details: JsonObject? = null,
    /** Trùng X-Request-Id app gửi lên. Báo lỗi cho BE thì gửi kèm mã này. */
    val requestId: String? = null,
    /** Câu báo lỗi tiếng Anh do server gửi (nếu có). */
    val messageEn: String? = null,
) : Exception(message) {

    /** Câu hiện cho khách, kèm mã lỗi (nếu có). */
    val displayMessage: String
        get() = if (errorCode.isNullOrEmpty()) message.orEmpty() else "$message\nMã lỗi: $errorCode"

    /**
     * Câu hiện trong popup lỗi theo ngôn ngữ của điện thoại, kèm mã lỗi (nếu có).
     * Không có câu tiếng Anh thì dùng câu tiếng Việt.
     */
    fun popupMessage(vietnamese: Boolean): String {
        val text = if (vietnamese) message.orEmpty() else messageEn ?: message.orEmpty()
        if (errorCode.isNullOrEmpty()) return text
        return if (vietnamese) "$text\nMã lỗi: $errorCode" else "$text\nError code: $errorCode"
    }

    /** Lấy số trong `details`, ví dụ `remainingAttempts`. */
    fun intDetail(name: String): Int? = runCatching { details?.get(name)?.asInt }.getOrNull()

    /** Lấy chuỗi trong `details`, ví dụ `side`, `currentStep`. */
    fun stringDetail(name: String): String? = runCatching { details?.get(name)?.asString }.getOrNull()

    /** Lỗi của ô nhập [field] khi server trả `VALIDATION_ERROR` (`details.fields.<field>.vi`). */
    fun fieldError(field: String): String? = runCatching {
        details?.getAsJsonObject("fields")?.getAsJsonObject(field)?.get("vi")?.asString
    }.getOrNull()

    companion object {
        const val NETWORK_ERROR = "NETWORK_ERROR"
        const val SERVER_ERROR = "SERVER_ERROR"
    }
}

/** Câu do server gửi kèm 2 ngôn ngữ, dùng trong body lỗi và một số response (ví dụ API 9 `PENDING_REVIEW`). */
data class LocalizedText(val vi: String?, val en: String?)

private data class ErrorBody(
    val code: String?,
    val errorCode: String?,
    val message: LocalizedText?,
    val details: JsonObject?,
    val requestId: String?,
)

private val gson = Gson()

/** Đọc body lỗi của server thành [ApiException]. Body không đúng dạng thì coi là lỗi hệ thống. */
fun parseApiError(body: String?): ApiException {
    val error = runCatching { gson.fromJson(body, ErrorBody::class.java) }.getOrNull()
    if (error?.code == null) return ApiException(ApiException.SERVER_ERROR, SERVER_ERROR_MESSAGE)
    return ApiException(
        code = error.code,
        message = error.message?.vi ?: error.message?.en ?: SERVER_ERROR_MESSAGE,
        errorCode = error.errorCode,
        details = error.details,
        requestId = error.requestId,
        messageEn = error.message?.en,
    )
}

/**
 * Gọi API, đổi mọi lỗi (server trả lỗi, mất mạng, quá thời gian chờ) thành [ApiException].
 * Lỗi BE có mã lỗi thì hiện popup và về màn đăng nhập, trừ các mã trong [inlineCodes]: màn tự hiện lỗi đó.
 */
suspend fun <T> apiCall(inlineCodes: Set<String> = emptySet(), block: suspend () -> T): T = try {
    block()
} catch (e: CancellationException) {
    throw e
} catch (e: HttpException) {
    val error = parseApiError(e.response()?.errorBody()?.string())
    // Popup: khách bấm "Tôi đã hiểu" thì về màn đăng nhập (xem AppNavHost)
    if (error.code !in inlineCodes) BackendErrors.report(error)
    throw error
} catch (e: SocketTimeoutException) {
    throw ApiException(ApiException.NETWORK_ERROR, "Máy chủ phản hồi quá lâu. Vui lòng thử lại.")
} catch (e: IOException) {
    throw ApiException(
        ApiException.NETWORK_ERROR,
        "Không kết nối được tới máy chủ. Vui lòng kiểm tra mạng và thử lại.",
    )
} catch (e: JsonParseException) {
    throw ApiException(ApiException.SERVER_ERROR, SERVER_ERROR_MESSAGE)
}
