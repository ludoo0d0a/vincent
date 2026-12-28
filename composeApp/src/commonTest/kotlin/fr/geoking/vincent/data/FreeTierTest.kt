package fr.geoking.vincent.data

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class FreeTierTest {

    @Test
    fun underCapAllowsAdd() {
        assertTrue(FreeTier.canAddBottles(currentTotal = 10, adding = 1, isPro = false))
        assertTrue(FreeTier.canAddBottles(currentTotal = 49, adding = 1, isPro = false))
    }

    @Test
    fun atCapBlocksAdd() {
        assertFalse(FreeTier.canAddBottles(currentTotal = 50, adding = 1, isPro = false))
        assertFalse(FreeTier.canAddBottles(currentTotal = 48, adding = 3, isPro = false))
    }

    @Test
    fun overCapGrandfatheringBlocksFurtherAddsOnly() {
        // Already above free limit: cannot add more…
        assertFalse(FreeTier.canAddBottles(currentTotal = 60, adding = 1, isPro = false))
        // …but non-growing mutations stay allowed (edit / drink / delete paths).
        assertTrue(FreeTier.canAddBottles(currentTotal = 60, adding = 0, isPro = false))
        assertTrue(FreeTier.canAddBottles(currentTotal = 60, adding = -1, isPro = false))
    }

    @Test
    fun proBypassesCap() {
        assertTrue(FreeTier.canAddBottles(currentTotal = 50, adding = 1, isPro = true))
        assertTrue(FreeTier.canAddBottles(currentTotal = 500, adding = 10, isPro = true))
    }

    @Test
    fun wouldExceedCapMirrorsCanAdd() {
        assertTrue(FreeTier.wouldExceedCap(50, 1, isPro = false))
        assertFalse(FreeTier.wouldExceedCap(49, 1, isPro = false))
        assertFalse(FreeTier.wouldExceedCap(50, 1, isPro = true))
    }
}
