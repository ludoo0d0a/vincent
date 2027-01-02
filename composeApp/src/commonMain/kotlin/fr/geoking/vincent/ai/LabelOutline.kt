package fr.geoking.vincent.ai

import kotlin.math.atan2
import kotlin.math.hypot

/**
 * Source of the live label outline drawn over the camera preview.
 *
 * Justification (curved bottle, no document scanner):
 * - [TEXT_HULL]: padded convex hull of OCR line corner points (or boxes). Always
 *   available when text is seen; follows the label without assuming page edges.
 * - [EDGE_REFINED]: optional light expansion of that hull using local luma contrast
 *   along outward normals (downsampled Y plane). Improves coverage when the paper
 *   edge sits outside the text. No OpenCV / BoofCV — a few gradient samples only.
 * - [NONE]: no usable geometry this frame.
 */
enum class OutlineSource {
    NONE,
    TEXT_HULL,
    EDGE_REFINED,
}

/**
 * Closed polygon in upright analysis-image coordinates (same space as OCR boxes).
 */
data class LabelOutline(
    val points: List<OcrPoint> = emptyList(),
    val source: OutlineSource = OutlineSource.NONE,
    /** True when the outline touches / crosses the image border (cut off). */
    val cutOff: Boolean = false,
) {
    val isEmpty: Boolean get() = points.size < 3
}

/**
 * Builds a label outline from OCR geometry, optionally refined with a luma patch.
 *
 * All work is pure / off-main-thread friendly. Callers pass a downsampled luma plane
 * (same convention as [FrameMetricsAndroid]) when available; otherwise hull-only.
 */
object LabelOutlineDetector {

    /** Padding around the text hull as a fraction of the hull's max side. */
    const val HULL_PAD_FRAC = 0.10f
    /** Minimum absolute pad in upright pixels. */
    const val HULL_PAD_MIN_PX = 12f
    /** Border margin (fraction of min image side) that counts as "cut off". */
    const val CUT_OFF_MARGIN_FRAC = 0.03f
    /** Max outward steps for edge refinement (in luma samples). */
    const val EDGE_MAX_STEPS = 8
    /** Stop expanding when local gradient drops below this fraction of the peak. */
    const val EDGE_GRAD_STOP_FRAC = 0.35f

    fun detect(
        lines: List<OcrLine>,
        imageWidth: Int,
        imageHeight: Int,
        luma: ByteArray? = null,
        lumaWidth: Int = 0,
        lumaHeight: Int = 0,
        /** CameraX buffer rotation applied to obtain upright OCR coords. */
        rotationDegrees: Int = 0,
        /** Unrotated analysis buffer width (defaults to upright width when rotation is 0). */
        bufferWidth: Int = imageWidth,
        /** Unrotated analysis buffer height (defaults to upright height when rotation is 0). */
        bufferHeight: Int = imageHeight,
    ): LabelOutline {
        if (imageWidth <= 0 || imageHeight <= 0) return LabelOutline()
        // Background fridge / paper text must not enter the hull — keep the
        // dominant spatial cluster (label) only. No reliable cluster → no outline.
        val labelLines = dominantLineCluster(lines, imageWidth, imageHeight)
        if (labelLines.isEmpty()) return LabelOutline()
        val seeds = collectSeedPoints(labelLines)
        if (seeds.size < 3) {
            val boxPts = labelLines.mapNotNull { it.box }.flatMap { boxCorners(it) }
            if (boxPts.size < 2) return LabelOutline()
            val hull = convexHull(boxPts)
            return finalizeOutline(hull, imageWidth, imageHeight, OutlineSource.TEXT_HULL, refine = false)
        }
        val hull = convexHull(seeds)
        if (hull.size < 3) return LabelOutline()
        val padded = padPolygon(hull, imageWidth, imageHeight)
        if (luma != null && lumaWidth > 1 && lumaHeight > 1 && luma.size >= lumaWidth * lumaHeight) {
            val refined = refineWithLuma(
                hull = padded,
                imageWidth = imageWidth,
                imageHeight = imageHeight,
                luma = luma,
                lumaWidth = lumaWidth,
                lumaHeight = lumaHeight,
                rotationDegrees = rotationDegrees,
                bufferWidth = bufferWidth,
                bufferHeight = bufferHeight,
            )
            if (refined.size >= 3 && polygonArea(refined) >= polygonArea(padded) * 0.95f) {
                return finalizeOutline(refined, imageWidth, imageHeight, OutlineSource.EDGE_REFINED, refine = true)
            }
        }
        return finalizeOutline(padded, imageWidth, imageHeight, OutlineSource.TEXT_HULL, refine = false)
    }

    /**
     * Keep the densest / tallest cluster of OCR lines (the bottle label).
     * Isolated background lines more than ~18% of the image diagonal away are dropped.
     */
    fun dominantLineCluster(
        lines: List<OcrLine>,
        imageWidth: Int,
        imageHeight: Int,
    ): List<OcrLine> {
        val withBox = lines.filter { it.box != null || (it.corners != null && it.corners!!.size >= 2) }
        if (withBox.size <= 1) return withBox
        val diag = hypot(imageWidth.toFloat(), imageHeight.toFloat()).coerceAtLeast(1f)
        val linkDist = diag * 0.18f
        fun center(line: OcrLine): OcrPoint {
            val c = line.corners
            if (c != null && c.size >= 2) return OverlayGeometry.centroid(c)
            val b = line.box!!
            return OcrPoint(b.centerX, b.centerY)
        }
        val centers = withBox.map(::center)
        // Greedy: seed with tallest line, grow by proximity.
        val seed = withBox.indices.maxBy { withBox[it].relativeHeight }
        val used = BooleanArray(withBox.size)
        val cluster = ArrayList<Int>()
        val queue = ArrayDeque<Int>()
        used[seed] = true
        queue.add(seed)
        cluster.add(seed)
        while (queue.isNotEmpty()) {
            val i = queue.removeFirst()
            val ci = centers[i]
            for (j in withBox.indices) {
                if (used[j]) continue
                val cj = centers[j]
                if (hypot(ci.x - cj.x, ci.y - cj.y) <= linkDist) {
                    used[j] = true
                    queue.add(j)
                    cluster.add(j)
                }
            }
        }
        // Prefer the cluster that covers the most relativeHeight mass.
        // If the seed cluster is tiny, try other seeds and pick the heaviest.
        var best = cluster
        var bestMass = cluster.sumOf { withBox[it].relativeHeight.toDouble() }
        for (s in withBox.indices) {
            if (s == seed) continue
            val u = BooleanArray(withBox.size)
            val c = ArrayList<Int>()
            val q = ArrayDeque<Int>()
            u[s] = true
            q.add(s)
            c.add(s)
            while (q.isNotEmpty()) {
                val i = q.removeFirst()
                val ci = centers[i]
                for (j in withBox.indices) {
                    if (u[j]) continue
                    val cj = centers[j]
                    if (hypot(ci.x - cj.x, ci.y - cj.y) <= linkDist) {
                        u[j] = true
                        q.add(j)
                        c.add(j)
                    }
                }
            }
            val mass = c.sumOf { withBox[it].relativeHeight.toDouble() }
            if (mass > bestMass || (mass == bestMass && c.size > best.size)) {
                best = c
                bestMass = mass
            }
        }
        if (best.size < 2 && bestMass < 0.8) return emptyList()
        return best.map { withBox[it] }
    }

    /** Padded axis-aligned hull of [boxes] — used by tests and as a simple fallback. */
    fun paddedHullFromBoxes(
        boxes: List<OcrBox>,
        imageWidth: Int,
        imageHeight: Int,
        padFrac: Float = HULL_PAD_FRAC,
    ): LabelOutline {
        val pts = boxes.flatMap { boxCorners(it) }
        if (pts.isEmpty()) return LabelOutline()
        val hull = convexHull(pts)
        val padded = padPolygon(hull, imageWidth, imageHeight, padFrac)
        return finalizeOutline(padded, imageWidth, imageHeight, OutlineSource.TEXT_HULL, refine = false)
    }

    internal fun collectSeedPoints(lines: List<OcrLine>): List<OcrPoint> {
        val out = ArrayList<OcrPoint>(lines.size * 4)
        for (line in lines) {
            val corners = line.corners
            if (corners != null && corners.size >= 3) {
                out.addAll(corners)
            } else {
                val box = line.box ?: continue
                out.addAll(boxCorners(box))
            }
        }
        return out
    }

    internal fun boxCorners(box: OcrBox): List<OcrPoint> = listOf(
        OcrPoint(box.left, box.top),
        OcrPoint(box.right, box.top),
        OcrPoint(box.right, box.bottom),
        OcrPoint(box.left, box.bottom),
    )

    /**
     * Monotone-chain convex hull. Returns points in counter-clockwise order.
     * Duplicate / collinear-ish inputs are fine; needs ≥ 1 point.
     */
    fun convexHull(points: List<OcrPoint>): List<OcrPoint> {
        if (points.size <= 1) return points
        val sorted = points.distinctBy { (it.x * 1000).toInt() to (it.y * 1000).toInt() }
            .sortedWith(compareBy<OcrPoint> { it.x }.thenBy { it.y })
        if (sorted.size <= 2) return sorted

        fun cross(o: OcrPoint, a: OcrPoint, b: OcrPoint): Float =
            (a.x - o.x) * (b.y - o.y) - (a.y - o.y) * (b.x - o.x)

        val lower = ArrayList<OcrPoint>()
        for (p in sorted) {
            while (lower.size >= 2 && cross(lower[lower.size - 2], lower[lower.size - 1], p) <= 0f) {
                lower.removeAt(lower.size - 1)
            }
            lower.add(p)
        }
        val upper = ArrayList<OcrPoint>()
        for (p in sorted.asReversed()) {
            while (upper.size >= 2 && cross(upper[upper.size - 2], upper[upper.size - 1], p) <= 0f) {
                upper.removeAt(upper.size - 1)
            }
            upper.add(p)
        }
        lower.removeAt(lower.size - 1)
        upper.removeAt(upper.size - 1)
        return lower + upper
    }

    fun padPolygon(
        hull: List<OcrPoint>,
        imageWidth: Int,
        imageHeight: Int,
        padFrac: Float = HULL_PAD_FRAC,
    ): List<OcrPoint> {
        if (hull.isEmpty()) return emptyList()
        val cx = hull.map { it.x }.average().toFloat()
        val cy = hull.map { it.y }.average().toFloat()
        var minX = Float.POSITIVE_INFINITY
        var minY = Float.POSITIVE_INFINITY
        var maxX = Float.NEGATIVE_INFINITY
        var maxY = Float.NEGATIVE_INFINITY
        for (p in hull) {
            if (p.x < minX) minX = p.x
            if (p.y < minY) minY = p.y
            if (p.x > maxX) maxX = p.x
            if (p.y > maxY) maxY = p.y
        }
        val pad = maxOf(HULL_PAD_MIN_PX, maxOf(maxX - minX, maxY - minY) * padFrac)
        return hull.map { p ->
            val dx = p.x - cx
            val dy = p.y - cy
            val len = hypot(dx, dy).coerceAtLeast(1f)
            val nx = dx / len
            val ny = dy / len
            OcrPoint(
                x = (p.x + nx * pad).coerceIn(0f, imageWidth.toFloat()),
                y = (p.y + ny * pad).coerceIn(0f, imageHeight.toFloat()),
            )
        }
    }

    /**
     * Walk each hull vertex outward; stop when luma gradient falls off.
     * Hull points are in **upright** OCR space. The luma plane from
     * [FrameMetricsAndroid.yPlane] is the **unrotated** buffer, so upright
     * coordinates are mapped back through [ScanCoordinateMapper.rotateUprightPointToBuffer]
     * before sampling.
     */
    fun refineWithLuma(
        hull: List<OcrPoint>,
        imageWidth: Int,
        imageHeight: Int,
        luma: ByteArray,
        lumaWidth: Int,
        lumaHeight: Int,
        rotationDegrees: Int = 0,
        bufferWidth: Int = imageWidth,
        bufferHeight: Int = imageHeight,
    ): List<OcrPoint> {
        if (hull.isEmpty()) return hull
        val sx = lumaWidth.toFloat() / bufferWidth.toFloat().coerceAtLeast(1f)
        val sy = lumaHeight.toFloat() / bufferHeight.toFloat().coerceAtLeast(1f)
        val cx = hull.map { it.x }.average().toFloat()
        val cy = hull.map { it.y }.average().toFloat()
        fun sampleUpright(ux: Float, uy: Float): Float {
            val buf = ScanCoordinateMapper.rotateUprightPointToBuffer(
                ux, uy, bufferWidth, bufferHeight, rotationDegrees,
            )
            return sampleLuma(luma, lumaWidth, lumaHeight, buf.x * sx, buf.y * sy)
        }
        return hull.map { p ->
            val dx = p.x - cx
            val dy = p.y - cy
            val len = hypot(dx, dy).coerceAtLeast(1f)
            val nx = dx / len
            val ny = dy / len
            var best = p
            var peakGrad = 0f
            var prev = sampleUpright(p.x, p.y)
            for (step in 1..EDGE_MAX_STEPS) {
                val x = (p.x + nx * step * (imageWidth / 40f))
                    .coerceIn(0f, imageWidth - 1f)
                val y = (p.y + ny * step * (imageHeight / 40f))
                    .coerceIn(0f, imageHeight - 1f)
                val v = sampleUpright(x, y)
                val grad = kotlin.math.abs(v - prev)
                prev = v
                if (grad > peakGrad) {
                    peakGrad = grad
                    best = OcrPoint(x, y)
                } else if (peakGrad > 8f && grad < peakGrad * EDGE_GRAD_STOP_FRAC) {
                    break
                }
            }
            best
        }
    }

    /** Sample the unrotated luma plane at an upright OCR coordinate (tests). */
    fun sampleUprightLuma(
        uprightX: Float,
        uprightY: Float,
        luma: ByteArray,
        lumaWidth: Int,
        lumaHeight: Int,
        rotationDegrees: Int,
        bufferWidth: Int,
        bufferHeight: Int,
    ): Float {
        val buf = ScanCoordinateMapper.rotateUprightPointToBuffer(
            uprightX, uprightY, bufferWidth, bufferHeight, rotationDegrees,
        )
        val sx = lumaWidth.toFloat() / bufferWidth.toFloat().coerceAtLeast(1f)
        val sy = lumaHeight.toFloat() / bufferHeight.toFloat().coerceAtLeast(1f)
        return sampleLuma(luma, lumaWidth, lumaHeight, buf.x * sx, buf.y * sy)
    }

    fun isCutOff(points: List<OcrPoint>, imageWidth: Int, imageHeight: Int): Boolean {
        if (points.isEmpty() || imageWidth <= 0 || imageHeight <= 0) return false
        val margin = minOf(imageWidth, imageHeight) * CUT_OFF_MARGIN_FRAC
        return points.any {
            it.x <= margin || it.y <= margin ||
                it.x >= imageWidth - margin || it.y >= imageHeight - margin
        }
    }

    /**
     * True when the outline still hugs the label text cluster.
     * Rejects huge hulls that spilled onto the table / bottle base (seen on device
     * as an irregular white octagon covering the lower FOV).
     */
    fun isReliable(
        outline: LabelOutline,
        lines: List<OcrLine>,
        imageWidth: Int,
        imageHeight: Int,
    ): Boolean {
        if (outline.isEmpty || imageWidth <= 0 || imageHeight <= 0) return false
        val textPts = collectSeedPoints(dominantLineCluster(lines, imageWidth, imageHeight))
        if (textPts.size < 2) return false
        val textBox = OverlayGeometry.aabb(textPts)
        val outlineBox = OverlayGeometry.aabb(outline.points)
        val textArea = (textBox.width * textBox.height).coerceAtLeast(1f)
        val outlineArea = (outlineBox.width * outlineBox.height).coerceAtLeast(1f)
        if (outlineArea > textArea * 4.5f) return false
        // Outline centre should stay near the text cluster, not the table below.
        val textCen = OverlayGeometry.centroid(textPts)
        val outCen = OverlayGeometry.centroid(outline.points)
        val diag = hypot(imageWidth.toFloat(), imageHeight.toFloat()).coerceAtLeast(1f)
        if (hypot(textCen.x - outCen.x, textCen.y - outCen.y) > diag * 0.28f) return false
        // Reject when most of the outline sits far below the text block.
        if (outlineBox.top > textBox.bottom + textBox.height * 0.55f) return false
        return true
    }

    private fun finalizeOutline(
        points: List<OcrPoint>,
        imageWidth: Int,
        imageHeight: Int,
        source: OutlineSource,
        refine: Boolean,
    ): LabelOutline {
        return LabelOutline(
            points = points,
            source = if (points.size >= 3) source else OutlineSource.NONE,
            cutOff = isCutOff(points, imageWidth, imageHeight),
        )
    }

    private fun sampleLuma(
        luma: ByteArray,
        w: Int,
        h: Int,
        x: Float,
        y: Float,
    ): Float {
        val ix = x.toInt().coerceIn(0, w - 1)
        val iy = y.toInt().coerceIn(0, h - 1)
        return (luma[iy * w + ix].toInt() and 0xFF).toFloat()
    }

    private fun polygonArea(pts: List<OcrPoint>): Float {
        if (pts.size < 3) return 0f
        var sum = 0f
        for (i in pts.indices) {
            val a = pts[i]
            val b = pts[(i + 1) % pts.size]
            sum += a.x * b.y - b.x * a.y
        }
        return kotlin.math.abs(sum) * 0.5f
    }

    /** Angle helper kept for tests / future radial sorts. */
    internal fun angleFrom(cx: Float, cy: Float, p: OcrPoint): Float =
        atan2((p.y - cy).toDouble(), (p.x - cx).toDouble()).toFloat()

    internal fun unitOutward(cx: Float, cy: Float, p: OcrPoint): Pair<Float, Float> {
        val dx = p.x - cx
        val dy = p.y - cy
        val len = hypot(dx, dy).coerceAtLeast(1f)
        return (dx / len) to (dy / len)
    }

    internal fun offsetPoint(p: OcrPoint, nx: Float, ny: Float, dist: Float): OcrPoint =
        OcrPoint(p.x + nx * dist, p.y + ny * dist)
}
