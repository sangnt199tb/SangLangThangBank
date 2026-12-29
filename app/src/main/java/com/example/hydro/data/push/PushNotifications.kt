package com.example.hydro.data.push

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.hydro.MainActivity
import com.example.hydro.R
import com.google.firebase.messaging.FirebaseMessaging
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

/**
 * Thông báo đẩy (Firebase Cloud Messaging) kết quả mở tài khoản. Đặc tả ở repo BE: docs/design/thong-bao-day.md.
 * Kênh phụ của email: máy không có Google Play Services hoặc khách tắt thông báo thì bỏ qua, không báo lỗi.
 */
object PushNotifications {

    /** Trùng `ANDROID_CHANNEL` của common-service. */
    const val CHANNEL_ID = "account"

    /** Dữ liệu ẩn trong thông báo: màn cần mở khi khách bấm vào. */
    const val EXTRA_SCREEN = "screen"
    const val SCREEN_LOGIN = "LOGIN"

    /** Biến động số dư: mở màn chính (đã đăng nhập). */
    const val SCREEN_HOME = "HOME"

    private const val TOKEN_TIMEOUT_MILLIS = 3_000L

    /**
     * FCM token của máy, gửi kèm API 2. Không lấy được (không có Google Play Services, mất mạng, quá 3 giây): null.
     * Lấy token không cần quyền thông báo.
     */
    suspend fun currentToken(): String? = try {
        withTimeoutOrNull(TOKEN_TIMEOUT_MILLIS) {
            suspendCancellableCoroutine { continuation ->
                FirebaseMessaging.getInstance().token.addOnCompleteListener { task ->
                    continuation.resume(if (task.isSuccessful) task.result else null)
                }
            }
        }
    } catch (e: IllegalStateException) {
        // Firebase chưa khởi tạo (thiếu google-services.json)
        null
    }

    /** Tạo kênh thông báo. Gọi khi app mở; gọi nhiều lần không sao. */
    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val channel = NotificationChannel(CHANNEL_ID, "Tài khoản", NotificationManager.IMPORTANCE_HIGH).apply {
            description = "Kết quả mở tài khoản và thông báo về tài khoản"
        }
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    fun canNotify(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED

    /**
     * Hiện thông báo khi app đang mở (lúc đó FCM không tự hiện). Bấm vào: mở app, sang màn [screen].
     */
    fun show(context: Context, title: String, body: String, screen: String?) {
        if (!canNotify(context)) return
        ensureChannel(context)
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            if (screen != null) putExtra(EXTRA_SCREEN, screen)
        }
        val pending = PendingIntent.getActivity(
            context, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_bank)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pending)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(System.currentTimeMillis().toInt(), notification)
        } catch (e: SecurityException) {
            // Khách vừa thu hồi quyền thông báo
        }
    }
}

/**
 * Khách bấm vào thông báo: [MainActivity] ghi màn cần mở, `AppNavHost` chuyển màn rồi [consume].
 */
object PushNavigation {
    private val state = MutableStateFlow<String?>(null)
    val pending: StateFlow<String?> = state

    fun open(screen: String) {
        state.value = screen
    }

    fun consume() {
        state.value = null
    }
}

/** Tên đăng nhập khách chọn lúc mở tài khoản, để điền sẵn khi bấm thông báo. Không phải mật khẩu, không nhạy cảm. */
object LastUsername {
    private const val PREFS = "onboarding"
    private const val KEY = "last_username"

    fun save(context: Context, username: String) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, username).apply()
    }

    fun get(context: Context): String =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null).orEmpty()
}
