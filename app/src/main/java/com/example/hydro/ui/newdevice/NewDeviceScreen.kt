package com.example.hydro.ui.newdevice

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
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
import com.example.hydro.ui.facecapture.FaceCameraScreen
import com.example.hydro.ui.otp.OtpInput
import com.example.hydro.ui.otp.formatCountdown
import com.example.hydro.ui.theme.HydroTheme

private val ButtonShape = RoundedCornerShape(12.dp)

/**
 * Màn xác thực thiết bị mới: thông báo, nhập OTP email, chụp khuôn mặt.
 * [onLoggedIn]: xác thực xong, đã đăng nhập. [onPasswordChangeRequired]: xác thực xong, phải đổi mật khẩu tạm.
 * [onBack]: về màn đăng nhập.
 */
@Composable
fun NewDeviceScreen(
    onLoggedIn: () -> Unit,
    onPasswordChangeRequired: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: NewDeviceViewModel = viewModel(),
) {
    val state = viewModel.uiState

    LaunchedEffect(state.isLoggedIn, state.needsPasswordChange) {
        if (state.isLoggedIn) {
            onLoggedIn()
            viewModel.onNavigated()
        } else if (state.needsPasswordChange) {
            onPasswordChangeRequired()
            viewModel.onNavigated()
        }
    }

    if (state.isCameraOpen) {
        FaceCameraScreen(
            pendingPhoto = state.pendingPhoto,
            error = state.cameraError,
            onPhotoTaken = viewModel::onPhotoTaken,
            onCaptureError = viewModel::onCaptureError,
            onRetake = viewModel::retake,
            onConfirm = viewModel::uploadFace,
            onClose = viewModel::closeCamera,
            modifier = modifier,
        )
        return
    }

    if (state.showNotice) {
        AlertDialog(
            onDismissRequest = viewModel::dismissNotice,
            title = { Text("Đăng nhập trên thiết bị mới") },
            text = {
                Text(
                    "Bạn đang đăng nhập HUST Bank trên một thiết bị khác thiết bị đang dùng. Để bảo vệ tài khoản, " +
                        "vui lòng nhập mã OTP gửi tới email ${state.recipient} và xác thực khuôn mặt.\n\n" +
                        "Sau khi xác thực, thiết bị cũ sẽ bị đăng xuất. Mỗi tài khoản chỉ dùng được trên một thiết bị.",
                )
            },
            confirmButton = {
                TextButton(onClick = viewModel::dismissNotice) { Text("Tiếp tục") }
            },
        )
    }

    NewDeviceContent(
        state = state,
        onCodeChange = viewModel::onCodeChange,
        onVerify = viewModel::verifyOtp,
        onResend = viewModel::resend,
        onCapture = viewModel::openCamera,
        onBack = onBack,
        modifier = modifier,
    )
}

@Composable
private fun NewDeviceContent(
    state: NewDeviceUiState,
    onCodeChange: (String) -> Unit,
    onVerify: () -> Unit,
    onResend: () -> Unit,
    onCapture: () -> Unit,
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
            title = "Xác thực thiết bị mới",
            subtitle = "Bảo vệ tài khoản khi bạn đổi điện thoại hoặc cài lại ứng dụng.",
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
                            text = "Phiên xác thực thiết bị đã hết. Vui lòng đăng nhập lại.",
                            style = MaterialTheme.typography.bodyMedium,
                            textAlign = TextAlign.Center,
                        )
                        PrimaryButton(text = "Về màn đăng nhập", onClick = onBack, modifier = Modifier.padding(top = 16.dp))
                        return@Column
                    }

                    StepIndicator(step = state.step)
                    Spacer(Modifier.height(20.dp))

                    when (state.step) {
                        NewDeviceStep.OTP -> OtpStep(state, onCodeChange, onVerify, onResend)
                        NewDeviceStep.FACE -> FaceStep(state, onCapture)
                    }
                }
            }

            Text(
                text = "Không phải bạn đang đăng nhập? Hãy gọi tổng đài HUST Bank để khoá tài khoản ngay. " +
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

/** Hai bước: 1 OTP email, 2 khuôn mặt. */
@Composable
private fun StepIndicator(step: NewDeviceStep) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        StepDot(number = 1, label = "Mã OTP", active = true, done = step == NewDeviceStep.FACE)
        Spacer(Modifier.width(24.dp))
        StepDot(number = 2, label = "Khuôn mặt", active = step == NewDeviceStep.FACE, done = false)
    }
}

@Composable
private fun StepDot(number: Int, label: String, active: Boolean, done: Boolean) {
    val color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(
            modifier = Modifier
                .size(28.dp)
                .background(color, CircleShape),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                text = if (done) "✓" else number.toString(),
                color = MaterialTheme.colorScheme.onPrimary,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
            color = if (active) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 8.dp),
        )
    }
}

@Composable
private fun OtpStep(
    state: NewDeviceUiState,
    onCodeChange: (String) -> Unit,
    onVerify: () -> Unit,
    onResend: () -> Unit,
) {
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

    Message(state)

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

    PrimaryButton(
        text = "Xác nhận",
        onClick = onVerify,
        enabled = state.canVerify,
        isLoading = state.isVerifying,
        modifier = Modifier.padding(top = 12.dp),
    )
}

@Composable
private fun FaceStep(state: NewDeviceUiState, onCapture: () -> Unit) {
    Text(
        text = "Chụp ảnh khuôn mặt để đối chiếu với ảnh bạn đã cung cấp khi mở tài khoản.",
        style = MaterialTheme.typography.bodyMedium,
        textAlign = TextAlign.Center,
    )
    Text(
        text = "Đứng nơi đủ sáng, không đeo kính râm, khẩu trang; giữ khuôn mặt trong khung.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        modifier = Modifier.padding(top = 8.dp),
    )

    Message(state)

    if (state.isUploading) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(top = 20.dp),
        ) {
            CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
            Text(
                text = "Đang xác thực khuôn mặt...",
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(start = 12.dp),
            )
        }
    } else {
        PrimaryButton(
            text = if (state.error != null) "Chụp lại" else "Chụp khuôn mặt",
            onClick = onCapture,
            modifier = Modifier.padding(top = 20.dp),
        )
    }
}

@Composable
private fun Message(state: NewDeviceUiState) {
    val message = state.error ?: state.info ?: return
    Text(
        text = message,
        style = MaterialTheme.typography.bodySmall,
        color = if (state.error != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
        textAlign = TextAlign.Center,
        modifier = Modifier.padding(top = 12.dp),
    )
}

@Composable
private fun PrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    isLoading: Boolean = false,
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        shape = ButtonShape,
        modifier = modifier
            .fillMaxWidth()
            .height(52.dp),
    ) {
        if (isLoading) {
            CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
        } else {
            Text(text, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Preview(showBackground = true, heightDp = 800)
@Composable
private fun NewDeviceOtpPreview() {
    HydroTheme {
        NewDeviceContent(
            state = NewDeviceUiState(recipient = "ng***@gmail.com", code = "123", resendCountdown = 45, showNotice = false),
            onCodeChange = {},
            onVerify = {},
            onResend = {},
            onCapture = {},
            onBack = {},
        )
    }
}

@Preview(showBackground = true, heightDp = 800)
@Composable
private fun NewDeviceFacePreview() {
    HydroTheme {
        NewDeviceContent(
            state = NewDeviceUiState(
                step = NewDeviceStep.FACE,
                showNotice = false,
                error = "Khuôn mặt chưa khớp với ảnh trên CCCD. Bạn còn 2 lần thử.",
            ),
            onCodeChange = {},
            onVerify = {},
            onResend = {},
            onCapture = {},
            onBack = {},
        )
    }
}
