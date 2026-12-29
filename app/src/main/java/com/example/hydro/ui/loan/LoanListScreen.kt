package com.example.hydro.ui.loan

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
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.hydro.data.api.LoanInfo
import com.example.hydro.data.api.LoanInstallment
import com.example.hydro.data.loan.LoanAppService
import com.example.hydro.ui.components.InfoRow
import com.example.hydro.ui.components.OrderMessage
import com.example.hydro.ui.components.OrderPrimaryButton
import com.example.hydro.ui.components.OrderScreenFrame
import com.example.hydro.ui.components.OrderSection
import com.example.hydro.ui.components.SectionTitle
import com.example.hydro.ui.home.formatAccountNumber
import com.example.hydro.ui.home.formatIsoDate
import com.example.hydro.ui.home.formatVnd
import com.example.hydro.ui.saving.formatRate
import com.example.hydro.ui.saving.termLabel
import com.example.hydro.ui.theme.HydroTheme

/** Khoản vay của tôi: tổng dư nợ, kỳ sắp tới, danh sách, nút vay mới. */
@Composable
fun LoanListScreen(
    onLoan: (accountNumber: String) -> Unit,
    onOpen: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: LoanListViewModel = viewModel(),
) {
    LifecycleResumeEffect(Unit) {
        viewModel.refresh()
        onPauseOrDispose { }
    }
    LoanListContent(viewModel.uiState, onLoan, onOpen, viewModel::refresh, viewModel::toggleClosed, onBack, modifier)
}

@Composable
private fun LoanListContent(
    state: LoanListUiState,
    onLoan: (String) -> Unit,
    onOpen: () -> Unit,
    onRetry: () -> Unit,
    onToggleClosed: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    OrderScreenFrame(
        title = "Vay",
        subtitle = "Vay nhanh bằng sổ tiết kiệm, tiền về tài khoản ngay.",
        onBack = onBack,
        modifier = modifier,
    ) {
        OrderSection {
            Text("Tổng dư nợ", style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                text = formatVnd(state.totalOutstanding),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
            )
            state.nextDue?.let {
                InfoRow("Kỳ sắp tới", formatIsoDate(it.nextDueDate))
                InfoRow("Số tiền", formatVnd(it.nextDueAmount ?: 0), emphasize = true)
            }
            OrderPrimaryButton(text = "Vay mới", onClick = onOpen)
        }
        val loans = state.loans
        when {
            loans == null && state.isLoading -> OrderSection(centered = true) {
                CircularProgressIndicator(modifier = Modifier.size(28.dp))
            }
            loans == null -> OrderSection(centered = true) {
                OrderMessage(state.error ?: "Không tải được danh sách khoản vay.", null)
                TextButton(onClick = onRetry) { Text("Thử lại") }
            }
            else -> OrderSection {
                SectionTitle("Khoản vay của tôi")
                if (state.open.isEmpty()) {
                    Text(
                        text = "Bạn chưa có khoản vay nào.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
                state.open.forEachIndexed { index, loan ->
                    if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
                    LoanRow(loan) { loan.accountNumber?.let(onLoan) }
                }
                if (state.closed.isNotEmpty()) {
                    TextButton(onClick = onToggleClosed, modifier = Modifier.fillMaxWidth()) {
                        Text(if (state.showClosed) "Ẩn khoản đã trả hết" else "Xem khoản đã trả hết (${state.closed.size})")
                    }
                    if (state.showClosed) {
                        state.closed.forEach { loan -> LoanRow(loan) { loan.accountNumber?.let(onLoan) } }
                    }
                }
            }
        }
    }
}

@Composable
private fun LoanRow(loan: LoanInfo, onClick: () -> Unit) {
    val overdue = loan.status == LoanAppService.LOAN_OVERDUE
    val closed = loan.status == LoanAppService.LOAN_CLOSED
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "${termLabel(loan.termMonths)} · ${formatRate(loan.interestRate)}",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
            )
            Text(
                text = formatAccountNumber(loan.accountNumber.orEmpty()),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = if (closed || overdue) loanStatusLabel(loan.status, loan.closeReason)
                else "Kỳ tới ${formatIsoDate(loan.nextDueDate)}",
                style = MaterialTheme.typography.bodySmall,
                color = if (overdue) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text(
            text = formatVnd((if (closed) loan.principal else loan.outstanding) ?: 0),
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Preview(showBackground = true, heightDp = 800)
@Composable
private fun LoanListPreview() {
    HydroTheme {
        LoanListContent(
            state = LoanListUiState(loans = listOf(previewLoan()), totalOutstanding = 9_000_000),
            onLoan = {}, onOpen = {}, onRetry = {}, onToggleClosed = {}, onBack = {},
        )
    }
}

internal fun previewLoan() = LoanInfo(
    accountNumber = "39030000000001", productName = "Vay cầm cố sổ tiết kiệm", principal = 9_000_000,
    outstanding = 9_000_000, interestRate = 6.5, overdueRatePercent = 150.0, termMonths = 2, startDate = "2026-12-29",
    maturityDate = "2027-02-28", repaymentAccount = "19030000000001", collateralAccount = "29030000000001",
    status = "ACTIVE", closeReason = null, openedAt = "29/12/2026 10:00:00", closedAt = null,
    nextDueDate = "2027-01-29", nextDueAmount = 49_684, installmentPayable = false, payoffAmount = 9_001_602,
    installments = listOf(
        LoanInstallment(1, "2027-01-29", 0, 49_684, 0, 49_684, "PENDING", null),
        LoanInstallment(2, "2027-02-28", 9_000_000, 48_082, 0, 9_048_082, "PENDING", null),
    ),
)
