package com.example.hydro.ui.facecapture

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FaceFrameTest {

    private val delta = 0.01f

    @Test
    fun faceFrameBox_keepsOvalRatioAndCentered() {
        val frame = faceFrameBox(1000f, 2000f)
        assertEquals(720f, frame.width, delta)
        assertEquals(FACE_OVAL_RATIO, frame.width / frame.height, delta)
        assertEquals(140f, frame.left, delta)
        assertEquals(1000f - frame.right, frame.left, delta)
        // Tâm khung ở 42% chiều cao
        assertEquals(840f, frame.top + frame.height / 2, delta)
    }

    @Test
    fun faceFrameBox_landscapeLimitsHeight() {
        val frame = faceFrameBox(2000f, 1000f)
        assertEquals(550f, frame.height, delta)
        assertTrue(frame.width < 2000f * 0.72f)
    }
}
