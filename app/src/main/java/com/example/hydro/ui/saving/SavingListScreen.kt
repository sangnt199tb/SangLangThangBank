package com.example.hydro.ui.saving

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.hydro.data.api.DepositInfo
import com.example.hydro.ui.components.OrderMessage
import com.example.hydro.ui.components.OrderPrimaryButton
import com.example.hydro.ui.components.OrderScreenFrame
import com.example.hydro.ui.components.OrderSection
import com.example.hydro.ui.components.SectionTitle
import com.example.hydro.ui.home.formatAccountNumber
import com.example.hydro.ui.home.formatIsoDate
import com.example.hydro.ui.home.formatVnd
import com.example.hydro.ui.theme.HydroTheme

/** Tiết kiệm: tổng tiền gửi, danh sách sổ, nút mở sổ mới. */
@Composable
fun SavingListScreen(
    onDeposit: (accountNumber: String) -> Unit,
    onOpen: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: SavingListViewModel = viewModel(),
) {
    LifecycleResumeEffect(Unit) {
        viewModel.refresh()
        onPauseOrDispose { }
    }
    SavingListContent(viewModel.uiState, onDeposit, onOpen, viewModel::refresh, viewModel::toggleClosed, onBack, modifier)
}

@Composable
private fun SavingListContent(
    state: SavingListUiState,
    onDeposit: (String) -> Unit,
    onOpen: () -> Unit,
    onRetry: () -> Unit,
    onToggleClosed: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    OrderScreenFrame(
        title = "Tiết kiệm",
        subtitle = "Gửi tiết kiệm có kỳ hạn trực tuyến, lãi suất hấp dẫn.",
        onBack = onBack,
        modifier = modifier,
    ) {
        OrderSection {
            Text("Tổng tiền gửi", style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                text = formatVnd(state.totalPrincipal),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
            )
            OrderPrimaryButton(text = "Mở sổ tiết kiệm", onClick = onOpen)
        }
        val deposits = state.deposits
        when {
            deposits == null && state.isLoading -> OrderSection(centered = true) {
                CircularProgressIndicator(modifier = Modifier.size(28.dp))
            }
            deposits == null -> OrderSection(centered = true) {
                OrderMessage(state.error ?: "Không tải được danh sách sổ.", null)
                TextButton(onClick = onRetry) { Text("Thử lại") }
            }
            else -> OrderSection {
                SectionTitle("Sổ đang gửi")
                if (state.active.isEmpty()) {
                    Text(
                        text = "Bạn chưa có sổ tiết kiệm nào đang gửi.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
                state.active.forEachIndexed { index, deposit ->
                    if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
                    DepositRow(deposit) { deposit.accountNumber?.let(onDeposit) }
                }
                if (state.closed.isNotEmpty()) {
                    TextButton(onClick = onToggleClosed, modifier = Modifier.fillMaxWidth()) {
                        Text(if (state.showClosed) "Ẩn sổ đã tất toán" else "Xem sổ đã tất toán (${state.closed.size})")
                    }
                    if (state.showClosed) {
                        state.closed.forEach { deposit -> DepositRow(deposit) { deposit.accountNumber?.let(onDeposit) } }
                    }
                }
            }
        }
    }
}

@Composable
private fun DepositRow(deposit: DepositInfo, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "${termLabel(deposit.termMonths)} · ${formatRate(deposit.interestRate)}",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
            )
            Text(
                text = formatAccountNumber(deposit.accountNumber.orEmpty()),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = if (deposit.status == "ACTIVE") "Đến hạn ${formatIsoDate(deposit.maturityDate)}" + if (deposit.pledged == true) " · Đang cầm cố" else ""
                else depositStatusLabel(deposit.status, deposit.closeReason),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text(formatVnd(deposit.principal ?: 0), style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold)
    }
}

@Preview(showBackground = true, heightDp = 800)
@Composable
private fun SavingListPreview() {
    HydroTheme {
        SavingListContent(
            state = SavingListUiState(deposits = listOf(previewDeposit()), totalPrincipal = 10_000_000),
            onDeposit = {}, onOpen = {}, onRetry = {}, onToggleClosed = {}, onBack = {},
        )
    }
}

internal fun previewDeposit() = DepositInfo(
    accountNumber = "29030000000001", productCode = "TD06", productName = "Tiết kiệm 6 tháng", principal = 10_000_000,
    interestRate = 4.5, termMonths = 6, startDate = "2026-12-29", maturityDate = "2027-06-29",
    maturityInstruction = "ROLLOVER_PRINCIPAL_INTEREST", settlementAccount = "19030000000001", status = "ACTIVE",
    closeReason = null, rolloverCount = 0, openedAt = "29/12/2026 10:00:00", closedAt = null, expectedInterest = 224_383,
    closeTodayInterest = 0, closeTodayAmount = 10_000_000,
)
