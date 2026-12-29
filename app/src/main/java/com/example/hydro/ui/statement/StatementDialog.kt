package com.example.hydro.ui.statement

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.hydro.data.account.BankAccount
import com.example.hydro.ui.components.PdfViewerDialog

/**
 * Hộp tải sao kê: chọn tài khoản, kỳ (chọn nhanh hoặc từ ngày – đến ngày, tối đa 3 tháng), rồi xem PDF trong ứng dụng,
 * lưu về máy hoặc chia sẻ. Dùng ở màn lịch sử giao dịch và trang chủ.
 */
@Composable
fun StatementDialog(
    accounts: List<BankAccount>,
    selectedAccount: String?,
    onDismiss: () -> Unit,
    viewModel: StatementViewModel = viewModel(key = "statement"),
) {
    LaunchedEffect(Unit) { viewModel.start(accounts, selectedAccount) }
    val state = viewModel.uiState

    val pdf = state.pdf
    if (pdf != null) {
        PdfViewerDialog(
            title = "Sao kê tài khoản",
            pdf = pdf,
            fileName = state.fileName,
            onDismiss = viewModel::closeViewer,
            allowShare = true,
            allowSave = true,
        )
        return
    }

    Dialog(onDismissRequest = onDismiss) {
        StatementForm(
            state = state,
            onSelectAccount = viewModel::selectAccount,
            onQuick = viewModel::selectQuick,
            onFrom = viewModel::setFrom,
            onTo = viewModel::setTo,
            onLoad = viewModel::load,
            onDismiss = onDismiss,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StatementForm(
    state: StatementUiState,
    onSelectAccount: (String) -> Unit,
    onQuick: (QuickRange) -> Unit,
    onFrom: (Day) -> Unit,
    onTo: (Day) -> Unit,
    onLoad: () -> Unit,
    onDismiss: () -> Unit,
) {
    var picking by remember { mutableStateOf<String?>(null) }   // "from" | "to"

    picking?.let { which ->
        val initial = (if (which == "from") state.from else state.to) ?: StatementRange.today()
        val pickerState = rememberDatePickerState(initialSelectedDateMillis = initial.utcMillis())
        DatePickerDialog(
            onDismissRequest = { picking = null },
            confirmButton = {
                TextButton(onClick = {
                    pickerState.selectedDateMillis?.let { millis ->
                        val day = Day.fromUtcMillis(millis)
                        if (which == "from") onFrom(day) else onTo(day)
                    }
                    picking = null
                }) { Text("Chọn") }
            },
            dismissButton = { TextButton(onClick = { picking = null }) { Text("Huỷ") } },
        ) {
            DatePicker(state = pickerState)
        }
    }

    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Tải sao kê tài khoản", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)

            if (state.accounts.size > 1) {
                Text("Tài khoản", style = MaterialTheme.typography.labelLarge)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                ) {
                    state.accounts.forEach { account ->
                        FilterChip(
                            selected = account.number == state.accountNumber,
                            onClick = { onSelectAccount(account.number) },
                            label = { Text(account.name + " · " + account.number.takeLast(4)) },
                        )
                    }
                }
            } else {
                Text(
                    text = "Tài khoản " + state.accountNumber.orEmpty(),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Text("Kỳ sao kê", style = MaterialTheme.typography.labelLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                QuickRange.entries.forEach { range ->
                    FilterChip(selected = state.quick == range, onClick = { onQuick(range) }, label = { Text(range.label) })
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedButton(onClick = { picking = "from" }, modifier = Modifier.weight(1f)) {
                    Text("Từ " + (state.from?.display() ?: "…"))
                }
                OutlinedButton(onClick = { picking = "to" }, modifier = Modifier.weight(1f)) {
                    Text("Đến " + (state.to?.display() ?: "…"))
                }
            }
            Text(
                text = "Tối đa 3 tháng mỗi lần tải. Sao kê mở ngay trong ứng dụng, bạn có thể lưu về máy hoặc chia sẻ.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            state.error?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = onDismiss, modifier = Modifier.weight(1f)) { Text("Đóng") }
                Button(
                    onClick = onLoad,
                    enabled = !state.isLoading,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1.4f).height(48.dp),
                ) {
                    if (state.isLoading) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    } else {
                        Text("Xem sao kê", fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}
