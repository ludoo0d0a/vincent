package fr.geoking.vincent.ai

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/**
 * Canonical coordinate space for live scan geometry:
 *
 * **Upright analysis image** — pixels after applying CameraX
 * [androidx.camera.core.ImageInfo.getRotationDegrees] so the bottle stands upright
 * as the user sees it in the preview. Width/height are swapped vs the unrotated
 * YUV buffer when rotation is 90° or 270°.
 *
 * All consumers (parser, merger, guidance, hull, linker, overlay, motion) must
 * receive [OcrResult] already in this space. [ScanCoordinateMapper] maps upright
 * → PreviewView FILL_CENTER using the ViewPort crop (cropRect is still buffer-space
 * and is rotated into upright inside the mapper). The unrotated Y plane used for
 * sharpness / edge refine is sampled only after
 * [ScanCoordinateMapper.rotateUprightPointToBuffer].
 *
 * Live capture prefers OCR on an upright bitmap (`InputImage.fromBitmap(..., 0)`)
 * so ML Kit boxes are unambiguous. [ensureUpright] is the safety net when a frame
 * still arrives with quarter-turn geometry (tall thin boxes for horizontal text).
 */
object OcrUprightNormalizer {

    /** Median |line angle| (degrees) treated as a quarter-turn mis-orientation. */
    const val QUARTER_TURN_ANGLE_DEG = 55f
    /** Box aspect: height/width above this → "tall strip" (rotated horizontal line). */
    const val TALL_ASPECT = 1.35f

    /**
     * If most OCR boxes look like vertical strips for horizontal label text,
     * rotate geometry by ±90° into upright reading space and recompute
     * [OcrLine.relativeHeight]. No-op when already upright.
     */
    fun ensureUpright(ocr: OcrResult): OcrResult {
        if (ocr.lines.isEmpty() || ocr.imageWidth <= 0 || ocr.imageHeight <= 0) return ocr
        val angle = medianLineAngleDegrees(ocr.lines)
        val tallFrac = tallBoxFraction(ocr.lines)
        val needsQuarterTurn = abs(angle) >= QUARTER_TURN_ANGLE_DEG || tallFrac >= 0.55f
        if (!needsQuarterTurn) {
            return assembleVisualLines(ocr)
        }
        // Prefer the rotation that makes lines wider than tall.
        val rot90 = rotateResult(ocr, +90)
        val rot270 = rotateResult(ocr, -90)
        val chosen = when {
            tallBoxFraction(rot90.lines) <= tallBoxFraction(rot270.lines) -> rot90
            else -> rot270
        }
        return assembleVisualLines(withRelativeHeights(chosen))
    }

    /**
     * Group fragments that share a visual band and sort them left→right along the
     * text direction, joining adjacent pieces with a small gap even without
     * character overlap. Never reverses reading order.
     */
    fun assembleVisualLines(ocr: OcrResult): OcrResult {
        if (ocr.lines.size < 2) return ocr
        val imgH = ocr.imageHeight.coerceAtLeast(1)
        val medianH = ocr.lines.mapNotNull { it.box?.height }.sorted().let { hs ->
            if (hs.isEmpty()) 20f else hs[hs.size / 2]
        }
        // Wide enough for curved-bottle fragments and post-rotation AABB jitter.
        val band = max(max(imgH * 0.06f, medianH * 1.15f), 22f)
        val remaining = ocr.lines.toMutableList()
        val assembled = ArrayList<OcrLine>()
        while (remaining.isNotEmpty()) {
            val seed = remaining.removeAt(0)
            val seedY = seed.box?.centerY
            if (seedY == null) {
                assembled += seed
                continue
            }
            val group = mutableListOf(seed)
            var i = 0
            while (i < remaining.size) {
                val other = remaining[i]
                val oy = other.box?.centerY
                if (oy != null && abs(oy - seedY) <= band) {
                    group += other
                    remaining.removeAt(i)
                } else {
                    i++
                }
            }
            if (group.size == 1) {
                assembled += group[0]
                continue
            }
            // Reading order: left → right by centerX (upright space).
            group.sortBy { it.box?.left ?: 0f }
            assembled += joinAdjacentGroup(group, ocr.imageWidth)
        }
        val sorted = assembled.sortedWith(
            compareBy({ it.box?.centerY ?: Float.MAX_VALUE }, { it.box?.left ?: 0f }),
        )
        return ocr.copy(
            lines = sorted,
            fullText = sorted.joinToString("\n") { it.text },
        )
    }

    /**
     * Join adjacent same-band fragments into one or more lines (left→right).
     * Overlap join when possible; small-gap join for short fragments only.
     * Heavily overlapping incompatible boxes stay as separate lines (e.g. "A" vs "B").
     */
    internal fun joinAdjacentGroup(group: List<OcrLine>, imageWidth: Int): List<OcrLine> {
        if (group.size == 1) return group
        val out = ArrayList<OcrLine>()
        var accText = group[0].text
        var accBox = group[0].box
        var accCorners = group[0].corners
        var accH = group[0].relativeHeight
        var accConf = group[0].confidence
        fun flush() {
            out += OcrLine(
                text = accText,
                box = accBox,
                relativeHeight = accH,
                confidence = accConf.coerceIn(0f, 1f),
                corners = accCorners,
            )
        }
        for (i in 1 until group.size) {
            val next = group[i]
            val joined = OcrFrameMerger.tryJoin(accText, next.text)
            val gapOk = smallGap(accBox, next.box, imageWidth)
            val sameTokenish = textsNearlyCompatible(accText, next.text)
            val heavyOverlap = boxesHeavilyOverlap(accBox, next.box)
            when {
                joined != null -> {
                    accText = joined
                    accBox = mergeBox(accBox, next.box)
                    accCorners = mergeCorners(accCorners, next.corners)
                    accH = max(accH, next.relativeHeight)
                    accConf = max(accConf, next.confidence)
                }
                sameTokenish -> {
                    if (next.text.length > accText.length) accText = next.text
                    accBox = mergeBox(accBox, next.box)
                    accCorners = mergeCorners(accCorners, next.corners)
                }
                gapOk && !heavyOverlap && looksLikeFragmentPair(accText, next.text) -> {
                    accText = "$accText ${next.text}".replace(Regex("""\s+"""), " ").trim()
                    accBox = mergeBox(accBox, next.box)
                    accCorners = mergeCorners(accCorners, next.corners)
                    accH = max(accH, next.relativeHeight)
                    accConf = (accConf + next.confidence) / 2f
                }
                else -> {
                    flush()
                    accText = next.text
                    accBox = next.box
                    accCorners = next.corners
                    accH = next.relativeHeight
                    accConf = next.confidence
                }
            }
        }
        flush()
        return out
    }

    private fun looksLikeFragmentPair(a: String, b: String): Boolean {
        val fa = a.trim()
        val fb = b.trim()
        if (fa.isEmpty() || fb.isEmpty()) return false
        // Short pieces (curved-label splits) — "LA" + "LOUVIÈRE".
        if (min(fa.length, fb.length) <= 12) return true
        return false
    }

    private fun boxesHeavilyOverlap(a: OcrBox?, b: OcrBox?): Boolean {
        if (a == null || b == null) return false
        return OverlayGeometry.iou(a, b) >= 0.35f
    }

    fun medianLineAngleDegrees(lines: List<OcrLine>): Float {
        val angles = lines.mapNotNull { lineAngleDegrees(it) }
        if (angles.isEmpty()) return 0f
        val sorted = angles.sorted()
        return sorted[sorted.size / 2]
    }

    fun lineAngleDegrees(line: OcrLine): Float? {
        val corners = line.corners
        if (corners != null && corners.size >= 2) {
            // Longest edge ≈ text baseline direction.
            var bestLen = -1f
            var bestAng = 0f
            for (i in corners.indices) {
                val a = corners[i]
                val b = corners[(i + 1) % corners.size]
                val dx = b.x - a.x
                val dy = b.y - a.y
                val len = hypot(dx, dy)
                if (len > bestLen) {
                    bestLen = len
                    bestAng = atan2(dy, dx) * 180f / Math.PI.toFloat()
                }
            }
            return normalizeAngle(bestAng)
        }
        val box = line.box ?: return null
        // AABB: tall → ~90°, wide → ~0°.
        return if (box.height > box.width * TALL_ASPECT) 90f else 0f
    }

    fun tallBoxFraction(lines: List<OcrLine>): Float {
        val boxes = lines.mapNotNull { it.box }.filter { it.width > 1f && it.height > 1f }
        if (boxes.isEmpty()) return 0f
        val tall = boxes.count { it.height > it.width * TALL_ASPECT }
        return tall.toFloat() / boxes.size.toFloat()
    }

    /** Scale OCR geometry from a (possibly downsampled) bitmap into [targetW]×[targetH]. */
    fun scaleToImageSize(ocr: OcrResult, targetW: Int, targetH: Int): OcrResult {
        if (ocr.imageWidth <= 0 || ocr.imageHeight <= 0) {
            return ocr.copy(imageWidth = targetW, imageHeight = targetH)
        }
        if (ocr.imageWidth == targetW && ocr.imageHeight == targetH) return ocr
        val sx = targetW.toFloat() / ocr.imageWidth.toFloat()
        val sy = targetH.toFloat() / ocr.imageHeight.toFloat()
        fun pt(p: OcrPoint) = OcrPoint(p.x * sx, p.y * sy)
        fun box(b: OcrBox) = OcrBox(b.left * sx, b.top * sy, b.right * sx, b.bottom * sy)
        val lines = ocr.lines.map { line ->
            line.copy(
                box = line.box?.let(::box),
                corners = line.corners?.map(::pt),
            )
        }
        return ocr.copy(lines = lines, imageWidth = targetW, imageHeight = targetH)
    }

    private fun rotateResult(ocr: OcrResult, degrees: Int): OcrResult {
        val w = ocr.imageWidth.toFloat()
        val h = ocr.imageHeight.toFloat()
        val (nw, nh) = if (abs(degrees) % 180 == 90) {
            ocr.imageHeight to ocr.imageWidth
        } else {
            ocr.imageWidth to ocr.imageHeight
        }
        fun rot(p: OcrPoint): OcrPoint = rotatePoint(p.x, p.y, w, h, degrees)
        fun rotBox(b: OcrBox): OcrBox {
            val corners = listOf(
                rot(OcrPoint(b.left, b.top)),
                rot(OcrPoint(b.right, b.top)),
                rot(OcrPoint(b.right, b.bottom)),
                rot(OcrPoint(b.left, b.bottom)),
            )
            return OcrBox(
                left = corners.minOf { it.x },
                top = corners.minOf { it.y },
                right = corners.maxOf { it.x },
                bottom = corners.maxOf { it.y },
            )
        }
        val lines = ocr.lines.map { line ->
            line.copy(
                box = line.box?.let(::rotBox),
                corners = line.corners?.map(::rot),
            )
        }
        return ocr.copy(lines = lines, imageWidth = nw, imageHeight = nh)
    }

    internal fun rotatePoint(x: Float, y: Float, w: Float, h: Float, degrees: Int): OcrPoint {
        val d = ((degrees % 360) + 360) % 360
        return when (d) {
            90 -> OcrPoint(h - y, x)
            180 -> OcrPoint(w - x, h - y)
            270 -> OcrPoint(y, w - x)
            else -> OcrPoint(x, y)
        }
    }

    private fun withRelativeHeights(ocr: OcrResult): OcrResult {
        val maxH = ocr.lines.mapNotNull { it.box?.height }.maxOrNull()?.takeIf { it > 0f } ?: 1f
        val lines = ocr.lines.map { line ->
            val h = line.box?.height ?: 0f
            line.copy(relativeHeight = if (h > 0f) (h / maxH).coerceIn(0f, 1f) else line.relativeHeight)
        }
        return ocr.copy(lines = lines)
    }

    private fun smallGap(a: OcrBox?, b: OcrBox?, imageWidth: Int): Boolean {
        if (a == null || b == null) return true
        val gap = b.left - a.right
        if (gap < 0f) return true // overlap
        val charW = max(a.height, b.height) * 0.55f
        val maxGap = max(charW * 2.2f, imageWidth * 0.04f)
        return gap <= maxGap
    }

    private fun textsNearlyCompatible(a: String, b: String): Boolean {
        val fa = WineLabelNormalizer.fold(a)
        val fb = WineLabelNormalizer.fold(b)
        if (fa.isEmpty() || fb.isEmpty()) return false
        return OcrFrameMerger.linesCompatible(fa, fb)
    }

    private fun mergeBox(a: OcrBox?, b: OcrBox?): OcrBox? {
        if (a == null) return b
        if (b == null) return a
        return OcrBox(
            left = min(a.left, b.left),
            top = min(a.top, b.top),
            right = max(a.right, b.right),
            bottom = max(a.bottom, b.bottom),
        )
    }

    private fun mergeCorners(a: List<OcrPoint>?, b: List<OcrPoint>?): List<OcrPoint>? {
        if (a == null) return b
        if (b == null) return a
        val box = mergeBox(
            OcrBox(a.minOf { it.x }, a.minOf { it.y }, a.maxOf { it.x }, a.maxOf { it.y }),
            OcrBox(b.minOf { it.x }, b.minOf { it.y }, b.maxOf { it.x }, b.maxOf { it.y }),
        ) ?: return a
        return listOf(
            OcrPoint(box.left, box.top),
            OcrPoint(box.right, box.top),
            OcrPoint(box.right, box.bottom),
            OcrPoint(box.left, box.bottom),
        )
    }

    private fun normalizeAngle(deg: Float): Float {
        var d = deg
        while (d > 90f) d -= 180f
        while (d < -90f) d += 180f
        return d
    }
}
