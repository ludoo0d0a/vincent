package fr.geoking.vincent.ai

/**
 * Axis-aligned box in image pixel space (after EXIF orientation).
 * Coordinates are inclusive of the origin at the top-left of the bitmap.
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
 */
data class OcrLine(
    val text: String,
    val box: OcrBox? = null,
    val relativeHeight: Float = 0f,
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

        /** Merge lines from several frames (e.g. live multi-frame scan) by text identity. */
        fun mergeFrames(frames: List<OcrResult>): OcrResult {
            if (frames.isEmpty()) return OcrResult("")
            if (frames.size == 1) return frames.first()
            val byNorm = linkedMapOf<String, OcrLine>()
            for (frame in frames) {
                for (line in frame.lines) {
                    val key = WineLabelNormalizer.fold(line.text)
                    if (key.isBlank()) continue
                    val prev = byNorm[key]
                    if (prev == null || line.relativeHeight > prev.relativeHeight) {
                        byNorm[key] = line
                    }
                }
            }
            val merged = byNorm.values.toList()
            return OcrResult(
                fullText = merged.joinToString("\n") { it.text },
                lines = merged,
                imageWidth = frames.maxOf { it.imageWidth },
                imageHeight = frames.maxOf { it.imageHeight },
            )
        }
    }
}
