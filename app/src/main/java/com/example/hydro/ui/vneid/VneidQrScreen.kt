package com.example.hydro.ui.vneid

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.hydro.ui.components.CameraPermissionMessage
import com.example.hydro.ui.components.CameraTopBar
import com.example.hydro.ui.components.QrCamera
import com.example.hydro.ui.components.StatusBarIcons
import com.example.hydro.ui.components.openAppSettings
import com.example.hydro.ui.components.rememberCameraPermission

/**
 * V1: quét QR ở mặt trước CCCD bằng camera sau. Bắt được QR thì gửi server, hiện số CCCD đã che và họ tên để khách
 * xác nhận đúng thẻ của mình rồi sang bước chụp khuôn mặt.
 */
@Composable
fun VneidQrScreen(
    onConfirmed: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: VneidQrViewModel = viewModel(),
) {
    val state = viewModel.uiState
    val context = LocalContext.current
    val permission = rememberCameraPermission()
    StatusBarIcons(darkIcons = false)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black),
    ) {
        if (permission.isGranted) {
            QrCamera(
                active = state.isScanning,
                onDetected = viewModel::onQrDetected,
                modifier = Modifier.fillMaxSize(),
            )
            // Khung ngắm
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(240.dp)
                    .border(3.dp, Color.White, RoundedCornerShape(16.dp)),
            )
        } else {
            CameraPermissionMessage(
                message = "Cần quyền camera để quét mã QR trên CCCD.",
                onRequestPermission = permission.request,
                onOpenSettings = { context.openAppSettings() },
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(24.dp),
            )
        }

        CameraTopBar(
            title = "Quét mã QR trên CCCD",
            onClose = onClose,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding(),
        )

        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val card = state.card
            if (card == null) {
                Text(
                    text = if (state.isSubmitting) "Đang kiểm tra thông tin..."
                    else "Đưa mã QR ở góc trên bên phải mặt trước CCCD vào khung.",
                    color = Color.White,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (state.isSubmitting) {
                    CircularProgressIndicator(color = Color.White, modifier = Modifier.align(Alignment.CenterHorizontally))
                }
                state.errorMessage?.let { message ->
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.errorContainer, RoundedCornerShape(12.dp))
                            .padding(12.dp),
                    ) {
                        Text(message, color = MaterialTheme.colorScheme.onErrorContainer)
                    }
                    OutlinedButton(onClick = viewModel::rescan, modifier = Modifier.fillMaxWidth()) {
                        Text("Quét lại", color = Color.White)
                    }
                }
            } else {
                VneidCard {
                    Text("Kiểm tra thông tin thẻ", style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold)
                    Text("Số CCCD: ${card.maskedIdNumber}")
                    Text("Họ tên: ${card.fullName}")
                    VneidPrimaryButton(text = "Đúng thẻ của tôi, tiếp tục", onClick = onConfirmed)
                    OutlinedButton(onClick = viewModel::rescan, modifier = Modifier.fillMaxWidth()) {
                        Text("Quét lại")
                    }
                }
            }
        }
    }
}
