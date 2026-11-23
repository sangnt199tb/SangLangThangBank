package com.example.hydro.ui.login

import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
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
}
