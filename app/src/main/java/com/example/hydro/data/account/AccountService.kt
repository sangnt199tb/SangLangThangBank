package com.example.hydro.data.account

import com.example.hydro.data.auth.DemoAccounts
import com.example.hydro.data.auth.UserProfile
import kotlinx.coroutines.delay
import kotlin.math.absoluteValue

/** Tài khoản thanh toán. Số tiền tính bằng đồng (VND), không có phần lẻ. */
data class BankAccount(
    val number: String,
    val name: String,
    val balance: Long,
)

/** Một giao dịch. [amount] dương là tiền vào, âm là tiền ra. */
data class Transaction(
    val title: String,
    val time: String,
    val amount: Long,
)

/** Dữ liệu cho màn chính. */
data class HomeData(
    val account: BankAccount,
    val recentTransactions: List<Transaction>,
)

/** Lấy thông tin tài khoản. Khi có API của BE thì viết lớp mới thay cho [MockAccountService]. */
interface AccountService {
    suspend fun loadHome(user: UserProfile): HomeData
}

/**
 * Bản giả lập: tài khoản demo có sẵn số dư và giao dịch mẫu,
 * tài khoản vừa đăng ký thì số dư 0 và chưa có giao dịch.
 */
class MockAccountService : AccountService {

    override suspend fun loadHome(user: UserProfile): HomeData {
        delay(800)
        if (DemoAccounts.isDemo(user.username)) {
            return HomeData(
                account = BankAccount(number = "190320268888", name = "Tài khoản thanh toán", balance = 25_750_000),
                recentTransactions = SAMPLE_TRANSACTIONS,
            )
        }
        // Số tài khoản giả, cố định theo tên đăng nhập
        val number = "1903" + (user.username.hashCode().absoluteValue % 100_000_000).toString().padStart(8, '0')
        return HomeData(
            account = BankAccount(number = number, name = "Tài khoản thanh toán", balance = 0),
            recentTransactions = emptyList(),
        )
    }

    private companion object {
        val SAMPLE_TRANSACTIONS = listOf(
            Transaction("Nhận lương tháng 9", "05/10/2026 08:30", 15_000_000),
            Transaction("Chuyển tiền cho Trần Thị Bình", "04/10/2026 19:12", -500_000),
            Transaction("Thanh toán tiền điện", "03/10/2026 10:05", -820_000),
            Transaction("Nạp tiền điện thoại", "02/10/2026 21:40", -100_000),
            Transaction("Nhận tiền từ Lê Văn Cường", "01/10/2026 14:22", 1_200_000),
        )
    }
}
