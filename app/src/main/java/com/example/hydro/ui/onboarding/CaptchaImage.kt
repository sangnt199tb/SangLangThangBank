package com.example.hydro.ui.onboarding

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp

private val CaptchaBackground = Color(0xFFF1F1F4)

/** Ảnh captcha do server cấp. Đang tải thì hiện vòng xoay, tải lỗi thì báo để khách bấm tải lại. */
@Composable
fun CaptchaImage(image: ImageBitmap?, isLoading: Boolean, modifier: Modifier = Modifier) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(CaptchaBackground),
    ) {
        when {
            image != null -> Image(
                bitmap = image,
                contentDescription = "Ảnh mã captcha",
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize(),
            )

            isLoading -> CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)

            else -> Text(
                text = "Chưa tải được mã",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
