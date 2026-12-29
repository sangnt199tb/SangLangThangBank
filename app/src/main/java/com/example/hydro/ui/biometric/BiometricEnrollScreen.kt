package com.example.hydro.ui.biometric

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.hydro.R
import com.example.hydro.ui.components.BrandHeader
import com.example.hydro.ui.components.BrandHeaderOverlap
import com.example.hydro.ui.components.findFragmentActivity
import com.example.hydro.ui.components.scanFingerprint
import com.example.hydro.ui.otp.OtpInput
import com.example.hydro.ui.otp.formatCountdown
import com.example.hydro.ui.theme.HydroTheme

private val ButtonShape = RoundedCornerShape(12.dp)

/** Màn bật đăng nhập bằng vân tay. [onDone]: đã bật xong. [onBack]: về màn chính. */
@Composable
fun BiometricEnrollScreen(
    onDone: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: BiometricEnrollViewModel = viewModel(),
) {
    val state = viewModel.uiState
    val context = LocalContext.current

    LaunchedEffect(state.isDone) {
        if (state.isDone) onDone()
    }

    LaunchedEffect(state.fingerprintRequest) {
        val request = state.fingerprintRequest ?: return@LaunchedEffect
        val activity = context.findFragmentActivity() ?: return@LaunchedEffect
        viewModel.onFingerprintResult(
            activity.scanFingerprint(
                title = "Bật đăng nhập bằng vân tay",
                subtitle = "Đặt ngón tay đã đăng ký lên cảm biến",
                signature = request.signature,
            ),
        )
    }

    BiometricEnrollContent(
        state = state,
        onCodeChange = viewModel::onCodeChange,
        onVerify = viewModel::verify,
        onResend = viewModel::start,
        onBack = onBack,
        modifier = modifier,
    )
}

@Composable
private fun BiometricEnrollContent(
    state: BiometricEnrollUiState,
    onCodeChange: (String) -> Unit,
    onVerify: () -> Unit,
    onResend: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .imePadding()
            .verticalScroll(rememberScrollState()),
    ) {
        BrandHeader(
            title = "Đăng nhập bằng vân tay",
            subtitle = "Đăng nhập, xác nhận giao dịch nhanh trên thiết bị này.",
            onBack = onBack,
        )

        Column(
            modifier = Modifier
                .offset(y = -BrandHeaderOverlap)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 6.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_fingerprint),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(48.dp),
                    )
                    Spacer(Modifier.height(12.dp))

                    if (state.isStarting) {
                        CircularProgressIndicator(modifier = Modifier.size(28.dp), strokeWidth = 2.dp)
                        Text(
                            text = "Đang gửi mã OTP...",
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(top = 12.dp),
                        )
                        return@Column
                    }

                    Text(
                        text = "Nhập mã OTP đã gửi đến email của bạn, sau đó quét vân tay để hoàn tất.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                    if (state.recipient.isNotEmpty()) {
                        Text(
                            text = state.recipient,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }

                    Spacer(Modifier.height(24.dp))

                    OtpInput(
                        code = state.code,
                        onCodeChange = onCodeChange,
                        isError = state.error != null,
                        enabled = !state.isVerifying && !state.needsRestart,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    val message = state.error ?: state.info
                    if (message != null) {
                        Text(
                            text = message,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (state.error != null) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MaterialTheme.colorScheme.primary
                            },
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(top = 12.dp),
                        )
                    }

                    if (state.needsRestart) {
                        TextButton(onClick = onResend, enabled = state.canResend) { Text("Gửi mã mới") }
                    } else if (state.resendCountdown > 0) {
                        Text(
                            text = "Gửi lại mã sau ${formatCountdown(state.resendCountdown)}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 12.dp),
                        )
                    } else {
                        TextButton(onClick = onResend, enabled = state.canResend) { Text("Gửi lại mã") }
                    }

                    Button(
                        onClick = onVerify,
                        enabled = state.canVerify,
                        shape = ButtonShape,
                        modifier = Modifier
                            .padding(top = 12.dp)
                            .fillMaxWidth()
                            .height(52.dp),
                    ) {
                        if (state.isVerifying) {
                            CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                        } else {
                            Text("Xác nhận và quét vân tay", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }

            Text(
                text = "Vân tay được kiểm tra ngay trên điện thoại, ngân hàng không nhận và không lưu vân tay của bạn. " +
                    "Nếu bạn thêm vân tay mới vào máy, đăng nhập bằng vân tay sẽ tự tắt để bảo vệ tài khoản.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
            )

            Spacer(Modifier.navigationBarsPadding())
        }
    }
}

@Preview(showBackground = true, heightDp = 800)
@Composable
private fun BiometricEnrollPreview() {
    HydroTheme {
        BiometricEnrollContent(
            state = BiometricEnrollUiState(isStarting = false, recipient = "ng***@gmail.com", code = "12", resendCountdown = 40),
            onCodeChange = {},
            onVerify = {},
            onResend = {},
            onBack = {},
        )
    }
}
