package com.example.hydro.ui.saving

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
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
import com.example.hydro.data.api.DepositInfo
import com.example.hydro.data.saving.SavingAppService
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
import com.example.hydro.ui.theme.HydroTheme

/** Màn chi tiết sổ tiết kiệm. [onDone]: về danh sách sổ sau khi tất toán. */
@Composable
fun SavingDetailScreen(
    onDone: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: SavingDetailViewModel = viewModel(),
) {
    val auth = viewModel.auth
    OrderFingerprintEffect(auth, title = "Xác nhận giao dịch tiết kiệm")
    val state = viewModel.uiState
    val authState = auth.state

    val deposit = state.deposit
    if (state.showCloseDialog && deposit != null) {
        AlertDialog(
            onDismissRequest = viewModel::dismissClose,
            title = { Text("Tất toán trước hạn?") },
            text = {
                Text(
                    "Bạn nhận ${formatVnd(deposit.closeTodayAmount ?: 0)}, gồm lãi không kỳ hạn " +
                        "${formatVnd(deposit.closeTodayInterest ?: 0)} thay vì lãi dự kiến " +
                        "${formatVnd(deposit.expectedInterest ?: 0)} nếu gửi đến hạn.",
                )
            },
            confirmButton = { TextButton(onClick = viewModel::close) { Text("Tất toán") } },
            dismissButton = { TextButton(onClick = viewModel::dismissClose) { Text("Không") } },
        )
    }

    OrderScreenFrame(
        title = "Sổ tiết kiệm",
        subtitle = deposit?.productName ?: "Chi tiết sổ tiết kiệm",
        onBack = if (authState.isOtpStep) auth::cancel else onBack,
        modifier = modifier,
    ) {
        val closed = state.closed
        when {
            closed != null -> OrderSection(centered = true) {
                Text("Tất toán thành công", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text(
                    text = formatVnd(closed.amount ?: 0),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(vertical = 8.dp),
                )
                InfoRow("Tiền lãi", formatVnd(closed.interestPaid ?: 0))
                closed.deposit?.settlementAccount?.let { InfoRow("Về tài khoản", formatAccountNumber(it)) }
                InfoRow("Mã giao dịch", closed.txnRef.orEmpty())
                OrderPrimaryButton(text = "Về danh sách sổ", onClick = onDone)
            }
            deposit == null && state.isLoading -> OrderSection(centered = true) {
                CircularProgressIndicator(modifier = Modifier.size(28.dp))
            }
            deposit == null -> OrderSection(centered = true) {
                OrderMessage(state.loadError ?: "Không tải được thông tin sổ.", null)
                TextButton(onClick = viewModel::load) { Text("Thử lại") }
            }
            authState.isOtpStep -> OrderOtpCard(authState, auth)
            else -> {
                DepositSummary(deposit)
                if (state.isActive) {
                    InstructionSection(state, authState, viewModel::selectInstruction, viewModel::selectSettlement,
                        viewModel::saveInstruction, auth::useOtp)
                    if (deposit.pledged == true) PledgedSection()
                    else CloseSection(deposit, state, authState, viewModel::requestClose)
                }
            }
        }
    }
}

@Composable
private fun DepositSummary(deposit: DepositInfo) {
    OrderSection {
        Text("Tiền gốc", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(
            text = formatVnd(deposit.principal ?: 0),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary,
        )
        Spacer(Modifier.height(8.dp))
        InfoRow("Số sổ", formatAccountNumber(deposit.accountNumber.orEmpty()))
        InfoRow("Trạng thái", depositStatusLabel(deposit.status, deposit.closeReason, deposit.pledged))
        InfoRow("Kỳ hạn", termLabel(deposit.termMonths))
        InfoRow("Lãi suất", formatRate(deposit.interestRate))
        InfoRow("Ngày gửi", formatIsoDate(deposit.startDate))
        InfoRow("Ngày đến hạn", formatIsoDate(deposit.maturityDate))
        if ((deposit.rolloverCount ?: 0) > 0) InfoRow("Số lần tái tục", "${deposit.rolloverCount}")
        HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
        if (deposit.status == SavingAppService.DEPOSIT_ACTIVE) {
            InfoRow("Lãi dự kiến khi đến hạn", formatVnd(deposit.expectedInterest ?: 0), emphasize = true)
        } else {
            deposit.closedAt?.let { InfoRow("Ngày tất toán", it) }
        }
        InfoRow("Khi đến hạn", instructionLabel(deposit.maturityInstruction))
        deposit.settlementAccount?.let { InfoRow("Tài khoản nhận", formatAccountNumber(it)) }
    }
}

@Composable
private fun InstructionSection(
    state: SavingDetailUiState,
    authState: OrderAuthState,
    onInstruction: (String) -> Unit,
    onSettlement: (String) -> Unit,
    onSave: () -> Unit,
    onUseOtp: () -> Unit,
) {
    OrderSection {
        SectionTitle("Đổi chỉ thị khi đến hạn")
        InstructionChoices(state.instruction, onInstruction)
        if (instructionPaysOut(state.instruction) && state.accounts.isNotEmpty()) {
            Text("Tài khoản nhận tiền", style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp))
            AccountChoices(state.accounts, state.settlementAccount, onSettlement)
        }
        OrderMessage(authState.error, authState.info ?: state.info)
        OrderPrimaryButton(
            text = "Lưu chỉ thị",
            onClick = onSave,
            enabled = state.instructionChanged && !authState.isSubmitting,
            loading = authState.isSubmitting && state.pendingType == SavingAppService.TYPE_INSTRUCTION,
        )
        UseOtpButton(authState, onUseOtp)
    }
}

/** Sổ đang bảo đảm cho khoản vay: thay cho nút tất toán. */
@Composable
private fun PledgedSection() {
    OrderSection {
        SectionTitle("Đang cầm cố")
        Text(
            text = "Sổ này đang bảo đảm cho một khoản vay nên chưa tất toán được. Trả hết khoản vay ở mục Vay thì sổ được " +
                "giải toả. Nếu sổ đáo hạn trước đó, ngân hàng thu nợ từ tiền của sổ rồi trả phần còn lại cho bạn.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun CloseSection(deposit: DepositInfo, state: SavingDetailUiState, authState: OrderAuthState, onClose: () -> Unit) {
    OrderSection {
        SectionTitle("Tất toán trước hạn")
        Column(verticalArrangement = Arrangement.spacedBy(2.dp), modifier = Modifier.fillMaxWidth()) {
            InfoRow("Lãi nếu tất toán hôm nay", formatVnd(deposit.closeTodayInterest ?: 0))
            InfoRow("Số tiền nhận", formatVnd(deposit.closeTodayAmount ?: 0), emphasize = true)
        }
        Text(
            text = "Rút trước hạn chỉ hưởng lãi không kỳ hạn.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        OrderPrimaryButton(
            text = "Tất toán sổ",
            onClick = onClose,
            enabled = !authState.isSubmitting,
            loading = authState.isSubmitting && state.pendingType == SavingAppService.TYPE_CLOSE,
        )
    }
}

@Preview(showBackground = true, heightDp = 900)
@Composable
private fun SavingDetailPreview() {
    HydroTheme {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            DepositSummary(previewDeposit())
        }
    }
}
