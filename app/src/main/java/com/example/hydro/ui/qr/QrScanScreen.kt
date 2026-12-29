package com.example.hydro.ui.qr

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.hydro.data.qr.VietQrData
import com.example.hydro.ui.components.CameraPermissionMessage
import com.example.hydro.ui.components.CameraTopBar
import com.example.hydro.ui.components.QrCamera
import com.example.hydro.ui.components.StatusBarIcons
import com.example.hydro.ui.components.openAppSettings
import com.example.hydro.ui.components.rememberCameraPermission
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import java.io.IOException

/**
 * Quét QR chuyển tiền bằng camera, hoặc chọn ảnh QR trong thư viện. Đọc được QR HUST Bank thì [onScanned] (sang màn
 * chuyển tiền, điền sẵn người nhận, số tiền, nội dung). [onReceive]: mở mã QR nhận tiền của chính mình.
 */
@Composable
fun QrScanScreen(
    onScanned: (VietQrData) -> Unit,
    onReceive: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: QrScanViewModel = viewModel(),
) {
    val state = viewModel.uiState
    val context = LocalContext.current
    val permission = rememberCameraPermission()
    StatusBarIcons(darkIcons = false)

    LaunchedEffect(state.target) {
        val target = state.target ?: return@LaunchedEffect
        viewModel.onNavigated()
        onScanned(target)
    }

    val pickImage = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
        if (uri == null) {
            viewModel.onImagePickCancelled()
            return@rememberLauncherForActivityResult
        }
        val image = try {
            InputImage.fromFilePath(context, uri)
        } catch (e: IOException) {
            viewModel.onImageWithoutQr()
            return@rememberLauncherForActivityResult
        }
        val scanner = BarcodeScanning.getClient(
            BarcodeScannerOptions.Builder().setBarcodeFormats(Barcode.FORMAT_QR_CODE).build(),
        )
        scanner.process(image)
            .addOnSuccessListener { codes ->
                val raw = codes.firstNotNullOfOrNull { it.rawValue?.takeIf(String::isNotBlank) }
                if (raw == null) viewModel.onImageWithoutQr() else viewModel.onQrDetected(raw)
            }
            .addOnFailureListener { viewModel.onImageWithoutQr() }
            .addOnCompleteListener { scanner.close() }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black),
    ) {
        if (permission.isGranted) {
            QrCamera(active = state.isScanning, onDetected = viewModel::onQrDetected, modifier = Modifier.fillMaxSize())
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(240.dp)
                    .border(3.dp, Color.White, RoundedCornerShape(16.dp)),
            )
        } else {
            CameraPermissionMessage(
                message = "Cần quyền camera để quét mã QR. Bạn vẫn có thể chọn ảnh mã QR trong thư viện.",
                onRequestPermission = permission.request,
                onOpenSettings = { context.openAppSettings() },
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(24.dp),
            )
        }

        CameraTopBar(title = "Quét mã QR chuyển tiền", onClose = onClose, modifier = Modifier.align(Alignment.TopCenter))

        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            when {
                state.isReadingImage -> CircularProgressIndicator(
                    color = Color.White,
                    modifier = Modifier.align(Alignment.CenterHorizontally),
                )
                state.error != null -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.errorContainer, RoundedCornerShape(12.dp))
                            .padding(12.dp),
                    ) {
                        Text(state.error, color = MaterialTheme.colorScheme.onErrorContainer)
                    }
                    Button(onClick = viewModel::rescan, modifier = Modifier.fillMaxWidth()) { Text("Quét tiếp") }
                }
                else -> Text(
                    text = "Đưa mã QR chuyển khoản vào khung. Hỗ trợ mã VietQR của tài khoản HUST Bank.",
                    color = Color.White,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton(
                    onClick = {
                        viewModel.onImagePicking()
                        pickImage.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                    modifier = Modifier.weight(1f),
                ) { Text("Chọn ảnh") }
                OutlinedButton(
                    onClick = onReceive,
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                    modifier = Modifier.weight(1f),
                ) { Text("Mã QR của tôi") }
            }
        }
    }
}
