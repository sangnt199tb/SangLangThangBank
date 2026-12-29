package com.example.hydro.data.saving

import com.example.hydro.data.api.DepositInfo
import com.example.hydro.data.api.DepositListResponse
import com.example.hydro.data.api.DepositProduct
import com.example.hydro.data.api.DepositProductListResponse
import com.example.hydro.data.api.DepositQuoteRequest
import com.example.hydro.data.api.DepositQuoteResponse
import com.example.hydro.data.api.OrderConfirmRequest
import com.example.hydro.data.api.SavingApi
import com.example.hydro.data.api.SavingOrderCreateRequest
import com.example.hydro.data.api.SavingOrderResult
import com.example.hydro.data.api.SavingOrderStartResponse
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class SavingAppServiceTest {

    @Test
    fun signingMessageMatchesBackendFormat() {
        val start = SavingOrderStartResponse("SV1", "OPEN", null, 1_000_000, "BIOMETRIC", "c-1", "xyz", "abc", null, 300)

        val message = service().signingMessage(start)

        assertEquals("HUSTBANK|SAVING|c-1|xyz|android-1|abc", String(message, Charsets.UTF_8))
    }

    @Test
    fun productsSortedByTerm() = runBlocking {
        val service = service(products = {
            DepositProductListResponse(listOf(product("TD12", 12), product("TD01", 1), product("TD06", 6)))
        })

        assertEquals(listOf(1, 6, 12), service.products().map { it.termMonths })
    }

    @Test
    fun quoteSendsProductAndAmount() = runBlocking {
        var sent: DepositQuoteRequest? = null
        service(quote = {
            sent = it
            DepositQuoteResponse("TD06", 10_000_000, 6, 4.5, 0.1, "2026-12-29", "2027-06-29", 182, 224_383, 10_224_383)
        }).quote("TD06", 10_000_000)

        assertEquals(DepositQuoteRequest("TD06", 10_000_000), sent)
    }

    private fun product(code: String, months: Int) =
        DepositProduct(code, "$months tháng", months, 4.5, 0.1, 1_000_000, 5_000_000_000)

    private fun service(
        products: suspend () -> DepositProductListResponse = { error("không dùng") },
        quote: suspend (DepositQuoteRequest) -> DepositQuoteResponse = { error("không dùng") },
    ) = SavingAppService(
        api = object : SavingApi {
            override suspend fun products() = products()
            override suspend fun deposits(): DepositListResponse = error("không dùng")
            override suspend fun deposit(accountNumber: String): DepositInfo = error("không dùng")
            override suspend fun quote(body: DepositQuoteRequest) = quote(body)
            override suspend fun create(idempotencyKey: String, body: SavingOrderCreateRequest): SavingOrderStartResponse =
                error("không dùng")
            override suspend fun confirm(orderId: String, body: OrderConfirmRequest): SavingOrderResult =
                error("không dùng")
            override suspend fun order(orderId: String): SavingOrderResult = error("không dùng")
        },
        deviceId = { "android-1" },
    )
}
