package fr.geoking.vincent.ai

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class BarcodeStabilizerTest {

    @Test
    fun freezesAfterNIdenticalValidFrames() {
        val s = BarcodeStabilizer(minStableHits = 3)
        assertNull(s.accept("3192371136871"))
        assertNull(s.accept("3192371136871"))
        assertEquals("3192371136871", s.accept("3192371136871"))
        assertEquals("3192371136871", s.stableEan)
        // Further frames keep the frozen value.
        assertEquals("3192371136871", s.accept("036000291452"))
    }

    @Test
    fun ignoresInvalidChecksums() {
        val s = BarcodeStabilizer(minStableHits = 2)
        assertNull(s.accept("3192371136870"))
        assertNull(s.accept("3192371136870"))
        assertNull(s.stableEan)
    }

    @Test
    fun streakResetsOnDifferentCode() {
        val s = BarcodeStabilizer(minStableHits = 3)
        s.accept("3192371136871")
        s.accept("3192371136871")
        assertNull(s.accept("0036000291452"))
        assertNull(s.accept("0036000291452"))
        assertEquals("0036000291452", s.accept("0036000291452"))
    }

    @Test
    fun absenceDoesNotClearStreak() {
        val s = BarcodeStabilizer(minStableHits = 3)
        s.accept("3192371136871")
        s.accept(null)
        s.accept("3192371136871")
        assertEquals("3192371136871", s.accept("3192371136871"))
    }
}
