package com.example.hydro.ui.card

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.hydro.data.api.CardInfo
import com.example.hydro.ui.components.OrderMessage
import com.example.hydro.ui.components.OrderPrimaryButton
import com.example.hydro.ui.components.OrderScreenFrame
import com.example.hydro.ui.components.OrderSection
import com.example.hydro.ui.theme.HydroTheme

/** Danh sách thẻ: bấm thẻ để xem chi tiết, nút phát hành thẻ mới. */
@Composable
fun CardListScreen(
    onCard: (cardRef: String) -> Unit,
    onIssue: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: CardListViewModel = viewModel(),
) {
    LifecycleResumeEffect(Unit) {
        viewModel.refresh()
        onPauseOrDispose { }
    }
    CardListContent(viewModel.uiState, onCard, onIssue, viewModel::refresh, onBack, modifier)
}

@Composable
private fun CardListContent(
    state: CardListUiState,
    onCard: (String) -> Unit,
    onIssue: () -> Unit,
    onRetry: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    OrderScreenFrame(
        title = "Thẻ của tôi",
        subtitle = "Thẻ ghi nợ, thẻ tín dụng: khoá, mở, xem số thẻ, hạn mức.",
        onBack = onBack,
        modifier = modifier,
    ) {
        val cards = state.cards
        when {
            cards == null && state.isLoading -> OrderSection(centered = true) {
                CircularProgressIndicator(modifier = Modifier.size(28.dp))
            }
            cards == null -> OrderSection(centered = true) {
                OrderMessage(state.error ?: "Không tải được danh sách thẻ.", null)
                TextButton(onClick = onRetry) { Text("Thử lại") }
            }
            cards.isEmpty() -> OrderSection(centered = true) {
                Text(
                    text = "Bạn chưa có thẻ nào. Phát hành thẻ ghi nợ miễn phí ngay trên ứng dụng.",
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center,
                )
            }
            else -> cards.forEach { card ->
                CardFace(card, modifier = Modifier.clickable { card.cardRef?.let(onCard) })
            }
        }
        OrderSection {
            Text(
                text = "Thẻ ghi nợ trừ tiền thẳng vào tài khoản thanh toán. Thẻ tín dụng chi tiêu trước, trả sau.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(4.dp))
            OrderPrimaryButton(text = "Phát hành thẻ mới", onClick = onIssue)
        }
    }
}

@Preview(showBackground = true, heightDp = 900)
@Composable
private fun CardListPreview() {
    HydroTheme {
        CardListContent(
            state = CardListUiState(cards = listOf<CardInfo>(previewCard("DEBIT", "ACTIVE"), previewCard("CREDIT", "LOCKED"))),
            onCard = {}, onIssue = {}, onRetry = {}, onBack = {},
        )
    }
}
