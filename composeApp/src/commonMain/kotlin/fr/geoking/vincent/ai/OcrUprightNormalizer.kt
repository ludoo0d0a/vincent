package fr.geoking.vincent.ai

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Coordinate-space helpers for live / still / group OCR.
 *
 * **Display geometry** always stays in the pixel space of the image given to OCR
 * (upright analysis bitmap for live scan: CameraX rotation already applied,
 * `InputImage.fromBitmap(..., 0)`). Overlay mapping uses that space via
 * [ScanCoordinateMapper] FILL_CENTER — never rotate display boxes based on
 * tall-strip heuristics (that breaks lying bottles and mis-maps the preview).
 *
 * **Reading order** is a derived view: [assembleVisualLines] joins only
 * side-by-side fragments of one visual line (geometric test, no % of image
 * height). [forReading] is that assembled copy; the original [OcrResult] is
 * kept for overlay / BottleGrouper.
 *
 * Quarter-turn mis-maps from `fromMediaImage` are handled by feeding an upright
 * bitmap instead. [remapBufferSpaceToUpright] exists for tests / diagnostics
 * when buffer-space boxes are known explicitly.
 */
object OcrUprightNormalizer {

    /** Median |line angle| (degrees) treated as near-vertical text. */
    const val QUARTER_TURN_ANGLE_DEG = 55f
    /** Box aspect: height/width above this → tall strip / vertical text AABB. */
    const val TALL_ASPECT = 1.35f

    /** Min across-axis overlap / min(height) for side-by-side fragments. */
    const val MIN_ACROSS_OVERLAP = 0.50f
    /** Max along-axis overlap / min(width) — stacked lines share X, fragments do not. */
    const val MAX_ALONG_OVERLAP = 0.12f
    /** Max negative gap (tilt AABB bleed) as a fraction of min text height. */
    const val MAX_NEG_GAP_FRAC = 0.18f
    /** Max positive gap between fragments as a fraction of max text height. */
    const val MAX_POS_GAP_FRAC = 1.85f
    /** Min height similarity (min/max) for fragment pairs. */
    const val MIN_HEIGHT_SIMILARITY = 0.42f

    /**
     * Derived reading-order view: join side-by-side fragments. Does **not** rotate
     * geometry — display coordinates stay in OCR image pixels.
     */
    fun forReading(ocr: OcrResult): OcrResult = assembleVisualLines(ocr)

    /**
     * @deprecated Use [forReading] for parser/merger input. Kept for call-site
     * migration; never rotates display geometry.
     */
    fun ensureUpright(ocr: OcrResult): OcrResult = forReading(ocr)

    /**
     * Remap boxes that are known to be in the unrotated YUV buffer into upright
     * analysis space using the CameraX rotation. Display and reading then share
     * the remapped result. Prefer upright-bitmap OCR over this path.
     */
    fun remapBufferSpaceToUpright(
        ocr: OcrResult,
        bufferWidth: Int,
        bufferHeight: Int,
        rotationDegrees: Int,
    ): OcrResult {
        if (ocr.lines.isEmpty() || bufferWidth <= 0 || bufferHeight <= 0) return ocr
        val rot = ((rotationDegrees % 360) + 360) % 360
        if (rot == 0) {
            return ocr.copy(imageWidth = bufferWidth, imageHeight = bufferHeight)
        }
        val (uw, uh) = ScanCoordinateMapper.uprightSize(bufferWidth, bufferHeight, rot)
        fun mapPt(p: OcrPoint): OcrPoint =
            ScanCoordinateMapper.rotateBufferPointToUpright(
                p.x, p.y, bufferWidth, bufferHeight, rot,
            )
        fun mapBox(b: OcrBox): OcrBox {
            val corners = listOf(
                mapPt(OcrPoint(b.left, b.top)),
                mapPt(OcrPoint(b.right, b.top)),
                mapPt(OcrPoint(b.right, b.bottom)),
                mapPt(OcrPoint(b.left, b.bottom)),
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
                box = line.box?.let(::mapBox),
                corners = line.corners?.map(::mapPt),
            )
        }
        return withRelativeHeights(
            ocr.copy(lines = lines, imageWidth = uw, imageHeight = uh),
        )
    }

    /**
     * Group only side-by-side fragments of one visual line (left→right along the
     * local text direction). Stacked lines never join, even with slight AABB
     * overlap from tilt. Band is **not** a fraction of image height.
     */
    fun assembleVisualLines(ocr: OcrResult): OcrResult {
        if (ocr.lines.size < 2) return ocr
        val n = ocr.lines.size
        val parent = IntArray(n) { it }
        fun find(i: Int): Int {
            var x = i
            while (parent[x] != x) {
                parent[x] = parent[parent[x]]
                x = parent[x]
            }
            return x
        }
        fun union(a: Int, b: Int) {
            val ra = find(a)
            val rb = find(b)
            if (ra != rb) parent[rb] = ra
        }
        for (i in 0 until n) {
            for (j in i + 1 until n) {
                if (areSideBySideFragments(ocr.lines[i], ocr.lines[j])) {
                    union(i, j)
                }
            }
        }
        val groups = LinkedHashMap<Int, MutableList<Int>>()
        for (i in 0 until n) {
            groups.getOrPut(find(i)) { mutableListOf() }.add(i)
        }
        val assembled = ArrayList<OcrLine>()
        for (idxs in groups.values) {
            if (idxs.size == 1) {
                assembled += ocr.lines[idxs[0]]
                continue
            }
            val members = idxs.map { ocr.lines[it] }
            val angle = members.mapNotNull { lineAngleDegrees(it) }.let { angs ->
                if (angs.isEmpty()) 0f else angs.sorted()[angs.size / 2]
            }
            val rad = angle * Math.PI.toFloat() / 180f
            val ux = cos(rad)
            val sorted = members.sortedBy { line ->
                val b = line.box ?: return@sortedBy 0f
                b.centerX * ux + b.centerY * sin(rad)
            }
            assembled += joinAdjacentGroup(sorted, ocr.imageWidth)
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
     * Geometric test: two fragments of the same visual line, side by side along
     * the local text direction. Never true for stacked lines (CHÂTEAU above
     * LA LOUVIÈRE) even when AABBs overlap slightly from tilt.
     */
    fun areSideBySideFragments(a: OcrLine, b: OcrLine): Boolean {
        val ba = a.box ?: return false
        val bb = b.box ?: return false
        if (ba.width < 1f || ba.height < 1f || bb.width < 1f || bb.height < 1f) return false

        val angleA = lineAngleDegrees(a) ?: 0f
        val angleB = lineAngleDegrees(b) ?: 0f
        // Reject pairs whose baselines disagree strongly (different lines / columns).
        if (abs(normalizeAngle(angleA - angleB)) > 25f) return false
        val angle = normalizeAngle((angleA + angleB) / 2f)
        val rad = angle * Math.PI.toFloat() / 180f
        val ux = cos(rad)
        val uy = sin(rad)
        val vx = -sin(rad)
        val vy = cos(rad)

        val pa = projectBox(ba, a.corners, ux, uy, vx, vy)
        val pb = projectBox(bb, b.corners, ux, uy, vx, vy)

        val acrossA = pa.acrossMax - pa.acrossMin
        val acrossB = pb.acrossMax - pb.acrossMin
        val minAcross = min(acrossA, acrossB).coerceAtLeast(1f)
        val acrossOverlap = overlapLen(pa.acrossMin, pa.acrossMax, pb.acrossMin, pb.acrossMax)
        if (acrossOverlap / minAcross < MIN_ACROSS_OVERLAP) return false

        if (min(acrossA, acrossB) / max(acrossA, acrossB) < MIN_HEIGHT_SIMILARITY) return false

        val alongA = pa.alongMax - pa.alongMin
        val alongB = pb.alongMax - pb.alongMin
        val minAlong = min(alongA, alongB).coerceAtLeast(1f)
        val alongOverlap = overlapLen(pa.alongMin, pa.alongMax, pb.alongMin, pb.alongMax)
        if (alongOverlap / minAlong > MAX_ALONG_OVERLAP) return false

        // Order left→right along text axis; require a small positive gap (tiny
        // negative allowed for tilt AABB bleed only).
        val (left, right) = if (pa.alongCenter <= pb.alongCenter) pa to pb else pb to pa
        val gap = right.alongMin - left.alongMax
        val refH = max(acrossA, acrossB)
        if (gap < -refH * MAX_NEG_GAP_FRAC) return false
        if (gap > refH * MAX_POS_GAP_FRAC) return false
        return true
    }

    /**
     * Join adjacent same-line fragments into one or more lines (left→right).
     * Only joins pairs that pass [areSideBySideFragments] (or character overlap).
     */
    internal fun joinAdjacentGroup(group: List<OcrLine>, imageWidth: Int): List<OcrLine> {
        if (group.size == 1) return group
        val out = ArrayList<OcrLine>()
        var acc = group[0]
        fun flush() {
            out += acc
        }
        for (i in 1 until group.size) {
            val next = group[i]
            val joined = OcrFrameMerger.tryJoin(acc.text, next.text)
            val sideBySide = areSideBySideFragments(acc, next)
            val sameTokenish = textsNearlyCompatible(acc.text, next.text)
            when {
                joined != null && (sideBySide || sameTokenish) -> {
                    acc = OcrLine(
                        text = joined,
                        box = mergeBox(acc.box, next.box),
                        relativeHeight = max(acc.relativeHeight, next.relativeHeight),
                        confidence = max(acc.confidence, next.confidence),
                        corners = mergeCorners(acc.corners, next.corners),
                    )
                }
                sameTokenish && sideBySide -> {
                    val text = if (next.text.length > acc.text.length) next.text else acc.text
                    acc = OcrLine(
                        text = text,
                        box = mergeBox(acc.box, next.box),
                        relativeHeight = max(acc.relativeHeight, next.relativeHeight),
                        confidence = max(acc.confidence, next.confidence),
                        corners = mergeCorners(acc.corners, next.corners),
                    )
                }
                sideBySide && looksLikeFragmentPair(acc.text, next.text) -> {
                    val glued = glueFragmentTexts(acc.text, next.text)
                    acc = OcrLine(
                        text = glued,
                        box = mergeBox(acc.box, next.box),
                        relativeHeight = max(acc.relativeHeight, next.relativeHeight),
                        confidence = (acc.confidence + next.confidence) / 2f,
                        corners = mergeCorners(acc.corners, next.corners),
                    )
                }
                else -> {
                    flush()
                    acc = next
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
        return min(fa.length, fb.length) <= 12
    }

    /**
     * "LA" + "LOUVIÈRE" → space; "LOUVI" + "ÈRE" → no space (suffix fragment).
     */
    internal fun glueFragmentTexts(left: String, right: String): String {
        val a = left.trim()
        val b = right.trim()
        if (a.isEmpty()) return b
        if (b.isEmpty()) return a
        val sep = when {
            b.length <= 3 -> ""
            b.first().isLetter() && !b.first().isAsciiLetter() -> ""
            a.endsWith("-") || b.startsWith("-") -> ""
            else -> " "
        }
        return "$a$sep$b".replace(Regex("""\s+"""), " ").trim()
    }

    private fun Char.isAsciiLetter(): Boolean =
        this in 'a'..'z' || this in 'A'..'Z'

    fun medianLineAngleDegrees(lines: List<OcrLine>): Float {
        val angles = lines.mapNotNull { lineAngleDegrees(it) }
        if (angles.isEmpty()) return 0f
        val sorted = angles.sorted()
        return sorted[sorted.size / 2]
    }

    /**
     * Text baseline angle in degrees (−90..90). Prefers ML Kit corner order
     * (first→second edge along the baseline when available), else AABB aspect.
     */
    fun lineAngleDegrees(line: OcrLine): Float? {
        val corners = line.corners
        if (corners != null && corners.size >= 2) {
            // Prefer edge 0→1 when it is one of the two longest (ML Kit order).
            val e01 = hypot(corners[1].x - corners[0].x, corners[1].y - corners[0].y)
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
            if (e01 >= bestLen * 0.85f) {
                bestAng = atan2(corners[1].y - corners[0].y, corners[1].x - corners[0].x) *
                    180f / Math.PI.toFloat()
            }
            return normalizeAngle(bestAng)
        }
        val box = line.box ?: return null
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

    internal fun rotatePoint(x: Float, y: Float, w: Float, h: Float, degrees: Int): OcrPoint {
        val d = ((degrees % 360) + 360) % 360
        return when (d) {
            90 -> OcrPoint(h - y, x)
            180 -> OcrPoint(w - x, h - y)
            270 -> OcrPoint(y, w - x)
            else -> OcrPoint(x, y)
        }
    }

    private data class Proj(
        val alongMin: Float,
        val alongMax: Float,
        val acrossMin: Float,
        val acrossMax: Float,
        val alongCenter: Float,
    )

    private fun projectBox(
        box: OcrBox,
        corners: List<OcrPoint>?,
        ux: Float,
        uy: Float,
        vx: Float,
        vy: Float,
    ): Proj {
        val pts = if (corners != null && corners.size >= 3) {
            corners
        } else {
            listOf(
                OcrPoint(box.left, box.top),
                OcrPoint(box.right, box.top),
                OcrPoint(box.right, box.bottom),
                OcrPoint(box.left, box.bottom),
            )
        }
        var aMin = Float.POSITIVE_INFINITY
        var aMax = Float.NEGATIVE_INFINITY
        var cMin = Float.POSITIVE_INFINITY
        var cMax = Float.NEGATIVE_INFINITY
        for (p in pts) {
            val along = p.x * ux + p.y * uy
            val across = p.x * vx + p.y * vy
            aMin = min(aMin, along)
            aMax = max(aMax, along)
            cMin = min(cMin, across)
            cMax = max(cMax, across)
        }
        return Proj(aMin, aMax, cMin, cMax, (aMin + aMax) / 2f)
    }

    private fun overlapLen(a0: Float, a1: Float, b0: Float, b1: Float): Float =
        max(0f, min(a1, b1) - max(a0, b0))

    private fun withRelativeHeights(ocr: OcrResult): OcrResult {
        val maxH = ocr.lines.mapNotNull { it.box?.height }.maxOrNull()?.takeIf { it > 0f } ?: 1f
        val lines = ocr.lines.map { line ->
            val h = line.box?.height ?: 0f
            line.copy(relativeHeight = if (h > 0f) (h / maxH).coerceIn(0f, 1f) else line.relativeHeight)
        }
        return ocr.copy(lines = lines)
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
