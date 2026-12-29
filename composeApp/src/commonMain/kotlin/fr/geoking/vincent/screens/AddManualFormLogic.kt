package fr.geoking.vincent.screens

import fr.geoking.vincent.model.BottlePhotoKind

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
 * True when [value] must not replace a filled form field: blank, or vintage "NM".
 */
internal fun isBlankOrUnknownScanValue(key: String, value: String): Boolean {
    if (value.isBlank()) return true
    if (key == "vintage" && value.equals("NM", ignoreCase = true)) return true
    return false
}

/**
 * Merge one scan string into the form: touched fields win; blank/unknown scan
 * never clears a filled previous value.
 */
internal fun mergeScanFieldValue(
    key: String,
    previous: String,
    scan: String,
    touched: Boolean,
): String {
    if (touched) return previous
    if (isBlankOrUnknownScanValue(key, scan)) return previous
    return scan
}

/**
 * Merge OCR/scan field values into the form without overwriting fields the user
 * already typed. Blank or unknown scan values never wipe a filled previous value.
 *
 * [userTouched] keys match ManualPane field ids: domain, appellation, cuvee, ...
 */
internal fun mergeScanFieldsIntoForm(
    previous: Map<String, String>,
    scan: Map<String, String>,
    userTouched: Set<String>,
): Map<String, String> {
    val keys = previous.keys + scan.keys
    return keys.associateWith { key ->
        mergeScanFieldValue(
            key = key,
            previous = previous[key].orEmpty(),
            scan = scan[key].orEmpty(),
            touched = key in userTouched,
        )
    }
}

/**
 * Merge grape lists: touched or empty scan keeps previous; non-empty scan replaces
 * when untouched.
 */
internal fun mergeScanGrapes(
    previous: List<String>,
    scan: List<String>,
    touched: Boolean,
): List<String> {
    if (touched) return previous
    if (scan.isEmpty()) return previous
    return scan
}

/**
 * Merge bottle photos from a seed. Null or blank seed paths never remove a photo
 * already on the form.
 */
internal fun mergeManualPhotos(
    previous: Map<BottlePhotoKind, String?>,
    seedPhotos: Map<BottlePhotoKind, String?>,
    seedImageUrl: String? = null,
): Map<BottlePhotoKind, String?> {
    val out = previous.toMutableMap()
    for ((kind, path) in seedPhotos) {
        if (!path.isNullOrBlank()) out[kind] = path
    }
    if (!seedImageUrl.isNullOrBlank()) {
        out[BottlePhotoKind.LABEL] = seedImageUrl
    }
    return out
}

/**
 * Optional enum from a seed: null means "no signal" (do not update the form).
 */
internal fun <T> mergeScanOptional(
    previous: T,
    scan: T?,
    touched: Boolean,
): T {
    if (touched) return previous
    return scan ?: previous
}

/**
 * Live scan / group-photo overlays keep [ManualPane] composed underneath.
 * While either is open the form must not receive pointer input or a11y focus.
 */
internal fun addOverlayShieldsForm(liveScanOpen: Boolean, groupOpen: Boolean): Boolean =
    liveScanOpen || groupOpen

/**
 * System back while the group splitter is open must dismiss that overlay only
 * (keep the add form), never fall through to [fr.geoking.vincent.App]'s stack pop.
 */
internal fun addOverlayBackDismissesGroupOnly(groupOpen: Boolean): Boolean = groupOpen
