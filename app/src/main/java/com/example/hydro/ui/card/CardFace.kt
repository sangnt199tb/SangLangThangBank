package com.example.hydro.ui.card

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.hydro.BuildConfig
import com.example.hydro.data.api.ApiClient
import com.example.hydro.data.api.CardInfo
import com.example.hydro.data.api.CardOffer
import com.example.hydro.data.api.CardReveal
import com.example.hydro.data.api.cardTemplateUrl
import com.example.hydro.ui.theme.BrandRed
import com.example.hydro.ui.theme.BrandRedDark
import com.example.hydro.ui.theme.HydroTheme

private val CreditStart = Color(0xFF263238)
private val CreditEnd = Color(0xFF0D1B2A)
private val Gold = Color(0xFFFFD27A)

/**
 * Mặt thẻ theo tỉ lệ thẻ thật (85,6 × 54 mm). Nền là ảnh thẻ mẫu BE trả ([CardInfo.templatePath]), app đặt số thẻ, tên, hạn
 * ở nửa dưới. Chưa có ảnh, đang tải hoặc tải lỗi: nền màu app tự vẽ (ghi nợ đỏ, tín dụng tối) kèm tên ngân hàng, tên thẻ.
 *
 * Có [reveal] thì hiện số thẻ đầy đủ, hạn, CVV (màn hình phải đang chặn chụp). Thẻ không dùng được (khoá, báo mất) thì mờ
 * đi.
 */
@Composable
fun CardFace(card: CardInfo, modifier: Modifier = Modifier, reveal: CardReveal? = null) {
    val credit = card.cardType == "CREDIT"
    val colors = if (credit) listOf(CreditStart, CreditEnd) else listOf(BrandRed, BrandRedDark)
    val opacity = if (card.status == "ACTIVE") 1f else 0.75f
    val imageUrl = cardTemplateUrl(BuildConfig.API_BASE_URL, card.templatePath)
    var imageShown by remember(imageUrl) { mutableStateOf(false) }
    Box(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(1.586f)
            .clip(RoundedCornerShape(18.dp))
            .background(Brush.linearGradient(colors)),
    ) {
        if (imageUrl != null && !LocalInspectionMode.current) {
            AsyncImage(
                model = imageUrl,
                contentDescription = null,
                imageLoader = ApiClient.images(LocalContext.current),
                contentScale = ContentScale.Crop,
                onSuccess = { imageShown = true },
                modifier = Modifier.fillMaxSize().alpha(opacity),
            )
        }
        CardFaceText(card, reveal, credit, showHeader = !imageShown,
            modifier = Modifier.fillMaxSize().alpha(opacity).padding(20.dp))
    }
}

/** Chữ trên mặt thẻ. [showHeader]: ảnh mẫu đã có sẵn tên ngân hàng, tên thẻ nên không viết lại. */
@Composable
private fun CardFaceText(
    card: CardInfo,
    reveal: CardReveal?,
    credit: Boolean,
    showHeader: Boolean,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        if (showHeader) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "HUST Bank",
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = card.productName ?: cardTypeLabel(card.cardType),
                    color = if (credit) Gold else Color.White,
                    style = MaterialTheme.typography.labelMedium,
                )
            }
        }
        Spacer(Modifier.weight(1f))
        Column {
            Text(
                text = formatPan(reveal?.pan ?: card.panMasked),
                color = Color.White,
                fontFamily = FontFamily.Monospace,
                fontSize = 20.sp,
                letterSpacing = 1.sp,
            )
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.Bottom) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = (reveal?.embossName ?: card.embossName).orEmpty(),
                        color = Color.White,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                    )
                    if (card.status != "ACTIVE") {
                        Text(
                            text = cardStatusLabel(card.status),
                            color = Gold,
                            style = MaterialTheme.typography.labelSmall,
                        )
                    }
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text("HẾT HẠN", color = Color.White.copy(alpha = 0.7f), style = MaterialTheme.typography.labelSmall)
                    Text(
                        text = (reveal?.expiry ?: card.expiry).orEmpty(),
                        color = Color.White,
                        fontFamily = FontFamily.Monospace,
                    )
                }
                if (reveal != null) {
                    Column(horizontalAlignment = Alignment.End, modifier = Modifier.padding(start = 16.dp)) {
                        Text("CVV", color = Color.White.copy(alpha = 0.7f), style = MaterialTheme.typography.labelSmall)
                        Text(reveal.cvv.orEmpty(), color = Color.White, fontFamily = FontFamily.Monospace)
                    }
                }
            }
        }
    }
}

/** Mặt thẻ mẫu ở màn phát hành: ảnh của sản phẩm và tên sẽ in, chưa có số thẻ. */
@Composable
fun CardSample(offer: CardOffer, embossName: String?, modifier: Modifier = Modifier) {
    CardFace(
        card = CardInfo(
            cardRef = null, cardType = offer.cardType, productCode = offer.productCode, productName = offer.name,
            panMasked = "****************", embossName = embossName, expiry = "--/--", accountNumber = null,
            status = "ACTIVE", onlineEnabled = null, dailyLimit = null, issuedAt = null, credit = null,
            templatePath = offer.templatePath,
        ),
        modifier = modifier,
    )
}

@Preview(showBackground = true)
@Composable
private fun CardFacePreview() {
    HydroTheme {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(16.dp)) {
            CardFace(previewCard("DEBIT", "ACTIVE"))
            CardFace(previewCard("CREDIT", "LOCKED"))
        }
    }
}

internal fun previewCard(type: String, status: String) = CardInfo(
    cardRef = "CRD000000000001", cardType = type, productCode = if (type == "CREDIT") "CREDIT_VISA" else "DEBIT_NAPAS",
    productName = if (type == "CREDIT") "Visa Credit" else "Napas Debit", panMasked = "970499******1234",
    embossName = "NGUYEN VAN AN", expiry = "12/31", accountNumber = "19030000000001", status = status,
    onlineEnabled = true, dailyLimit = 20_000_000, issuedAt = "29/12/2026 10:00:00", credit = null,
)
