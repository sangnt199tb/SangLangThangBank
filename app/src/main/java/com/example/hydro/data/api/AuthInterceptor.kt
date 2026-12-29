package com.example.hydro.data.api

import com.example.hydro.data.auth.AuthTokens
import com.example.hydro.data.auth.TokenStore
import com.google.gson.Gson
import okhttp3.Interceptor
import okhttp3.Request
import okhttp3.Response
import java.io.IOException

/**
 * Gắn access token vào request và tự refresh, theo bảng xử lý ở auth-api.md:
 * - Token sắp hết hạn: refresh trước khi gửi.
 * - 401 `TOKEN_EXPIRED`: refresh rồi gửi lại một lần.
 * - 401 khác: phiên không còn dùng được, xoá token.
 *
 * Refresh lỗi thì trả response lỗi của API refresh cho nơi gọi, để app hiện đúng `REFRESH_TOKEN_INVALID`.
 *
 * Refresh token chỉ dùng được một lần, gửi lại token đã dùng thì server xoá mọi phiên của khách.
 * Vì vậy mỗi lúc chỉ một request được refresh, các request khác chờ rồi dùng token mới.
 *
 * Chỉ được ném [IOException]: OkHttp không xử lý các loại lỗi khác, app sẽ bị tắt đột ngột.
 *
 * @param refreshCall gọi API refresh, chạy đồng bộ, không đi qua interceptor này
 */
class AuthInterceptor(
    private val tokens: TokenStore,
    private val refreshCall: (refreshToken: String) -> Response,
) : Interceptor {

    private val refreshLock = Any()
    private val gson = Gson()

    override fun intercept(chain: Interceptor.Chain): Response {
        var used = tokens.get() ?: return chain.proceed(chain.request())

        if (tokens.isExpiring(used)) {
            when (val result = refresh(used)) {
                is RefreshResult.Ok -> used = result.tokens
                is RefreshResult.Failed -> return result.response
            }
        }

        val response = chain.proceed(chain.request().withToken(used))
        if (response.code != HTTP_UNAUTHORIZED) return response

        if (parseApiError(response.peekBody(MAX_ERROR_BODY_BYTES).string()).code != TOKEN_EXPIRED) {
            tokens.clear()
            return response
        }
        return when (val result = refresh(used)) {
            is RefreshResult.Ok -> {
                response.close()
                chain.proceed(chain.request().withToken(result.tokens))
            }
            is RefreshResult.Failed -> {
                response.close()
                result.response
            }
        }
    }

    private fun refresh(stale: AuthTokens): RefreshResult = synchronized(refreshLock) {
        // Khách vừa đăng xuất: cứ gửi bằng token cũ, server sẽ từ chối
        val current = tokens.get() ?: return RefreshResult.Ok(stale)
        // Request khác đã refresh trong lúc request này chờ
        if (current.accessToken != stale.accessToken) return RefreshResult.Ok(current)

        val response = refreshCall(stale.refreshToken)
        if (!response.isSuccessful) {
            // 5xx là lỗi tạm thời của server, giữ token để khách thử lại
            if (response.code == HTTP_UNAUTHORIZED) tokens.clear()
            return RefreshResult.Failed(response)
        }
        val fresh = response.use { parseTokens(it) } ?: throw IOException("Refresh response has no tokens")
        tokens.replace(stale, fresh)
        RefreshResult.Ok(fresh)
    }

    private fun parseTokens(response: Response): AuthTokens? = runCatching {
        tokens.toTokens(gson.fromJson(response.body?.string(), TokenResponse::class.java))
    }.getOrNull()

    private fun Request.withToken(tokens: AuthTokens): Request =
        newBuilder().header("Authorization", "Bearer ${tokens.accessToken}").build()

    private sealed interface RefreshResult {
        data class Ok(val tokens: AuthTokens) : RefreshResult
        data class Failed(val response: Response) : RefreshResult
    }

    private companion object {
        const val HTTP_UNAUTHORIZED = 401
        const val TOKEN_EXPIRED = "TOKEN_EXPIRED"
        const val MAX_ERROR_BODY_BYTES = 4096L
    }
}
