package fr.geoking.vincent

import fr.geoking.vincent.data.Features

/** Global feature switches. Compile-time values come from BuildConfig / env. */
object FeatureFlags {
    /**
     * AI/LLM and online enrichment catalogues (grapeminds / Wikidata / WineMag).
     * Offline guided label OCR is independent of this flag (available in V1).
     * Driven by `AI_ENABLED` in local.properties / Gradle / env (default: false).
     */
    val AI_ENABLED: Boolean get() = Features.aiEnabled

    /**
     * ARCore "AR cellar" screen.
     * Driven by `AR_ENABLED` in local.properties / Gradle / env (default: false).
     */
    val AR_ENABLED: Boolean get() = Features.arEnabled

    /**
     * Origins map (carte des origines).
     * Driven by `ORIGINS_MAP_ENABLED` in local.properties / Gradle / env (default: true).
     */
    val ORIGINS_MAP_ENABLED: Boolean get() = Features.originsMapEnabled

    /**
     * Reference catalogues (cépages / appellations / régions) management UI.
     * Driven by `REFERENCE_CATALOGS_ENABLED` in local.properties / Gradle / env (default: false).
     */
    val REFERENCE_CATALOGS_ENABLED: Boolean get() = Features.referenceCatalogsEnabled

    /**
     * Cloud sync of cellar metadata (no photos) via Firestore when signed in with Google.
     * Driven by `CLOUD_SYNC` in local.properties / Gradle / env (default: false).
     */
    val CLOUD_SYNC: Boolean get() = Features.cloudSync

    /**
     * V1.1 monetization master switch (default: true). Runtime caps and Pro
     * gates also require a configured RevenueCat key — see
     * [fr.geoking.vincent.data.BillingManager.isMonetizationActive].
     */
    val MONETIZATION_ENABLED: Boolean get() = Features.monetizationEnabled

    /**
     * Optional Open Food Facts lookup by EAN after a live scan freezes a barcode.
     * Online-only, never blocks the form; cellar / local catalog matches win first.
     */
    const val LIVE_SCAN_OFF_LOOKUP: Boolean = true
}
