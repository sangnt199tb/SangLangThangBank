package com.example.hydro.ui.facecapture

import androidx.camera.core.CameraSelector
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.hydro.ui.components.CameraBottomBar
import com.example.hydro.ui.components.CameraPermissionMessage
import com.example.hydro.ui.components.CameraPreview
import com.example.hydro.ui.components.CameraTopBar
import com.example.hydro.ui.components.StatusBarIcons
import com.example.hydro.ui.components.openAppSettings
import com.example.hydro.ui.components.rememberCameraPermission
import com.example.hydro.ui.components.rememberCameraSession
import com.example.hydro.ui.components.takePhoto
import com.example.hydro.ui.components.toCroppedPhoto
import com.example.hydro.ui.idcapture.PixelBox
import com.example.hydro.ui.idcapture.cropBoxInImage
import com.example.hydro.ui.theme.HydroTheme

/** Ảnh khuôn mặt thu nhỏ về chiều rộng này: đủ cho việc so khớp mà không tốn bộ nhớ. */
private const val MAX_SELFIE_WIDTH = 720

/** Cắt rộng hơn khung oval một chút (theo tỉ lệ kích thước khung) để giữ đủ cằm, tóc, hai tai. */
private const val SELFIE_CROP_MARGIN = 0.15f

/** Hình oval, dùng để cắt ảnh xem lại cho khớp với khung. */
private val OvalShape = GenericShape { size, _ -> addOval(Rect(Offset.Zero, size)) }

/**
 * Màn camera trước chụp ảnh khuôn mặt: khung oval, nút chụp, rồi xem lại ảnh vừa chụp.
 * Tự xin quyền camera khi mở. Ảnh trả về qua [onPhotoTaken] đã được cắt quanh khung oval.
 */
@Composable
fun FaceCameraScreen(
    pendingPhoto: ImageBitmap?,
    error: String?,
    onPhotoTaken: (ImageBitmap) -> Unit,
    onCaptureError: (String) -> Unit,
    onRetake: () -> Unit,
    onConfirm: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val permission = rememberCameraPermission()
    val camera = rememberCameraSession(CameraSelector.DEFAULT_FRONT_CAMERA, permission.isGranted)

    var isCapturing by remember { mutableStateOf(false) }

    FaceCameraContent(
        pendingPhoto = pendingPhoto,
        error = error,
        hasPermission = permission.isGranted,
        isCapturing = isCapturing,
        cameraPreview = { previewModifier -> CameraPreview(camera, previewModifier) },
        onShutter = { viewWidth, viewHeight ->
            isCapturing = true
            camera.imageCapture.takePhoto(
                context = context,
                scope = scope,
                process = { image ->
                    // Khung oval nằm giữa theo chiều ngang, nên dù hình xem trước camera trước bị lật
                    // như soi gương thì vùng cắt vẫn đúng
                    image.toCroppedPhoto(MAX_SELFIE_WIDTH) { imageWidth, imageHeight ->
                        cropBoxInImage(
                            imageWidth = imageWidth,
                            imageHeight = imageHeight,
                            viewWidth = viewWidth,
                            viewHeight = viewHeight,
                            frame = faceFrameBox(viewWidth, viewHeight),
                            margin = SELFIE_CROP_MARGIN,
                        )
                    }
                },
                onPhoto = { photo ->
                    isCapturing = false
                    onPhotoTaken(photo)
                },
                onFailure = {
                    isCapturing = false
                    onCaptureError("Không chụp được ảnh. Vui lòng thử lại.")
                },
            )
        },
        onRetake = onRetake,
        onConfirm = onConfirm,
        onClose = onClose,
        onRequestPermission = permission.request,
        onOpenSettings = { context.openAppSettings() },
        modifier = modifier,
    )
}

@Composable
private fun FaceCameraContent(
    pendingPhoto: ImageBitmap?,
    error: String?,
    hasPermission: Boolean,
    isCapturing: Boolean,
    cameraPreview: @Composable (Modifier) -> Unit,
    onShutter: (viewWidth: Float, viewHeight: Float) -> Unit,
    onRetake: () -> Unit,
    onConfirm: () -> Unit,
    onClose: () -> Unit,
    onRequestPermission: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // Nền camera tối nên icon thanh trạng thái màu trắng
    StatusBarIcons(darkIcons = false)

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black),
    ) {
        val density = LocalDensity.current
        val viewWidth = constraints.maxWidth.toFloat()
        val viewHeight = constraints.maxHeight.toFloat()
        val frame = faceFrameBox(viewWidth, viewHeight)
        val frameTop = with(density) { frame.top.toDp() }
        val frameBottom = with(density) { frame.bottom.toDp() }
        val frameLeft = with(density) { frame.left.toDp() }
        val frameWidth = with(density) { frame.width.toDp() }
        val frameHeight = with(density) { frame.height.toDp() }
        val isReviewing = pendingPhoto != null

        if (hasPermission) {
            cameraPreview(Modifier.fillMaxSize())
        }

        if (pendingPhoto != null) {
            Image(
                bitmap = pendingPhoto,
                contentDescription = "Ảnh khuôn mặt vừa chụp",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .offset(x = frameLeft, y = frameTop)
                    .size(frameWidth, frameHeight)
                    .clip(OvalShape),
            )
        }

        // Lớp phủ vẽ sau ảnh để viền trắng của khung nằm đè lên ảnh
        OvalOverlay(frame = frame, dimAlpha = if (isReviewing) 0.9f else 0.6f)

        CameraTopBar(title = "Chụp ảnh khuôn mặt", onClose = onClose)

        // Hướng dẫn phía trên khung
        Text(
            text = when {
                !hasPermission -> ""
                isReviewing -> "Kiểm tra ảnh: rõ mặt, đủ sáng, không bị che khuất"
                else -> "Nhìn thẳng vào camera, đưa khuôn mặt vào giữa khung"
            },
            style = MaterialTheme.typography.bodyLarge,
            color = Color.White,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .offset(y = frameTop - 64.dp)
                .padding(horizontal = 32.dp),
        )

        // Nhắc lưu ý ngắn phía dưới khung
        if (hasPermission && !isReviewing) {
            Text(
                text = "Không đeo kính, khẩu trang, mũ",
                style = MaterialTheme.typography.labelLarge,
                color = Color.White,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .offset(y = frameBottom + 16.dp)
                    .background(Color.White.copy(alpha = 0.2f), CircleShape)
                    .padding(horizontal = 14.dp, vertical = 6.dp),
            )
        }

        if (!hasPermission) {
            CameraPermissionMessage(
                message = "Ứng dụng cần quyền truy cập camera để chụp ảnh khuôn mặt.",
                onRequestPermission = onRequestPermission,
                onOpenSettings = onOpenSettings,
                modifier = Modifier
                    .offset(x = frameLeft, y = frameTop)
                    .size(frameWidth, frameHeight)
                    .padding(16.dp),
            )
        }

        CameraBottomBar(
            error = error,
            isReviewing = isReviewing,
            showShutter = hasPermission,
            isCapturing = isCapturing,
            onShutter = { onShutter(viewWidth, viewHeight) },
            onRetake = onRetake,
            onConfirm = onConfirm,
            modifier = Modifier.align(Alignment.BottomCenter),
        )
    }
}

/** Lớp phủ tối, khoét một ô oval trong suốt đúng vị trí [frame] và viền trắng quanh ô. */
@Composable
private fun OvalOverlay(frame: PixelBox, dimAlpha: Float) {
    Canvas(
        modifier = Modifier
            .fillMaxSize()
            // Vẽ ra lớp riêng thì BlendMode.Clear mới khoét thủng được lớp phủ
            .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen),
    ) {
        val topLeft = Offset(frame.left, frame.top)
        val frameSize = Size(frame.width, frame.height)

        drawRect(Color.Black.copy(alpha = dimAlpha))
        drawOval(
            color = Color.Transparent,
            topLeft = topLeft,
            size = frameSize,
            blendMode = BlendMode.Clear,
        )
        drawOval(
            color = Color.White,
            topLeft = topLeft,
            size = frameSize,
            style = Stroke(width = 3.dp.toPx()),
        )
    }
}

@Preview(showBackground = true, heightDp = 800)
@Composable
private fun FaceCameraPreview() {
    HydroTheme {
        FaceCameraContent(
            pendingPhoto = null,
            error = null,
            hasPermission = true,
            isCapturing = false,
            // Preview trong Android Studio không có camera thật: dùng nền xám thay thế
            cameraPreview = { Box(it.background(Color(0xFF5A5A5A))) },
            onShutter = { _, _ -> },
            onRetake = {},
            onConfirm = {},
            onClose = {},
            onRequestPermission = {},
            onOpenSettings = {},
        )
    }
}
