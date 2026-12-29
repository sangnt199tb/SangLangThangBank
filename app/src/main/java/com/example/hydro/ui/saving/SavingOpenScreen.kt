package com.example.hydro.ui.saving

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
import androidx.compose.material3.CircularProgressIndicator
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
import com.example.hydro.data.api.DepositProduct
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

/** Màn mở sổ tiết kiệm. [onDone]: về danh sách sổ. */
@Composable
fun SavingOpenScreen(
    onDone: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: SavingOpenViewModel = viewModel(),
) {
    val auth = viewModel.auth
    OrderFingerprintEffect(auth, title = "Xác nhận mở sổ tiết kiệm")
    val state = viewModel.uiState
    val authState = auth.state

    OrderScreenFrame(
        title = "Mở sổ tiết kiệm",
        subtitle = "Chọn kỳ hạn, số tiền và cách xử lý khi đến hạn.",
        onBack = if (authState.isOtpStep) auth::cancel else onBack,
        modifier = modifier,
    ) {
        val opened = state.opened
        when {
            opened != null -> OrderSection(centered = true) {
                Text("Mở sổ thành công", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text(
                    text = formatVnd(opened.principal ?: 0),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(vertical = 8.dp),
                )
                InfoRow("Số sổ", formatAccountNumber(opened.accountNumber.orEmpty()))
                InfoRow("Kỳ hạn", "${termLabel(opened.termMonths)} · ${formatRate(opened.interestRate)}")
                InfoRow("Ngày đến hạn", formatIsoDate(opened.maturityDate))
                InfoRow("Lãi dự kiến", formatVnd(opened.expectedInterest ?: 0), emphasize = true)
                OrderPrimaryButton(text = "Về danh sách sổ", onClick = onDone)
            }
            state.isLoading -> OrderSection(centered = true) { CircularProgressIndicator(modifier = Modifier.size(28.dp)) }
            state.loadError != null -> OrderSection(centered = true) {
                OrderMessage(state.loadError, null)
                TextButton(onClick = viewModel::load) { Text("Thử lại") }
            }
            authState.isOtpStep -> OrderOtpCard(authState, auth)
            else -> OpenForm(
                state = state,
                authState = authState,
                actions = OpenFormActions(
                    onProduct = viewModel::selectProduct,
                    onAmount = viewModel::onAmountChange,
                    onSource = viewModel::selectSource,
                    onInstruction = viewModel::selectInstruction,
                    onSettlement = viewModel::selectSettlement,
                    onSubmit = viewModel::submit,
                    onUseOtp = auth::useOtp,
                ),
            )
        }
    }
}

private class OpenFormActions(
    val onProduct: (String) -> Unit,
    val onAmount: (String) -> Unit,
    val onSource: (String) -> Unit,
    val onInstruction: (String) -> Unit,
    val onSettlement: (String) -> Unit,
    val onSubmit: () -> Unit,
    val onUseOtp: () -> Unit,
)

@Composable
private fun OpenForm(state: SavingOpenUiState, authState: OrderAuthState, actions: OpenFormActions) {
    OrderSection {
        SectionTitle("Kỳ hạn")
        if (state.products.isEmpty()) {
            Text("Hiện chưa có kỳ hạn nào mở bán.", style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        state.products.forEach { product ->
            ProductRow(product, selected = product.productCode == state.productCode) {
                product.productCode?.let(actions.onProduct)
            }
        }
    }
    OrderSection {
        SectionTitle("Số tiền gửi")
        OutlinedTextField(
            value = state.amount,
            onValueChange = actions.onAmount,
            label = { Text("Số tiền (đồng)") },
            supportingText = { Text(state.amountError ?: formatVnd(state.amountValue)) },
            isError = state.amountError != null,
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier
                .padding(top = 8.dp)
                .fillMaxWidth(),
        )
        val quote = state.quote
        when {
            state.isQuoting -> Text("Đang tính lãi...", style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            quote != null -> {
                InfoRow("Ngày đến hạn", "${formatIsoDate(quote.maturityDate)} (${quote.days ?: 0} ngày)")
                InfoRow("Lãi dự kiến", formatVnd(quote.expectedInterest ?: 0))
                InfoRow("Nhận khi đến hạn", formatVnd(quote.maturityAmount ?: 0), emphasize = true)
                Text(
                    text = "Rút trước hạn hưởng lãi không kỳ hạn ${formatRate(quote.earlyRate)}.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        SectionTitle("Tài khoản nguồn")
        AccountChoices(state.accounts, state.sourceAccount, actions.onSource)
    }
    OrderSection {
        SectionTitle("Khi đến hạn")
        InstructionChoices(state.instruction, actions.onInstruction)
        if (instructionPaysOut(state.instruction) && state.accounts.size > 1) {
            Text("Tài khoản nhận tiền", style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp))
            AccountChoices(state.accounts, state.settlementAccount ?: state.sourceAccount, actions.onSettlement)
        }
        OrderMessage(authState.error, authState.info ?: state.info)
        OrderPrimaryButton(
            text = "Mở sổ",
            onClick = actions.onSubmit,
            enabled = state.canSubmit,
            loading = authState.isSubmitting,
        )
        UseOtpButton(authState, actions.onUseOtp)
    }
}

@Composable
private fun ProductRow(product: DepositProduct, selected: Boolean, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
    ) {
        RadioButton(selected = selected, onClick = onClick)
        Column(modifier = Modifier.weight(1f)) {
            Text(termLabel(product.termMonths), style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium)
            Text(
                text = "Từ ${formatVnd(product.minAmount ?: 0)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text(
            text = formatRate(product.interestRate),
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary,
        )
    }
}

/** Ba chỉ thị khi đến hạn (dùng ở màn mở sổ và màn chi tiết sổ). */
@Composable
internal fun InstructionChoices(selected: String?, onSelect: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        MATURITY_INSTRUCTIONS.forEach { instruction ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSelect(instruction) },
            ) {
                RadioButton(selected = instruction == selected, onClick = { onSelect(instruction) })
                Text(instructionLabel(instruction), style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

@Preview(showBackground = true, heightDp = 1200)
@Composable
private fun SavingOpenPreview() {
    HydroTheme {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            OpenForm(
                state = SavingOpenUiState(
                    isLoading = false,
                    products = listOf(
                        DepositProduct("TD01", "1 tháng", 1, 3.0, 0.1, 1_000_000, 5_000_000_000),
                        DepositProduct("TD06", "6 tháng", 6, 4.5, 0.1, 1_000_000, 5_000_000_000),
                    ),
                    productCode = "TD06",
                    amount = "10000000",
                    accounts = listOf(BankAccount("19030000000001", "Tài khoản thanh toán", 25_000_000)),
                    sourceAccount = "19030000000001",
                ),
                authState = OrderAuthState(),
                actions = OpenFormActions({}, {}, {}, {}, {}, {}, {}),
            )
        }
    }
}
