package com.example.hydro.ui.qr

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.hydro.data.qr.QrImages
import com.example.hydro.ui.components.BrandHeader
import com.example.hydro.ui.components.BrandHeaderOverlap
import com.example.hydro.ui.home.formatAccountNumber
import com.example.hydro.ui.home.formatVnd

private const val QR_SIZE = 720

/** Mã QR nhận tiền: chọn tài khoản, nhập số tiền / nội dung (không bắt buộc), lưu ảnh hoặc chia sẻ. */
@Composable
fun QrReceiveScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: QrReceiveViewModel = viewModel(),
) {
    val state = viewModel.uiState
    val context = LocalContext.current
    val snackbar = remember { SnackbarHostState() }
    val qrText = state.qrText
    val qr = remember(qrText) { qrText?.let { QrImages.qrBitmap(it, QR_SIZE) } }

    LaunchedEffect(state.message) {
        val message = state.message ?: return@LaunchedEffect
        viewModel.onMessageShown()
        snackbar.showSnackbar(message)
    }

    fun card() = qr?.let {
        QrImages.cardBitmap(it, listOfNotNull(
            state.holderName.ifBlank { null },
            "STK " + formatAccountNumber(state.selectedAccount.orEmpty()),
            state.amountValue?.let { amount -> "Số tiền: " + formatVnd(amount) },
            state.note.trim().ifEmpty { null },
        ))
    }

    Box(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .imePadding()
                .verticalScroll(rememberScrollState()),
        ) {
            BrandHeader(
                title = "Nhận tiền bằng QR",
                subtitle = "Người chuyển quét mã này bằng app HUST Bank.",
                onBack = onBack,
            )
            Column(
                modifier = Modifier
                    .offset(y = -BrandHeaderOverlap)
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 6.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(20.dp),
                    ) {
                        when {
                            state.isLoading -> CircularProgressIndicator(modifier = Modifier.padding(48.dp))
                            qr == null -> Text(
                                text = state.error ?: "Chưa có tài khoản để nhận tiền.",
                                color = MaterialTheme.colorScheme.error,
                                textAlign = TextAlign.Center,
                            )
                            else -> {
                                Image(
                                    bitmap = qr.asImageBitmap(),
                                    contentDescription = "Mã QR nhận tiền",
                                    modifier = Modifier.size(240.dp),
                                )
                                Spacer(Modifier.height(12.dp))
                                Text(state.holderName, style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold)
                                Text(
                                    text = formatAccountNumber(state.selectedAccount.orEmpty()) + " · HUST Bank",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                state.amountValue?.let {
                                    Text(
                                        text = formatVnd(it),
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.padding(top = 4.dp),
                                    )
                                }
                            }
                        }
                    }
                }

                if (state.accounts.size > 1) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        state.accounts.take(3).forEach { account ->
                            FilterChip(
                                selected = account.number == state.selectedAccount,
                                onClick = { viewModel.selectAccount(account.number) },
                                label = { Text(account.number) },
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = state.amount,
                    onValueChange = viewModel::onAmountChange,
                    label = { Text("Số tiền (không bắt buộc)") },
                    supportingText = {
                        Text(state.amountValue?.let { formatVnd(it) + " · người chuyển không sửa được" }
                            ?: "Để trống: người chuyển tự nhập số tiền")
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = state.note,
                    onValueChange = viewModel::onNoteChange,
                    label = { Text("Nội dung (không bắt buộc)") },
                    supportingText = { Text("Trong mã QR nội dung được bỏ dấu") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedButton(
                        onClick = {
                            val image = card() ?: return@OutlinedButton
                            val saved = QrImages.saveToGallery(context, image, "hustbank-qr-${System.currentTimeMillis()}")
                            viewModel.showMessage(
                                if (saved) "Đã lưu vào thư viện ảnh (Pictures/HUST Bank)"
                                else "Máy này không lưu trực tiếp được, hãy dùng Chia sẻ",
                            )
                        },
                        enabled = qr != null,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(52.dp),
                    ) { Text("Lưu ảnh") }
                    Button(
                        onClick = { card()?.let { QrImages.share(context, it) } },
                        enabled = qr != null,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(52.dp),
                    ) { Text("Chia sẻ", fontWeight = FontWeight.SemiBold) }
                }
                Spacer(Modifier.navigationBarsPadding())
            }
        }
        SnackbarHost(
            hostState = snackbar,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(16.dp),
        )
    }
}
