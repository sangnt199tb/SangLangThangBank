package com.example.hydro.data.account

import com.example.hydro.data.api.StatementEmailRequest
import com.example.hydro.data.api.AccountApi
import com.example.hydro.data.api.AccountEntryItem
import com.example.hydro.data.api.ApiClient
import com.example.hydro.data.api.ApiException
import com.example.hydro.data.api.CustomerMeResponse
import com.example.hydro.data.api.SessionApi
import com.example.hydro.data.api.apiCall
import com.example.hydro.data.api.toPdfFile

/** Tài khoản thanh toán. Số tiền tính bằng đồng (VND), không có phần lẻ. */
data class BankAccount(
    val number: String,
    val name: String,
    val balance: Long,
    /** Hạng số đẹp (STANDARD, NICE, VERY_NICE, VIP), null với tài khoản mở lúc onboard. */
    val tier: String? = null,
)

/** Một giao dịch. [amount] dương là tiền vào, âm là tiền ra. */
data class Transaction(
    val title: String,
    val time: String,
    val amount: Long,
    /** Nội dung chuyển tiền. */
    val note: String? = null,
)

/** Dữ liệu cho màn chính. */
data class HomeData(
    /** Tài khoản chính (mở lúc onboard), cũng là tài khoản đầu tiên của [accounts]. */
    val account: BankAccount,
    val recentTransactions: List<Transaction>,
    /** Mọi tài khoản đang hoạt động, tài khoản chính lên đầu. */
    val accounts: List<BankAccount> = listOf(account),
    /** Đang nhận sao kê qua email hằng tháng. */
    val statementEmailEnabled: Boolean = true,
)

/** Lấy thông tin tài khoản. Lỗi thì ném [ApiException]. */
interface AccountService {
    suspend fun loadHome(): HomeData

    /**
     * C8. PDF sao kê của [accountNumber] từ [from] đến [to] (yyyy-MM-dd). Khoảng sai: [ApiException]
     * STATEMENT_RANGE_INVALID, quá nhiều giao dịch: STATEMENT_TOO_LARGE (hiện trên màn, không popup).
     */
    suspend fun statement(accountNumber: String, from: String, to: String): ByteArray =
        throw UnsupportedOperationException()

    /** C9. Bật / tắt email sao kê hằng tháng, trả cài đặt sau khi đổi. */
    suspend fun setStatementEmail(enabled: Boolean): Boolean = throw UnsupportedOperationException()

    /** C7. PDF hợp đồng mở tài khoản. Khách mở tài khoản trước khi có hợp đồng: [ApiException] CONTRACT_NOT_FOUND. */
    suspend fun contract(): ByteArray = throw UnsupportedOperationException()
}

/** Lấy tài khoản của khách đang đăng nhập bằng `GET /customer-client/v1/customers/me`. */
class RemoteAccountService(
    private val sessionApi: SessionApi = ApiClient.session,
    private val accountApi: AccountApi = ApiClient.accounts,
) : AccountService {

    override suspend fun statement(accountNumber: String, from: String, to: String): ByteArray =
        apiCall(STATEMENT_INLINE_CODES) { accountApi.statement(accountNumber, from, to).toPdfFile() }.bytes

    override suspend fun setStatementEmail(enabled: Boolean): Boolean =
        apiCall { accountApi.updateStatementEmail(StatementEmailRequest(enabled)) }.enabled ?: enabled

    /** Lỗi CONTRACT_NOT_FOUND hiện ngay trên màn, không popup. */
    override suspend fun contract(): ByteArray =
        apiCall(setOf("CONTRACT_NOT_FOUND")) { accountApi.contract().toPdfFile() }.bytes

    /** Thông tin tài khoản, rồi 5 giao dịch gần nhất của tài khoản chính (lỗi lịch sử thì để trống). */
    override suspend fun loadHome(): HomeData {
        val data = apiCall { sessionApi.me() }.toHomeData()
        val recent = try {
            apiCall { accountApi.entries(data.account.number, 0, RECENT_SIZE) }.items.orEmpty().map { it.toTransaction() }
        } catch (e: ApiException) {
            emptyList()
        }
        return data.copy(recentTransactions = recent)
    }

    /** Lịch sử biến động số dư một tài khoản. */
    suspend fun entries(accountNumber: String, page: Int): Pair<List<Transaction>, Boolean> {
        val response = apiCall { accountApi.entries(accountNumber, page, PAGE_SIZE) }
        return response.items.orEmpty().map { it.toTransaction() } to (response.hasMore == true)
    }

    /** Một trang lịch sử, giữ nguyên các trường (số dư sau, mã giao dịch) cho màn lịch sử. Mới nhất trước. */
    suspend fun entryPage(accountNumber: String, page: Int): Pair<List<AccountEntryItem>, Boolean> {
        val response = apiCall { accountApi.entries(accountNumber, page, PAGE_SIZE) }
        return response.items.orEmpty() to (response.hasMore == true)
    }

    private companion object {
        const val RECENT_SIZE = 5
        const val PAGE_SIZE = 20
    }
}

/** Một dòng biến động số dư thành giao dịch hiện trên màn hình: tiền ra là số âm. */
internal fun AccountEntryItem.toTransaction(): Transaction {
    val value = amount ?: 0
    val title = when {
        entryType == "FEE" -> description ?: "Phí dịch vụ"
        direction == "CREDIT" -> "Nhận từ " + (counterpartyName ?: counterpartyAccount ?: "")
        else -> "Chuyển tới " + (counterpartyName ?: counterpartyAccount ?: "")
    }.trim()
    return Transaction(
        title = title,
        time = createdAt.orEmpty(),
        amount = if (direction == "DEBIT") -value else value,
        note = description,
    )
}

/** Lịch sử giao dịch lấy riêng (customer-client entries), ở đây để trống. */
internal fun CustomerMeResponse.toHomeData(): HomeData {
    val all = accounts.orEmpty().filter { !it.accountNumber.isNullOrBlank() }
    // BE trả theo ngày mở, tài khoản onboard lên đầu
    val active = all.filter { it.status == STATUS_ACTIVE }.ifEmpty { all.take(1) }
    if (active.isEmpty()) {
        throw ApiException(ApiException.SERVER_ERROR, "Chưa tìm thấy tài khoản của bạn. Vui lòng thử lại sau.")
    }
    val list = active.map { account ->
        BankAccount(
            number = account.accountNumber.orEmpty(),
            name = account.nickname?.takeIf { it.isNotBlank() }
                ?: if (account.accountType == TYPE_PAYMENT) "Tài khoản thanh toán" else "Tài khoản",
            balance = (account.availableBalance ?: account.balance)?.toLong() ?: 0,
            tier = account.numberTier,
        )
    }
    return HomeData(
        account = list.first(),
        recentTransactions = emptyList(),
        accounts = list,
        statementEmailEnabled = statementEmailEnabled ?: true,
    )
}

private const val STATUS_ACTIVE = "ACTIVE"

/** Lỗi sao kê hiện trên hộp chọn kỳ, không popup. */
private val STATEMENT_INLINE_CODES = setOf("STATEMENT_RANGE_INVALID", "STATEMENT_TOO_LARGE", "NOT_FOUND")
private const val TYPE_PAYMENT = "PAYMENT"
