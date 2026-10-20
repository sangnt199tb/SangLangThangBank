package com.example.hydro.ui.components

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Matrix
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import android.view.Surface
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.lifecycle.awaitInstance
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.hydro.R
import com.example.hydro.ui.idcapture.PixelBox
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// Các phần dùng chung cho màn camera chụp CCCD và màn camera chụp khuôn mặt.

private val ButtonShape = RoundedCornerShape(12.dp)

/** Tình trạng quyền camera. [request] hiện hộp thoại xin quyền của hệ thống. */
class CameraPermission(val isGranted: Boolean, val request: () -> Unit)

/** Quyền camera: mở màn là hỏi ngay, mỗi lần quay lại app (ví dụ từ Cài đặt) thì kiểm tra lại. */
@Composable
fun rememberCameraPermission(): CameraPermission {
    val context = LocalContext.current
    var isGranted by remember { mutableStateOf(context.hasCameraPermission()) }
    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted -> isGranted = granted }

    LaunchedEffect(Unit) {
        if (!isGranted) launcher.launch(Manifest.permission.CAMERA)
    }
    LifecycleResumeEffect(Unit) {
        isGranted = context.hasCameraPermission()
        onPauseOrDispose { }
    }
    return CameraPermission(isGranted) { launcher.launch(Manifest.permission.CAMERA) }
}

/** Camera đang mở: [preview] để hiện hình xem trước, [imageCapture] để chụp. */
class CameraSession(val preview: Preview, val imageCapture: ImageCapture)

/**
 * Mở camera và tự bật/tắt theo vòng đời màn hình. [cameraSelector] chọn camera sau (chụp thẻ)
 * hay camera trước (chụp mặt). Chỉ bật camera khi [hasPermission].
 *
 * Hướng ảnh chụp được cố định theo hướng màn hình, nên ảnh luôn đúng chiều với hình xem trước.
 * (Không dùng `LifecycleCameraController` vì nó tự đổi hướng ảnh theo cảm biến nghiêng của máy:
 * cầm máy chĩa xuống bàn để chụp thẻ là cảm biến dễ tưởng máy đang nằm ngang, ảnh bị xoay 90°.)
 */
@Composable
fun rememberCameraSession(cameraSelector: CameraSelector, hasPermission: Boolean): CameraSession {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    // Xoay màn hình thì Activity được tạo lại, nên hướng lấy lúc này luôn là hướng hiện tại
    val displayRotation = LocalView.current.display?.rotation ?: Surface.ROTATION_0
    val session = remember(displayRotation) {
        CameraSession(
            preview = Preview.Builder().setTargetRotation(displayRotation).build(),
            imageCapture = ImageCapture.Builder().setTargetRotation(displayRotation).build(),
        )
    }

    LaunchedEffect(lifecycleOwner, cameraSelector, hasPermission, session) {
        if (!hasPermission) return@LaunchedEffect
        val provider = ProcessCameraProvider.awaitInstance(context)
        try {
            provider.bindToLifecycle(lifecycleOwner, cameraSelector, session.preview, session.imageCapture)
            awaitCancellation() // giữ camera mở đến khi rời màn
        } catch (e: IllegalArgumentException) {
            // Máy không có camera cần dùng (ví dụ không có camera trước): màn hình sẽ để đen
        } finally {
            provider.unbind(session.preview, session.imageCapture)
        }
    }
    return session
}

/** Hình xem trước camera. Phóng ảnh phủ kín ô (FILL_CENTER), khớp với phép tính trong `cropBoxInImage`. */
@Composable
fun CameraPreview(session: CameraSession, modifier: Modifier = Modifier) {
    AndroidView(
        factory = { ctx ->
            PreviewView(ctx).apply {
                scaleType = PreviewView.ScaleType.FILL_CENTER
                session.preview.setSurfaceProvider(surfaceProvider)
            }
        },
        modifier = modifier,
    )
}

/**
 * Chụp một ảnh. [process] (xoay, cắt, thu nhỏ...) là việc nặng nên chạy ở luồng nền,
 * xong thì trả ảnh qua [onPhoto]. Lỗi thì gọi [onFailure].
 */
fun ImageCapture.takePhoto(
    context: Context,
    scope: CoroutineScope,
    process: (ImageProxy) -> ImageBitmap,
    onPhoto: (ImageBitmap) -> Unit,
    onFailure: () -> Unit,
) {
    takePicture(
        ContextCompat.getMainExecutor(context),
        object : ImageCapture.OnImageCapturedCallback() {
            override fun onCaptureSuccess(image: ImageProxy) {
                scope.launch {
                    val photo = try {
                        withContext(Dispatchers.Default) {
                            try {
                                process(image)
                            } finally {
                                image.close()
                            }
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        null
                    }
                    if (photo != null) onPhoto(photo) else onFailure()
                }
            }

            override fun onError(exception: ImageCaptureException) {
                onFailure()
            }
        },
    )
}

/**
 * Ảnh camera trả về → ảnh dùng được: xoay cho đứng, cắt theo vùng [cropBox] tính trên ảnh đã xoay,
 * rồi thu nhỏ về chiều rộng tối đa [maxWidth] cho đỡ tốn bộ nhớ.
 */
fun ImageProxy.toCroppedPhoto(
    maxWidth: Int,
    cropBox: (imageWidth: Int, imageHeight: Int) -> PixelBox,
): ImageBitmap {
    val source = toBitmap()
    val rotation = imageInfo.rotationDegrees
    val upright = if (rotation == 0) {
        source
    } else {
        Bitmap.createBitmap(
            source, 0, 0, source.width, source.height,
            Matrix().apply { postRotate(rotation.toFloat()) }, true,
        )
    }

    val crop = cropBox(upright.width, upright.height)
    val cropped = if (crop.width < 1f || crop.height < 1f) {
        upright // Trường hợp hiếm: khung nằm ngoài ảnh thì giữ nguyên ảnh
    } else {
        Bitmap.createBitmap(upright, crop.left.toInt(), crop.top.toInt(), crop.width.toInt(), crop.height.toInt())
    }

    val result = if (cropped.width > maxWidth) {
        val height = cropped.height * maxWidth / cropped.width
        Bitmap.createScaledBitmap(cropped, maxWidth, height, true)
    } else {
        cropped
    }
    return result.asImageBitmap()
}

/** Thanh trên cùng màn camera: nút đóng bên trái, tiêu đề ở giữa. */
@Composable
fun CameraTopBar(title: String, onClose: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 4.dp, vertical = 4.dp),
    ) {
        IconButton(onClick = onClose) {
            Icon(
                painter = painterResource(R.drawable.ic_close),
                contentDescription = "Đóng camera",
                tint = Color.White,
            )
        }
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = Color.White,
            textAlign = TextAlign.Center,
            modifier = Modifier.weight(1f),
        )
        // Ô trống cùng cỡ nút đóng để tiêu đề nằm chính giữa
        Spacer(Modifier.size(48.dp))
    }
}

/**
 * Phần dưới màn camera: thông báo lỗi, rồi nút chụp (khi [showShutter])
 * hoặc hai nút "Chụp lại" / "Dùng ảnh này" (khi [isReviewing] ảnh vừa chụp).
 */
@Composable
fun CameraBottomBar(
    error: String?,
    isReviewing: Boolean,
    showShutter: Boolean,
    isCapturing: Boolean,
    onShutter: () -> Unit,
    onRetake: () -> Unit,
    onConfirm: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(start = 24.dp, end = 24.dp, bottom = 32.dp),
    ) {
        if (error != null) {
            Text(
                text = error,
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White,
                modifier = Modifier
                    .background(MaterialTheme.colorScheme.error, RoundedCornerShape(8.dp))
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            )
        }

        if (isReviewing) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton(
                    onClick = onRetake,
                    shape = ButtonShape,
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp),
                ) {
                    Text("Chụp lại", fontWeight = FontWeight.SemiBold)
                }
                Button(
                    onClick = onConfirm,
                    shape = ButtonShape,
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp),
                ) {
                    Text("Dùng ảnh này", fontWeight = FontWeight.SemiBold)
                }
            }
        } else if (showShutter) {
            ShutterButton(isCapturing = isCapturing, onClick = onShutter)
        }
    }
}

/** Nút chụp tròn kiểu camera điện thoại. */
@Composable
private fun ShutterButton(isCapturing: Boolean, onClick: () -> Unit) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(76.dp)
            .border(4.dp, Color.White, CircleShape)
            .padding(8.dp)
            .clip(CircleShape)
            .background(if (isCapturing) Color.White.copy(alpha = 0.5f) else Color.White)
            .clickable(enabled = !isCapturing, onClickLabel = "Chụp ảnh", onClick = onClick),
    ) {
        if (isCapturing) {
            CircularProgressIndicator(
                color = MaterialTheme.colorScheme.primary,
                strokeWidth = 3.dp,
                modifier = Modifier.size(28.dp),
            )
        }
    }
}

/** Hiện khi chưa có quyền camera. [message] giải thích vì sao cần quyền. */
@Composable
fun CameraPermissionMessage(
    message: String,
    onRequestPermission: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = modifier,
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = Color.White,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(12.dp))
        Button(onClick = onRequestPermission, shape = ButtonShape) {
            Text("Cấp quyền camera")
        }
        // Nếu khách đã chọn "Không hỏi lại", hệ thống sẽ không hiện hộp thoại nữa: phải vào Cài đặt
        TextButton(onClick = onOpenSettings) {
            Text("Mở Cài đặt", color = Color.White)
        }
    }
}

private fun Context.hasCameraPermission(): Boolean =
    ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED

/** Mở trang thông tin app trong Cài đặt, nơi khách tự bật quyền camera. */
fun Context.openAppSettings() {
    startActivity(
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
    )
}
