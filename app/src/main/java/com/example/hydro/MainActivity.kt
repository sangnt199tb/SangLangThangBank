package com.example.hydro

import android.content.Intent
import android.os.Bundle
import androidx.fragment.app.FragmentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.example.hydro.data.api.ApiClient
import com.example.hydro.data.auth.VneidCallback
import com.example.hydro.data.auth.VneidCallbacks
import com.example.hydro.data.push.PushNavigation
import com.example.hydro.data.push.PushNotifications
import com.example.hydro.navigation.AppNavHost
import com.example.hydro.ui.theme.HydroTheme

// FragmentActivity (con của ComponentActivity): BiometricPrompt cần FragmentActivity
class MainActivity : FragmentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ApiClient.init(applicationContext)
        com.example.hydro.data.biometric.BiometricLogin.init(applicationContext)
        // Xoay màn hình thì Activity tạo lại với intent cũ: chỉ xử lý callback lần đầu
        PushNotifications.ensureChannel(applicationContext)
        if (savedInstanceState == null) {
            handleVneidCallback(intent)
            handlePushTap(intent)
        }
        enableEdgeToEdge()
        setContent {
            HydroTheme {
                AppNavHost()
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleVneidCallback(intent)
        handlePushTap(intent)
    }

    /** Khách bấm vào thông báo: dữ liệu ẩn `screen` (FCM đưa vào extras khi app chạy nền). */
    private fun handlePushTap(intent: Intent?) {
        val screen = intent?.getStringExtra(PushNotifications.EXTRA_SCREEN) ?: return
        intent.removeExtra(PushNotifications.EXTRA_SCREEN)
        PushNavigation.open(screen)
    }

    /** `ebank://sso/callback?code=...&state=...`: chuyển cho màn đăng nhập xử lý. */
    private fun handleVneidCallback(intent: Intent?) {
        val uri = intent?.data ?: return
        if (uri.scheme != "ebank" || uri.host != "sso" || uri.path != "/callback") return
        VneidCallbacks.deliver(
            VneidCallback(
                code = uri.getQueryParameter("code"),
                state = uri.getQueryParameter("state"),
                error = uri.getQueryParameter("error"),
            ),
        )
    }
}
