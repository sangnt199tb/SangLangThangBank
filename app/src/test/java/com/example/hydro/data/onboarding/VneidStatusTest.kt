package com.example.hydro.data.onboarding

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VneidStatusTest {

    @Test
    fun stopsPollingOnlyWhenThereIsAResult() {
        assertFalse(VneidStatus(VneidStatus.WAITING_CONSENT, null).isFinal)
        assertFalse(VneidStatus(VneidStatus.PROCESSING, null).isFinal)
        assertTrue(VneidStatus(VneidStatus.REGISTERED, null).isFinal)
        assertTrue(VneidStatus(VneidStatus.PENDING_REVIEW, null).isFinal)
        assertTrue(VneidStatus(VneidStatus.FAILED, "x").isFailure)
        assertTrue(VneidStatus(VneidStatus.REJECTED, "x").isFinal)
    }
}
