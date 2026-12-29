package com.example.hydro.data.card

import com.example.hydro.data.api.CardApi
import com.example.hydro.data.api.CardEntry
import com.example.hydro.data.api.CardHistoryResponse
import com.example.hydro.data.api.CardInfo
import com.example.hydro.data.api.CardListResponse
import com.example.hydro.data.api.CardOffersResponse
import com.example.hydro.data.api.CardOrderCreateRequest
import com.example.hydro.data.api.CardOrderResult
import com.example.hydro.data.api.CardOrderStartResponse
import com.example.hydro.data.api.CardReveal
import com.example.hydro.data.api.OrderConfirmRequest
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CardAppServiceTest {

    private val start = CardOrderStartResponse(
        orderId = "CD1", type = "REVEAL", cardRef = "CRD1", amount = null, authMethod = "BIOMETRIC",
        challengeId = "c-1", challenge = "xyz", payloadHash = "abc", otp = null, expiresInSeconds = 300, result = null,
    )

    @Test
    fun signingMessageMatchesBackendFormat() {
        val message = service().signingMessage(start)

        assertEquals("HUSTBANK|CARD|c-1|xyz|android-1|abc", String(message, Charsets.UTF_8))
    }

    @Test
    fun historyReportsMorePages() = runBlocking {
        val entry = CardEntry("T1", "CARD_SPEND", "DR", 100_000, -100_000, null, null)
        val service = service(history = { page, size ->
            CardHistoryResponse(page, size, 45, List(if (page < 2) size else 5) { entry })
        })

        assertTrue(service.history("CRD1", 0).second)
        assertTrue(service.history("CRD1", 1).second)
        assertFalse(service.history("CRD1", 2).second)
    }

    @Test
    fun confirmSendsSignatureOrOtp() = runBlocking {
        var sent: Pair<String, OrderConfirmRequest>? = null
        service(confirm = { id, body ->
            sent = id to body
            CardOrderResult("CD1", "REVEAL", "SUCCESS", "CRD1", null, null, null, null, null, null)
        }).confirm("CD1", otp = "123456")

        assertEquals("CD1" to OrderConfirmRequest(null, "123456"), sent)
    }

    @Test
    fun createUsesNewIdempotencyKeyEachTime() = runBlocking {
        val keys = mutableListOf<String>()
        val service = service(create = { key, _ -> keys += key; start })
        service.create(CardOrderCreateRequest(type = "REVEAL", cardRef = "CRD1"))
        service.create(CardOrderCreateRequest(type = "REVEAL", cardRef = "CRD1"))

        assertEquals(2, keys.toSet().size)
    }

    @Test
    fun revealNeverPrintsCardNumber() {
        val reveal = CardReveal("CRD1", "9704991234567890", "12/31", "987", "NGUYEN VAN AN", 60)

        assertFalse(reveal.toString().contains("9704991234567890"))
        assertFalse(reveal.toString().contains("987"))
    }

    private fun service(
        history: suspend (Int, Int) -> CardHistoryResponse = { _, _ -> error("không dùng") },
        create: suspend (String, CardOrderCreateRequest) -> CardOrderStartResponse = { _, _ -> start },
        confirm: suspend (String, OrderConfirmRequest) -> CardOrderResult = { _, _ -> error("không dùng") },
    ) = CardAppService(
        api = object : CardApi {
            override suspend fun list(): CardListResponse = error("không dùng")
            override suspend fun offers(): CardOffersResponse = error("không dùng")
            override suspend fun get(cardRef: String): CardInfo = error("không dùng")
            override suspend fun history(cardRef: String, page: Int, size: Int) = history(page, size)
            override suspend fun lock(cardRef: String): CardInfo = error("không dùng")
            override suspend fun block(cardRef: String): CardInfo = error("không dùng")
            override suspend fun create(idempotencyKey: String, body: CardOrderCreateRequest) = create(idempotencyKey, body)
            override suspend fun confirm(orderId: String, body: OrderConfirmRequest) = confirm(orderId, body)
            override suspend fun order(orderId: String): CardOrderResult = error("không dùng")
        },
        deviceId = { "android-1" },
    )
}
