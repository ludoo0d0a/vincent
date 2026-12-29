package fr.geoking.vincent.data

/**
 * Compile-time feature gates surfaced to commonMain. The Android `actual` reads
 * `BuildConfig` so a single flag can hide an entire feature from the UI.
 */
expect object Features {
    /**
     * Master switch for AI/LLM entry points (voice, Gemma/Gemini settings, price
     * estimation, AI pairings, online enrichment catalogues). Offline guided
     * label scan (ML Kit OCR + local parse) and barcode → Open Food Facts stay
     * available when this is off.
     */
    val aiEnabled: Boolean

    /** Master switch for the ARCore "AR cellar" feature (entry point + screen). */
    val arEnabled: Boolean

    /** Master switch for the origins map (dashboard card, detail "view on map"). */
    val originsMapEnabled: Boolean

    /**
     * Master switch for reference catalogue management screens
     * (régions / cépages / appellations) reached from data management.
     */
    val referenceCatalogsEnabled: Boolean

    /** Master switch for Firestore cloud sync when signed in with Google. */
    val cloudSync: Boolean

    /**
     * Master switch for V1.1 monetization (free-tier cap, paywall, Pro gates).
     * When false, bottle caps and upgrade CTAs are disabled.
     */
    val monetizationEnabled: Boolean

    /** RevenueCat Google API key (blank = unconfigured free fallback). */
    val revenueCatGoogleApiKey: String

    /** Optional Amazon Associates tag for comparator links (blank = none). */
    val affiliateAmazonTag: String

    /**
     * Optional per-retailer affiliate settings, `retailer:param=value;…` (blank = none).
     * Special key `redirect` wraps the destination in an https tracking template with `{url}`.
     */
    val affiliateComparatorParams: String
}
