package com.example.hydro.ui.history

import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import com.example.hydro.ui.statement.StatementDialog
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.hydro.R
import com.example.hydro.ui.components.BrandHeader
import com.example.hydro.ui.home.formatAccountNumber
import com.example.hydro.ui.home.formatSignedVnd
import com.example.hydro.ui.home.formatVnd
import com.example.hydro.ui.theme.MoneyInGreen
import com.example.hydro.ui.theme.MoneyInGreenDark

/** Màn lịch sử giao dịch (docs/design/lich-su-va-qr.md mục 1). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: HistoryViewModel = viewModel(),
) {
    val state = viewModel.uiState
    val listState = rememberLazyListState()
    var showStatement by rememberSaveable { mutableStateOf(false) }
    if (showStatement) {
        StatementDialog(
            accounts = state.accounts,
            selectedAccount = state.selectedAccount,
            onDismiss = { showStatement = false },
        )
    }

    // Còn 5 dòng nữa là hết danh sách thì tải trang tiếp
    val nearEnd by remember {
        derivedStateOf {
            val last = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            last >= listState.layoutInfo.totalItemsCount - 5
        }
    }
    LaunchedEffect(nearEnd, state.hasMore) {
        if (nearEnd && state.hasMore) viewModel.loadMore()
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        BrandHeader(title = "Lịch sử giao dịch", subtitle = "Biến động số dư theo từng tài khoản.", onBack = onBack)

        if (state.accounts.size > 1) {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            ) {
                items(state.accounts, key = { it.number }) { account ->
                    FilterChip(
                        selected = account.number == state.selectedAccount,
                        onClick = { viewModel.selectAccount(account.number) },
                        label = { Text(account.name + " · " + account.number.takeLast(4)) },
                    )
                }
            }
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(start = 16.dp, end = 4.dp),
        ) {
            Text(
                text = state.selectedAccount?.let { "Tài khoản " + formatAccountNumber(it) }.orEmpty(),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = { showStatement = true }, enabled = state.accounts.isNotEmpty()) {
                Text("Sao kê", fontWeight = FontWeight.SemiBold)
            }
            IconButton(onClick = viewModel::toggleBalance) {
                Icon(
                    painter = painterResource(
                        if (state.isBalanceVisible) R.drawable.ic_visibility_off else R.drawable.ic_visibility,
                    ),
                    contentDescription = if (state.isBalanceVisible) "Ẩn số dư" else "Hiện số dư",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        PullToRefreshBox(
            isRefreshing = state.isRefreshing,
            onRefresh = viewModel::refresh,
            modifier = Modifier.weight(1f),
        ) {
            when {
                state.isLoading && state.items.isEmpty() -> Box(Modifier.fillMaxSize(), Alignment.Center) {
                    CircularProgressIndicator()
                }
                state.error != null && state.items.isEmpty() -> Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                ) {
                    Text(state.error, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.error)
                    TextButton(onClick = viewModel::retry) { Text("Thử lại") }
                }
                else -> HistoryList(state, listState = listState, onClick = viewModel::openDetail)
            }
        }
    }

    state.selected?.let { item ->
        ModalBottomSheet(onDismissRequest = viewModel::closeDetail) {
            EntryDetail(item, state.isBalanceVisible)
        }
    }
}

@Composable
private fun HistoryList(
    state: HistoryUiState,
    listState: androidx.compose.foundation.lazy.LazyListState,
    onClick: (HistoryItem) -> Unit,
) {
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
    ) {
        if (state.items.isEmpty()) {
            item {
                Text(
                    text = "Chưa có giao dịch nào.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(32.dp),
                )
            }
        }
        state.items.groupBy { it.dayLabel }.forEach { (day, rows) ->
            item(key = "day-$day") {
                Text(
                    text = day,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                )
            }
            items(rows, key = { "${it.entry.refId}-${it.entry.entryType}-${it.entry.direction}" }) { row ->
                HistoryRow(row, state.isBalanceVisible, onClick = { onClick(row) })
                HorizontalDivider(
                    color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f),
                    modifier = Modifier.padding(start = 68.dp),
                )
            }
        }
        if (state.isLoadingMore) {
            item {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    Alignment.Center,
                ) { CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp) }
            }
        }
        item { Spacer(Modifier.navigationBarsPadding()) }
    }
}

@Composable
private fun HistoryRow(item: HistoryItem, isBalanceVisible: Boolean, onClick: () -> Unit) {
    val isMoneyIn = item.amount > 0
    val moneyInColor = if (isSystemInDarkTheme()) MoneyInGreenDark else MoneyInGreen
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(40.dp)
                .background(
                    if (isMoneyIn) moneyInColor.copy(alpha = 0.15f) else MaterialTheme.colorScheme.primaryContainer,
                    CircleShape,
                ),
        ) {
            Text(
                text = if (isMoneyIn) "+" else "−",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = if (isMoneyIn) moneyInColor else MaterialTheme.colorScheme.primary,
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = listOfNotNull(item.time.ifBlank { null }, item.note?.takeIf { it.isNotBlank() })
                    .joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(8.dp))
        Column(horizontalAlignment = Alignment.End) {
            Text(
                text = formatSignedVnd(item.amount),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = if (isMoneyIn) moneyInColor else MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = "Số dư " + if (isBalanceVisible) formatVnd(item.entry.balanceAfter ?: 0) else "••••• ₫",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun EntryDetail(item: HistoryItem, isBalanceVisible: Boolean) {
    val entry = item.entry
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .navigationBarsPadding()
            .padding(bottom = 24.dp),
    ) {
        Text(
            text = formatSignedVnd(item.amount),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary,
        )
        Text(item.title, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
        Spacer(Modifier.height(12.dp))
        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
        DetailRow("Loại giao dịch", entryTypeLabel(entry.entryType))
        DetailRow("Thời gian", entry.createdAt ?: "—")
        entry.counterpartyName?.let { DetailRow(if (item.amount > 0) "Người chuyển" else "Người nhận", it) }
        entry.counterpartyAccount?.let { DetailRow("Tài khoản", formatAccountNumber(it)) }
        DetailRow("Nội dung", entry.description ?: "—")
        DetailRow("Số dư sau giao dịch", if (isBalanceVisible) formatVnd(entry.balanceAfter ?: 0) else "••••• ₫")
        DetailRow("Mã giao dịch", entry.refId ?: "—")
    }
}

@Composable
private fun DetailRow(label: String, value: String) {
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
