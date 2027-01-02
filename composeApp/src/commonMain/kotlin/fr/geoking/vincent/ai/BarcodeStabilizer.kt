package fr.geoking.vincent.ai

/**
 * Freezes a retail barcode once the same valid EAN/UPC is seen on [minStableHits]
 * consecutive frames. Ignores invalid checksums and flicker between codes.
 */
class BarcodeStabilizer(
    private val minStableHits: Int = 3,
) {
    private var candidate: String? = null
    private var hits: Int = 0
    private var frozen: String? = null

    val stableEan: String? get() = frozen

    /** Feed one frame's raw barcode value (or null when none detected). */
    fun accept(raw: String?): String? {
        frozen?.let { return it }
        val normalized = EanCodes.normalize(raw)
        if (normalized == null) {
            // Absence alone does not clear a growing streak of the same code —
            // back-label barcodes often leave the frame while the bottle turns.
            return null
        }
        if (normalized == candidate) {
            hits++
        } else {
            candidate = normalized
            hits = 1
        }
        if (hits >= minStableHits) {
            frozen = normalized
        }
        return frozen
    }

    fun reset() {
        candidate = null
        hits = 0
        frozen = null
    }
}
