package com.example.hydro.ui.vneid

import com.example.hydro.ui.components.PdfViewerDialog
import androidx.compose.ui.Alignment
import androidx.compose.material3.Checkbox
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.hydro.R
import com.example.hydro.ui.components.BrandHeader
import com.example.hydro.ui.components.BrandHeaderOverlap
import com.example.hydro.ui.theme.HydroTheme

/** V3: chọn tên đăng nhập rồi gửi yêu cầu chia sẻ thông tin sang VNeID. */
@Composable
fun VneidSubmitScreen(
    onSubmitted: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: VneidSubmitViewModel = viewModel(),
) {
    val state = viewModel.uiState
    LaunchedEffect(state.isSubmitted) {
        if (state.isSubmitted) {
            onSubmitted()
            viewModel.onSubmittedHandled()
        }
    }
    VneidSubmitContent(
        state = state,
        onUsernameChange = viewModel::onUsernameChange,
        onSubmit = viewModel::submit,
        modifier = modifier,
        onOpenContract = viewModel::openContract,
    )
    val pdf = state.contractPdf
    if (state.isContractOpen && pdf != null) {
        PdfViewerDialog(
            title = state.contractSample?.title ?: "Thoả thuận mở tài khoản",
            pdf = pdf,
            fileName = "thoa-thuan-mau.pdf",
            onDismiss = viewModel::onContractClosed,
            acceptLabel = "Tôi đã đọc và đồng ý",
            requireReadToEnd = true,
            onAccept = viewModel::onContractAccepted,
        )
    }
}

@Composable
private fun VneidSubmitContent(
    state: VneidSubmitUiState,
    onUsernameChange: (String) -> Unit,
    onSubmit: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenContract: () -> Unit = {},
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .imePadding()
            .verticalScroll(rememberScrollState()),
    ) {
        BrandHeader(
            title = "Chọn tên đăng nhập",
            subtitle = "Mật khẩu tạm sẽ được gửi qua email khi tài khoản mở xong.",
        )
        Column(
            modifier = Modifier
                .offset(y = -BrandHeaderOverlap)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            VneidCard {
                OutlinedTextField(
                    value = state.username,
                    onValueChange = onUsernameChange,
                    label = { Text("Tên đăng nhập") },
                    leadingIcon = { Icon(painterResource(R.drawable.ic_person), contentDescription = null) },
                    isError = state.usernameError != null,
                    supportingText = {
                        Text(state.usernameError ?: "Mặc định là số điện thoại, bạn có thể đổi (6-20 ký tự).")
                    },
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Ascii,
                        autoCorrectEnabled = false,
                        imeAction = ImeAction.Done,
                    ),
                    keyboardActions = KeyboardActions(onDone = { onSubmit() }),
                    singleLine = true,
                    enabled = !state.isSubmitting,
                    shape = VneidFieldShape,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    "Bấm \"Gửi yêu cầu\", ngân hàng sẽ gửi yêu cầu chia sẻ thông tin tới tài khoản VNeID của bạn. " +
                        "Bạn có 15 phút để mở VNeID và đồng ý.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                ContractConsent(
                    accepted = state.contractAccepted,
                    loading = state.isContractLoading,
                    enabled = !state.isSubmitting,
                    onOpen = onOpenContract,
                )
                VneidError(state.errorMessage)
                VneidPrimaryButton(
                    text = "Gửi yêu cầu",
                    onClick = onSubmit,
                    enabled = state.contractAccepted,
                    isLoading = state.isSubmitting,
                )
            }
            Spacer(Modifier.navigationBarsPadding())
        }
    }
}

/**
 * Đồng ý bản mẫu thoả thuận mở tài khoản. Ô chỉ được tích sau khi khách mở, đọc tới trang cuối và bấm đồng ý.
 * Hợp đồng có thông tin khách được ngân hàng gửi qua email khi mở tài khoản xong.
 */
@Composable
private fun ContractConsent(accepted: Boolean, loading: Boolean, enabled: Boolean, onOpen: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled && !loading, onClick = onOpen),
    ) {
        Checkbox(checked = accepted, onCheckedChange = null, enabled = enabled)
        Text(
            text = if (loading) "Đang tải thoả thuận…" else if (accepted) {
                "Tôi đã đọc và đồng ý Thoả thuận mở và sử dụng tài khoản thanh toán (bấm để xem lại)."
            } else {
                "Bấm để đọc Thoả thuận mở và sử dụng tài khoản thanh toán. Thông tin của bạn được điền khi ngân hàng " +
                    "nhận dữ liệu từ VNeID."
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun VneidSubmitPreview() {
    HydroTheme { VneidSubmitContent(VneidSubmitUiState(username = "0912345678"), {}, {}) }
}
