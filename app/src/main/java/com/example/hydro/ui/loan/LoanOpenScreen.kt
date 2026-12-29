package com.example.hydro.ui.loan

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.hydro.data.account.BankAccount
import com.example.hydro.data.api.LoanInstallment
import com.example.hydro.data.api.LoanOffer
import com.example.hydro.data.api.LoanQuoteResponse
import com.example.hydro.data.api.LoanTerms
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
import com.example.hydro.ui.home.formatAccountNumber
import com.example.hydro.ui.home.formatIsoDate
import com.example.hydro.ui.home.formatVnd
import com.example.hydro.ui.saving.formatRate
import com.example.hydro.ui.saving.termLabel
import com.example.hydro.ui.theme.HydroTheme

/** Số nút kỳ hạn mỗi hàng. */
private const val TERMS_PER_ROW = 4

/** Màn vay mới. [onDone]: về danh sách khoản vay. */
@Composable
fun LoanOpenScreen(
    onDone: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: LoanOpenViewModel = viewModel(),
) {
    val auth = viewModel.auth
    OrderFingerprintEffect(auth, title = "Xác nhận vay")
    val state = viewModel.uiState
    val authState = auth.state

    OrderScreenFrame(
        title = "Vay mới",
        subtitle = "Dùng sổ tiết kiệm làm bảo đảm, sổ vẫn hưởng lãi như cũ.",
        onBack = if (authState.isOtpStep) auth::cancel else onBack,
        modifier = modifier,
    ) {
        val opened = state.opened
        when {
            opened != null -> OrderSection(centered = true) {
                Text("Vay thành công", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text(
                    text = formatVnd(opened.principal ?: 0),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(vertical = 8.dp),
                )
                InfoRow("Tiền về tài khoản", formatAccountNumber(opened.repaymentAccount.orEmpty()))
                InfoRow("Số khoản vay", formatAccountNumber(opened.accountNumber.orEmpty()))
                InfoRow("Kỳ hạn", "${termLabel(opened.termMonths)} · ${formatRate(opened.interestRate)}")
                InfoRow("Kỳ trả đầu tiên", formatIsoDate(opened.nextDueDate))
                InfoRow("Số tiền kỳ đầu", formatVnd(opened.nextDueAmount ?: 0), emphasize = true)
                OrderPrimaryButton(text = "Về danh sách khoản vay", onClick = onDone)
            }
            state.isLoading -> OrderSection(centered = true) { CircularProgressIndicator(modifier = Modifier.size(28.dp)) }
            state.loadError != null -> OrderSection(centered = true) {
                OrderMessage(state.loadError, null)
                TextButton(onClick = viewModel::load) { Text("Thử lại") }
            }
            authState.isOtpStep -> OrderOtpCard(authState, auth)
            else -> LoanForm(
                state = state,
                authState = authState,
                actions = LoanFormActions(
                    onCollateral = viewModel::selectCollateral,
                    onAmount = viewModel::onAmountChange,
                    onMaxAmount = viewModel::useMaxAmount,
                    onTerm = viewModel::selectTerm,
                    onAccount = viewModel::selectRepaymentAccount,
                    onTermsAccepted = viewModel::setTermsAccepted,
                    onSubmit = viewModel::submit,
                    onUseOtp = auth::useOtp,
                ),
            )
        }
    }
}

private class LoanFormActions(
    val onCollateral: (String) -> Unit,
    val onAmount: (String) -> Unit,
    val onMaxAmount: () -> Unit,
    val onTerm: (Int) -> Unit,
    val onAccount: (String) -> Unit,
    val onTermsAccepted: (Boolean) -> Unit,
    val onSubmit: () -> Unit,
    val onUseOtp: () -> Unit,
)

@Composable
private fun LoanForm(state: LoanOpenUiState, authState: OrderAuthState, actions: LoanFormActions) {
    val offer = state.offer
    OrderSection {
        SectionTitle("Sổ tiết kiệm bảo đảm")
        if (state.offers.isEmpty()) {
            HintText("Bạn cần có sổ tiết kiệm đang gửi để vay. Hãy mở sổ ở mục Tiết kiệm.")
        } else if (offer == null) {
            HintText("Hiện chưa có sổ nào vay được.")
        }
        state.offers.forEach { item ->
            OfferRow(item, selected = item.depositAccount == state.collateral) {
                item.depositAccount?.let(actions.onCollateral)
            }
        }
        // Sổ không vay được vẫn liệt kê ở trên; lệnh trước bị từ chối vì sổ thì câu lỗi hiện ở đây
        if (offer == null) OrderMessage(authState.error, state.info)
    }
    if (offer == null) return
    OrderSection {
        SectionTitle("Số tiền và kỳ hạn")
        OutlinedTextField(
            value = state.amount,
            onValueChange = actions.onAmount,
            label = { Text("Số tiền vay (đồng)") },
            supportingText = { Text(state.amountError ?: formatVnd(state.amountValue)) },
            isError = state.amountError != null,
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier
                .padding(top = 8.dp)
                .fillMaxWidth(),
        )
        TextButton(onClick = actions.onMaxAmount) { Text("Vay tối đa ${formatVnd(offer.maxAmount ?: 0)}") }
        HintText("Kỳ hạn (tháng)")
        TermChoices(offer.maxTermMonths ?: 0, state.termMonths, actions.onTerm)
        Spacer(Modifier.height(12.dp))
        SectionTitle("Tài khoản nhận tiền")
        HintText("Ngân hàng cũng trích tiền trả nợ từ tài khoản này khi đến hạn.")
        AccountChoices(state.accounts, state.repaymentAccount, actions.onAccount)
    }
    OrderSection {
        SectionTitle("Lịch trả dự kiến")
        QuoteContent(state)
    }
    OrderSection {
        SectionTitle("Điều khoản")
        state.terms?.items.orEmpty().forEachIndexed { index, item ->
            Text("${index + 1}. $item", style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(top = 6.dp))
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .clickable { actions.onTermsAccepted(!state.termsAccepted) },
        ) {
            Checkbox(checked = state.termsAccepted, onCheckedChange = actions.onTermsAccepted)
            Text("Tôi đã đọc và đồng ý các điều khoản trên", style = MaterialTheme.typography.bodyMedium)
        }
        OrderMessage(authState.error, authState.info ?: state.info)
        OrderPrimaryButton(
            text = "Vay ngay",
            onClick = actions.onSubmit,
            enabled = state.canSubmit,
            loading = authState.isSubmitting,
        )
        if (state.canSubmit) UseOtpButton(authState, actions.onUseOtp)
    }
}

@Composable
private fun QuoteContent(state: LoanOpenUiState) {
    val quote = state.quote
    when {
        state.isQuoting -> HintText("Đang tính lịch trả...")
        state.quoteError != null -> OrderMessage(state.quoteError, null)
        quote == null -> HintText("Nhập số tiền vay để xem lịch trả.")
        else -> {
            InfoRow("Lãi suất", formatRate(quote.interestRate))
            InfoRow("Ngày trả hết", formatIsoDate(quote.maturityDate))
            InfoRow("Tổng lãi", formatVnd(quote.totalInterest ?: 0))
            InfoRow("Tổng phải trả", formatVnd(quote.totalPayment ?: 0), emphasize = true)
            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
            InstallmentRows(quote.installments.orEmpty())
        }
    }
}

@Composable
private fun OfferRow(offer: LoanOffer, selected: Boolean, onClick: () -> Unit) {
    val eligible = offer.eligible == true
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = eligible, onClick = onClick),
    ) {
        RadioButton(selected = selected, onClick = onClick, enabled = eligible)
        Column(modifier = Modifier.weight(1f)) {
            Text(formatAccountNumber(offer.depositAccount.orEmpty()), style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium)
            HintText("Gốc ${formatVnd(offer.depositPrincipal ?: 0)} · đến hạn ${formatIsoDate(offer.depositMaturityDate)}")
            HintText(
                if (eligible) "Vay tối đa ${formatVnd(offer.maxAmount ?: 0)}, lãi ${formatRate(offer.interestRate)}"
                else offerReasonLabel(offer.reason),
            )
        }
    }
}

@Composable
private fun TermChoices(maxTerm: Int, selected: Int?, onSelect: (Int) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.padding(top = 4.dp)) {
        (1..maxTerm).chunked(TERMS_PER_ROW).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                row.forEach { months ->
                    ChoiceButton("$months", months == selected, Modifier.weight(1f)) { onSelect(months) }
                }
                repeat(TERMS_PER_ROW - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

/** Lịch trả: mỗi kỳ một dòng (dùng ở màn vay mới và màn chi tiết). */
@Composable
internal fun InstallmentRows(installments: List<LoanInstallment>) {
    installments.forEach { item ->
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp)) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Kỳ ${item.installmentNo ?: 0} · ${formatIsoDate(item.dueDate)}",
                    style = MaterialTheme.typography.bodyMedium)
                HintText(installmentDetail(item))
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(formatVnd(item.total ?: 0), style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold)
                if (item.status != null) {
                    Text(
                        text = installmentStatusLabel(item.status),
                        style = MaterialTheme.typography.bodySmall,
                        color = if (item.status == "OVERDUE") MaterialTheme.colorScheme.error
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
internal fun HintText(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Preview(showBackground = true, heightDp = 1600)
@Composable
private fun LoanOpenPreview() {
    HydroTheme {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            LoanForm(
                state = LoanOpenUiState(
                    isLoading = false,
                    offers = listOf(
                        LoanOffer("29030000000001", "Tiết kiệm 6 tháng", 10_000_000, 4.5, "2027-06-29", true, null,
                            9_000_000, 6, 6.5),
                        LoanOffer("29030000000002", "Tiết kiệm 1 tháng", 5_000_000, 3.0, "2027-01-10", false,
                            "MATURITY_TOO_CLOSE", 0, 0, 5.0),
                    ),
                    minAmount = 1_000_000,
                    terms = LoanTerms("LOAN-2026.12", listOf("Sổ tiết kiệm được cầm cố tới khi trả hết nợ.")),
                    collateral = "29030000000001",
                    amount = "9000000",
                    termMonths = 2,
                    accounts = listOf(BankAccount("19030000000001", "Tài khoản thanh toán", 25_000_000)),
                    repaymentAccount = "19030000000001",
                    quote = LoanQuoteResponse(9_000_000, 2, 6.5, 150.0, "2026-12-29", "2027-02-28", 97_766, 9_097_766,
                        previewLoan().installments),
                ),
                authState = OrderAuthState(),
                actions = LoanFormActions({}, {}, {}, {}, {}, {}, {}, {}),
            )
        }
    }
}
