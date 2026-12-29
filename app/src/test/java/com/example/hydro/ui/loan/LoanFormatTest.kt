package com.example.hydro.ui.loan

import com.example.hydro.data.api.LoanInstallment
import com.example.hydro.data.api.LoanOffer
import com.example.hydro.ui.saving.formatRate
import com.example.hydro.data.account.BankAccount
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LoanFormatTest {

    private val offer = LoanOffer("29030000000001", "Tiết kiệm 6 tháng", 10_000_000, 4.5, "2027-06-29", true, null,
        9_000_000, 6, 6.5)

    @Test
    fun amountMustStayWithinOffer() {
        assertNull(loanAmountError(0, offer, 1_000_000))
        assertNull(loanAmountError(1_000_000, offer, 1_000_000))
        assertNull(loanAmountError(9_000_000, offer, 1_000_000))
        assertEquals("Số tiền vay tối thiểu 1.000.000 ₫", loanAmountError(999_999, offer, 1_000_000))
        assertEquals("Sổ này vay được tối đa 9.000.000 ₫", loanAmountError(9_000_001, offer, 1_000_000))
    }

    @Test
    fun termFollowsSelectedDeposit() {
        assertEquals(6, clampTerm(null, 6))
        assertEquals(3, clampTerm(3, 6))
        assertEquals(2, clampTerm(6, 2))
        assertNull(clampTerm(3, 0))
        assertNull(clampTerm(3, null))
    }

    @Test
    fun labels() {
        assertEquals("Đã thu từ sổ tiết kiệm", loanStatusLabel("CLOSED", "COLLATERAL"))
        assertEquals("Quá hạn", loanStatusLabel("OVERDUE", null))
        assertEquals("Không phải trả", installmentStatusLabel("CANCELLED"))
        assertEquals("Đang cầm cố cho khoản vay khác", offerReasonLabel("PLEDGED"))
        assertEquals("Hiện không vay được trên sổ này", offerReasonLabel("SOMETHING_NEW"))
        assertEquals("9,75%/năm", formatRate(overdueRate(previewLoan())))
    }

    @Test
    fun installmentDetailSkipsZeroParts() {
        assertEquals("Lãi 49.684 ₫",
            installmentDetail(LoanInstallment(1, "2027-01-29", 0, 49_684, 0, 49_684, "PENDING", null)))
        assertEquals("Gốc 9.000.000 ₫ + lãi 48.082 ₫ + lãi quá hạn 2.404 ₫",
            installmentDetail(LoanInstallment(2, "2027-02-28", 9_000_000, 48_082, 2_404, 9_050_486, "OVERDUE", null)))
    }

    @Test
    fun submitNeedsQuoteAndAcceptedTerms() {
        val state = LoanOpenUiState(
            offers = listOf(offer), minAmount = 1_000_000, collateral = offer.depositAccount, amount = "9000000",
            termMonths = 2, repaymentAccount = "19030000000001", termsAccepted = true,
            terms = com.example.hydro.data.api.LoanTerms("LOAN-2026.12", emptyList()),
            quote = com.example.hydro.data.api.LoanQuoteResponse(9_000_000, 2, 6.5, 150.0, null, null, 0, 0, null),
        )
        assertTrue(state.canSubmit)
        assertFalse(state.copy(quote = null).canSubmit)
        assertFalse(state.copy(termsAccepted = false).canSubmit)
        assertFalse(state.copy(terms = null).canSubmit)
        assertFalse(state.copy(amount = "9000001").canSubmit)
    }

    @Test
    fun repayAmountsFollowLoanStatusAndBalance() {
        val account = BankAccount("19030000000001", "Tài khoản thanh toán", 100_000)
        val state = LoanDetailUiState(loan = previewLoan(), accounts = listOf(account), fromAccount = account.number)
        assertNull(state.installmentAmount)
        assertEquals(9_001_602L, state.payoffAmount)
        assertFalse(state.canPay(state.payoffAmount))
        assertFalse(state.canPay(null))

        val due = state.copy(loan = previewLoan().copy(status = "OVERDUE", installmentPayable = true))
        assertEquals(49_684L, due.installmentAmount)
        assertTrue(due.canPay(due.installmentAmount))

        val closed = state.copy(loan = previewLoan().copy(status = "CLOSED", installmentPayable = true))
        assertNull(closed.installmentAmount)
        assertNull(closed.payoffAmount)
    }

    @Test
    fun nextDueIsEarliestOpenLoan() {
        val state = LoanListUiState(loans = listOf(
            previewLoan().copy(accountNumber = "2", nextDueDate = "2027-02-01"),
            previewLoan().copy(accountNumber = "1", nextDueDate = "2027-01-15"),
            previewLoan().copy(accountNumber = "3", status = "CLOSED", nextDueDate = "2027-01-01"),
        ))
        assertEquals("1", state.nextDue?.accountNumber)
        assertEquals(1, state.closed.size)
    }
}
