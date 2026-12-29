package com.example.hydro.ui.card

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.hydro.data.api.CardOffer
import com.example.hydro.data.card.CardAppService
import com.example.hydro.ui.components.AccountChoices
import com.example.hydro.ui.components.ChoiceButton
import com.example.hydro.ui.components.InfoRow
import com.example.hydro.ui.components.OrderAuthState
import com.example.hydro.ui.components.OrderFingerprintEffect
import com.example.hydro.ui.components.OrderMessage
import com.example.hydro.ui.components.OrderOtpCard
import com.example.hydro.ui.components.OrderPrimaryButton
import com.example.hydro.ui.components.OrderScreenFrame
import com.example.hydro.ui.components.OrderSection
import com.example.hydro.ui.components.SectionTitle
import com.example.hydro.ui.components.UseOtpButton
import com.example.hydro.ui.home.formatVnd
import com.example.hydro.ui.theme.HydroTheme

/** Màn phát hành thẻ. [onDone]: về danh sách thẻ. */
@Composable
fun CardIssueScreen(
    onDone: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: CardIssueViewModel = viewModel(),
) {
    val auth = viewModel.auth
    OrderFingerprintEffect(auth, title = "Xác nhận phát hành thẻ")
    val state = viewModel.uiState
    val authState = auth.state

    OrderScreenFrame(
        title = "Phát hành thẻ",
        subtitle = "Thẻ phi vật lý dùng ngay để thanh toán trực tuyến.",
        onBack = if (authState.isOtpStep) auth::cancel else onBack,
        modifier = modifier,
    ) {
        val issued = state.issued
        when {
            issued != null -> {
                OrderSection(centered = true) {
                    Text("Phát hành thẻ thành công", style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(12.dp))
                    CardFace(issued)
                    Text(
                        text = "Thẻ đã sẵn sàng. Vào chi tiết thẻ để xem số thẻ đầy đủ khi cần thanh toán.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 12.dp),
                    )
                    OrderPrimaryButton(text = "Về danh sách thẻ", onClick = onDone)
                }
            }
            authState.isOtpStep -> OrderOtpCard(authState, auth)
            else -> IssueForm(
                state = state,
                authState = authState,
                onType = viewModel::selectType,
                onProduct = viewModel::selectProduct,
                onAccount = viewModel::selectAccount,
                onSubmit = viewModel::submit,
                onUseOtp = auth::useOtp,
                onRetry = viewModel::load,
            )
        }
    }
}

@Composable
private fun IssueForm(
    state: CardIssueUiState,
    authState: OrderAuthState,
    onType: (String) -> Unit,
    onProduct: (String?) -> Unit,
    onAccount: (String) -> Unit,
    onSubmit: () -> Unit,
    onUseOtp: () -> Unit,
    onRetry: () -> Unit,
) {
    if (state.isLoading) {
        OrderSection(centered = true) { CircularProgressIndicator(modifier = Modifier.size(28.dp)) }
        return
    }
    if (state.loadError != null) {
        OrderSection(centered = true) {
            OrderMessage(state.loadError, null)
            TextButton(onClick = onRetry) { Text("Thử lại") }
        }
        return
    }
    OrderSection {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ChoiceButton("Thẻ ghi nợ", state.cardType == CardAppService.CARD_DEBIT, Modifier.weight(1f)) {
                onType(CardAppService.CARD_DEBIT)
            }
            ChoiceButton("Thẻ tín dụng", state.cardType == CardAppService.CARD_CREDIT, Modifier.weight(1f)) {
                onType(CardAppService.CARD_CREDIT)
            }
        }
        Spacer(Modifier.height(12.dp))
        SectionTitle("Sản phẩm")
        state.typeOffers.forEach { offer ->
            OfferRow(offer, selected = offer.productCode == state.productCode) { onProduct(offer.productCode) }
        }
        InfoRow("Tên in trên thẻ", state.embossName)
        state.selectedOffer?.let { CardSample(it, state.embossName, Modifier.padding(top = 12.dp)) }
    }

    val offer = state.selectedOffer
    if (offer != null && offer.allowed == true) {
        OrderSection {
            if (offer.cardType == CardAppService.CARD_DEBIT) {
                SectionTitle("Tài khoản gắn với thẻ")
                AccountChoices(state.linkableAccounts, state.accountNumber, onAccount)
            } else {
                SectionTitle("Hạn mức tín dụng")
                InfoRow("Hạn mức được cấp", formatVnd(offer.creditLimit ?: 0), emphasize = true)
                Text(
                    text = "Hạn mức theo mức xác minh danh tính của bạn. Trả nợ trước ngày đến hạn hằng tháng.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            OrderMessage(authState.error, authState.info ?: state.info)
            OrderPrimaryButton(
                text = "Phát hành thẻ",
                onClick = onSubmit,
                enabled = state.canSubmit,
                loading = authState.isSubmitting,
            )
            UseOtpButton(authState, onUseOtp)
        }
    }
}

@Composable
private fun OfferRow(offer: CardOffer, selected: Boolean, onClick: () -> Unit) {
    val allowed = offer.allowed == true
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
    ) {
        RadioButton(selected = selected, onClick = onClick)
        Column(modifier = Modifier.weight(1f)) {
            Text(offer.name.orEmpty(), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            Text(
                text = if (allowed) "Miễn phí phát hành" else offerReasonLabel(offer.reason),
                style = MaterialTheme.typography.bodySmall,
                color = if (allowed) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error,
            )
        }
    }
}

@Preview(showBackground = true, heightDp = 900)
@Composable
private fun CardIssuePreview() {
    HydroTheme {
        Column(modifier = Modifier.padding(16.dp)) {
            IssueForm(
                state = CardIssueUiState(
                    isLoading = false,
                    embossName = "NGUYEN VAN AN",
                    offers = listOf(
                        CardOffer("DEBIT_NAPAS", "DEBIT", "Napas Debit", true, null, null, listOf("19030000000001")),
                        CardOffer("DEBIT_VISA", "DEBIT", "Visa Debit", true, null, null, listOf("19030000000001")),
                    ),
                    productCode = "DEBIT_NAPAS",
                    accountNumber = "19030000000001",
                ),
                authState = OrderAuthState(),
                onType = {}, onProduct = {}, onAccount = {}, onSubmit = {}, onUseOtp = {}, onRetry = {},
            )
        }
    }
}
