package com.example.hydro.data.auth

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import okhttp3.HttpUrl.Companion.toHttpUrl
import okio.ByteString.Companion.encodeUtf8
import okio.ByteString.Companion.toByteString
import java.security.MessageDigest
import java.security.SecureRandom

/** Một lần đăng nhập VNeID đang chờ VNeID gọi về. Không ghi ra log. */
data class VneidRequest(val state: String, val codeVerifier: String, val nonce: String)

/** Tham số VNeID gửi về qua `ebank://sso/callback`. */
data class VneidCallback(val code: String?, val state: String?, val error: String?)

/**
 * Tạo yêu cầu đăng nhập VNeID theo OpenID Connect (Authorization Code + PKCE).
 * Đặc tả: D:\code\ebank-system\docs\design\sso-vneid.md.
 *
 * App chỉ nhận `code`. Đổi `code` lấy token và kiểm tra ID Token là việc của auth-service (giữ client secret).
 * `state` chống giả mạo callback, `nonce` gắn ID Token với đúng lần đăng nhập này, `code_verifier` (PKCE) để app
 * khác chặn được `code` cũng không đổi được.
 */
object VneidAuthorization {

    const val CLIENT_ID = "ebank-app"
    const val REDIRECT_URI = "ebank://sso/callback"

    private val random = SecureRandom()

    /** Chỉ giữ trong bộ nhớ: Android tắt app giữa chừng thì khách bấm đăng nhập lại. */
    @Volatile
    private var pending: VneidRequest? = null

    /** Tạo yêu cầu mới, thay yêu cầu cũ (nếu có). */
    fun newRequest(): VneidRequest =
        VneidRequest(state = randomToken(16), codeVerifier = randomToken(32), nonce = randomToken(16))
            .also { pending = it }

    /**
     * Địa chỉ trang đăng nhập VNeID. Luôn gửi `prompt=login`: phiên VNeID còn trong trình duyệt sau khi khách
     * đăng xuất eBank cũng không được dùng để vào thẳng.
     */
    fun authorizationUrl(issuer: String, request: VneidRequest): String =
        (issuer.trimEnd('/') + "/protocol/openid-connect/auth").toHttpUrl().newBuilder()
            .addQueryParameter("response_type", "code")
            .addQueryParameter("client_id", CLIENT_ID)
            .addQueryParameter("redirect_uri", REDIRECT_URI)
            .addQueryParameter("scope", "openid profile")
            .addQueryParameter("code_challenge", codeChallenge(request.codeVerifier))
            .addQueryParameter("code_challenge_method", "S256")
            .addQueryParameter("state", request.state)
            .addQueryParameter("nonce", request.nonce)
            .addQueryParameter("prompt", "login")
            .build()
            .toString()

    /** PKCE S256: base64url (không đệm) của SHA-256(code_verifier). */
    fun codeChallenge(codeVerifier: String): String = codeVerifier.encodeUtf8().sha256().base64Url().trimEnd('=')

    /**
     * Lấy yêu cầu đang chờ nếu [state] khớp. Chỉ dùng được một lần: gọi xong thì yêu cầu bị xoá, kể cả khi không khớp.
     * Không khớp hoặc không có yêu cầu nào thì trả null.
     */
    fun consume(state: String?): VneidRequest? {
        val request = pending
        pending = null
        if (request == null || state == null) return null
        return request.takeIf { MessageDigest.isEqual(it.state.toByteArray(), state.toByteArray()) }
    }

    private fun randomToken(bytes: Int): String {
        val data = ByteArray(bytes).also(random::nextBytes)
        return data.toByteString().base64Url().trimEnd('=')
    }
}

/**
 * Callback VNeID vừa nhận ở `MainActivity`, chờ màn đăng nhập xử lý.
 * Màn đăng nhập chưa mở (Android đã tắt app giữa chừng) thì callback nằm chờ đến khi mở.
 */
object VneidCallbacks {
    private val state = MutableStateFlow<VneidCallback?>(null)

    val pending: StateFlow<VneidCallback?> = state

    fun deliver(callback: VneidCallback) {
        state.value = callback
    }

    fun clear() {
        state.value = null
    }
}
