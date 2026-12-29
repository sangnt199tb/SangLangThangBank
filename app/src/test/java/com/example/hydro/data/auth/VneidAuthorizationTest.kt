package com.example.hydro.data.auth

import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VneidAuthorizationTest {

    private val issuer = "https://vneid.sanglangthang.cloud/realms/vneid-realm"

    @Test
    fun codeChallenge_matchesRfc7636Example() {
        // Ví dụ trong RFC 7636, phụ lục B
        assertEquals(
            "E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM",
            VneidAuthorization.codeChallenge("dBjftJeZ4CVP-mB92K27uhbUJU1p1r_wW1gFWFOEjXk"),
        )
    }

    @Test
    fun authorizationUrl_hasEveryOidcParameter() {
        val request = VneidAuthorization.newRequest()

        val url = VneidAuthorization.authorizationUrl("$issuer/", request).toHttpUrl()

        assertEquals("/realms/vneid-realm/protocol/openid-connect/auth", url.encodedPath)
        assertEquals("code", url.queryParameter("response_type"))
        assertEquals("ebank-app", url.queryParameter("client_id"))
        assertEquals("ebank://sso/callback", url.queryParameter("redirect_uri"))
        assertEquals("openid profile", url.queryParameter("scope"))
        assertEquals(VneidAuthorization.codeChallenge(request.codeVerifier), url.queryParameter("code_challenge"))
        assertEquals("S256", url.queryParameter("code_challenge_method"))
        assertEquals(request.state, url.queryParameter("state"))
        assertEquals(request.nonce, url.queryParameter("nonce"))
        assertEquals("login", url.queryParameter("prompt"))
        // Không gửi code_verifier lên trình duyệt
        assertTrue(url.queryParameterNames.none { it == "code_verifier" })
    }

    @Test
    fun newRequest_isRandomAndUrlSafe() {
        val first = VneidAuthorization.newRequest()
        val second = VneidAuthorization.newRequest()

        assertNotEquals(first.state, second.state)
        assertNotEquals(first.codeVerifier, second.codeVerifier)
        // PKCE: code_verifier dài 43–128 ký tự, chỉ gồm chữ, số và - . _ ~
        assertTrue(first.codeVerifier.length in 43..128)
        assertTrue(first.codeVerifier.all { it.isLetterOrDigit() || it in "-._~" })
    }

    @Test
    fun consume_returnsRequestOnceWhenStateMatches() {
        val request = VneidAuthorization.newRequest()

        assertEquals(request, VneidAuthorization.consume(request.state))
        assertNull(VneidAuthorization.consume(request.state))
    }

    @Test
    fun consume_rejectsOtherStateAndDropsPendingRequest() {
        val request = VneidAuthorization.newRequest()

        assertNull(VneidAuthorization.consume("state-khac"))
        // Callback giả mạo đã làm mất yêu cầu: callback thật đến sau cũng không dùng được, khách phải bấm lại
        assertNull(VneidAuthorization.consume(request.state))
        assertNull(VneidAuthorization.consume(null))
    }

    @Test
    fun newerRequestReplacesOlderOne() {
        val older = VneidAuthorization.newRequest()
        val newer = VneidAuthorization.newRequest()

        assertNull(VneidAuthorization.consume(older.state))
        VneidAuthorization.newRequest().also { assertNotEquals(newer, it) }
    }
}
