package fr.geoking.vincent.ai

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CaptureHoldControllerTest {

    @Test
    fun firesAfterHoldWhenSteady() {
        val hold = CaptureHoldController(holdMs = 480L)
        hold.start(0L)
        assertEquals(CaptureHoldEvent.CONTINUE, hold.onCheck(steady = true, nowMs = 200L))
        assertTrue(hold.progress(200L) in 0.3f..0.5f)
        assertEquals(CaptureHoldEvent.FIRE, hold.onCheck(steady = true, nowMs = 480L))
        assertFalse(hold.isActive)
    }

    @Test
    fun cancelsWhenPhoneMoves() {
        val hold = CaptureHoldController(holdMs = 480L)
        hold.start(0L)
        assertEquals(CaptureHoldEvent.CONTINUE, hold.onCheck(steady = true, nowMs = 100L))
        assertEquals(CaptureHoldEvent.CANCEL, hold.onCheck(steady = false, nowMs = 180L))
        assertFalse(hold.isActive)
        assertEquals(0f, hold.progress(200L))
    }
}
