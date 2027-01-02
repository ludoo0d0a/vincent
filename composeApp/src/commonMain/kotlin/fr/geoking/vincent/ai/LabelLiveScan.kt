package fr.geoking.vincent.ai

import androidx.compose.runtime.Composable

/**
 * Result of a guided multi-frame (or still/gallery fallback) label scan.
 * Always confirmed by the user via the existing review form after this returns.
 */
data class LabelLiveScanResult(
    val ocr: OcrResult,
    val fields: WineLabelFields,
    /** Best frame JPEG for the bottle photo when available. */
    val bestJpeg: ByteArray? = null,
    /** True when the user picked still photo / gallery instead of live multi-frame. */
    val usedFallback: Boolean = false,
    /**
     * Form fields to flag for review. Live multi-frame agreement clears entries;
     * still / gallery / "Use this" with unvalidated readings keep them.
     */
    val reviewFields: Set<String> = emptySet(),
    /** Stable EAN/UPC frozen during the live scan, when one was read. */
    val ean: String? = null,
    /** Top bag-of-words / barcode catalog candidates for the user to confirm. */
    val matchCandidates: List<CatalogMatchCandidate> = emptyList(),
    /** True when [fields] came from a barcode/catalog hit rather than the line parser. */
    val matchedFromCatalog: Boolean = false,
)

/**
 * Full-screen guided live scan: CameraX preview + multi-frame OCR merge,
 * on-screen guidance, field progress, auto-finish / "Use this".
 *
 * Fallbacks (still photo, gallery) are offered inside the screen when camera
 * permission is denied, the ML Kit model is missing, or the camera fails.
 */
@Composable
expect fun LabelLiveScanScreen(
    onResult: (LabelLiveScanResult) -> Unit,
    onDismiss: () -> Unit,
)
