package com.example.hydro.ui.welcome

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.hydro.R
import com.example.hydro.ui.components.BrandLogo
import com.example.hydro.ui.components.StatusBarIcons
import com.example.hydro.ui.theme.BrandRed
import com.example.hydro.ui.theme.BrandRedDark
import com.example.hydro.ui.theme.HydroTheme

private val ButtonShape = RoundedCornerShape(12.dp)

/**
 * Màn chưa đăng nhập (màn đầu tiên khi mở app): nút "Đăng nhập" và lựa chọn đăng ký khách hàng mới.
 * Chỉ hiển thị, không có logic nên không cần ViewModel.
 * [onLogin] được gọi khi bấm "Đăng nhập", [onRegister] khi bấm "Đăng ký khách hàng mới".
 */
@Composable
fun WelcomeScreen(
    onLogin: () -> Unit,
    onRegister: () -> Unit,
    modifier: Modifier = Modifier,
) {
    WelcomeContent(
        onLogin = onLogin,
        onRegister = onRegister,
        modifier = modifier,
    )
}

/** Phần giao diện chỉ hiển thị, không chứa logic: dễ xem trước (Preview). */
@Composable
private fun WelcomeContent(
    onLogin: () -> Unit,
    onRegister: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // Nền đỏ nên icon giờ, pin... trên thanh trạng thái phải màu trắng
    StatusBarIcons(darkIcons = false)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Brush.linearGradient(listOf(BrandRed, BrandRedDark)))
            .drawBehind {
                // Các vòng tròn mờ trang trí, giống phần đầu màu đỏ của các màn khác
                drawCircle(
                    color = Color.White.copy(alpha = 0.08f),
                    radius = size.width * 0.6f,
                    center = Offset(size.width * 1.0f, size.height * 0.08f),
                )
                drawCircle(
                    color = Color.White.copy(alpha = 0.06f),
                    radius = size.width * 0.35f,
                    center = Offset(size.width * 0.1f, size.height * 0.45f),
                )
            },
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 20.dp),
        ) {
            BrandLogo(modifier = Modifier.padding(horizontal = 8.dp))

            Spacer(Modifier.weight(1f))

            Column(modifier = Modifier.padding(horizontal = 8.dp)) {
                Text(
                    text = "Xin chào!",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "Ngân hàng số trong tầm tay bạn. Giao dịch mọi lúc, mọi nơi.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = Color.White.copy(alpha = 0.85f),
                )
            }

            Spacer(Modifier.height(28.dp))

            Card(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 6.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Button(
                        onClick = onLogin,
                        shape = ButtonShape,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_lock),
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(Modifier.size(8.dp))
                        Text("Đăng nhập", fontWeight = FontWeight.SemiBold)
                    }

                    OrDivider(
                        text = "Bạn chưa có tài khoản?",
                        modifier = Modifier.padding(vertical = 16.dp),
                    )

                    OutlinedButton(
                        onClick = onRegister,
                        shape = ButtonShape,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_person),
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(Modifier.size(8.dp))
                        Text("Đăng ký khách hàng mới", fontWeight = FontWeight.SemiBold)
                    }

                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = "Mở tài khoản trực tuyến chỉ với CCCD gắn chip, không cần đến quầy giao dịch.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}

/** Đường kẻ ngang có chữ ở giữa, ví dụ: ——— Bạn chưa có tài khoản? ——— */
@Composable
private fun OrDivider(text: String, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        HorizontalDivider(modifier = Modifier.weight(1f))
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        HorizontalDivider(modifier = Modifier.weight(1f))
    }
}

@Preview(showBackground = true, heightDp = 800)
@Composable
private fun WelcomePreview() {
    HydroTheme {
        WelcomeContent(
            onLogin = {},
            onRegister = {},
        )
    }
}
