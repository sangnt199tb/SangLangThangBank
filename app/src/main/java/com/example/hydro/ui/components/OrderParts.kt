package com.example.hydro.ui.components

import android.app.Activity
import android.view.WindowManager
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.hydro.data.account.BankAccount
import com.example.hydro.ui.home.formatAccountNumber
import com.example.hydro.ui.home.formatVnd
import com.example.hydro.ui.otp.OTP_LENGTH
import com.example.hydro.ui.otp.OtpInput
import com.example.hydro.ui.otp.formatCountdown

/** Các phần giao diện dùng chung cho màn thẻ và tiết kiệm (khung màn, thẻ nội dung, nút, bước OTP). */

val OrderButtonShape = RoundedCornerShape(12.dp)

/** Khung màn: phần đầu đỏ, nội dung cuộn được đè lên phần đầu. */
@Composable
fun OrderScreenFrame(
    title: String,
    subtitle: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .imePadding()
            .verticalScroll(rememberScrollState()),
    ) {
        BrandHeader(title = title, subtitle = subtitle, onBack = onBack)
        Column(
            modifier = Modifier
                .offset(y = -BrandHeaderOverlap)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            content()
            Spacer(Modifier.navigationBarsPadding())
        }
    }
}

@Composable
fun OrderSection(
    modifier: Modifier = Modifier,
    centered: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 6.dp),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            horizontalAlignment = if (centered) Alignment.CenterHorizontally else Alignment.Start,
            content = content,
        )
    }
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = modifier)
}

/** Một dòng "nhãn ....... giá trị". */
@Composable
fun InfoRow(label: String, value: String, modifier: Modifier = Modifier, emphasize: Boolean = false) {
    Row(modifier = modifier
        .fillMaxWidth()
        .padding(vertical = 4.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = if (emphasize) FontWeight.Bold else FontWeight.Medium,
            color = if (emphasize) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.End,
            modifier = Modifier.padding(start = 12.dp),
        )
    }
}

/** Câu báo lỗi (đỏ) hoặc thông tin (màu chính). */
@Composable
fun OrderMessage(error: String?, info: String?, modifier: Modifier = Modifier) {
    if (error != null) {
        Text(error, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error,
            modifier = modifier.padding(top = 8.dp))
    }
    if (info != null) {
        Text(info, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary,
            modifier = modifier.padding(top = 8.dp))
    }
}

@Composable
fun OrderPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    loading: Boolean = false,
) {
    Button(
        onClick = onClick,
        enabled = enabled && !loading,
        shape = OrderButtonShape,
        modifier = modifier
            .padding(top = 16.dp)
            .fillMaxWidth()
            .height(52.dp),
    ) {
        if (loading) {
            CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
        } else {
            Text(text, fontWeight = FontWeight.SemiBold)
        }
    }
}

/** Nút chọn một trong vài lựa chọn (đang chọn: nút đặc, còn lại: nút viền). */
@Composable
fun ChoiceButton(label: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    if (selected) {
        Button(onClick = onClick, shape = OrderButtonShape, modifier = modifier) {
            Text(label, textAlign = TextAlign.Center)
        }
    } else {
        OutlinedButton(onClick = onClick, shape = OrderButtonShape, modifier = modifier) {
            Text(label, textAlign = TextAlign.Center)
        }
    }
}

/** Danh sách tài khoản thanh toán để chọn (tài khoản nguồn, tài khoản gắn thẻ...). */
@Composable
fun AccountChoices(accounts: List<BankAccount>, selected: String?, onSelect: (String) -> Unit) {
    accounts.forEach { account ->
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onSelect(account.number) },
        ) {
            RadioButton(selected = account.number == selected, onClick = { onSelect(account.number) })
            Column(modifier = Modifier.weight(1f)) {
                Text(account.name, style = MaterialTheme.typography.bodyMedium)
                Text(
                    text = formatAccountNumber(account.number),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(formatVnd(account.balance), style = MaterialTheme.typography.bodySmall)
        }
    }
}

/** Mở hộp quét vân tay khi [OrderAuth] có challenge chờ ký. */
@Composable
fun OrderFingerprintEffect(auth: OrderAuth<*, *>, title: String) {
    val context = LocalContext.current
    val request = auth.state.fingerprintRequest
    LaunchedEffect(request) {
        if (request == null) return@LaunchedEffect
        val activity = context.findFragmentActivity() ?: return@LaunchedEffect
        auth.onFingerprintResult(
            activity.scanFingerprint(
                title = title,
                subtitle = "Đặt ngón tay đã đăng ký lên cảm biến",
                signature = request.signature,
            ),
        )
    }
}

/** Nút phụ "Xác nhận bằng mã OTP" khi khách huỷ quét vân tay. */
@Composable
fun UseOtpButton(state: OrderAuthState, onUseOtp: () -> Unit) {
    if (state.canUseOtp) {
        TextButton(onClick = onUseOtp, modifier = Modifier.fillMaxWidth()) {
            Text("Xác nhận bằng mã OTP qua email")
        }
    }
}

/** Bước nhập OTP của một lệnh. */
@Composable
fun OrderOtpCard(state: OrderAuthState, auth: OrderAuth<*, *>) {
    OrderSection(centered = true) {
        Text(
            text = "Mã OTP đã được gửi đến email",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(state.recipient, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(20.dp))
        OtpInput(
            code = state.code,
            onCodeChange = auth::onCodeChange,
            isError = state.error != null,
            enabled = !state.isSubmitting,
            modifier = Modifier.fillMaxWidth(),
        )
        if (state.error != null) {
            Text(
                text = state.error,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 12.dp),
            )
        }
        if (state.resendCountdown > 0) {
            Text(
                text = "Gửi lại mã sau ${formatCountdown(state.resendCountdown)}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 12.dp),
            )
        } else {
            TextButton(onClick = auth::resendOtp, enabled = !state.isSubmitting) { Text("Gửi lại mã") }
        }
        OrderPrimaryButton(
            text = "Xác nhận",
            onClick = auth::verifyOtp,
            enabled = state.code.length == OTP_LENGTH,
            loading = state.isSubmitting,
        )
        TextButton(onClick = auth::cancel, enabled = !state.isSubmitting) { Text("Huỷ") }
    }
}

/**
 * Chặn chụp, quay màn hình và ẩn nội dung trong danh sách ứng dụng gần đây khi [enabled] (đang hiện số thẻ đầy đủ).
 * Tắt lại khi rời màn hoặc khi số thẻ đã ẩn.
 */
@Composable
fun SecureWindow(enabled: Boolean) {
    val view = LocalView.current
    DisposableEffect(enabled) {
        val window = (view.context as? Activity)?.window ?: (view.context.findFragmentActivity())?.window
        if (enabled) window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        onDispose { if (enabled) window?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE) }
    }
}
