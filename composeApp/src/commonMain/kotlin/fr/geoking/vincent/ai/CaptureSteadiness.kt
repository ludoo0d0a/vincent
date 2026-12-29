package fr.geoking.vincent.ai

import kotlin.math.hypot
import kotlin.math.max

/**
 * Geometric steadiness between consecutive analysed frames.
 * Preferred over OCR text delta: noisy labels change spelling while the phone
 * stays still, and a moving phone can keep similar text.
 */
data class CaptureMotionSample(
    val outline: List<OcrPoint> = emptyList(),
    val lineCentroids: List<OcrPoint> = emptyList(),
    val lineTexts: List<String> = emptyList(),
    val ocrFullText: String = "",
)

data class MotionMeasure(
    /** 0 = still. */
    val amount: Float,
    /** True when [amount] is a geometric shift; false when it is a text-delta fallback. */
    val geometric: Boolean,
)

object CaptureSteadiness {
    /** Outline / line shift (fraction of image diagonal) treated as "moving". */
    const val MAX_GEO_MOTION = 0.035f
    /** Previous-frame OCR Jaccard used only when geometry is missing. */
    const val MAX_FALLBACK_TEXT_DELTA = 0.55f

    fun sample(
        outline: LabelOutline,
        lines: List<OcrLine>,
        ocrFullText: String,
    ): CaptureMotionSample {
        val centroids = lines.mapNotNull { line ->
            val corners = when {
                line.corners != null && line.corners.size >= 2 -> line.corners
                line.box != null -> LabelOutlineDetector.boxCorners(line.box)
                else -> null
            } ?: return@mapNotNull null
            OverlayGeometry.centroid(corners)
        }
        return CaptureMotionSample(
            outline = outline.points,
            lineCentroids = centroids,
            lineTexts = lines.map { it.text },
            ocrFullText = ocrFullText,
        )
    }

    fun measure(
        previous: CaptureMotionSample?,
        current: CaptureMotionSample,
        imageWidth: Int,
        imageHeight: Int,
    ): MotionMeasure {
        if (previous == null) return MotionMeasure(0f, geometric = true)
        val diag = hypot(imageWidth.toFloat(), imageHeight.toFloat()).coerceAtLeast(1f)
        val outlineShift = if (previous.outline.size >= 3 && current.outline.size >= 3) {
            val a = OverlayGeometry.centroid(previous.outline)
            val b = OverlayGeometry.centroid(current.outline)
            hypot(a.x - b.x, a.y - b.y) / diag
        } else {
            -1f
        }
        val lineShiftRaw = matchedLineShift(previous, current)
        val lineShift = if (lineShiftRaw >= 0f) lineShiftRaw / diag else -1f
        val geo = when {
            outlineShift >= 0f && lineShift >= 0f -> max(outlineShift, lineShift)
            outlineShift >= 0f -> outlineShift
            lineShift >= 0f -> lineShift
            else -> -1f
        }
        if (geo >= 0f) return MotionMeasure(geo, geometric = true)
        if (previous.ocrFullText.isBlank() && current.ocrFullText.isBlank()) {
            return MotionMeasure(0f, geometric = false)
        }
        return MotionMeasure(ocrTextDelta(previous.ocrFullText, current.ocrFullText), geometric = false)
    }

    fun isMoving(measure: MotionMeasure): Boolean =
        if (measure.geometric) {
            measure.amount >= MAX_GEO_MOTION
        } else {
            measure.amount >= MAX_FALLBACK_TEXT_DELTA
        }

    private fun matchedLineShift(prev: CaptureMotionSample, curr: CaptureMotionSample): Float {
        if (prev.lineCentroids.isEmpty() || curr.lineCentroids.isEmpty()) return -1f
        var sum = 0f
        var n = 0
        val used = BooleanArray(prev.lineCentroids.size)
        for (i in curr.lineCentroids.indices) {
            val c = curr.lineCentroids[i]
            val cFold = WineLabelNormalizer.fold(curr.lineTexts.getOrElse(i) { "" })
            var best = -1
            var bestDist = Float.POSITIVE_INFINITY
            for (j in prev.lineCentroids.indices) {
                if (used[j]) continue
                val pFold = WineLabelNormalizer.fold(prev.lineTexts.getOrElse(j) { "" })
                val textOk = cFold.isEmpty() || pFold.isEmpty() ||
                    cFold == pFold || OcrFrameMerger.linesCompatible(cFold, pFold)
                if (!textOk) continue
                val p = prev.lineCentroids[j]
                val d = hypot(c.x - p.x, c.y - p.y)
                if (d < bestDist) {
                    bestDist = d
                    best = j
                }
            }
            if (best >= 0) {
                used[best] = true
                sum += bestDist
                n++
            }
        }
        return if (n == 0) -1f else sum / n.toFloat()
    }
}
