package com.example.hydro.data.loan

import com.example.hydro.data.api.LoanApi
import com.example.hydro.data.api.LoanInfo
import com.example.hydro.data.api.LoanListResponse
import com.example.hydro.data.api.LoanOfferListResponse
import com.example.hydro.data.api.LoanOrderCreateRequest
import com.example.hydro.data.api.LoanOrderResult
import com.example.hydro.data.api.LoanOrderStartResponse
import com.example.hydro.data.api.LoanQuoteRequest
import com.example.hydro.data.api.LoanQuoteResponse
import com.example.hydro.data.api.OrderConfirmRequest
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LoanAppServiceTest {

    private var balanceNotices = 0

    @Test
    fun signingMessageMatchesBackendFormat() {
        val start = LoanOrderStartResponse("LN1", "OPEN", null, 9_000_000, "BIOMETRIC", "c-1", "xyz", "abc", null, 300)

        val message = service().signingMessage(start)

        assertEquals("HUSTBANK|LOAN|c-1|xyz|android-1|abc", String(message, Charsets.UTF_8))
    }

    @Test
    fun quoteSendsDepositAmountAndTerm() = runBlocking {
        var sent: LoanQuoteRequest? = null
        service(quote = {
            sent = it
            LoanQuoteResponse(9_000_000, 3, 6.5, 150.0, "2026-12-29", "2027-03-29", 144_246, 9_144_246, emptyList())
        }).quote("29030000000001", 9_000_000, 3)

        assertEquals(LoanQuoteRequest("29030000000001", 9_000_000, 3), sent)
    }

    @Test
    fun balanceReloadsOnlyWhenOrderSucceeded() = runBlocking {
        service(confirm = { result("SUCCESS") }).confirm("LN1", signature = "sig")
        assertEquals(1, balanceNotices)
        service(confirm = { result("PROCESSING") }).confirm("LN1", otp = "123456")
        assertEquals(1, balanceNotices)
    }

    @Test
    fun staleCodesAreShownOnScreen() {
        assertTrue(LoanAppService.INLINE_CODES.containsAll(LoanAppService.STALE_CODES))
        assertTrue("SERVER_ERROR" in LoanAppService.CONFIRM_INLINE_CODES)
    }

    private fun result(status: String) =
        LoanOrderResult("LN1", "REPAY", status, "39030000000001", 49_684, null, null, null, null, null, null)

    private fun service(
        quote: suspend (LoanQuoteRequest) -> LoanQuoteResponse = { error("không dùng") },
        confirm: suspend (OrderConfirmRequest) -> LoanOrderResult = { error("không dùng") },
    ) = LoanAppService(
        api = object : LoanApi {
            override suspend fun offers(): LoanOfferListResponse = error("không dùng")
            override suspend fun quote(body: LoanQuoteRequest) = quote(body)
            override suspend fun loans(): LoanListResponse = error("không dùng")
            override suspend fun loan(accountNumber: String): LoanInfo = error("không dùng")
            override suspend fun create(idempotencyKey: String, body: LoanOrderCreateRequest): LoanOrderStartResponse =
                error("không dùng")
            override suspend fun confirm(orderId: String, body: OrderConfirmRequest) = confirm(body)
            override suspend fun order(orderId: String): LoanOrderResult = error("không dùng")
        },
        deviceId = { "android-1" },
        onBalanceChanged = { balanceNotices++ },
    )
}
