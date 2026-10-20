package com.example.hydro.ui.login

import com.example.hydro.data.auth.DEMO_PASSWORD
import com.example.hydro.data.auth.DEMO_USERNAME
import com.example.hydro.data.auth.DemoAccounts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LoginValidatorTest {

    @Test
    fun emptyFields_returnError() {
        assertNotNull(LoginValidator.validateUsername(""))
        assertNotNull(LoginValidator.validateUsername("   "))
        assertNotNull(LoginValidator.validatePassword(""))
    }

    @Test
    fun filledFields_areValid() {
        assertNull(LoginValidator.validateUsername("hustbank"))
        assertNull(LoginValidator.validatePassword("x"))
    }

    @Test
    fun wrongCredentialsMessage_showsRemainingAttemptsOrLock() {
        assertEquals(
            "Tên đăng nhập hoặc mật khẩu không đúng. Bạn còn 3 lần thử.",
            LoginValidator.wrongCredentialsMessage(3),
        )
        assertTrue(LoginValidator.wrongCredentialsMessage(0).startsWith("Bạn đã nhập sai quá"))
    }

    @Test
    fun demoAccounts_findOnlyWithCorrectPassword() {
        assertNotNull(DemoAccounts.find(DEMO_USERNAME, DEMO_PASSWORD))
        assertNull(DemoAccounts.find(DEMO_USERNAME, "sai-mat-khau"))
        assertNull(DemoAccounts.find("khongtontai", DEMO_PASSWORD))

        DemoAccounts.add("nguoimoi", "Moi@2026", "Trần Thị Bình")
        assertEquals("Trần Thị Bình", DemoAccounts.find("nguoimoi", "Moi@2026")?.fullName)
    }
}
