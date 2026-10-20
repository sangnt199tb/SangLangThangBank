package com.example.hydro.data.ekyc

import org.junit.Assert.assertEquals
import org.junit.Test

class ChipProgressTrackerTest {

    @Test
    fun update_weightsEachGroup() {
        val tracker = ChipProgressTracker()
        assertEquals(5, tracker.update("COM", 100))
        // DG2 nặng 50%: đọc được một nửa thì cộng thêm 25
        assertEquals(30, tracker.update("DG2", 50))
    }

    @Test
    fun update_reachesHundredWhenAllGroupsDone() {
        val tracker = ChipProgressTracker()
        var overall = 0
        listOf("DG13", "DG2", "SOD", "COM", "DG1", "DG14", "DG15").forEach { overall = tracker.update(it, 100) }
        assertEquals(100, overall)
    }

    @Test
    fun update_neverGoesBackwards() {
        val tracker = ChipProgressTracker()
        tracker.update("DG2", 80)
        assertEquals(40, tracker.update("DG2", 10))
    }

    @Test
    fun update_ignoresUnknownGroupsAndClamps() {
        val tracker = ChipProgressTracker()
        assertEquals(0, tracker.update("DG11", 100))
        assertEquals(5, tracker.update("COM", 250))
    }

    @Test
    fun stepOf_mapsGroups() {
        assertEquals(ChipReadStep.PORTRAIT, ChipProgressTracker.stepOf("DG2"))
        assertEquals(ChipReadStep.PERSONAL_INFO, ChipProgressTracker.stepOf("DG13"))
        assertEquals(ChipReadStep.VERIFYING, ChipProgressTracker.stepOf("SOD"))
        assertEquals(ChipReadStep.CONNECTING, ChipProgressTracker.stepOf("COM"))
    }
}
