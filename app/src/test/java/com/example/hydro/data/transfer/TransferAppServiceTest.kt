package com.example.hydro.data.transfer

import com.example.hydro.data.account.toTransaction
import com.example.hydro.data.api.AccountEntryItem
import com.example.hydro.data.api.RecipientLookupRequest
import com.example.hydro.data.api.RecipientResponse
import com.example.hydro.data.api.TransferApi
import com.example.hydro.data.api.TransferConfirmRequest
import com.example.hydro.data.api.TransferCreateRequest
import com.example.hydro.data.api.TransferLimits
import com.example.hydro.data.api.TransferReceipt
import com.example.hydro.data.api.TransferStartResponse
import com.example.hydro.ui.transfer.failureText
import kotlinx.coroutines.runBlocking
import okhttp3.MultipartBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TransferAppServiceTest {

    private val start = TransferStartResponse(
        transferId = "TF1", amount = 500_000, debitAccount = "19030000000001", creditAccount = "19030000000007",
        creditName = "NGUYEN VAN B", description = null, authMethod = "BIOMETRIC", challengeId = "c-1",
        challenge = "xyz", payloadHash = "abc", otp = null, expiresInSeconds = 300,
    )

    private val receipt = TransferReceipt(
        "TF1", "SUCCESS", 500_000, "19030000000001", "19030000000007", "NGUYEN VAN B", null, 24_500_000, null, null, null,
    )

    @Test
    fun signingMessageMatchesBackendFormat() {
        val message = service().signingMessage(start)

        assertEquals("HUSTBANK|TRANSFER|c-1|xyz|android-1|abc", String(message, Charsets.UTF_8))
    }

    @Test
    fun lookupByPhoneWhenTenDigitsStartingWithZero() = runBlocking {
        val sent = mutableListOf<RecipientLookupRequest>()
        val service = service(lookup = { sent += it; RecipientResponse("19030000000007", "B", "HUST BANK", false) })

        service.lookup("0912 345 678")
        service.lookup("19030000000007")
        service.lookup("15081996")

        assertEquals(RecipientLookupRequest(phoneNumber = "0912345678"), sent[0])
        assertEquals(RecipientLookupRequest(accountNumber = "19030000000007"), sent[1])
        assertEquals(RecipientLookupRequest(accountNumber = "15081996"), sent[2])
    }

    @Test
    fun eachCreateUsesNewIdempotencyKey() = runBlocking {
        val keys = mutableListOf<String>()
        val service = service(create = { key, _ -> keys += key; start })
        val request = TransferCreateRequest("19030000000001", "19030000000007", 500_000)

        service.create(request)
        service.create(request)

        assertEquals(2, keys.size)
        assertNotEquals(keys[0], keys[1])
    }

    @Test
    fun confirmSendsSignatureOrOtp() = runBlocking {
        val sent = mutableListOf<TransferConfirmRequest>()
        val service = service(confirm = { _, body -> sent += body; receipt })

        service.confirm("TF1", signature = "sig")
        service.confirm("TF1", otp = "123456")

        assertEquals(TransferConfirmRequest("sig", null), sent[0])
        assertEquals(TransferConfirmRequest(null, "123456"), sent[1])
    }

    @Test
    fun phoneDetection() {
        assertTrue(TransferAppService.isPhone("0912345678"))
        assertFalse(TransferAppService.isPhone("1912345678"))
        assertFalse(TransferAppService.isPhone("19030000000007"))
    }

    @Test
    fun entryToTransaction() {
        val credit = AccountEntryItem("CREDIT", 500_000, 1_500_000, "TRANSFER", "Tra tien", "19030000000001",
            "NGUYEN VAN A", "TF1", "2026-11-17T20:15:00+07:00").toTransaction()
        val debit = AccountEntryItem("DEBIT", 500_000, 0, "TRANSFER", null, "19030000000007", "NGUYEN VAN B",
            "TF1", null).toTransaction()
        val fee = AccountEntryItem("DEBIT", 99_000, 0, "FEE", "Phí mở tài khoản số đẹp", null, null, "o-1", null)
            .toTransaction()

        assertEquals("Nhận từ NGUYEN VAN A", credit.title)
        assertEquals(500_000L, credit.amount)
        assertEquals("Tra tien", credit.note)
        assertEquals("Chuyển tới NGUYEN VAN B", debit.title)
        assertEquals(-500_000L, debit.amount)
        assertEquals("Phí mở tài khoản số đẹp", fee.title)
        assertEquals(-99_000L, fee.amount)
    }

    @Test
    fun limitsErrorIsIgnored() = runBlocking {
        val ok = TransferLimits(2, 10_000, 500_000_000, 1_000_000_000, 0, 100_000_000, 15_000_000, 85_000_000)

        assertEquals(85_000_000L, service(limits = { ok }).limits()?.monthlyRemaining)
        assertEquals(null, service(limits = { throw java.io.IOException("offline") }).limits())
    }

    @Test
    fun failureReasonText() {
        assertEquals("Số dư không đủ.", failureText("INSUFFICIENT_BALANCE"))
        assertEquals("Giao dịch không thực hiện được (X).", failureText("X"))
    }

    private fun service(
        lookup: suspend (RecipientLookupRequest) -> RecipientResponse = { error("không dùng") },
        create: suspend (String, TransferCreateRequest) -> TransferStartResponse = { _, _ -> start },
        confirm: suspend (String, TransferConfirmRequest) -> TransferReceipt = { _, _ -> receipt },
        limits: suspend () -> TransferLimits = { error("không dùng") },
    ) = TransferAppService(
        api = object : TransferApi {
            override suspend fun lookup(body: RecipientLookupRequest) = lookup(body)
            override suspend fun create(idempotencyKey: String, body: TransferCreateRequest) = create(idempotencyKey, body)
            override suspend fun confirm(transferId: String, body: TransferConfirmRequest) = confirm(transferId, body)
            override suspend fun confirmFace(transferId: String, selfie: MultipartBody.Part): TransferReceipt =
                error("không dùng")
            override suspend fun get(transferId: String): TransferReceipt = error("không dùng")
            override suspend fun limits(): TransferLimits = limits()
        },
        deviceId = { "android-1" },
    )
}
