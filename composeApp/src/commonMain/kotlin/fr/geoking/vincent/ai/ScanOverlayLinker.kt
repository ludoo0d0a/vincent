package fr.geoking.vincent.ai

/**
 * Links OCR lines to field readings using the **evidence values actually shown**,
 * not a fresh re-parse guess. A line lights up amber / green only when its text
 * is compatible with a TO_CONFIRM / VALIDATED field value.
 */
enum class OverlayLineKind {
    NEUTRAL,
    TO_CONFIRM,
    VALIDATED,
}

data class OverlayLineStyle(
    val kind: OverlayLineKind,
    /** Stable field this line supports, when known. */
    val field: StableField? = null,
)

/**
 * Pure linker: given current OCR lines and the live field readings, assign a
 * highlight style per line index.
 */
object ScanOverlayLinker {

    fun link(
        lines: List<OcrLine>,
        readings: Map<StableField, FieldReading>,
    ): List<OverlayLineStyle> {
        if (lines.isEmpty()) return emptyList()
        // Precompute folded evidence per field that has a value.
        val evidence = StableField.entries.mapNotNull { field ->
            val reading = readings[field] ?: return@mapNotNull null
            if (!reading.hasValue) return@mapNotNull null
            if (reading.status == FieldReadingStatus.SEARCHING) return@mapNotNull null
            val fold = WineLabelNormalizer.fold(reading.value)
            if (fold.isEmpty()) return@mapNotNull null
            Triple(field, reading.status, fold)
        }
        if (evidence.isEmpty()) {
            return List(lines.size) { OverlayLineStyle(OverlayLineKind.NEUTRAL) }
        }
        return lines.map { line ->
            val lineFold = WineLabelNormalizer.fold(line.text)
            if (lineFold.isEmpty()) return@map OverlayLineStyle(OverlayLineKind.NEUTRAL)
            var bestField: StableField? = null
            var bestStatus: FieldReadingStatus? = null
            for ((field, status, fold) in evidence) {
                if (!lineSupportsEvidence(lineFold, fold)) continue
                if (bestStatus == null || statusRank(status) > statusRank(bestStatus)) {
                    bestStatus = status
                    bestField = field
                }
            }
            when (bestStatus) {
                FieldReadingStatus.VALIDATED ->
                    OverlayLineStyle(OverlayLineKind.VALIDATED, bestField)
                FieldReadingStatus.TO_CONFIRM ->
                    OverlayLineStyle(OverlayLineKind.TO_CONFIRM, bestField)
                else -> OverlayLineStyle(OverlayLineKind.NEUTRAL)
            }
        }
    }

    fun readingsFromProgress(progress: LabelScanProgress): Map<StableField, FieldReading> =
        StableField.entries.associateWith { progress.reading(it) }

    /**
     * Evidence match: same rules the session uses for identity support
     * ([OcrFrameMerger.linesCompatible] / containment), never a blind keyword guess.
     */
    internal fun lineSupportsEvidence(lineFolded: String, evidenceFolded: String): Boolean {
        if (lineFolded.isEmpty() || evidenceFolded.isEmpty()) return false
        if (OcrFrameMerger.linesCompatible(lineFolded, evidenceFolded)) return true
        val lc = lineFolded.replace(" ", "")
        val ec = evidenceFolded.replace(" ", "")
        if (lc.length >= 4 && ec.contains(lc)) return true
        if (ec.length >= 4 && lc.contains(ec)) return true
        return false
    }

    private fun statusRank(status: FieldReadingStatus): Int = when (status) {
        FieldReadingStatus.VALIDATED -> 2
        FieldReadingStatus.TO_CONFIRM -> 1
        FieldReadingStatus.SEARCHING -> 0
    }
}
