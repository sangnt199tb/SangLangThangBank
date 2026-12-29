package com.example.hydro.data.onboarding

import com.example.hydro.data.api.DocumentInfo
import com.example.hydro.data.api.isPdf
import com.example.hydro.data.api.toPdfFile
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response

/** Văn bản khách đồng ý khi mở tài khoản (D0) và đọc tệp PDF (D1, 7a, C7). */
class OnboardingDocumentsTest {

    @Test
    fun picksEachDocumentByType() {
        val documents = OnboardingDocuments.from(
            listOf(
                DocumentInfo("PRIVACY", "2026.11", "Đồng ý xử lý dữ liệu", "p"),
                DocumentInfo("TERMS", "2026.11", "Điều khoản", "t"),
                DocumentInfo("CONTRACT_SAMPLE", "2026.12", "Thoả thuận (bản mẫu)", "c"),
            ),
        )!!

        assertEquals("t", documents.terms.sha256)
        assertEquals("p", documents.privacy.sha256)
        assertEquals("2026.12", documents.contractSample.version)
    }

    @Test
    fun missingDocumentOrVersionIsNull() {
        assertNull(OnboardingDocuments.from(listOf(DocumentInfo("TERMS", "2026.11", null, null))))
        assertNull(
            OnboardingDocuments.from(
                listOf(
                    DocumentInfo("TERMS", "2026.11", null, null),
                    DocumentInfo("PRIVACY", "", null, null),
                    DocumentInfo("CONTRACT_SAMPLE", "2026.11", null, null),
                ),
            ),
        )
    }

    @Test
    fun pdfMagicBytes() {
        assertTrue(isPdf("%PDF-1.7".toByteArray()))
        assertFalse(isPdf("{\"code\":1}".toByteArray()))
        assertFalse(isPdf("%PD".toByteArray()))
    }

    @Test
    fun readsPdfBodyAndHeaders() = runBlocking {
        val bytes = "%PDF-1.7 hop dong".toByteArray()
        val response = Response.success(
            bytes.toResponseBody("application/pdf".toMediaType()),
            okhttp3.Headers.headersOf("X-Contract-Hash", "abc", "X-Contract-Version", "2026.11"),
        )

        val file = response.toPdfFile()

        assertArrayEquals(bytes, file.bytes)
        assertEquals("abc", file.header("X-Contract-Hash"))
        assertEquals("2026.11", file.header("x-contract-version"))
    }

    @Test
    fun errorResponseIsThrownAsHttpExceptionForApiCall() = runBlocking {
        val response = Response.error<okhttp3.ResponseBody>(
            400,
            "{\"code\":\"CONTRACT_NOT_FOUND\"}".toResponseBody("application/json".toMediaType()),
        )
        try {
            response.toPdfFile()
            fail("expected HttpException")
        } catch (e: HttpException) {
            assertEquals(400, e.code())
        }
    }
}
