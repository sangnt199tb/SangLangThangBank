package com.example.hydro.ui.facecapture

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.hydro.R
import com.example.hydro.ui.components.BrandHeader
import com.example.hydro.ui.components.BrandHeaderOverlap
import com.example.hydro.ui.theme.HydroTheme

private val ButtonShape = RoundedCornerShape(12.dp)
private val CardShape = RoundedCornerShape(20.dp)
private val PhotoShape = RoundedCornerShape(12.dp)

/**
 * Màn chụp ảnh khuôn mặt để so khớp với ảnh chân dung trong chip CCCD.
 * Bấm nút chụp thì mở camera trước ngay trong màn này.
 * [onCompleted] được gọi khi khuôn mặt khớp, [onBack] khi bấm quay lại (cũng dùng để quét lại chip).
 */
@Composable
fun FaceCaptureScreen(
    onCompleted: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: FaceCaptureViewModel = viewModel(),
) {
    val state = viewModel.uiState

    LaunchedEffect(state.isCompleted) {
        if (state.isCompleted) {
            onCompleted()
            viewModel.onCompletedHandled()
        }
    }

    if (state.isCameraOpen) {
        // Đang mở camera: nút Back của điện thoại chỉ đóng camera, không thoát màn
        BackHandler { viewModel.closeCamera() }
        FaceCameraScreen(
            pendingPhoto = state.pendingPhoto,
            error = state.cameraError,
            onPhotoTaken = viewModel::onPhotoTaken,
            onCaptureError = viewModel::onCaptureError,
            onRetake = viewModel::retake,
            onConfirm = viewModel::confirmPhoto,
            onClose = viewModel::closeCamera,
            modifier = modifier,
        )
    } else {
        FaceCaptureContent(
            state = state,
            onOpenCamera = viewModel::openCamera,
            onContinue = viewModel::continueNext,
            onBack = onBack,
            modifier = modifier,
        )
    }
}

@Composable
private fun FaceCaptureContent(
    state: FaceCaptureUiState,
    onOpenCamera: () -> Unit,
    onContinue: () -> Unit,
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
            title = "Xác thực khuôn mặt",
            subtitle = "Chụp ảnh khuôn mặt để đối chiếu với ảnh chân dung trong chip CCCD.",
            onBack = onBack,
        )

        Column(
            modifier = Modifier
                .offset(y = -BrandHeaderOverlap)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (!state.hasChipData) {
                MissingChipCard(onBack = onBack)
            } else {
                Card(
                    shape = CardShape,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 6.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                            PortraitBox(portrait = state.portrait, modifier = Modifier.weight(1f))
                            SelfieBox(
                                selfie = state.selfie,
                                enabled = state.canCapture,
                                onClick = onOpenCamera,
                                modifier = Modifier.weight(1f),
                            )
                        }

                        Spacer(Modifier.height(16.dp))
                        MatchStatus(state)
                        Spacer(Modifier.height(16.dp))

                        if (state.isMatched) {
                            Button(
                                onClick = onContinue,
                                shape = ButtonShape,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(52.dp),
                            ) {
                                Text("Tiếp tục", fontWeight = FontWeight.SemiBold)
                            }
                        } else {
                            Button(
                                onClick = onOpenCamera,
                                enabled = state.canCapture,
                                shape = ButtonShape,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(52.dp),
                            ) {
                                Text(
                                    text = if (state.selfie == null) "Chụp ảnh khuôn mặt" else "Chụp lại",
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                    }
                }

                CaptureTips()

                Text(
                    text = "(Bản demo: so khớp giả lập, chưa kiểm tra người thật)",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_shield),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "Ảnh khuôn mặt chỉ dùng để xác minh danh tính khi mở tài khoản.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
            }

            Spacer(Modifier.navigationBarsPadding())
        }
    }
}

/** Ô ảnh chân dung đọc từ chip (tỉ lệ 3×4 như trên thẻ). Bản giả lập chưa có ảnh nên hiện hình người. */
@Composable
private fun PortraitBox(portrait: ImageBitmap?, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme

    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = modifier) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(3f / 4f)
                .clip(PhotoShape)
                .background(colors.primaryContainer),
        ) {
            if (portrait != null) {
                Image(
                    bitmap = portrait,
                    contentDescription = "Ảnh chân dung trong chip CCCD",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Icon(
                    painter = painterResource(R.drawable.ic_person),
                    contentDescription = null,
                    tint = colors.onPrimaryContainer,
                    modifier = Modifier.size(56.dp),
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = "Ảnh trong chip",
            style = MaterialTheme.typography.labelLarge,
            color = colors.onSurfaceVariant,
        )
    }
}

/** Ô ảnh khuôn mặt khách chụp. Chưa chụp thì bấm vào để mở camera. */
@Composable
private fun SelfieBox(
    selfie: ImageBitmap?,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme

    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = modifier) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(3f / 4f)
                .clip(PhotoShape)
                .background(colors.primaryContainer.copy(alpha = 0.35f))
                .clickable(enabled = enabled, onClickLabel = "Chụp ảnh khuôn mặt", onClick = onClick),
        ) {
            if (selfie != null) {
                Image(
                    bitmap = selfie,
                    contentDescription = "Ảnh khuôn mặt vừa chụp",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(52.dp)
                            .background(colors.primary, CircleShape),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_face),
                            contentDescription = null,
                            tint = colors.onPrimary,
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "Chạm để chụp",
                        style = MaterialTheme.typography.labelLarge,
                        color = colors.primary,
                    )
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = "Ảnh bạn chụp",
            style = MaterialTheme.typography.labelLarge,
            color = colors.onSurfaceVariant,
        )
    }
}

/** Dòng trạng thái dưới hai ảnh: đang so khớp, đã khớp, lỗi, hoặc lời nhắc. */
@Composable
private fun MatchStatus(state: FaceCaptureUiState) {
    val colors = MaterialTheme.colorScheme

    // Giữ chiều cao tối thiểu để giao diện không bị giật khi đổi trạng thái
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 40.dp),
    ) {
        when {
            state.isMatching -> Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(10.dp))
                Text(
                    text = "Đang so khớp khuôn mặt...",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant,
                )
            }

            state.isMatched -> Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    painter = painterResource(R.drawable.ic_check_circle),
                    contentDescription = null,
                    tint = colors.primary,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "Khuôn mặt khớp với ảnh trong chip CCCD",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.primary,
                )
            }

            state.error != null -> Text(
                text = state.error,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.error,
                textAlign = TextAlign.Center,
            )

            else -> Text(
                text = "Chụp ảnh khuôn mặt của bạn để so khớp với ảnh trong chip.",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun CaptureTips() {
    val tips = listOf(
        "Tháo kính, khẩu trang, mũ. Không để tóc che trán, mắt hay tai.",
        "Chụp ở nơi đủ sáng, ánh sáng chiếu từ phía trước, tránh đứng ngược sáng.",
        "Nhìn thẳng vào camera, giữ khuôn mặt nằm trọn trong khung oval.",
        "Người mở tài khoản phải tự chụp, không dùng ảnh in hay ảnh trên màn hình khác.",
    )
    Column(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface, CardShape)
            .padding(20.dp),
    ) {
        Text(
            text = "Lưu ý khi chụp",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
        )
        tips.forEach { tip ->
            Row {
                Icon(
                    painter = painterResource(R.drawable.ic_check),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .padding(top = 2.dp)
                        .size(16.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = tip,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** Hiện khi không còn dữ liệu chip trong bộ nhớ. */
@Composable
private fun MissingChipCard(onBack: () -> Unit) {
    Card(
        shape = CardShape,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 6.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(20.dp),
        ) {
            Text(
                text = "Phiên xác thực đã hết. Vui lòng quét lại chip CCCD.",
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(16.dp))
            Button(
                onClick = onBack,
                shape = ButtonShape,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
            ) {
                Text("Quét lại chip", fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Preview(showBackground = true, heightDp = 1100)
@Composable
private fun FaceCapturePreview() {
    HydroTheme {
        FaceCaptureContent(
            state = FaceCaptureUiState(),
            onOpenCamera = {},
            onContinue = {},
            onBack = {},
        )
    }
}

@Preview(showBackground = true, heightDp = 1100)
@Composable
private fun FaceCaptureNotMatchedPreview() {
    HydroTheme {
        FaceCaptureContent(
            state = FaceCaptureUiState(error = "Khuôn mặt chưa khớp với ảnh trên CCCD. Bạn còn 3 lần thử."),
            onOpenCamera = {},
            onContinue = {},
            onBack = {},
        )
    }
}
