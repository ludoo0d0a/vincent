package fr.geoking.vincent.screens

/**
 * Offline guided label scan (ML Kit OCR + [fr.geoking.vincent.ai.WineLabelParser]) is a
 * V1 feature, independent of [fr.geoking.vincent.FeatureFlags.AI_ENABLED].
 * AI modes (Identify tab, voice, LLM enrichment) stay gated separately.
 */
internal fun isOfflineLabelScanAvailable(): Boolean = true

/** Identify / Voice mode tabs require the AI feature flag. */
internal fun isAiAddModesAvailable(aiEnabled: Boolean): Boolean = aiEnabled

/**
 * Optional rack placement chosen (or prefilled) on the manual add form.
 */
internal data class ManualPlacementSeed(
    val spot: String = "",
    val placeRack: Int? = null,
    val placeCell: Int? = null,
)

/**
 * Keep the user's rack placement when a label scan seeds the form.
 * Scan results never invent a placement; an existing one always wins.
 */
internal fun preservePlacementAfterScan(
    previous: ManualPlacementSeed,
    scan: ManualPlacementSeed = ManualPlacementSeed(),
): ManualPlacementSeed = ManualPlacementSeed(
    spot = previous.spot.ifBlank { scan.spot },
    placeRack = previous.placeRack ?: scan.placeRack,
    placeCell = previous.placeCell ?: scan.placeCell,
)

/**
 * Merge OCR/scan field values into the form without overwriting fields the user
 * already typed. Blank scan values never wipe a filled previous value.
 *
 * [userTouched] keys match ManualPane field ids: domain, appellation, cuvee, …
 */
internal fun mergeScanFieldsIntoForm(
    previous: Map<String, String>,
    scan: Map<String, String>,
    userTouched: Set<String>,
): Map<String, String> {
    val merged = previous.toMutableMap()
    for ((key, value) in scan) {
        if (key in userTouched) continue
        if (value.isNotBlank()) merged[key] = value
    }
    return merged
}
