package com.example.hydro.data.auth

import com.example.hydro.data.api.TokenResponse
import java.util.concurrent.atomic.AtomicReference

/** Cặp token của phiên đăng nhập. Không ghi ra log. */
data class AuthTokens(
    val accessToken: String,
    val refreshToken: String,
    /** Thời điểm access token hết hạn (epoch mili giây). */
    val expiresAtMillis: Long,
)

/**
 * Giữ token trong bộ nhớ: tắt app là phải đăng nhập lại, không lưu token xuống máy.
 * Được đọc và ghi từ nhiều luồng (mỗi request chạy trên một luồng của OkHttp).
 */
class TokenStore(private val now: () -> Long = System::currentTimeMillis) {

    private val current = AtomicReference<AuthTokens?>(null)

    fun get(): AuthTokens? = current.get()

    /** Đổi response của API đăng nhập, refresh sang [AuthTokens]. Thiếu token thì trả null. */
    fun toTokens(response: TokenResponse?): AuthTokens? {
        val accessToken = response?.accessToken?.takeIf { it.isNotBlank() } ?: return null
        val refreshToken = response.refreshToken?.takeIf { it.isNotBlank() } ?: return null
        val seconds = response.expiresInSeconds ?: return null
        return AuthTokens(accessToken, refreshToken, now() + seconds * 1000)
    }

    fun save(tokens: AuthTokens) {
        current.set(tokens)
    }

    /** Thay bằng token mới, trừ khi khách đã đăng xuất trong lúc đang refresh. */
    fun replace(stale: AuthTokens, fresh: AuthTokens) {
        current.compareAndSet(stale, fresh)
    }

    fun clear() {
        current.set(null)
    }

    /** Sắp hết hạn: nên refresh trước để khỏi bị server từ chối rồi phải gọi lại. */
    fun isExpiring(tokens: AuthTokens): Boolean = now() >= tokens.expiresAtMillis - REFRESH_MARGIN_MILLIS

    private companion object {
        const val REFRESH_MARGIN_MILLIS = 30_000L
    }
}
