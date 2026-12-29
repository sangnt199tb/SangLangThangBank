package com.example.hydro.ui.transfer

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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AssistChip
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
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.hydro.data.account.BankAccount
import com.example.hydro.data.api.RecipientResponse
import com.example.hydro.data.api.TransferLimits
import com.example.hydro.data.api.TransferReceipt
import com.example.hydro.ui.components.BrandHeader
import com.example.hydro.ui.components.BrandHeaderOverlap
import com.example.hydro.ui.components.findFragmentActivity
import com.example.hydro.ui.components.scanFingerprint
import com.example.hydro.ui.facecapture.FaceCameraScreen
import com.example.hydro.ui.home.formatAccountNumber
import com.example.hydro.ui.home.formatIsoDateTime
import com.example.hydro.ui.home.formatVnd
import com.example.hydro.ui.otp.OTP_LENGTH
import com.example.hydro.ui.otp.OtpInput
import com.example.hydro.ui.otp.formatCountdown
import com.example.hydro.ui.theme.HydroTheme

private val ButtonShape = RoundedCornerShape(12.dp)

/** Màn chuyển tiền nội bộ HUST Bank. [onBack]: về màn chính (màn chính tự tải lại số dư qua BalanceUpdates). */
@Composable
fun TransferScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: TransferViewModel = viewModel(),
) {
    val state = viewModel.uiState
    val context = LocalContext.current

    LaunchedEffect(state.fingerprintRequest) {
        val request = state.fingerprintRequest ?: return@LaunchedEffect
        val activity = context.findFragmentActivity() ?: return@LaunchedEffect
        viewModel.onFingerprintResult(
            activity.scanFingerprint(
                title = "Xác nhận chuyển ${formatVnd(state.amountValue)}",
                subtitle = "Đặt ngón tay đã đăng ký lên cảm biến",
                signature = request.signature,
            ),
        )
    }

    if (state.isCameraOpen) {
        FaceCameraScreen(
            pendingPhoto = state.pendingPhoto,
            error = state.cameraError,
            onPhotoTaken = viewModel::onPhotoTaken,
            onCaptureError = viewModel::onCaptureError,
            onRetake = viewModel::retake,
            onConfirm = viewModel::confirmFace,
            onClose = viewModel::closeCamera,
            modifier = modifier,
        )
        return
    }

    TransferContent(
        state = state,
        actions = TransferActions(
            onDebitAccountChange = viewModel::onDebitAccountChange,
            onRecipientInputChange = viewModel::onRecipientInputChange,
            onLookup = viewModel::lookupRecipient,
            onPickOwnAccount = viewModel::pickOwnAccount,
            onAmountChange = viewModel::onAmountChange,
            onDescriptionChange = viewModel::onDescriptionChange,
            onSubmit = viewModel::submit,
            onUseOtp = viewModel::useOtp,
            onCodeChange = viewModel::onCodeChange,
            onVerifyOtp = viewModel::verifyOtp,
            onResendOtp = viewModel::resendOtp,
            onOpenCamera = viewModel::openCamera,
            onBackToForm = viewModel::backToForm,
            onNewTransfer = viewModel::newTransfer,
            onBack = onBack,
        ),
        modifier = modifier,
    )
}

/** Gom các hàm xử lý để Content gọn tham số. */
class TransferActions(
    val onDebitAccountChange: (String) -> Unit = {},
    val onRecipientInputChange: (String) -> Unit = {},
    val onLookup: () -> Unit = {},
    val onPickOwnAccount: (String) -> Unit = {},
    val onAmountChange: (String) -> Unit = {},
    val onDescriptionChange: (String) -> Unit = {},
    val onSubmit: () -> Unit = {},
    val onUseOtp: () -> Unit = {},
    val onCodeChange: (String) -> Unit = {},
    val onVerifyOtp: () -> Unit = {},
    val onResendOtp: () -> Unit = {},
    val onOpenCamera: () -> Unit = {},
    val onBackToForm: () -> Unit = {},
    val onNewTransfer: () -> Unit = {},
    val onBack: () -> Unit = {},
)

@Composable
private fun TransferContent(state: TransferUiState, actions: TransferActions, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .imePadding()
            .verticalScroll(rememberScrollState()),
    ) {
        BrandHeader(
            title = "Chuyển tiền",
            subtitle = "Chuyển tiền miễn phí tới tài khoản HUST Bank.",
            onBack = when (state.step) {
                TransferStep.OTP, TransferStep.FACE -> actions.onBackToForm
                else -> actions.onBack
            },
        )
        Column(
            modifier = Modifier
                .offset(y = -BrandHeaderOverlap)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            when (state.step) {
                TransferStep.FORM -> FormStep(state, actions)
                TransferStep.OTP -> OtpStep(state, actions)
                TransferStep.FACE -> FaceStep(state, actions)
                TransferStep.RESULT -> ResultStep(state.receipt, actions)
            }
            Spacer(Modifier.navigationBarsPadding())
        }
    }
}

@Composable
private fun FormStep(state: TransferUiState, actions: TransferActions) {
    SectionCard {
        SectionTitle("Từ tài khoản")
        if (state.accounts.isEmpty()) {
            CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
        }
        state.accounts.forEach { account ->
            AccountRow(account, selected = account.number == state.debitAccount) {
                actions.onDebitAccountChange(account.number)
            }
        }
    }

    SectionCard {
        SectionTitle("Người nhận")
        OutlinedTextField(
            value = state.recipientInput,
            onValueChange = actions.onRecipientInputChange,
            label = { Text("Số tài khoản hoặc số điện thoại") },
            singleLine = true,
            isError = state.recipientError != null,
            supportingText = state.recipientError?.let { { Text(it) } },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { actions.onLookup() }),
            trailingIcon = {
                if (state.isLookingUp) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                } else {
                    TextButton(onClick = actions.onLookup, enabled = state.recipientInput.length >= 6) { Text("Kiểm tra") }
                }
            },
            modifier = Modifier.fillMaxWidth(),
        )
        val ownOthers = state.accounts.filter { it.number != state.debitAccount }
        if (ownOthers.isNotEmpty() && state.recipient == null) {
            Text(
                text = "Chuyển giữa các tài khoản của bạn",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ownOthers.take(3).forEach { account ->
                    AssistChip(
                        onClick = { actions.onPickOwnAccount(account.number) },
                        label = { Text(account.number) },
                    )
                }
            }
        }
        state.recipient?.let { RecipientCard(it) }
    }

    SectionCard {
        SectionTitle("Số tiền")
        OutlinedTextField(
            value = state.amount,
            onValueChange = actions.onAmountChange,
            label = { Text("Số tiền (đồng)") },
            singleLine = true,
            readOnly = state.amountLocked,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next),
            supportingText = { Text(amountHint(state)) },
            isError = state.amountValue in 1 until TransferUiState.MIN_AMOUNT ||
                (state.sourceBalance != null && state.amountValue > state.sourceBalance!!) || exceedsMonthly(state),
            modifier = Modifier.fillMaxWidth(),
        )
        if (state.amountLocked) {
            Text(
                text = "Số tiền do người nhận đặt trong mã QR, không sửa được.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        MonthlyLimitNote(state)
        OutlinedTextField(
            value = state.description,
            onValueChange = actions.onDescriptionChange,
            label = { Text("Nội dung (không bắt buộc)") },
            placeholder = { Text("Ví dụ: Tra tien an trua") },
            singleLine = true,
            modifier = Modifier
                .padding(top = 8.dp)
                .fillMaxWidth(),
        )
        Text(
            text = "Dưới 10 triệu: xác nhận bằng vân tay (hoặc OTP). Từ 10 triệu, hoặc tổng trong ngày trên 20 triệu: " +
                "xác thực khuôn mặt.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 8.dp),
        )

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
                Text("Chuyển tiền", fontWeight = FontWeight.SemiBold)
            }
        }
        if (state.canUseOtp) {
            TextButton(onClick = actions.onUseOtp, modifier = Modifier.fillMaxWidth()) {
                Text("Xác nhận bằng mã OTP qua email")
            }
        }
    }
}

private fun amountHint(state: TransferUiState): String {
    val amount = state.amountValue
    val balance = state.sourceBalance
    return when {
        amount == 0L -> "Tối thiểu ${formatVnd(TransferUiState.MIN_AMOUNT)}" +
            (balance?.let { " · Số dư ${formatVnd(it)}" } ?: "")
        amount < TransferUiState.MIN_AMOUNT -> "Tối thiểu ${formatVnd(TransferUiState.MIN_AMOUNT)}"
        balance != null && amount > balance -> "Vượt số dư (${formatVnd(balance)})"
        exceedsMonthly(state) -> "Vượt hạn mức tháng còn lại (${formatVnd(state.monthlyRemaining ?: 0)})"
        else -> formatVnd(amount)
    }
}

/** Tài khoản mở trực tuyến chuyển cho người khác quá hạn mức tháng còn lại (chuyển cho chính mình không tính). */
private fun exceedsMonthly(state: TransferUiState): Boolean {
    val remaining = state.monthlyRemaining ?: return false
    return state.recipient?.ownAccount != true && state.amountValue > remaining
}

@Composable
private fun MonthlyLimitNote(state: TransferUiState) {
    val limits = state.limits ?: return
    val remaining = state.monthlyRemaining ?: return
    Text(
        text = "Hạn mức tháng còn lại: ${formatVnd(remaining)} / ${formatVnd(limits.monthlyLimit ?: 0)} " +
            "(tài khoản mở trực tuyến). Mang CCCD đến quầy HUST Bank để bỏ giới hạn này.",
        style = MaterialTheme.typography.bodySmall,
        color = if (exceedsMonthly(state)) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 8.dp),
    )
}

@Composable
private fun RecipientCard(recipient: RecipientResponse) {
    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.08f)),
        modifier = Modifier
            .padding(top = 8.dp)
            .fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(recipient.name.orEmpty(), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(
                text = formatAccountNumber(recipient.accountNumber.orEmpty()) + " · " + recipient.bankName.orEmpty(),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (recipient.ownAccount == true) {
                Text(
                    text = "Tài khoản của bạn",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}

@Composable
private fun AccountRow(account: BankAccount, selected: Boolean, onClick: () -> Unit) {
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

/** Tóm tắt lệnh ở bước xác thực. */
@Composable
private fun OrderSummary(state: TransferUiState) {
    val start = state.start
    Text(
        text = formatVnd(start?.amount ?: state.amountValue),
        style = MaterialTheme.typography.headlineSmall,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.primary,
    )
    Text(
        text = "tới ${start?.creditName ?: state.recipient?.name.orEmpty()} · " +
            formatAccountNumber(start?.creditAccount ?: state.recipient?.accountNumber.orEmpty()),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
    )
    Spacer(Modifier.height(16.dp))
}

@Composable
private fun OtpStep(state: TransferUiState, actions: TransferActions) {
    SectionCard(centered = true) {
        OrderSummary(state)
        Text(
            text = "Mã OTP đã được gửi đến email",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = state.start?.otp?.maskedRecipient.orEmpty(),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.height(20.dp))
        OtpInput(
            code = state.code,
            onCodeChange = actions.onCodeChange,
            isError = state.error != null,
            enabled = !state.isSubmitting,
            modifier = Modifier.fillMaxWidth(),
        )
        ErrorText(state.error)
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
        PrimaryButton("Xác nhận", state.isSubmitting, enabled = state.code.length == OTP_LENGTH, onClick = actions.onVerifyOtp)
    }
}

@Composable
private fun FaceStep(state: TransferUiState, actions: TransferActions) {
    SectionCard(centered = true) {
        OrderSummary(state)
        Text(
            text = "Giao dịch giá trị lớn cần xác thực khuôn mặt. Hãy chụp ảnh chân dung ở nơi đủ sáng, " +
                "không đeo kính, khẩu trang.",
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center,
        )
        ErrorText(state.error)
        PrimaryButton(
            label = if (state.error != null) "Chụp lại" else "Chụp khuôn mặt",
            loading = state.isSubmitting,
            onClick = actions.onOpenCamera,
        )
        if (state.isSubmitting) {
            Text(
                text = "Đang so khớp khuôn mặt, vui lòng chờ...",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
    }
}

@Composable
private fun ResultStep(receipt: TransferReceipt?, actions: TransferActions) {
    val success = receipt?.status == "SUCCESS"
    SectionCard(centered = true) {
        Text(
            text = when (receipt?.status) {
                "SUCCESS" -> "Chuyển tiền thành công"
                "PROCESSING" -> "Giao dịch đang xử lý"
                else -> "Chuyển tiền không thành công"
            },
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = if (receipt?.status == "FAILED") MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
        )
        Text(
            text = formatVnd(receipt?.amount ?: 0),
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(top = 8.dp),
        )
        if (!success && receipt?.failureReason != null) {
            ErrorText(failureText(receipt.failureReason))
        }
        Spacer(Modifier.height(12.dp))
        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
        ReceiptRow("Người nhận", receipt?.creditName.orEmpty())
        ReceiptRow("Tài khoản nhận", formatAccountNumber(receipt?.creditAccount.orEmpty()))
        ReceiptRow("Từ tài khoản", formatAccountNumber(receipt?.debitAccount.orEmpty()))
        receipt?.description?.let { ReceiptRow("Nội dung", it) }
        receipt?.debitBalanceAfter?.let { ReceiptRow("Số dư sau giao dịch", formatVnd(it)) }
        ReceiptRow("Thời gian", formatIsoDateTime(receipt?.completedAt ?: receipt?.createdAt))
        ReceiptRow("Mã giao dịch", receipt?.transferId.orEmpty())

        PrimaryButton("Về màn chính", loading = false, onClick = actions.onBack)
        OutlinedButton(
            onClick = actions.onNewTransfer,
            shape = ButtonShape,
            modifier = Modifier
                .padding(top = 8.dp)
                .fillMaxWidth()
                .height(48.dp),
        ) {
            Text("Chuyển tiếp giao dịch khác")
        }
    }
}

/** `failureReason` của biên lai là mã lỗi BE. */
internal fun failureText(code: String): String = when (code) {
    "INSUFFICIENT_BALANCE" -> "Số dư không đủ."
    "ACCOUNT_INVALID" -> "Tài khoản chuyển hoặc nhận không còn hoạt động."
    "BIOMETRIC_INVALID" -> "Xác thực vân tay không hợp lệ."
    "OTP_LOCKED" -> "Nhập sai OTP quá số lần cho phép."
    "OTP_EXPIRED" -> "Mã OTP đã hết hạn."
    "FACE_LOCKED" -> "Xác thực khuôn mặt sai quá số lần cho phép."
    "MONTHLY_LIMIT_EXCEEDED" -> "Vượt hạn mức 100 triệu đồng/tháng của tài khoản mở trực tuyến."
    "EXPIRED" -> "Lệnh chuyển tiền đã hết hạn."
    else -> "Giao dịch không thực hiện được ($code)."
}

@Composable
private fun ReceiptRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(1.4f),
        )
    }
}

@Composable
private fun ErrorText(message: String?) {
    if (message == null) return
    Text(
        text = message,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.error,
        textAlign = TextAlign.Center,
        modifier = Modifier.padding(top = 12.dp),
    )
}

@Composable
private fun PrimaryButton(label: String, loading: Boolean, enabled: Boolean = true, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        enabled = enabled && !loading,
        shape = ButtonShape,
        modifier = Modifier
            .padding(top = 16.dp)
            .fillMaxWidth()
            .height(52.dp),
    ) {
        if (loading) {
            CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
        } else {
            Text(label, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(bottom = 8.dp),
    )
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
private fun TransferFormPreview() {
    HydroTheme {
        TransferContent(
            state = TransferUiState(
                accounts = listOf(
                    BankAccount("19030000000001", "Tài khoản thanh toán", 25_000_000),
                    BankAccount("15081996", "Tiết kiệm", 1_000_000, "NICE"),
                ),
                debitAccount = "19030000000001",
                recipientInput = "0912345678",
                recipient = RecipientResponse("19030000000007", "NGUYEN VAN B", "HUST BANK", false),
                amount = "500000",
                description = "Tra tien an trua",
                limits = TransferLimits(2, 10_000, 500_000_000, 1_000_000_000, 0, 100_000_000, 15_000_000, 85_000_000),
            ),
            actions = TransferActions(),
        )
    }
}

@Preview(showBackground = true, heightDp = 900)
@Composable
private fun TransferResultPreview() {
    HydroTheme {
        TransferContent(
            state = TransferUiState(
                step = TransferStep.RESULT,
                receipt = TransferReceipt(
                    "TF20261117000001", "SUCCESS", 500_000, "19030000000001", "19030000000007", "NGUYEN VAN B",
                    "Tra tien an trua", 24_500_000, null, "2026-11-17T20:15:00+07:00", "2026-11-17T20:15:02+07:00",
                ),
            ),
            actions = TransferActions(),
        )
    }
}
