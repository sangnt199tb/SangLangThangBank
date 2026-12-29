package com.example.hydro.ui.vneid

import android.content.ActivityNotFoundException
import android.net.Uri
import androidx.browser.customtabs.CustomTabsIntent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.hydro.BuildConfig
import com.example.hydro.R
import com.example.hydro.data.ekyc.EkycSession
import com.example.hydro.data.ekyc.VneidSubmitted
import com.example.hydro.data.onboarding.DEFAULT_VNEID_MESSAGE
import com.example.hydro.data.onboarding.VneidStatus
import com.example.hydro.data.push.LastUsername
import com.example.hydro.ui.components.RequestNotificationPermission
import com.example.hydro.ui.components.StatusBarIcons
import com.example.hydro.ui.theme.HydroTheme

/**
 * Khách đã làm xong phần trên app: hướng dẫn mở VNeID để đồng ý trong thời hạn. Màn hình tự cập nhật trạng thái hồ sơ
 * (V4); app tắt thì kết quả đến qua thông báo đẩy và email. Rời màn thì xoá dữ liệu mở tài khoản khỏi bộ nhớ.
 */
@Composable
fun VneidSentScreen(
    onHome: () -> Unit,
    onLogin: (username: String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: VneidSentViewModel = viewModel(),
) {
    val context = LocalContext.current
    var openError by remember { mutableStateOf<String?>(null) }

    RequestNotificationPermission()
    LaunchedEffect(Unit) {
        // Bấm thông báo kết quả sau này thì điền sẵn tên đăng nhập
        if (viewModel.submitted.username.isNotEmpty()) LastUsername.save(context, viewModel.submitted.username)
    }

    VneidSentContent(
        submitted = viewModel.submitted,
        remainingSeconds = viewModel.remainingSeconds,
        status = viewModel.status,
        openError = openError,
        onOpenVneid = {
            try {
                CustomTabsIntent.Builder().build().launchUrl(context, Uri.parse(BuildConfig.VNEID_PORTAL_URL))
            } catch (e: ActivityNotFoundException) {
                openError = "Không mở được trang VNeID trên máy này."
            }
        },
        onHome = {
            EkycSession.clear()
            onHome()
        },
        onLogin = {
            val username = viewModel.submitted.username
            EkycSession.clear()
            onLogin(username)
        },
        modifier = modifier,
    )
}

@Composable
private fun VneidSentContent(
    submitted: VneidSubmitted,
    remainingSeconds: Long,
    status: VneidStatus?,
    openError: String?,
    onOpenVneid: () -> Unit,
    onHome: () -> Unit,
    onLogin: () -> Unit,
    modifier: Modifier = Modifier,
) {
    StatusBarIcons(darkIcons = true)
    val colors = MaterialTheme.colorScheme
    val state = status?.state ?: VneidStatus.WAITING_CONSENT
    val waiting = state == VneidStatus.WAITING_CONSENT
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
    ) {
        Spacer(Modifier.height(24.dp))
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(88.dp)
                .background(colors.primaryContainer, CircleShape),
        ) {
            Icon(
                painterResource(if (state == VneidStatus.REGISTERED) R.drawable.ic_check_circle else R.drawable.ic_shield),
                contentDescription = null, tint = colors.primary, modifier = Modifier.size(44.dp),
            )
        }
        Text(
            text = when (state) {
                VneidStatus.REGISTERED -> "Mở tài khoản thành công"
                VneidStatus.PENDING_REVIEW -> "Hồ sơ đang được xem xét"
                VneidStatus.FAILED, VneidStatus.REJECTED -> "Mở tài khoản chưa thành công"
                VneidStatus.PROCESSING -> "Đang xử lý hồ sơ"
                else -> "Đã gửi yêu cầu tới VNeID"
            },
            style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
        )
        Text(
            text = status?.message ?: submitted.message,
            style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center,
            color = if (status?.isFailure == true) colors.error else colors.onSurfaceVariant,
        )

        VneidCard {
            if (submitted.username.isNotEmpty()) {
                Text("Tên đăng nhập: ${submitted.username}", fontWeight = FontWeight.SemiBold)
            }
            when {
                state == VneidStatus.PROCESSING -> Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(8.dp))
                    Text("Ngân hàng đang đối chiếu thông tin và khuôn mặt...", color = colors.primary)
                }
                waiting -> Text(
                    text = if (remainingSeconds > 0) "Thời gian còn lại để đồng ý: ${formatCountdown(remainingSeconds)}"
                    else "Đã hết thời gian đồng ý. Nếu chưa đồng ý kịp, bạn mở tài khoản lại từ đầu.",
                    color = if (remainingSeconds > 0) colors.primary else colors.error,
                )
            }
            Text(
                "Kết quả và mật khẩu tạm được gửi tới email đã đăng ký; bạn cũng nhận được thông báo trên điện thoại. " +
                    "Lần đăng nhập đầu bạn sẽ đặt mật khẩu mới.",
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
            )
        }
        VneidError(openError)
        when {
            state == VneidStatus.REGISTERED ->
                VneidPrimaryButton(text = "Đăng nhập", onClick = onLogin)
            waiting ->
                VneidPrimaryButton(text = "Mở trang VNeID", onClick = onOpenVneid, enabled = remainingSeconds > 0)
        }
        OutlinedButton(
            onClick = onHome, shape = VneidFieldShape,
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp),
        ) {
            Text("Về trang đầu")
        }
    }
}

/** 905 → "15:05". */
internal fun formatCountdown(seconds: Long): String {
    val safe = seconds.coerceAtLeast(0)
    return "%02d:%02d".format(safe / 60, safe % 60)
}

@Preview(showBackground = true, heightDp = 900)
@Composable
private fun VneidSentPreview() {
    HydroTheme {
        VneidSentContent(VneidSubmitted("0912345678", 900, DEFAULT_VNEID_MESSAGE), 754, null, null, {}, {}, {})
    }
}

@Preview(showBackground = true, heightDp = 900)
@Composable
private fun VneidSentSuccessPreview() {
    HydroTheme {
        VneidSentContent(
            VneidSubmitted("0912345678", 900, DEFAULT_VNEID_MESSAGE), 600,
            VneidStatus(VneidStatus.REGISTERED, "Mở tài khoản thành công. Mật khẩu tạm đã được gửi qua email."),
            null, {}, {}, {},
        )
    }
}
