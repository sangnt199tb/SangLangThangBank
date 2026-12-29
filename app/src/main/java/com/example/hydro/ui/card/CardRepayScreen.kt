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
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.hydro.data.account.BankAccount
import com.example.hydro.data.api.CreditInfo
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
import com.example.hydro.ui.theme.HydroTheme

/** Màn trả nợ thẻ tín dụng. [onDone]: về chi tiết thẻ. */
@Composable
fun CardRepayScreen(
    onDone: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: CardRepayViewModel = viewModel(),
) {
    val auth = viewModel.auth
    OrderFingerprintEffect(auth, title = "Xác nhận trả nợ thẻ")
    val state = viewModel.uiState
    val authState = auth.state

    OrderScreenFrame(
        title = "Trả nợ thẻ tín dụng",
        subtitle = "Trả trước hạn để không phát sinh lãi và phí chậm trả.",
        onBack = if (authState.isOtpStep) auth::cancel else onBack,
        modifier = modifier,
    ) {
        val repayment = state.repayment
        when {
            repayment != null -> OrderSection(centered = true) {
                Text("Trả nợ thành công", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text(
                    text = formatVnd(repayment.amount ?: 0),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(vertical = 8.dp),
                )
                InfoRow("Từ tài khoản", formatAccountNumber(repayment.fromAccount.orEmpty()))
                if (repayment.outstandingAfter != null) InfoRow("Dư nợ còn lại", formatVnd(repayment.outstandingAfter))
                InfoRow("Mã giao dịch", repayment.txnRef.orEmpty())
                InfoRow("Thời gian", repayment.postedAt.orEmpty())
                OrderPrimaryButton(text = "Về chi tiết thẻ", onClick = onDone)
            }
            state.isLoading -> OrderSection(centered = true) { CircularProgressIndicator(modifier = Modifier.size(28.dp)) }
            state.card == null -> OrderSection(centered = true) {
                OrderMessage(state.loadError ?: "Không tải được thông tin thẻ.", null)
                TextButton(onClick = viewModel::load) { Text("Thử lại") }
            }
            authState.isOtpStep -> OrderOtpCard(authState, auth)
            else -> RepayForm(
                state = state,
                authState = authState,
                onOption = viewModel::onOptionChange,
                onCustom = viewModel::onCustomAmountChange,
                onAccount = viewModel::onFromAccountChange,
                onSubmit = viewModel::submit,
                onUseOtp = auth::useOtp,
            )
        }
    }
}

@Composable
private fun RepayForm(
    state: CardRepayUiState,
    authState: OrderAuthState,
    onOption: (RepayOption) -> Unit,
    onCustom: (String) -> Unit,
    onAccount: (String) -> Unit,
    onSubmit: () -> Unit,
    onUseOtp: () -> Unit,
) {
    val credit = state.card?.credit
    OrderSection {
        SectionTitle("Dư nợ")
        InfoRow("Dư nợ hiện tại", formatVnd(state.outstanding), emphasize = true)
        InfoRow("Thanh toán tối thiểu", formatVnd(credit?.minimumPayment ?: 0))
        if (credit?.dueDate != null) InfoRow("Hạn thanh toán", formatIsoDate(credit.dueDate))
    }
    OrderSection {
        SectionTitle("Số tiền trả")
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            ChoiceButton("Tối thiểu", state.option == RepayOption.MINIMUM, Modifier.weight(1f)) {
                onOption(RepayOption.MINIMUM)
            }
            ChoiceButton("Toàn bộ", state.option == RepayOption.FULL, Modifier.weight(1f)) {
                onOption(RepayOption.FULL)
            }
            ChoiceButton("Tự nhập", state.option == RepayOption.CUSTOM, Modifier.weight(1f)) {
                onOption(RepayOption.CUSTOM)
            }
        }
        if (state.option == RepayOption.CUSTOM) {
            OutlinedTextField(
                value = state.customAmount,
                onValueChange = onCustom,
                label = { Text("Số tiền (đồng)") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier
                    .padding(top = 12.dp)
                    .fillMaxWidth(),
            )
        }
        InfoRow("Sẽ trả", formatVnd(state.amount), emphasize = true, modifier = Modifier.padding(top = 8.dp))
        state.amountError?.let { OrderMessage(it, null) }
    }
    OrderSection {
        SectionTitle("Tài khoản nguồn")
        AccountChoices(state.accounts, state.fromAccount, onAccount)
        OrderMessage(authState.error, authState.info ?: state.info)
        OrderPrimaryButton(
            text = "Trả nợ",
            onClick = onSubmit,
            enabled = state.canSubmit,
            loading = authState.isSubmitting,
        )
        UseOtpButton(authState, onUseOtp)
    }
}

@Preview(showBackground = true, heightDp = 1000)
@Composable
private fun CardRepayPreview() {
    HydroTheme {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            RepayForm(
                state = CardRepayUiState(
                    isLoading = false,
                    card = previewCard("CREDIT", "ACTIVE").copy(
                        credit = CreditInfo(10_000_000, 2_000_000, 8_000_000, 25, null, 0, 0, 100_000, "2027-01-10"),
                    ),
                    accounts = listOf(BankAccount("19030000000001", "Tài khoản thanh toán", 5_000_000)),
                    fromAccount = "19030000000001",
                ),
                authState = OrderAuthState(),
                onOption = {}, onCustom = {}, onAccount = {}, onSubmit = {}, onUseOtp = {},
            )
        }
    }
}
