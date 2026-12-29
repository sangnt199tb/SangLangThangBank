package com.example.hydro.ui.card

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.hydro.data.api.CardEntry
import com.example.hydro.data.api.CreditInfo
import com.example.hydro.data.card.CardAppService
import com.example.hydro.ui.components.InfoRow
import com.example.hydro.ui.components.OrderAuthState
import com.example.hydro.ui.components.OrderButtonShape
import com.example.hydro.ui.components.OrderFingerprintEffect
import com.example.hydro.ui.components.OrderMessage
import com.example.hydro.ui.components.OrderOtpCard
import com.example.hydro.ui.components.OrderPrimaryButton
import com.example.hydro.ui.components.OrderScreenFrame
import com.example.hydro.ui.components.OrderSection
import com.example.hydro.ui.components.SectionTitle
import com.example.hydro.ui.components.SecureWindow
import com.example.hydro.ui.components.UseOtpButton
import com.example.hydro.ui.home.formatSignedVnd
import com.example.hydro.ui.home.formatIsoDate
import com.example.hydro.ui.home.formatVnd
import com.example.hydro.ui.otp.formatCountdown
import com.example.hydro.ui.theme.HydroTheme

/** Màn chi tiết thẻ. [onRepay]: sang màn trả nợ (thẻ tín dụng). */
@Composable
fun CardDetailScreen(
    onRepay: (cardRef: String) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: CardDetailViewModel = viewModel(),
) {
    val auth = viewModel.auth
    OrderFingerprintEffect(auth, title = "Xác nhận thao tác thẻ")
    val state = viewModel.uiState
    val authState = auth.state

    // Đang hiện số thẻ: chặn chụp màn hình. App xuống nền thì ẩn số thẻ luôn.
    SecureWindow(enabled = state.reveal != null)
    LifecycleResumeEffect(Unit) {
        onPauseOrDispose { viewModel.hideReveal() }
    }

    if (state.showBlockDialog) {
        AlertDialog(
            onDismissRequest = viewModel::dismissBlock,
            title = { Text("Báo mất thẻ?") },
            text = {
                Text("Thẻ sẽ bị khoá vĩnh viễn và không mở lại được. Bạn có thể phát hành thẻ mới sau khi báo mất.")
            },
            confirmButton = {
                TextButton(onClick = viewModel::block) {
                    Text("Báo mất", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = viewModel::dismissBlock) { Text("Không") } },
        )
    }

    OrderScreenFrame(
        title = "Chi tiết thẻ",
        subtitle = state.card?.productName ?: "Quản lý thẻ của bạn",
        onBack = if (authState.isOtpStep) auth::cancel else onBack,
        modifier = modifier,
    ) {
        val card = state.card
        when {
            card == null && state.isLoading -> OrderSection(centered = true) {
                CircularProgressIndicator(modifier = Modifier.size(28.dp))
            }
            card == null -> OrderSection(centered = true) {
                OrderMessage(state.loadError ?: "Không tải được thông tin thẻ.", null)
                TextButton(onClick = viewModel::load) { Text("Thử lại") }
            }
            authState.isOtpStep -> OrderOtpCard(authState, auth)
            else -> {
                CardFace(card, reveal = state.reveal)
                RevealSection(state, authState, viewModel::reveal, viewModel::hideReveal)
                StatusSection(state, authState, viewModel::lock, viewModel::unlock, viewModel::requestBlock, auth::useOtp)
                if (state.isUsable) {
                    ControlsSection(state, authState, viewModel::onDailyLimitChange, viewModel::onOnlineChange,
                        viewModel::saveControls)
                }
                val credit = card.credit
                if (state.isCredit && credit != null) {
                    CreditSection(credit, canRepay = card.status != "CLOSED" && (credit.outstanding ?: 0) > 0) {
                        card.cardRef?.let(onRepay)
                    }
                    HistorySection(state, viewModel::loadHistory)
                }
            }
        }
    }
}

@Composable
private fun RevealSection(state: CardDetailUiState, authState: OrderAuthState, onReveal: () -> Unit, onHide: () -> Unit) {
    if (!state.isUsable) return
    OrderSection {
        if (state.reveal != null) {
            Text(
                text = "Số thẻ tự ẩn sau ${formatCountdown(state.revealSeconds)}. Không chia sẻ số thẻ, CVV cho bất kỳ ai.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedButton(onClick = onHide, shape = OrderButtonShape, modifier = Modifier
                .padding(top = 8.dp)
                .fillMaxWidth()) {
                Text("Ẩn số thẻ")
            }
        } else {
            Text(
                text = "Xem số thẻ đầy đủ, ngày hết hạn và CVV để thanh toán trực tuyến (cần xác thực).",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OrderPrimaryButton(
                text = "Xem số thẻ",
                onClick = onReveal,
                loading = authState.isSubmitting && state.pendingType == CardAppService.TYPE_REVEAL,
                enabled = !authState.isSubmitting,
            )
        }
    }
}

@Composable
private fun StatusSection(
    state: CardDetailUiState,
    authState: OrderAuthState,
    onLock: () -> Unit,
    onUnlock: () -> Unit,
    onBlock: () -> Unit,
    onUseOtp: () -> Unit,
) {
    val card = state.card ?: return
    OrderSection {
        SectionTitle("Trạng thái thẻ")
        InfoRow("Trạng thái", cardStatusLabel(card.status), emphasize = true)
        if (card.accountNumber != null) InfoRow("Tài khoản gắn thẻ", card.accountNumber)
        InfoRow("Ngày phát hành", card.issuedAt.orEmpty())
        OrderMessage(authState.error ?: state.error, authState.info ?: state.info)
        when {
            state.isActive -> OrderPrimaryButton(
                text = "Khoá tạm thẻ",
                onClick = onLock,
                loading = state.isProtecting,
                enabled = !authState.isSubmitting,
            )
            state.isLocked -> OrderPrimaryButton(
                text = "Mở khoá thẻ",
                onClick = onUnlock,
                loading = authState.isSubmitting && state.pendingType == CardAppService.TYPE_UNLOCK,
                enabled = !state.isProtecting,
            )
        }
        UseOtpButton(authState, onUseOtp)
        if (state.isUsable) {
            TextButton(onClick = onBlock, enabled = !state.isProtecting, modifier = Modifier.fillMaxWidth()) {
                Text("Báo mất thẻ", color = MaterialTheme.colorScheme.error)
            }
        }
    }
}

@Composable
private fun ControlsSection(
    state: CardDetailUiState,
    authState: OrderAuthState,
    onLimitChange: (String) -> Unit,
    onOnlineChange: (Boolean) -> Unit,
    onSave: () -> Unit,
) {
    OrderSection {
        SectionTitle("Hạn mức và thanh toán online")
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = state.dailyLimitInput,
            onValueChange = onLimitChange,
            label = { Text("Hạn mức chi tiêu mỗi ngày (đồng)") },
            supportingText = {
                Text("${formatVnd(state.dailyLimitValue ?: 0)} · tối đa ${formatVnd(CARD_DAILY_LIMIT_MAX)}")
            },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.fillMaxWidth(),
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Thanh toán trực tuyến", style = MaterialTheme.typography.bodyMedium)
                Text(
                    text = "Tắt khi không dùng để tránh bị lợi dụng số thẻ",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(checked = state.onlineEnabled, onCheckedChange = onOnlineChange)
        }
        Text(
            text = "Giảm hạn mức hoặc tắt thanh toán online có hiệu lực ngay; nâng hạn mức, bật lại cần xác thực.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 8.dp),
        )
        OrderPrimaryButton(
            text = "Lưu thay đổi",
            onClick = onSave,
            enabled = state.controlsChanged && !authState.isSubmitting,
            loading = authState.isSubmitting && state.pendingType == CardAppService.TYPE_CONTROLS,
        )
    }
}

@Composable
private fun CreditSection(credit: CreditInfo, canRepay: Boolean, onRepay: () -> Unit) {
    OrderSection {
        SectionTitle("Thông tin tín dụng")
        Spacer(Modifier.height(4.dp))
        InfoRow("Hạn mức", formatVnd(credit.creditLimit ?: 0))
        InfoRow("Còn được chi tiêu", formatVnd(credit.availableLimit ?: 0))
        InfoRow("Dư nợ hiện tại", formatVnd(credit.outstanding ?: 0), emphasize = true)
        HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
        InfoRow("Ngày sao kê hằng tháng", "Ngày ${credit.statementDay ?: 0}")
        if (credit.lastStatementDate != null) {
            InfoRow("Kỳ sao kê gần nhất", formatIsoDate(credit.lastStatementDate))
            InfoRow("Dư nợ kỳ sao kê", formatVnd(credit.statementBalance ?: 0))
            InfoRow("Còn phải trả của kỳ", formatVnd(credit.statementRemaining ?: 0))
        }
        InfoRow("Thanh toán tối thiểu", formatVnd(credit.minimumPayment ?: 0))
        if (credit.dueDate != null) InfoRow("Hạn thanh toán", formatIsoDate(credit.dueDate))
        if (canRepay) OrderPrimaryButton(text = "Trả nợ thẻ", onClick = onRepay)
    }
}

@Composable
private fun HistorySection(state: CardDetailUiState, onLoadMore: (Boolean) -> Unit) {
    OrderSection {
        SectionTitle("Lịch sử giao dịch")
        if (state.history.isEmpty()) {
            Text(
                text = if (state.isLoadingHistory) "Đang tải..." else "Chưa có giao dịch nào.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
        state.history.forEachIndexed { index, entry ->
            if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
            HistoryRow(entry)
        }
        if (state.hasMoreHistory) {
            TextButton(onClick = { onLoadMore(false) }, enabled = !state.isLoadingHistory,
                modifier = Modifier.fillMaxWidth()) {
                Text("Xem thêm")
            }
        }
    }
}

@Composable
private fun HistoryRow(entry: CardEntry) {
    // DR: chi tiêu (dư nợ tăng) hiện số âm; CR: trả nợ hiện số dương
    val amount = entry.amount ?: 0
    val signed = if (entry.direction == "CR") amount else -amount
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 10.dp)) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(cardEntryLabel(entry.txnType, entry.direction), style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium)
            if (!entry.narrative.isNullOrBlank()) {
                Text(entry.narrative, style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(entry.postedAt.orEmpty(), style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text(
            text = formatSignedVnd(signed),
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            color = if (signed > 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Preview(showBackground = true, heightDp = 900)
@Composable
private fun CreditSectionPreview() {
    HydroTheme {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            CardFace(previewCard("CREDIT", "ACTIVE"))
            CreditSection(
                CreditInfo(10_000_000, 2_000_000, 8_000_000, 25, "2026-12-25", 2_000_000, 2_000_000, 100_000,
                    "2027-01-10"),
                canRepay = true,
            ) {}
        }
    }
}
