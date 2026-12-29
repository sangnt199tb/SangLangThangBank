package com.example.hydro.ui.vneid

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.hydro.R
import com.example.hydro.ui.components.BrandHeader
import com.example.hydro.ui.components.BrandHeaderOverlap
import com.example.hydro.ui.theme.HydroTheme

/**
 * Sau khi xác thực OTP: khách chọn cách xác thực danh tính.
 * - Quét chip CCCD: chụp CCCD, quét chip NFC, chụp khuôn mặt (luồng cũ).
 * - Xác thực qua VNeID: quét QR trên CCCD, chụp khuôn mặt, đồng ý chia sẻ trên ứng dụng VNeID. Không cần NFC.
 */
@Composable
fun VerifyMethodScreen(
    onChooseNfc: () -> Unit,
    onChooseVneid: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState()),
    ) {
        BrandHeader(
            title = "Xác thực danh tính",
            subtitle = "Chọn một cách để ngân hàng xác minh thông tin của bạn.",
        )
        Column(
            modifier = Modifier
                .offset(y = -BrandHeaderOverlap)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            MethodCard(
                icon = R.drawable.ic_nfc,
                title = "Quét chip CCCD",
                description = "Chụp 2 mặt CCCD, áp thẻ vào mặt sau điện thoại để đọc chip, rồi chụp khuôn mặt. " +
                    "Cần điện thoại có NFC.",
                onClick = onChooseNfc,
            )
            MethodCard(
                icon = R.drawable.ic_shield,
                title = "Xác thực qua VNeID",
                description = "Quét mã QR trên CCCD, chụp khuôn mặt, rồi đồng ý chia sẻ thông tin trên ứng dụng " +
                    "VNeID. Kết quả mở tài khoản gửi qua email.",
                onClick = onChooseVneid,
            )
            Spacer(Modifier.navigationBarsPadding())
        }
    }
}

@Composable
private fun MethodCard(icon: Int, title: String, description: String, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = colors.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 6.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
    ) {
        Row(modifier = Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(48.dp)
                    .background(colors.primaryContainer, CircleShape),
            ) {
                Icon(painterResource(icon), contentDescription = null, tint = colors.primary)
            }
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.size(4.dp))
                Text(description, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun VerifyMethodPreview() {
    HydroTheme { VerifyMethodScreen(onChooseNfc = {}, onChooseVneid = {}) }
}
