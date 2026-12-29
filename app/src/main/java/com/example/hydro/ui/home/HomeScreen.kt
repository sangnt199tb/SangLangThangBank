package com.example.hydro.ui.home

import com.example.hydro.ui.statement.StatementDialog
import com.example.hydro.ui.components.PdfViewerDialog
import androidx.annotation.DrawableRes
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.hydro.data.api.DeviceItem
import com.example.hydro.data.account.tierLabel
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import com.example.hydro.R
import com.example.hydro.data.account.BankAccount
import com.example.hydro.data.account.HomeData
import com.example.hydro.data.account.Transaction
import com.example.hydro.data.auth.UserProfile
import com.example.hydro.ui.components.StatusBarIcons
import com.example.hydro.ui.theme.BrandRed
import com.example.hydro.ui.theme.BrandRedDark
import com.example.hydro.ui.theme.HydroTheme
import com.example.hydro.ui.theme.MoneyInGreen
import com.example.hydro.ui.theme.MoneyInGreenDark
import kotlinx.coroutines.launch

/** Thẻ tài khoản đè lên phần đầu màu đỏ một đoạn bằng chừng này. */
private val HeaderOverlap = 56.dp

/** Các tiện ích trên màn chính. Đã làm: chuyển tiền, quét QR, mở tài khoản số đẹp, thẻ, tiết kiệm, vay. */
private enum class QuickAction(val label: String, @param:DrawableRes val icon: Int) {
    TRANSFER("Chuyển tiền", R.drawable.ic_transfer),
    QR("Quét QR", R.drawable.ic_qr),
    TOP_UP("Nạp tiền\nđiện thoại", R.drawable.ic_smartphone),
    BILL("Thanh toán\nhoá đơn", R.drawable.ic_receipt),
    OPEN_ACCOUNT("Mở tài khoản\nsố đẹp", R.drawable.ic_bank),
    CARD("Thẻ", R.drawable.ic_card),
    SAVING("Tiết kiệm", R.drawable.ic_savings),
    LOAN("Vay", R.drawable.ic_loan),
}

/**
 * Màn chính sau khi đăng nhập: lời chào, thẻ tài khoản, tiện ích và giao dịch gần đây.
 * [onLoggedOut] được gọi khi khách đăng xuất, hoặc khi không còn khách đăng nhập (phải đăng nhập lại).
 */
@Composable
fun HomeScreen(
    onLoggedOut: () -> Unit,
    onEnableBiometric: () -> Unit,
    onOpenAccount: () -> Unit,
    onTransfer: () -> Unit = {},
    onHistory: (balanceVisible: Boolean) -> Unit = {},
    onScanQr: () -> Unit = {},
    onReceiveQr: () -> Unit = {},
    onCards: () -> Unit = {},
    onSavings: () -> Unit = {},
    onLoans: () -> Unit = {},
    modifier: Modifier = Modifier,
    viewModel: HomeViewModel = viewModel(),
) {
    val state = viewModel.uiState
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    LaunchedEffect(state.isLoggedOut, state.isSessionExpired) {
        if (state.isLoggedOut || state.isSessionExpired) onLoggedOut()
    }

    LaunchedEffect(state.biometricMessage) {
        val message = state.biometricMessage ?: return@LaunchedEffect
        viewModel.onBiometricMessageShown()
        snackbarHostState.currentSnackbarData?.dismiss()
        snackbarHostState.showSnackbar(message)
    }

    HomeContent(
        state = state,
        onToggleBalance = viewModel::toggleBalanceVisible,
        onLogout = viewModel::logout,
        onRetry = viewModel::retry,
        onEnableBiometric = onEnableBiometric,
        onOpenAccount = onOpenAccount,
        onTransfer = onTransfer,
        onHistory = { onHistory(state.isBalanceVisible) },
        onScanQr = onScanQr,
        onReceiveQr = onReceiveQr,
        onCards = onCards,
        onSavings = onSavings,
        onLoans = onLoans,
        onDisableBiometric = viewModel::disableBiometric,
        onOpenContract = viewModel::openContract,
        onStatementEmailChange = viewModel::setStatementEmail,
        onFeatureClick = { label ->
            // TODO: làm từng chức năng khi có API của BE
            scope.launch {
                snackbarHostState.currentSnackbarData?.dismiss()
                snackbarHostState.showSnackbar("Chức năng \"${label.replace('\n', ' ')}\" đang được phát triển")
            }
        },
        snackbarHostState = snackbarHostState,
        modifier = modifier,
    )

    state.contractPdf?.let { pdf ->
        PdfViewerDialog(
            title = "Thoả thuận mở tài khoản",
            pdf = pdf,
            fileName = "thoa-thuan-mo-tai-khoan.pdf",
            onDismiss = viewModel::onContractClosed,
            allowShare = true,
        )
    }
}

/** Phần giao diện chỉ hiển thị theo [state], không chứa logic: dễ xem trước (Preview). */
@Composable
private fun HomeContent(
    state: HomeUiState,
    onToggleBalance: () -> Unit,
    onLogout: () -> Unit,
    onRetry: () -> Unit,
    onEnableBiometric: () -> Unit,
    onDisableBiometric: () -> Unit,
    onFeatureClick: (label: String) -> Unit,
    onOpenAccount: () -> Unit = {},
    onTransfer: () -> Unit = {},
    onHistory: () -> Unit = {},
    onScanQr: () -> Unit = {},
    onReceiveQr: () -> Unit = {},
    onCards: () -> Unit = {},
    onSavings: () -> Unit = {},
    onLoans: () -> Unit = {},
    snackbarHostState: SnackbarHostState,
    modifier: Modifier = Modifier,
    onOpenContract: () -> Unit = {},
    onStatementEmailChange: (Boolean) -> Unit = {},
) {
    var showStatement by rememberSaveable { mutableStateOf(false) }
    val homeData = state.data
    if (showStatement && homeData != null) {
        StatementDialog(
            accounts = homeData.accounts,
            selectedAccount = homeData.account.number,
            onDismiss = { showStatement = false },
        )
    }
    var showLogoutDialog by rememberSaveable { mutableStateOf(false) }
    var showDisableBiometricDialog by rememberSaveable { mutableStateOf(false) }

    if (showDisableBiometricDialog) {
        AlertDialog(
            onDismissRequest = { showDisableBiometricDialog = false },
            title = { Text("Tắt đăng nhập bằng vân tay") },
            text = { Text("Bạn sẽ phải đăng nhập bằng mật khẩu. Muốn bật lại cần xác thực OTP qua email.") },
            confirmButton = {
                TextButton(onClick = {
                    showDisableBiometricDialog = false
                    onDisableBiometric()
                }) { Text("Tắt") }
            },
            dismissButton = {
                TextButton(onClick = { showDisableBiometricDialog = false }) { Text("Huỷ") }
            },
        )
    }

    if (showLogoutDialog) {
        AlertDialog(
            onDismissRequest = { showLogoutDialog = false },
            title = { Text("Đăng xuất") },
            text = { Text("Bạn có chắc muốn đăng xuất khỏi HUST Bank?") },
            confirmButton = {
                TextButton(onClick = {
                    showLogoutDialog = false
                    onLogout()
                }) { Text("Đăng xuất") }
            },
            dismissButton = {
                TextButton(onClick = { showLogoutDialog = false }) { Text("Huỷ") }
            },
        )
    }

    Box(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .verticalScroll(rememberScrollState()),
        ) {
            HomeHeader(
                fullName = state.user?.fullName.orEmpty(),
                greeting = state.greeting,
                onLogoutClick = { showLogoutDialog = true },
            )

            Column(
                modifier = Modifier
                    .offset(y = -HeaderOverlap)
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                val accounts = state.data?.accounts.orEmpty()
                if (accounts.size > 1) {
                    AccountsPager(
                        accounts = accounts,
                        isBalanceVisible = state.isBalanceVisible,
                        onToggleBalance = onToggleBalance,
                        onReceiveQr = onReceiveQr,
                    )
                } else {
                    AccountCard(
                        account = state.data?.account,
                        isLoading = state.isLoading,
                        errorMessage = state.errorMessage,
                        isBalanceVisible = state.isBalanceVisible,
                        onToggleBalance = onToggleBalance,
                        onRetry = onRetry,
                        onReceiveQr = onReceiveQr,
                    )
                }

                QuickActions(onClick = {
                    when (it) {
                        QuickAction.OPEN_ACCOUNT -> onOpenAccount()
                        QuickAction.TRANSFER -> onTransfer()
                        QuickAction.QR -> onScanQr()
                        QuickAction.CARD -> onCards()
                        QuickAction.SAVING -> onSavings()
                        QuickAction.LOAN -> onLoans()
                        else -> onFeatureClick(it.label)
                    }
                })

                RecentTransactions(
                    transactions = state.data?.recentTransactions,
                    isBalanceVisible = state.isBalanceVisible,
                    onSeeAll = onHistory,
                )

                if (state.biometricAvailable) {
                    BiometricCard(
                        enabled = state.biometricEnabled,
                        updating = state.isBiometricUpdating,
                        onToggle = { turnOn -> if (turnOn) onEnableBiometric() else showDisableBiometricDialog = true },
                    )
                }

                state.devices?.let { DevicesCard(it) }

                if (homeData != null) {
                    StatementCard(
                        emailEnabled = homeData.statementEmailEnabled,
                        updating = state.isStatementEmailUpdating,
                        onDownload = { showStatement = true },
                        onEmailChange = onStatementEmailChange,
                    )
                }

                ContractCard(loading = state.isContractLoading, onOpen = onOpenContract)

                Spacer(Modifier.navigationBarsPadding())
            }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(16.dp),
        )
    }
}

/** Phần đầu màu đỏ: ảnh đại diện (chữ cái đầu của tên), lời chào, nút đăng xuất. */
@Composable
private fun HomeHeader(
    fullName: String,
    greeting: String,
    onLogoutClick: () -> Unit,
) {
    // Nền đỏ nên icon giờ, pin... trên thanh trạng thái phải màu trắng
    StatusBarIcons(darkIcons = false)

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(bottomStart = 28.dp, bottomEnd = 28.dp))
            .background(Brush.linearGradient(listOf(BrandRed, BrandRedDark)))
            .drawBehind {
                // Vòng tròn mờ trang trí ở góc phải, giống phần đầu các màn khác
                drawCircle(
                    color = Color.White.copy(alpha = 0.08f),
                    radius = size.width * 0.45f,
                    center = Offset(size.width * 0.95f, size.height * 0.1f),
                )
            }
            .statusBarsPadding()
            .padding(start = 20.dp, end = 8.dp, top = 16.dp, bottom = 24.dp + HeaderOverlap),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(48.dp)
                .background(Color.White.copy(alpha = 0.2f), CircleShape),
        ) {
            Text(
                text = avatarInitial(fullName),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = Color.White,
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "$greeting,",
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.85f),
            )
            Text(
                text = toDisplayName(fullName),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        IconButton(onClick = onLogoutClick) {
            Icon(
                painter = painterResource(R.drawable.ic_logout),
                contentDescription = "Đăng xuất",
                tint = Color.White,
            )
        }
    }
}

/** Thẻ tài khoản thanh toán: số tài khoản và số dư (bấm con mắt để hiện/ẩn). */
/** Nhiều tài khoản: vuốt ngang để xem từng tài khoản, chấm bên dưới cho biết đang ở tài khoản nào. */
@Composable
private fun AccountsPager(
    accounts: List<BankAccount>,
    isBalanceVisible: Boolean,
    onToggleBalance: () -> Unit,
    onReceiveQr: () -> Unit,
) {
    val pagerState = rememberPagerState(pageCount = { accounts.size })
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        HorizontalPager(state = pagerState, pageSpacing = 12.dp) { page ->
            AccountCard(
                account = accounts[page],
                isLoading = false,
                errorMessage = null,
                isBalanceVisible = isBalanceVisible,
                onToggleBalance = onToggleBalance,
                onRetry = {},
                onReceiveQr = onReceiveQr,
            )
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(top = 8.dp),
        ) {
            repeat(accounts.size) { index ->
                Box(
                    modifier = Modifier
                        .size(if (index == pagerState.currentPage) 8.dp else 6.dp)
                        .background(
                            if (index == pagerState.currentPage) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.outline,
                            CircleShape,
                        ),
                )
            }
        }
    }
}

@Composable
private fun AccountCard(
    account: BankAccount?,
    isLoading: Boolean,
    errorMessage: String?,
    isBalanceVisible: Boolean,
    onToggleBalance: () -> Unit,
    onRetry: () -> Unit,
    onReceiveQr: () -> Unit = {},
) {
    HomeCard {
        if (!isLoading && account == null) {
            Text(
                text = errorMessage ?: "Chưa tải được thông tin tài khoản.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            TextButton(onClick = onRetry) { Text("Thử lại") }
            return@HomeCard
        }
        if (isLoading || account == null) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(96.dp),
            ) {
                CircularProgressIndicator(modifier = Modifier.size(28.dp), strokeWidth = 2.dp)
            }
            return@HomeCard
        }

        Text(
            text = account.name + (account.tier?.takeIf { it != "STANDARD" }?.let { " · " + tierLabel(it) } ?: ""),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = formatAccountNumber(account.number),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onReceiveQr) { Text("Mã QR") }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = "Số dư khả dụng",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = if (isBalanceVisible) formatVnd(account.balance) else "•••••••• ₫",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = onToggleBalance) {
                Icon(
                    painter = painterResource(
                        if (isBalanceVisible) R.drawable.ic_visibility_off else R.drawable.ic_visibility,
                    ),
                    contentDescription = if (isBalanceVisible) "Ẩn số dư" else "Hiện số dư",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** Lưới tiện ích 3 cột. */
@Composable
private fun QuickActions(onClick: (QuickAction) -> Unit) {
    HomeCard {
        Text(
            text = "Tiện ích",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
        )
        Spacer(Modifier.height(12.dp))
        QuickAction.entries.chunked(3).forEach { row ->
            Row(modifier = Modifier.fillMaxWidth()) {
                row.forEach { action ->
                    QuickActionItem(
                        action = action,
                        onClick = { onClick(action) },
                        modifier = Modifier.weight(1f),
                    )
                }
                // Hàng cuối thiếu ô: chừa chỗ trống để các ô giữ nguyên độ rộng
                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun QuickActionItem(
    action: QuickAction,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(48.dp)
                .background(MaterialTheme.colorScheme.primaryContainer, RoundedCornerShape(14.dp)),
        ) {
            Icon(
                painter = painterResource(action.icon),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
            )
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = action.label,
            style = MaterialTheme.typography.bodySmall,
            textAlign = TextAlign.Center,
            minLines = 2,
        )
    }
}

/** Danh sách giao dịch gần đây. Số tiền ẩn/hiện theo nút con mắt ở thẻ tài khoản. */
@Composable
private fun RecentTransactions(
    transactions: List<Transaction>?,
    isBalanceVisible: Boolean,
    onSeeAll: () -> Unit = {},
) {
    HomeCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "Giao dịch gần đây",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onSeeAll) { Text("Xem tất cả") }
        }
        Spacer(Modifier.height(4.dp))
        when {
            transactions == null -> Unit // đang tải, thẻ tài khoản đã có vòng xoay
            transactions.isEmpty() -> Text(
                text = "Chưa có giao dịch nào.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 12.dp),
            )
            else -> transactions.forEachIndexed { index, transaction ->
                if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
                TransactionRow(transaction, isBalanceVisible)
            }
        }
    }
}

@Composable
private fun TransactionRow(transaction: Transaction, isBalanceVisible: Boolean) {
    val isMoneyIn = transaction.amount > 0
    val moneyInColor = if (isSystemInDarkTheme()) MoneyInGreenDark else MoneyInGreen

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(40.dp)
                .background(
                    color = if (isMoneyIn) moneyInColor.copy(alpha = 0.15f) else MaterialTheme.colorScheme.primaryContainer,
                    shape = CircleShape,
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
                text = transaction.title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = transaction.time,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.width(8.dp))
        Text(
            text = if (isBalanceVisible) formatSignedVnd(transaction.amount) else "••••• ₫",
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            color = if (isMoneyIn) moneyInColor else MaterialTheme.colorScheme.onSurface,
        )
    }
}

/** Thẻ trắng bo góc dùng chung cho các khối trên màn chính. */
/** Công tắc đăng nhập bằng vân tay. Bật: sang màn OTP + quét vân tay. Tắt: hỏi lại rồi tắt. */
@Composable
private fun BiometricCard(enabled: Boolean, updating: Boolean, onToggle: (Boolean) -> Unit) {
    HomeCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                painter = painterResource(R.drawable.ic_fingerprint),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(28.dp),
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 12.dp),
            ) {
                Text(
                    text = "Đăng nhập bằng vân tay",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = if (enabled) "Đang bật trên thiết bị này" else "Đăng nhập nhanh, không cần gõ mật khẩu",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            androidx.compose.material3.Switch(
                checked = enabled,
                onCheckedChange = onToggle,
                enabled = !updating,
            )
        }
    }
}

/**
 * Sao kê (docs/design/sao-ke-tai-khoan.md): khách chủ động tải sao kê bất cứ lúc nào, và bật / tắt email sao kê
 * gửi đầu mỗi tháng.
 */
@Composable
private fun StatementCard(
    emailEnabled: Boolean,
    updating: Boolean,
    onDownload: () -> Unit,
    onEmailChange: (Boolean) -> Unit,
) {
    HomeCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Sao kê tài khoản",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = "Tải sao kê tối đa 3 tháng, xem, lưu về máy hoặc chia sẻ",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            TextButton(onClick = onDownload) { Text("Tải sao kê", fontWeight = FontWeight.SemiBold) }
        }
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
            Text(
                text = "Nhận sao kê qua email đầu mỗi tháng",
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f),
            )
            androidx.compose.material3.Switch(checked = emailEnabled, onCheckedChange = onEmailChange, enabled = !updating)
        }
    }
}

/** Xem lại Thoả thuận mở và sử dụng tài khoản thanh toán khách đã đồng ý khi mở tài khoản (PDF). */
@Composable
private fun ContractCard(loading: Boolean, onOpen: () -> Unit) {
    HomeCard {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.clickable(enabled = !loading, onClick = onOpen),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Hợp đồng mở tài khoản",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = "Xem lại, lưu thoả thuận bạn đã đồng ý khi mở tài khoản",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (loading) {
                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
            } else {
                Text("Xem", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

/** Thiết bị đăng nhập: máy đang dùng và các máy đã gỡ gần nhất (tối đa 2 dòng lịch sử cho gọn). */
@Composable
private fun DevicesCard(devices: List<DeviceItem>) {
    HomeCard {
        Text(
            text = "Thiết bị đăng nhập",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
        )
        Text(
            text = "Tài khoản chỉ dùng trên một thiết bị. Đăng nhập máy khác cần xác thực OTP và khuôn mặt.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 4.dp, bottom = 4.dp),
        )
        val shown = devices.take(3)
        if (shown.isEmpty()) {
            Text(
                text = "Chưa có thông tin thiết bị.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 12.dp),
            )
        }
        shown.forEachIndexed { index, device ->
            if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
            DeviceRow(device)
        }
    }
}

@Composable
private fun DeviceRow(device: DeviceItem) {
    val trusted = device.status == "TRUSTED"
    Column(modifier = Modifier.padding(vertical = 10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = device.deviceName ?: "Thiết bị không rõ tên",
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = when {
                    trusted && device.current == true -> "Máy này"
                    trusted -> "Đang dùng"
                    else -> "Đã gỡ"
                },
                style = MaterialTheme.typography.labelMedium,
                color = if (trusted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        val detail = if (trusted) {
            "Xác thực lúc ${formatIsoDateTime(device.boundAt)}"
        } else {
            val reason = when (device.revokeReason) {
                "REPLACED" -> "đăng nhập máy khác"
                "STAFF_LOCK" -> "ngân hàng khoá theo yêu cầu"
                else -> null
            }
            "Gỡ lúc ${formatIsoDateTime(device.revokedAt)}" + (reason?.let { " ($it)" } ?: "")
        }
        Text(
            text = listOfNotNull(device.osVersion, detail).joinToString(" · "),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun HomeCard(content: @Composable () -> Unit) {
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            content()
        }
    }
}

@Preview(showBackground = true, heightDp = 1100)
@Composable
private fun HomePreview() {
    HydroTheme {
        HomeContent(
            state = HomeUiState(
                user = UserProfile("hustbank", "Nguyễn Văn An"),
                greeting = "Chào buổi sáng",
                isLoading = false,
                isBalanceVisible = true,
                data = HomeData(
                    account = BankAccount("19030000000001", "Tài khoản thanh toán", 25_750_000),
                    recentTransactions = listOf(
                        Transaction("Nhận lương tháng 9", "05/10/2026 08:30", 15_000_000),
                        Transaction("Thanh toán tiền điện", "03/10/2026 10:05", -820_000),
                    ),
                ),
            ),
            onToggleBalance = {},
            onLogout = {},
            onRetry = {},
            onEnableBiometric = {},
            onDisableBiometric = {},
            onFeatureClick = {},
            snackbarHostState = remember { SnackbarHostState() },
        )
    }
}
