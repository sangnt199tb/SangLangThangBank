package com.example.hydro.data.api

import com.example.hydro.data.auth.AuthTokens
import com.example.hydro.data.auth.TokenStore
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

class AuthInterceptorTest {

    private lateinit var server: MockWebServer
    private var now = 1_000_000L
    private val store = TokenStore { now }
    private val plainClient = OkHttpClient()
    private lateinit var client: OkHttpClient

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        client = OkHttpClient.Builder().addInterceptor(AuthInterceptor(store, ::postRefresh)).build()
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun sendsAccessTokenAsBearer() {
        store.save(valid("access-1", "refresh-1"))
        server.enqueue(MockResponse().setResponseCode(200))

        assertEquals(200, callApi().use { it.code })

        assertEquals("Bearer access-1", server.takeRequest().getHeader("Authorization"))
    }

    @Test
    fun withoutTokenSendsNoAuthorization() {
        server.enqueue(MockResponse().setResponseCode(200))

        callApi().close()

        assertNull(server.takeRequest().getHeader("Authorization"))
    }

    @Test
    fun tokenExpired_refreshesThenRetriesWithNewToken() {
        store.save(valid("access-1", "refresh-1"))
        server.enqueue(error(401, "TOKEN_EXPIRED"))
        server.enqueue(tokens("access-2", "refresh-2"))
        server.enqueue(MockResponse().setResponseCode(200))

        assertEquals(200, callApi().use { it.code })

        assertEquals("Bearer access-1", server.takeRequest().getHeader("Authorization"))
        val refresh = server.takeRequest()
        assertEquals("/refresh", refresh.path)
        assertEquals("""{"refreshToken":"refresh-1"}""", refresh.body.readUtf8())
        assertEquals("Bearer access-2", server.takeRequest().getHeader("Authorization"))
        assertEquals("refresh-2", store.get()?.refreshToken)
    }

    @Test
    fun nearExpiry_refreshesBeforeSending() {
        store.save(AuthTokens("access-1", "refresh-1", now + 10_000))
        server.enqueue(tokens("access-2", "refresh-2"))
        server.enqueue(MockResponse().setResponseCode(200))

        assertEquals(200, callApi().use { it.code })

        assertEquals("/refresh", server.takeRequest().path)
        assertEquals("Bearer access-2", server.takeRequest().getHeader("Authorization"))
        assertEquals(2, server.requestCount)
    }

    @Test
    fun unauthorized_clearsTokensWithoutRefreshing() {
        store.save(valid("access-1", "refresh-1"))
        server.enqueue(error(401, "UNAUTHORIZED"))

        assertEquals(401, callApi().use { it.code })

        assertNull(store.get())
        assertEquals(1, server.requestCount)
    }

    @Test
    fun refreshRejected_returnsRefreshErrorAndClearsTokens() {
        store.save(valid("access-1", "refresh-1"))
        server.enqueue(error(401, "TOKEN_EXPIRED"))
        server.enqueue(error(401, "REFRESH_TOKEN_INVALID"))

        val body = callApi().use { it.body?.string() }

        assertEquals("REFRESH_TOKEN_INVALID", parseApiError(body).code)
        assertNull(store.get())
    }

    @Test
    fun refreshServerError_keepsTokensSoCustomerCanRetry() {
        store.save(valid("access-1", "refresh-1"))
        server.enqueue(error(401, "TOKEN_EXPIRED"))
        server.enqueue(error(500, "SERVER_ERROR"))

        assertEquals(500, callApi().use { it.code })

        assertNotNull(store.get())
    }

    @Test
    fun otherErrorsPassThroughUntouched() {
        store.save(valid("access-1", "refresh-1"))
        server.enqueue(error(400, "CUSTOMER_NOT_FOUND"))

        assertEquals(400, callApi().use { it.code })

        assertNotNull(store.get())
        assertEquals(1, server.requestCount)
    }

    @Test
    fun concurrentExpiredRequests_refreshOnlyOnce() {
        store.save(valid("access-1", "refresh-1"))
        val refreshCount = AtomicInteger()
        val bothRejected = CountDownLatch(2)
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse = when {
                request.path == "/refresh" -> {
                    refreshCount.incrementAndGet()
                    tokens("access-2", "refresh-2")
                }
                request.getHeader("Authorization") == "Bearer access-1" -> {
                    bothRejected.countDown()
                    // Giữ lại để cả hai request đều nhận TOKEN_EXPIRED bằng token cũ
                    bothRejected.await(5, TimeUnit.SECONDS)
                    error(401, "TOKEN_EXPIRED")
                }
                else -> MockResponse().setResponseCode(200)
            }
        }
        val pool = Executors.newFixedThreadPool(2)

        val calls = List(2) { pool.submit<Int> { callApi().use { it.code } } }

        assertEquals(listOf(200, 200), calls.map { it.get(10, TimeUnit.SECONDS) })
        assertEquals(1, refreshCount.get())
        pool.shutdown()
    }

    private fun valid(access: String, refresh: String) = AuthTokens(access, refresh, now + 900_000)

    private fun callApi(): Response = client.newCall(Request.Builder().url(server.url("/api")).build()).execute()

    private fun postRefresh(refreshToken: String): Response {
        val body = """{"refreshToken":"$refreshToken"}""".toRequestBody("application/json".toMediaType())
        return plainClient.newCall(Request.Builder().url(server.url("/refresh")).post(body).build()).execute()
    }

    private fun tokens(access: String, refresh: String) = MockResponse().setBody(
        """{"accessToken":"$access","refreshToken":"$refresh","tokenType":"Bearer","expiresInSeconds":900}""",
    )

    private fun error(status: Int, code: String) = MockResponse().setResponseCode(status).setBody(
        """{"code":"$code","errorCode":"HYD-00-001","message":{"vi":"Lỗi","en":"Error"}}""",
    )
}
