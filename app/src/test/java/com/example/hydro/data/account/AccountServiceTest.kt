package com.example.hydro.data.account

import com.example.hydro.data.api.ApiException
import com.example.hydro.data.api.CustomerAccount
import com.example.hydro.data.api.CustomerMeResponse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal

class AccountServiceTest {

    @Test
    fun picksActiveAccountAndConvertsBalance() {
        val data = me(
            account("19030000000001", "CLOSED", available = "100.00"),
            account("19030000000002", "ACTIVE", available = "2500000.00"),
        ).toHomeData()

        assertEquals(BankAccount("19030000000002", "Tài khoản thanh toán", 2_500_000), data.account)
        assertTrue(data.recentTransactions.isEmpty())
    }

    @Test
    fun fallsBackToBalanceWhenAvailableBalanceMissing() {
        val response = me(account("19030000000001", "ACTIVE", available = null, balance = "700.00"))

        assertEquals(700L, response.toHomeData().account.balance)
    }

    @Test
    fun usesFirstAccountWhenNoneActive() {
        assertEquals("19030000000001", me(account("19030000000001", "CLOSED")).toHomeData().account.number)
    }

    @Test
    fun listsAllActiveAccountsWithNicknameAndTier() {
        val data = me(
            account("19030000000001", "ACTIVE"),
            account("1508196868", "ACTIVE").copy(nickname = "Du lịch", numberTier = "NICE"),
            account("19030000000003", "CLOSED"),
        ).toHomeData()

        assertEquals(listOf("19030000000001", "1508196868"), data.accounts.map { it.number })
        assertEquals("19030000000001", data.account.number)
        assertEquals(BankAccount("1508196868", "Du lịch", 0, "NICE"), data.accounts[1])
    }

    @Test
    fun noAccountIsAnError() {
        assertThrows(ApiException::class.java) { me().toHomeData() }
    }

    private fun me(vararg accounts: CustomerAccount) = CustomerMeResponse("u", null, accounts.toList())

    private fun account(number: String, status: String, available: String? = "0.00", balance: String? = "0.00") =
        CustomerAccount(number, "PAYMENT", "VND", balance?.let(::BigDecimal), available?.let(::BigDecimal), status)
}
