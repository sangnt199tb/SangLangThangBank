package com.example.hydro.ui.components

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.window.DialogProperties
import com.example.hydro.data.api.ApiException
import com.example.hydro.ui.theme.HydroTheme

/**
 * Popup báo lỗi BE, câu chữ theo ngôn ngữ của điện thoại (tiếng Việt, còn lại là tiếng Anh).
 * Không đóng được bằng nút Back hay chạm ra ngoài: khách phải bấm "Tôi đã hiểu".
 */
@Composable
fun BackendErrorDialog(error: ApiException, onConfirm: () -> Unit) {
    val vietnamese = LocalConfiguration.current.locales[0].language == "vi"
    AlertDialog(
        onDismissRequest = {},
        properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false),
        title = { Text(if (vietnamese) "Thông báo" else "Notice") },
        text = { Text(error.popupMessage(vietnamese)) },
        confirmButton = {
            Button(onClick = onConfirm, modifier = Modifier.fillMaxWidth()) {
                Text(if (vietnamese) "Tôi đã hiểu" else "I understand")
            }
        },
    )
}

@Preview
@Composable
private fun BackendErrorDialogPreview() {
    HydroTheme {
        BackendErrorDialog(
            error = ApiException(
                code = "OTP_INVALID",
                message = "Mã OTP không đúng. Bạn còn 4 lần thử.",
                errorCode = "HYD-35-016",
                messageEn = "Incorrect OTP. You have 4 attempts left.",
            ),
            onConfirm = {},
        )
    }
}
