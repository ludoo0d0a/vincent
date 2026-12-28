package fr.geoking.vincent

import kotlin.test.Test
import kotlin.test.assertFalse

/**
 * V1 Play Store scope: AI, AR, origins map, and reference catalogues stay off
 * unless explicitly enabled via BuildConfig / local.properties.
 */
class FeatureFlagsTest {
    @Test
    fun v1DefaultsDisableDeferredFeatures() {
        assertFalse(FeatureFlags.AI_ENABLED, "AI_ENABLED should default to false for V1")
        assertFalse(FeatureFlags.AR_ENABLED, "AR_ENABLED should default to false for V1")
        assertFalse(FeatureFlags.ORIGINS_MAP_ENABLED, "ORIGINS_MAP_ENABLED should default to false for V1")
        assertFalse(FeatureFlags.REFERENCE_CATALOGS_ENABLED, "REFERENCE_CATALOGS_ENABLED should default to false for V1")
    }
}
