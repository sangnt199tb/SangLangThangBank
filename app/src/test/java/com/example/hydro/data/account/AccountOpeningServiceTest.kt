package com.example.hydro.data.account

import com.example.hydro.data.api.AccountApi
import com.example.hydro.data.api.AccountOpenConfirmRequest
import com.example.hydro.data.api.AccountOpenRequest
import com.example.hydro.data.api.AccountOpenStartResponse
import com.example.hydro.data.api.AccountOpenedResponse
import com.example.hydro.data.api.ApiException
import com.example.hydro.data.api.CustomerAccount
import com.example.hydro.data.api.VanityCheckRequest
import com.example.hydro.data.api.VanityCheckResponse
import com.example.hydro.data.api.VanitySuggestionResponse
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class AccountOpeningServiceTest {

    private val start = AccountOpenStartResponse(
        openingId = "o-1", accountNumber = "1508196868", tier = "NICE", fee = 99_000, feeAccountNumber = "19030000000001",
        method = "BIOMETRIC", challengeId = "c-1", challenge = "xyz", payloadHash = "abc", otp = null, expiresInSeconds = 300,
    )

    @Test
    fun signingMessageMatchesBackendFormat() {
        val message = service().signingMessage(start)

        assertEquals("HUSTBANK|OPEN_ACCOUNT|c-1|xyz|android-1|abc", String(message, Charsets.UTF_8))
    }

    @Test
    fun suggestionsSendNullForBlankFilter() = runBlocking {
        var sent: String? = "not called"
        service(suggest = { sent = it; VanitySuggestionResponse(emptyList()) }).suggestions(" ")

        assertNull(sent)
    }

    @Test
    fun confirmReturnsOpenedAccount() = runBlocking {
        var sent: AccountOpenConfirmRequest? = null
        val account = service(confirm = {
            sent = it
            AccountOpenedResponse(CustomerAccount("1508196868", "PAYMENT", "VND", null, null, "ACTIVE"))
        }).confirm("o-1", signature = "sig")

        assertEquals(AccountOpenConfirmRequest("o-1", "sig", null), sent)
        assertEquals("1508196868", account.accountNumber)
    }

    @Test
    fun startWithoutOpeningIdIsServerError() {
        val service = service(startCall = { start.copy(openingId = null) })

        val error = assertThrows(ApiException::class.java) { runBlocking { service.start(AccountOpenRequest()) } }
        assertEquals(ApiException.SERVER_ERROR, error.code)
    }

    @Test
    fun tierLabels() {
        assertEquals("Số đẹp", tierLabel("NICE"))
        assertEquals("Số VIP", tierLabel("VIP"))
        assertEquals("Số thường", tierLabel(null))
    }

    private fun service(
        suggest: suspend (String?) -> VanitySuggestionResponse = { error("không dùng") },
        startCall: suspend (AccountOpenRequest) -> AccountOpenStartResponse = { start },
        confirm: suspend (AccountOpenConfirmRequest) -> AccountOpenedResponse = { error("không dùng") },
    ) = AccountOpeningService(
        api = object : AccountApi {
            override suspend fun statement(accountNumber: String, from: String, to: String) = error("không dùng")
            override suspend fun updateStatementEmail(body: com.example.hydro.data.api.StatementEmailRequest) =
                error("không dùng")
            override suspend fun contract() = error("không dùng")
            override suspend fun entries(accountNumber: String, page: Int, size: Int) =
                error("không dùng") as com.example.hydro.data.api.AccountEntryPageResponse
            override suspend fun suggestions(contains: String?) = suggest(contains)
            override suspend fun check(body: VanityCheckRequest): VanityCheckResponse = error("không dùng")
            override suspend fun startOpening(body: AccountOpenRequest) = startCall(body)
            override suspend fun confirmOpening(body: AccountOpenConfirmRequest) = confirm(body)
        },
        deviceId = { "android-1" },
    )
}
