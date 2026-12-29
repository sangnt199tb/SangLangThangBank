package com.example.hydro.ui.vneidlink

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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.hydro.ui.components.BrandHeader
import com.example.hydro.ui.components.BrandHeaderOverlap
import com.example.hydro.ui.otp.OtpInput
import com.example.hydro.ui.otp.formatCountdown
import com.example.hydro.ui.theme.HydroTheme

private val ButtonShape = RoundedCornerShape(12.dp)

/**
 * Màn nhập OTP liên kết VNeID. [onLinked] được gọi khi liên kết xong (đã đăng nhập), [onBack] khi quay lại màn đăng nhập.
 */
@Composable
fun VneidLinkScreen(
    onLinked: () -> Unit,
    onDeviceVerificationRequired: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: VneidLinkViewModel = viewModel(),
) {
    val state = viewModel.uiState

    LaunchedEffect(state.isLinked) {
        if (state.isLinked) onLinked()
    }

    LaunchedEffect(state.needsDeviceVerification) {
        if (state.needsDeviceVerification) onDeviceVerificationRequired()
    }

    VneidLinkContent(
        state = state,
        onCodeChange = viewModel::onCodeChange,
        onVerify = viewModel::verify,
        onResend = viewModel::resend,
        onBack = onBack,
        modifier = modifier,
    )
}

@Composable
private fun VneidLinkContent(
    state: VneidLinkUiState,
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
            title = "Liên kết VNeID",
            subtitle = "Lần đầu đăng nhập bằng VNeID: xác nhận bạn là chủ tài khoản HUST Bank.",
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
                    if (state.isExpired) {
                        Text(
                            text = "Phiên liên kết đã hết. Vui lòng đăng nhập bằng VNeID lại.",
                            style = MaterialTheme.typography.bodyMedium,
                            textAlign = TextAlign.Center,
                        )
                        Button(
                            onClick = onBack,
                            shape = ButtonShape,
                            modifier = Modifier
                                .padding(top = 16.dp)
                                .fillMaxWidth()
                                .height(52.dp),
                        ) {
                            Text("Về màn đăng nhập", fontWeight = FontWeight.SemiBold)
                        }
                        return@Column
                    }

                    Text(
                        text = "Mã OTP đã được gửi đến email bạn đăng ký với ngân hàng",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                    Text(
                        text = state.recipient,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(top = 4.dp),
                    )

                    Spacer(Modifier.height(24.dp))

                    OtpInput(
                        code = state.code,
                        onCodeChange = onCodeChange,
                        isError = state.error != null,
                        enabled = !state.isVerifying,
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

                    if (state.resendCountdown > 0) {
                        Text(
                            text = "Gửi lại mã sau ${formatCountdown(state.resendCountdown)}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 12.dp),
                        )
                    } else {
                        TextButton(onClick = onResend, enabled = state.canResend) {
                            Text(if (state.isResending) "Đang gửi..." else "Gửi lại mã")
                        }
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
                            Text("Xác nhận", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }

            Text(
                text = "Mỗi tài khoản HUST Bank chỉ liên kết được với một tài khoản VNeID. " +
                    "Không chia sẻ mã OTP cho bất kỳ ai, kể cả nhân viên ngân hàng.",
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
private fun VneidLinkPreview() {
    HydroTheme {
        VneidLinkContent(
            state = VneidLinkUiState(recipient = "ng***@gmail.com", code = "123", resendCountdown = 45),
            onCodeChange = {},
            onVerify = {},
            onResend = {},
            onBack = {},
        )
    }
}
