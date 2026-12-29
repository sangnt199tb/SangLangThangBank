package com.example.hydro.ui.openaccount

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.hydro.data.account.BankAccount
import com.example.hydro.data.account.tierLabel
import com.example.hydro.data.api.VanityNumberInfo
import com.example.hydro.ui.components.BrandHeader
import com.example.hydro.ui.components.BrandHeaderOverlap
import com.example.hydro.ui.components.findFragmentActivity
import com.example.hydro.ui.components.scanFingerprint
import com.example.hydro.ui.home.formatAccountNumber
import com.example.hydro.ui.home.formatVnd
import com.example.hydro.ui.otp.OtpInput
import com.example.hydro.ui.otp.formatCountdown
import com.example.hydro.ui.theme.HydroTheme

private val ButtonShape = RoundedCornerShape(12.dp)

/** Màn mở thêm tài khoản, chọn số đẹp. [onDone]: về màn chính (tải lại danh sách tài khoản). */
@Composable
fun OpenAccountScreen(
    onDone: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: OpenAccountViewModel = viewModel(),
) {
    val state = viewModel.uiState
    val context = LocalContext.current

    LaunchedEffect(state.fingerprintRequest) {
        val request = state.fingerprintRequest ?: return@LaunchedEffect
        val activity = context.findFragmentActivity() ?: return@LaunchedEffect
        viewModel.onFingerprintResult(
            activity.scanFingerprint(
                title = "Xác nhận mở tài khoản",
                subtitle = "Đặt ngón tay đã đăng ký lên cảm biến",
                signature = request.signature,
            ),
        )
    }

    OpenAccountContent(
        state = state,
        actions = OpenAccountActions(
            onModeChange = viewModel::onModeChange,
            onNumberChange = viewModel::onNumberChange,
            onSuggestion = viewModel::selectSuggestion,
            onRefreshSuggestions = viewModel::loadSuggestions,
            onNicknameChange = viewModel::onNicknameChange,
            onFeeAccountChange = viewModel::onFeeAccountChange,
            onSubmit = viewModel::submit,
            onUseOtp = viewModel::useOtp,
            onCodeChange = viewModel::onCodeChange,
            onVerifyOtp = viewModel::verifyOtp,
            onResendOtp = viewModel::resendOtp,
            onBackToForm = viewModel::backToForm,
            onDone = onDone,
            onBack = onBack,
        ),
        modifier = modifier,
    )
}

/** Gom các hàm xử lý để Content gọn tham số. */
class OpenAccountActions(
    val onModeChange: (NumberMode) -> Unit,
    val onNumberChange: (String) -> Unit,
    val onSuggestion: (VanityNumberInfo) -> Unit,
    val onRefreshSuggestions: () -> Unit,
    val onNicknameChange: (String) -> Unit,
    val onFeeAccountChange: (String) -> Unit,
    val onSubmit: () -> Unit,
    val onUseOtp: () -> Unit,
    val onCodeChange: (String) -> Unit,
    val onVerifyOtp: () -> Unit,
    val onResendOtp: () -> Unit,
    val onBackToForm: () -> Unit,
    val onDone: () -> Unit,
    val onBack: () -> Unit,
)

@Composable
private fun OpenAccountContent(state: OpenAccountUiState, actions: OpenAccountActions, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .imePadding()
            .verticalScroll(rememberScrollState()),
    ) {
        BrandHeader(
            title = "Mở tài khoản",
            subtitle = "Chọn số tài khoản đẹp theo ngày sinh, số lộc phát của bạn.",
            onBack = if (state.step == OpenStep.OTP) actions.onBackToForm else actions.onBack,
        )
        Column(
            modifier = Modifier
                .offset(y = -BrandHeaderOverlap)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            when (state.step) {
                OpenStep.FORM -> FormStep(state, actions)
                OpenStep.OTP -> OtpStep(state, actions)
                OpenStep.DONE -> DoneStep(state, actions)
            }
            Spacer(Modifier.navigationBarsPadding())
        }
    }
}

@Composable
private fun FormStep(state: OpenAccountUiState, actions: OpenAccountActions) {
    SectionCard {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ModeButton("Số đẹp", state.mode == NumberMode.VANITY, Modifier.weight(1f)) {
                actions.onModeChange(NumberMode.VANITY)
            }
            ModeButton("Số thường (miễn phí)", state.mode == NumberMode.STANDARD, Modifier.weight(1f)) {
                actions.onModeChange(NumberMode.STANDARD)
            }
        }
        if (state.mode == NumberMode.VANITY) {
            Spacer(Modifier.height(16.dp))
            OutlinedTextField(
                value = state.number,
                onValueChange = actions.onNumberChange,
                label = { Text("Số tài khoản mong muốn (6 – 12 số)") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                supportingText = { CheckText(state) },
                isError = state.check?.available == false,
                modifier = Modifier.fillMaxWidth(),
            )
        } else {
            Text(
                text = "Hệ thống tự cấp số tài khoản 14 chữ số, không mất phí.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 16.dp),
            )
        }
    }

    if (state.mode == NumberMode.VANITY) {
        SectionCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "Gợi ý theo ngày sinh",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = actions.onRefreshSuggestions, enabled = !state.isLoadingSuggestions) {
                    Text("Đổi số khác")
                }
            }
            if (state.isLoadingSuggestions && state.suggestions.isEmpty()) {
                CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
            }
            state.suggestions.forEachIndexed { index, item ->
                if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
                SuggestionRow(item, selected = item.number == state.number) { actions.onSuggestion(item) }
            }
        }
    }

    SectionCard {
        OutlinedTextField(
            value = state.nickname,
            onValueChange = actions.onNicknameChange,
            label = { Text("Tên gợi nhớ (không bắt buộc)") },
            placeholder = { Text("Ví dụ: Tiết kiệm du lịch") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(12.dp))
        Row {
            Text("Phí mở tài khoản", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            Text(
                text = if (state.fee > 0) formatVnd(state.fee) else "Miễn phí",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        if (state.fee > 0 && state.accounts.isNotEmpty()) {
            Text(
                text = "Trích phí từ tài khoản",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 8.dp),
            )
            state.accounts.forEach { account ->
                FeeAccountRow(account, selected = account.number == state.feeAccount) {
                    actions.onFeeAccountChange(account.number)
                }
            }
        }

        val message = state.error ?: state.info
        if (message != null) {
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = if (state.error != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(top = 12.dp),
            )
        }
        Button(
            onClick = actions.onSubmit,
            enabled = state.canSubmit,
            shape = ButtonShape,
            modifier = Modifier
                .padding(top = 16.dp)
                .fillMaxWidth()
                .height(52.dp),
        ) {
            if (state.isSubmitting) {
                CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
            } else {
                Text("Mở tài khoản", fontWeight = FontWeight.SemiBold)
            }
        }
        if (state.canUseOtp) {
            TextButton(onClick = actions.onUseOtp, modifier = Modifier.fillMaxWidth()) {
                Text("Xác nhận bằng mã OTP qua email")
            }
        }
    }
}

@Composable
private fun CheckText(state: OpenAccountUiState) {
    val check = state.check
    val text = when {
        state.isChecking -> "Đang kiểm tra..."
        state.number.isNotEmpty() && state.number.length < 6 -> "Nhập ít nhất 6 chữ số"
        check == null -> "Có thể dùng số điện thoại của bạn"
        check.available == true ->
            "Dùng được · ${tierLabel(check.tier)} · " + if ((check.fee ?: 0) > 0) formatVnd(check.fee ?: 0) else "Miễn phí"
        check.reason == "TAKEN" -> "Số này đã có người dùng"
        check.reason == "RESERVED" -> "Số này không được phép sử dụng"
        else -> "Số tài khoản phải gồm 6 đến 12 chữ số"
    }
    Text(text)
}

@Composable
private fun SuggestionRow(item: VanityNumberInfo, selected: Boolean, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp),
    ) {
        RadioButton(selected = selected, onClick = onClick)
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = formatAccountNumber(item.number.orEmpty()),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = tierLabel(item.tier),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text(
            text = if ((item.fee ?: 0) > 0) formatVnd(item.fee ?: 0) else "Miễn phí",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.primary,
        )
    }
}

@Composable
private fun FeeAccountRow(account: BankAccount, selected: Boolean, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
    ) {
        RadioButton(selected = selected, onClick = onClick)
        Column(modifier = Modifier.weight(1f)) {
            Text(account.name, style = MaterialTheme.typography.bodyMedium)
            Text(
                text = formatAccountNumber(account.number),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text(formatVnd(account.balance), style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun OtpStep(state: OpenAccountUiState, actions: OpenAccountActions) {
    SectionCard(centered = true) {
        Text(
            text = "Mã OTP đã được gửi đến email",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(state.recipient, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(20.dp))
        OtpInput(
            code = state.code,
            onCodeChange = actions.onCodeChange,
            isError = state.error != null,
            enabled = !state.isSubmitting,
            modifier = Modifier.fillMaxWidth(),
        )
        if (state.error != null) {
            Text(
                text = state.error,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 12.dp),
            )
        }
        if (state.resendCountdown > 0) {
            Text(
                text = "Gửi lại mã sau ${formatCountdown(state.resendCountdown)}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 12.dp),
            )
        } else {
            TextButton(onClick = actions.onResendOtp, enabled = !state.isSubmitting) { Text("Gửi lại mã") }
        }
        Button(
            onClick = actions.onVerifyOtp,
            enabled = state.code.length == 6 && !state.isSubmitting,
            shape = ButtonShape,
            modifier = Modifier
                .padding(top = 12.dp)
                .fillMaxWidth()
                .height(52.dp),
        ) {
            if (state.isSubmitting) {
                CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
            } else {
                Text("Xác nhận", fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun DoneStep(state: OpenAccountUiState, actions: OpenAccountActions) {
    val account = state.opened
    SectionCard(centered = true) {
        Text("Mở tài khoản thành công", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(12.dp))
        Text(
            text = formatAccountNumber(account?.accountNumber.orEmpty()),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary,
        )
        Text(
            text = listOfNotNull(account?.nickname, tierLabel(account?.numberTier)).joinToString(" · "),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = if (state.openedFee > 0) "Phí đã trừ: ${formatVnd(state.openedFee)}" else "Miễn phí",
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(top = 8.dp),
        )
        Button(
            onClick = actions.onDone,
            shape = ButtonShape,
            modifier = Modifier
                .padding(top = 20.dp)
                .fillMaxWidth()
                .height(52.dp),
        ) {
            Text("Về màn chính", fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun ModeButton(label: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    if (selected) {
        Button(onClick = onClick, shape = ButtonShape, modifier = modifier) { Text(label, textAlign = TextAlign.Center) }
    } else {
        OutlinedButton(onClick = onClick, shape = ButtonShape, modifier = modifier) {
            Text(label, textAlign = TextAlign.Center)
        }
    }
}

@Composable
private fun SectionCard(centered: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 6.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            horizontalAlignment = if (centered) Alignment.CenterHorizontally else Alignment.Start,
            content = content,
        )
    }
}

@Preview(showBackground = true, heightDp = 1100)
@Composable
private fun OpenAccountPreview() {
    HydroTheme {
        OpenAccountContent(
            state = OpenAccountUiState(
                number = "1508196868",
                suggestions = listOf(
                    VanityNumberInfo("15081996", "NICE", 99_000),
                    VanityNumberInfo("19968888", "VERY_NICE", 499_000),
                ),
                accounts = listOf(BankAccount("19030000000001", "Tài khoản thanh toán", 25_000_000)),
                feeAccount = "19030000000001",
            ),
            actions = OpenAccountActions({}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}),
        )
    }
}
