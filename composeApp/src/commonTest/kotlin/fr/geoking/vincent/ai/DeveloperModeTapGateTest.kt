package fr.geoking.vincent.ai

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DeveloperModeTapGateTest {

    @Test
    fun unlocksAfterSevenTaps() {
        var enabled = false
        var unlockedCalls = 0
        val gate = DeveloperModeTapGate(
            isEnabled = { enabled },
            setEnabled = { enabled = it },
            onUnlocked = { unlockedCalls++ },
            tapsRequired = 7,
        )
        repeat(6) {
            assertFalse(gate.onVersionTap())
            assertFalse(enabled)
        }
        assertTrue(gate.onVersionTap())
        assertTrue(enabled)
        assertEquals(1, unlockedCalls)
        // Further taps while enabled do nothing.
        assertFalse(gate.onVersionTap())
        assertEquals(1, unlockedCalls)
    }

    @Test
    fun turningOffClearsOverlayPreferenceContract() {
        // Mirrors Settings.setDeveloperModeEnabled(false) → setDebugScanOverlay(false).
        var developer = true
        var overlay = true
        fun setDeveloper(enabled: Boolean) {
            developer = enabled
            if (!enabled) overlay = false
        }
        fun setOverlay(enabled: Boolean) {
            overlay = enabled && developer
        }
        setOverlay(true)
        assertTrue(overlay)
        setDeveloper(false)
        assertFalse(developer)
        assertFalse(overlay)
        // Cannot enable overlay without developer mode.
        setOverlay(true)
        assertFalse(overlay)
    }
}
