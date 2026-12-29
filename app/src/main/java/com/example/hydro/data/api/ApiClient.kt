package com.example.hydro.data.api

import android.content.Context
import coil.ImageLoader
import coil.disk.DiskCache
import com.example.hydro.BuildConfig
import com.example.hydro.data.auth.UserSession
import com.google.gson.Gson
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.UUID
import java.util.concurrent.TimeUnit

/**
 * Nơi tạo các đối tượng gọi API. Mọi request tự gắn 3 header BE yêu cầu:
 * `X-Request-Id` (mới cho mỗi lần gọi), `X-Device-Id` (cố định theo máy), `X-App-Version`.
 * Phải gọi [init] một lần khi mở app (trong MainActivity).
 */
object ApiClient {

    /** X-Device-Id của máy, cũng nằm trong nội dung ký vân tay. */
    var deviceId = ""
        private set

    fun init(context: Context) {
        if (deviceId.isEmpty()) deviceId = loadDeviceId(context)
    }

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .writeTimeout(60, TimeUnit.SECONDS)
            .addInterceptor { chain ->
                val request = chain.request().newBuilder()
                    .header("X-Request-Id", UUID.randomUUID().toString())
                    .header("X-Device-Id", deviceId)
                    .header("X-App-Version", BuildConfig.VERSION_NAME)
                    .build()
                chain.withReadTimeout(readTimeoutSeconds(request.url.encodedPath), TimeUnit.SECONDS)
                    .proceed(request)
            }
            .build()
    }

    /** Client cho API cần đăng nhập: thêm [AuthInterceptor]. */
    private val authorizedClient: OkHttpClient by lazy {
        httpClient.newBuilder()
            .addInterceptor(AuthInterceptor(UserSession.tokens, ::postRefresh))
            .build()
    }

    private val retrofit: Retrofit by lazy { retrofitWith(httpClient) }

    private val authorizedRetrofit: Retrofit by lazy { retrofitWith(authorizedClient) }

    val onboarding: OnboardingApi by lazy { retrofit.create(OnboardingApi::class.java) }

    val auth: AuthApi by lazy { retrofit.create(AuthApi::class.java) }

    val session: SessionApi by lazy { authorizedRetrofit.create(SessionApi::class.java) }

    val accounts: AccountApi by lazy { authorizedRetrofit.create(AccountApi::class.java) }

    val transfers: TransferApi by lazy { authorizedRetrofit.create(TransferApi::class.java) }

    val cards: CardApi by lazy { authorizedRetrofit.create(CardApi::class.java) }

    val savings: SavingApi by lazy { authorizedRetrofit.create(SavingApi::class.java) }

    val loans: LoanApi by lazy { authorizedRetrofit.create(LoanApi::class.java) }

    @Volatile
    private var imageLoader: ImageLoader? = null

    /**
     * Tải ảnh thẻ mẫu qua gateway (cần access token), lưu trên đĩa. Đường dẫn ảnh có phiên bản nên không cần hỏi lại
     * server ảnh đã lưu. Ảnh không chứa thông tin của khách.
     */
    fun images(context: Context): ImageLoader = imageLoader ?: synchronized(this) {
        imageLoader ?: ImageLoader.Builder(context.applicationContext)
            .okHttpClient { authorizedClient }
            .diskCache {
                DiskCache.Builder()
                    .directory(context.applicationContext.cacheDir.resolve("card_templates"))
                    .maxSizeBytes(10L * 1024 * 1024)
                    .build()
            }
            .respectCacheHeaders(false)
            .build()
            .also { imageLoader = it }
    }

    private fun retrofitWith(client: OkHttpClient): Retrofit =
        Retrofit.Builder()
            .baseUrl(BuildConfig.API_BASE_URL)
            .client(client)
            .addConverterFactory(GsonConverterFactory.create())
            .build()

    /** API 2 của auth-api.md. Chạy đồng bộ trên luồng của request đang chờ token mới. */
    private fun postRefresh(refreshToken: String): Response {
        val body = Gson().toJson(RefreshRequest(refreshToken)).toRequestBody("application/json".toMediaType())
        val request = Request.Builder()
            .url(BuildConfig.API_BASE_URL + "auth-client/v1/auth/refresh")
            .post(body)
            .build()
        return httpClient.newCall(request).execute()
    }

    /**
     * Mã thiết bị: tự sinh lần đầu mở app rồi giữ cố định (giao dịch mở tài khoản gắn với mã này,
     * đổi giữa chừng thì server báo TRANSACTION_INVALID). Không phải dữ liệu cá nhân.
     */
    private fun loadDeviceId(context: Context): String {
        val prefs = context.getSharedPreferences("api", Context.MODE_PRIVATE)
        prefs.getString("device_id", null)?.let { return it }
        val id = "android-" + UUID.randomUUID()
        prefs.edit().putString("device_id", id).apply()
        return id
    }
}

/**
 * Thời gian chờ server trả lời (giây) theo từng API, theo bảng timeout BE đưa:
 * OCR và so khớp khuôn mặt chạy mô hình nhận dạng nên lâu nhất.
 */
fun readTimeoutSeconds(path: String): Int = when {
    path.endsWith("/id-card/ocr") || path.endsWith("/face/compare") || path.endsWith("/confirm-face") -> 120
    // Gửi OTP mất vài giây để gửi email, BE khuyên chờ như API tải ảnh
    path.endsWith("/id-card") || path.endsWith("/register") || path.endsWith("/otp/send") ||
        path.endsWith("/transfer-client/v1/transfers") ||
        (path.contains("/transfer-client/") && path.endsWith("/confirm")) ||
        // Lệnh thẻ, tiết kiệm, vay: tạo lệnh có thể gửi OTP email, xác nhận đi qua ESB và core
        path.contains("/card-client/v1/orders") || path.contains("/saving-client/v1/orders") ||
        path.contains("/loan-client/v1/orders") -> 60
    else -> 30
}
