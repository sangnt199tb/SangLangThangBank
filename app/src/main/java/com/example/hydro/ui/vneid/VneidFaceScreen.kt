package com.example.hydro.ui.vneid

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.hydro.data.ekyc.VneidCard
import com.example.hydro.ui.components.BrandHeader
import com.example.hydro.ui.components.BrandHeaderOverlap
import com.example.hydro.ui.facecapture.FaceCameraScreen
import com.example.hydro.ui.theme.HydroTheme

/** Nội dung điều khoản khách phải đồng ý trước khi chụp khuôn mặt (luồng VNeID). */
internal const val VNEID_BIOMETRIC_TERMS =
    "Tôi đồng ý để HUST Bank thu thập ảnh khuôn mặt của tôi và gửi cho hệ thống VNeID để đối chiếu với ảnh chân dung " +
        "trong cơ sở dữ liệu định danh, phục vụ việc mở tài khoản. Hồ sơ không thành công được xoá sau 30 ngày."

/** V2: đồng ý điều khoản, chụp khuôn mặt (camera trước), gửi ảnh. Xong thì sang bước chọn tên đăng nhập. */
@Composable
fun VneidFaceScreen(
    onCompleted: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: VneidFaceViewModel = viewModel(),
) {
    val state = viewModel.uiState

    LaunchedEffect(state.isDone) {
        if (state.isDone) {
            onCompleted()
            viewModel.onDoneHandled()
        }
    }

    if (state.isCameraOpen) {
        FaceCameraScreen(
            pendingPhoto = state.pendingPhoto,
            error = state.cameraError,
            onPhotoTaken = viewModel::onPhotoTaken,
            onCaptureError = viewModel::onCaptureError,
            onRetake = viewModel::retake,
            onConfirm = viewModel::upload,
            onClose = viewModel::closeCamera,
            modifier = modifier,
        )
        return
    }

    VneidFaceContent(
        state = state,
        onTermsChange = viewModel::onTermsChange,
        onCapture = viewModel::openCamera,
        onBack = onBack,
        modifier = modifier,
    )
}

@Composable
private fun VneidFaceContent(
    state: VneidFaceUiState,
    onTermsChange: (Boolean) -> Unit,
    onCapture: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState()),
    ) {
        BrandHeader(
            title = "Chụp ảnh khuôn mặt",
            subtitle = "Ảnh được gửi VNeID để đối chiếu sau khi bạn đồng ý chia sẻ thông tin.",
            onBack = onBack,
        )
        Column(
            modifier = Modifier
                .offset(y = -BrandHeaderOverlap)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            state.card?.let { card ->
                VneidCard {
                    Text("Thẻ đã quét", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    Text("Số CCCD: ${card.maskedIdNumber}")
                    Text("Họ tên: ${card.fullName}")
                }
            }
            VneidCard {
                Text("Điều khoản dữ liệu sinh trắc học", style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold)
                Row(verticalAlignment = Alignment.Top) {
                    Checkbox(
                        checked = state.termsAccepted,
                        onCheckedChange = onTermsChange,
                        enabled = !state.isUploading,
                    )
                    Text(
                        text = VNEID_BIOMETRIC_TERMS,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(top = 12.dp),
                    )
                }
                Text(
                    "Mẹo: nhìn thẳng, đủ sáng, không đeo kính râm hay khẩu trang.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                VneidError(state.errorMessage)
                VneidPrimaryButton(
                    text = if (state.errorMessage != null) "Chụp lại" else "Chụp ảnh khuôn mặt",
                    onClick = onCapture,
                    enabled = state.termsAccepted,
                    isLoading = state.isUploading,
                )
            }
            Spacer(Modifier.navigationBarsPadding())
        }
    }
}

@Preview(showBackground = true, heightDp = 900)
@Composable
private fun VneidFacePreview() {
    HydroTheme {
        VneidFaceContent(
            state = VneidFaceUiState(card = VneidCard("001******345", "NGUYỄN VĂN AN"), termsAccepted = true),
            onTermsChange = {},
            onCapture = {},
            onBack = {},
        )
    }
}
