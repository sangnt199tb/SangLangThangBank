package com.example.hydro.ui.loan

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.hydro.data.account.BankAccount
import com.example.hydro.data.api.LoanInfo
import com.example.hydro.data.api.LoanOrderResult
import com.example.hydro.data.loan.LoanAppService
import com.example.hydro.ui.components.AccountChoices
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
import com.example.hydro.ui.home.formatAccountNumber
import com.example.hydro.ui.home.formatIsoDate
import com.example.hydro.ui.home.formatVnd
import com.example.hydro.ui.saving.formatRate
import com.example.hydro.ui.saving.termLabel
import com.example.hydro.ui.theme.HydroTheme

/** Màn chi tiết khoản vay. [onDone]: về danh sách sau khi trả hết. */
@Composable
fun LoanDetailScreen(
    onDone: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: LoanDetailViewModel = viewModel(),
) {
    val auth = viewModel.auth
    OrderFingerprintEffect(auth, title = "Xác nhận trả nợ")
    val state = viewModel.uiState
    val authState = auth.state

    if (state.showPayoffDialog) {
        AlertDialog(
            onDismissRequest = viewModel::dismissPayoff,
            title = { Text("Trả hết khoản vay?") },
            text = {
                Text(
                    "Tài khoản ${formatAccountNumber(state.fromAccount.orEmpty())} bị trừ " +
                        "${formatVnd(state.payoffAmount ?: 0)}. Sổ tiết kiệm được giải toả ngay sau đó.",
                )
            },
            confirmButton = { TextButton(onClick = viewModel::payOff) { Text("Trả hết") } },
            dismissButton = { TextButton(onClick = viewModel::dismissPayoff) { Text("Không") } },
        )
    }

    OrderScreenFrame(
        title = "Khoản vay",
        subtitle = state.loan?.productName ?: "Chi tiết khoản vay",
        onBack = if (authState.isOtpStep) auth::cancel else onBack,
        modifier = modifier,
    ) {
        val loan = state.loan
        val paid = state.paid
        when {
            paid != null -> PaidSection(paid, onDone, viewModel::continueAfterPaid)
            loan == null && state.isLoading -> OrderSection(centered = true) {
                CircularProgressIndicator(modifier = Modifier.size(28.dp))
            }
            loan == null -> OrderSection(centered = true) {
                OrderMessage(state.loadError ?: "Không tải được thông tin khoản vay.", null)
                TextButton(onClick = viewModel::load) { Text("Thử lại") }
            }
            authState.isOtpStep -> OrderOtpCard(authState, auth)
            else -> {
                LoanSummary(loan)
                if (state.isOpen) {
                    RepaySection(state, authState, viewModel::selectAccount, viewModel::payInstallment,
                        viewModel::requestPayoff, auth::useOtp)
                }
                OrderSection {
                    SectionTitle("Lịch trả nợ")
                    InstallmentRows(loan.installments.orEmpty())
                }
            }
        }
    }
}

@Composable
private fun PaidSection(paid: LoanOrderResult, onDone: () -> Unit, onContinue: () -> Unit) {
    val repayment = paid.repayment
    val closed = repayment?.loanStatus == LoanAppService.LOAN_CLOSED
    OrderSection(centered = true) {
        Text(if (closed) "Đã trả hết khoản vay" else "Trả nợ thành công", style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold)
        Text(
            text = formatVnd(paid.amount ?: 0),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(vertical = 8.dp),
        )
        InfoRow("Tiền gốc", formatVnd(repayment?.paidPrincipal ?: 0))
        InfoRow("Tiền lãi", formatVnd(repayment?.paidInterest ?: 0))
        InfoRow("Dư nợ còn lại", formatVnd(repayment?.outstanding ?: 0))
        InfoRow("Mã giao dịch", paid.txnRef.orEmpty())
        if (closed) HintText("Sổ tiết kiệm bảo đảm đã được giải toả.")
        if (closed) OrderPrimaryButton(text = "Về danh sách khoản vay", onClick = onDone)
        else OrderPrimaryButton(text = "Xem khoản vay", onClick = onContinue)
    }
}

@Composable
private fun LoanSummary(loan: LoanInfo) {
    OrderSection {
        Text("Dư nợ gốc", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(
            text = formatVnd(loan.outstanding ?: 0),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary,
        )
        Spacer(Modifier.height(8.dp))
        InfoRow("Số khoản vay", formatAccountNumber(loan.accountNumber.orEmpty()))
        InfoRow("Trạng thái", loanStatusLabel(loan.status, loan.closeReason))
        InfoRow("Số tiền vay", formatVnd(loan.principal ?: 0))
        InfoRow("Kỳ hạn", termLabel(loan.termMonths))
        InfoRow("Lãi suất", formatRate(loan.interestRate))
        InfoRow("Lãi suất quá hạn", formatRate(overdueRate(loan)))
        InfoRow("Ngày vay", formatIsoDate(loan.startDate))
        InfoRow("Ngày trả hết", formatIsoDate(loan.maturityDate))
        loan.closedAt?.let { InfoRow("Ngày đóng", it) }
        HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
        InfoRow("Sổ tiết kiệm bảo đảm", formatAccountNumber(loan.collateralAccount.orEmpty()))
        InfoRow("Tài khoản trả nợ", formatAccountNumber(loan.repaymentAccount.orEmpty()))
    }
}

@Composable
private fun RepaySection(
    state: LoanDetailUiState,
    authState: OrderAuthState,
    onAccount: (String) -> Unit,
    onInstallment: () -> Unit,
    onPayoff: () -> Unit,
    onUseOtp: () -> Unit,
) {
    val installment = state.installmentAmount
    val payoff = state.payoffAmount
    OrderSection {
        SectionTitle("Trả nợ")
        if (installment != null) {
            InfoRow("Kỳ đến hạn ${formatIsoDate(state.loan?.nextDueDate)}", formatVnd(installment), emphasize = true)
        } else {
            HintText("Kỳ tới ${formatIsoDate(state.loan?.nextDueDate)}, ngân hàng tự trích từ tài khoản trả nợ.")
        }
        InfoRow("Trả hết hôm nay", formatVnd(payoff ?: 0))
        HintText("Trả trước hạn không mất phí.")
        AccountChoices(state.accounts, state.fromAccount, onAccount)
        if (state.accounts.isNotEmpty() && !state.canPay(installment ?: payoff)) {
            OrderMessage("Số dư tài khoản không đủ.", null)
        }
        OrderMessage(authState.error, authState.info ?: state.info)
        if (installment != null) {
            OrderPrimaryButton(
                text = "Trả kỳ này",
                onClick = onInstallment,
                enabled = state.canPay(installment) && !authState.isSubmitting,
                loading = authState.isSubmitting && state.pendingType == LoanAppService.REPAY_INSTALLMENT,
            )
        }
        OrderPrimaryButton(
            text = "Trả hết khoản vay",
            onClick = onPayoff,
            enabled = state.canPay(payoff) && !authState.isSubmitting,
            loading = authState.isSubmitting && state.pendingType == LoanAppService.REPAY_PAYOFF,
        )
        UseOtpButton(authState, onUseOtp)
    }
}

@Preview(showBackground = true, heightDp = 1200)
@Composable
private fun LoanDetailPreview() {
    HydroTheme {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            LoanSummary(previewLoan())
            RepaySection(
                state = LoanDetailUiState(
                    loan = previewLoan(),
                    accounts = listOf(BankAccount("19030000000001", "Tài khoản thanh toán", 25_000_000)),
                    fromAccount = "19030000000001",
                ),
                authState = OrderAuthState(),
                onAccount = {}, onInstallment = {}, onPayoff = {}, onUseOtp = {},
            )
        }
    }
}
