package fr.geoking.vincent.data

/**
 * Compile-time feature gates surfaced to commonMain. The Android `actual` reads
 * `BuildConfig` so a single flag can hide an entire feature from the UI.
 */
expect object Features {
    /**
     * Master switch for AI/LLM entry points (label photo, voice, Gemma/Gemini
     * settings, price estimation, AI pairings, online enrichment catalogues).
     * Barcode → Open Food Facts stays available when this is off.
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
}
