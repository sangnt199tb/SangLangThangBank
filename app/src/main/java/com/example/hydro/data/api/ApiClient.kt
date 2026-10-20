package com.example.hydro.data.api

import android.content.Context
import com.example.hydro.BuildConfig
import okhttp3.OkHttpClient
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

    private var deviceId = ""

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

    private val retrofit: Retrofit by lazy {
        Retrofit.Builder()
            .baseUrl(BuildConfig.API_BASE_URL)
            .client(httpClient)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
    }

    val onboarding: OnboardingApi by lazy { retrofit.create(OnboardingApi::class.java) }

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
    path.endsWith("/id-card/ocr") || path.endsWith("/face/compare") -> 120
    // Gửi OTP mất vài giây để gửi email, BE khuyên chờ như API tải ảnh
    path.endsWith("/id-card") || path.endsWith("/register") || path.endsWith("/otp/send") -> 60
    else -> 30
}
