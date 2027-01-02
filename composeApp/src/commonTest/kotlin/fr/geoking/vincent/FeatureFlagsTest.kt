package fr.geoking.vincent

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Feature flag defaults: AI, AR, and reference catalogues stay off unless
 * enabled via BuildConfig / local.properties. Origins map defaults to on
 * (Gradle blank → true); CI may override via `ORIGINS_MAP_ENABLED` env.
 */
class FeatureFlagsTest {
    @Test
    fun v1DefaultsMatchProductScope() {
        assertFalse(FeatureFlags.AI_ENABLED, "AI_ENABLED should default to false for V1")
        assertFalse(FeatureFlags.AR_ENABLED, "AR_ENABLED should default to false for V1")
        assertFalse(FeatureFlags.REFERENCE_CATALOGS_ENABLED, "REFERENCE_CATALOGS_ENABLED should default to false for V1")
        assertTrue(FeatureFlags.LIVE_SCAN_OFF_LOOKUP, "OFF lookup during live scan is optional and on by default")
        assertEquals(
            originsMapExpectedFromEnv(),
            FeatureFlags.ORIGINS_MAP_ENABLED,
            "ORIGINS_MAP_ENABLED should follow Gradle default (true) or ORIGINS_MAP_ENABLED env override",
        )
    }

    private fun originsMapExpectedFromEnv(): Boolean {
        val raw = System.getenv("ORIGINS_MAP_ENABLED")?.trim()?.lowercase()
        return when {
            raw.isNullOrBlank() -> true // composeApp/build.gradle.kts blank default
            raw == "true" || raw == "1" || raw == "yes" -> true
            else -> false
        }
    }
}
