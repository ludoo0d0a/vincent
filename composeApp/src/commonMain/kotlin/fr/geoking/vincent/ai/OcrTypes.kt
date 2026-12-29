package fr.geoking.vincent.ai

/**
 * Point in **upright analysis** pixel space (see [OcrUprightNormalizer]).
 */
data class OcrPoint(
    val x: Float,
    val y: Float,
)

/**
 * Axis-aligned box in **upright analysis** pixel space (see [OcrUprightNormalizer]).
 * Origin at the top-left of the upright image.
 */
data class OcrBox(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
) {
    val width: Float get() = (right - left).coerceAtLeast(0f)
    val height: Float get() = (bottom - top).coerceAtLeast(0f)
    val centerX: Float get() = (left + right) / 2f
    val centerY: Float get() = (top + bottom) / 2f
}

/**
 * One OCR text line with geometry, suitable for multi-frame merge and subset parsing.
 *
 * [relativeHeight] is the line height divided by the tallest line in the same result
 * (1f = tallest). Callers that lack geometry may leave [box] null and [relativeHeight] at 0.
 * [confidence] is 0..1 when the recogniser exposes it (else a neutral default).
 * [corners] are ML Kit corner points when available (typically 4), so overlays can
 * follow tilted or slightly curved text; fall back to [box] when null.
 */
data class OcrLine(
    val text: String,
    val box: OcrBox? = null,
    val relativeHeight: Float = 0f,
    val confidence: Float = 0.5f,
    val corners: List<OcrPoint>? = null,
)

/**
 * Structured on-device OCR output: full text plus per-line geometry.
 * Reusable for single-shot labels, multi-frame scan (PR 2), and crop subsets (PR 3).
 */
data class OcrResult(
    val fullText: String,
    val lines: List<OcrLine> = emptyList(),
    /** Bitmap width after EXIF orientation (0 when unknown). */
    val imageWidth: Int = 0,
    /** Bitmap height after EXIF orientation (0 when unknown). */
    val imageHeight: Int = 0,
) {
    val isBlank: Boolean get() = fullText.isBlank() && lines.all { it.text.isBlank() }

    companion object {
        fun fromPlainText(text: String): OcrResult {
            val trimmed = text.replace('\u00a0', ' ').trim()
            if (trimmed.isEmpty()) return OcrResult("")
            val lines = trimmed.lines()
                .map { it.trim().replace(Regex("""\s+"""), " ") }
                .filter { it.isNotEmpty() }
                .map { OcrLine(it) }
            return OcrResult(fullText = lines.joinToString("\n"), lines = lines)
        }

        /**
         * Merge lines from several frames (live multi-frame scan).
         * Delegates to [OcrFrameMerger] (vote, cut-edge completion, safe fragment join).
         */
        fun mergeFrames(frames: List<OcrResult>): OcrResult = OcrFrameMerger.merge(frames)
    }
}
