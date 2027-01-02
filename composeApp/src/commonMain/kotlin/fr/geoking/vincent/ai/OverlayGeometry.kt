package fr.geoking.vincent.ai

import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/**
 * Ring alignment and line matching for the live overlay.
 * Hull start vertices and OCR line order both change between frames; matching
 * by list index twists the outline and slides highlights across lines.
 */
object OverlayGeometry {

    /** Fixed vertex count for outline compare / lerp (arc-length resampled). */
    const val CANONICAL_RING_COUNT = 32
    /** Max centroid distance (px) to treat two lines as the same physical line. */
    const val LINE_MATCH_MAX_DIST = 48f
    /** When texts are compatible (OCR noise), allow a wider match so they replace. */
    const val LINE_MATCH_TEXT_DIST = 120f

    fun signedArea(points: List<OcrPoint>): Float {
        if (points.size < 3) return 0f
        var sum = 0f
        for (i in points.indices) {
            val a = points[i]
            val b = points[(i + 1) % points.size]
            sum += a.x * b.y - b.x * a.y
        }
        return sum * 0.5f
    }

    fun ensureCcw(points: List<OcrPoint>): List<OcrPoint> =
        if (signedArea(points) < 0f) points.asReversed() else points

    /** Resample a closed ring to [count] vertices by arc length. */
    fun resampleClosed(points: List<OcrPoint>, count: Int): List<OcrPoint> {
        if (points.isEmpty() || count <= 0) return emptyList()
        if (points.size == 1) return List(count) { points[0] }
        if (points.size == count) return points
        val ring = points + points.first()
        val segLens = FloatArray(ring.size - 1)
        var total = 0f
        for (i in 0 until ring.size - 1) {
            val len = hypot(ring[i + 1].x - ring[i].x, ring[i + 1].y - ring[i].y)
            segLens[i] = len
            total += len
        }
        if (total < 1e-3f) return List(count) { points[0] }
        val out = ArrayList<OcrPoint>(count)
        for (k in 0 until count) {
            val target = total * (k.toFloat() / count.toFloat())
            var acc = 0f
            var idx = 0
            while (idx < segLens.size && acc + segLens[idx] < target) {
                acc += segLens[idx]
                idx++
            }
            if (idx >= segLens.size) {
                out.add(points.last())
                continue
            }
            val local = ((target - acc) / segLens[idx].coerceAtLeast(1e-3f)).coerceIn(0f, 1f)
            val a = ring[idx]
            val b = ring[idx + 1]
            out.add(OcrPoint(a.x + (b.x - a.x) * local, a.y + (b.y - a.y) * local))
        }
        return out
    }

    /**
     * Canonicalise a ring: CCW winding, [CANONICAL_RING_COUNT] samples, then the
     * cyclic shift that best matches [reference] (or a stable min-x/min-y start).
     */
    fun alignRing(
        points: List<OcrPoint>,
        reference: List<OcrPoint> = emptyList(),
        count: Int = CANONICAL_RING_COUNT,
    ): List<OcrPoint> {
        if (points.size < 3) return points
        val sampled = resampleClosed(ensureCcw(points), count)
        if (reference.size == count) {
            return cyclicAlign(sampled, reference)
        }
        return rotateToCanonicalStart(sampled)
    }

    fun cyclicAlign(ring: List<OcrPoint>, reference: List<OcrPoint>): List<OcrPoint> {
        if (ring.size != reference.size || ring.isEmpty()) return ring
        val n = ring.size
        var bestShift = 0
        var bestScore = Float.POSITIVE_INFINITY
        for (shift in 0 until n) {
            var score = 0f
            for (i in 0 until n) {
                val a = ring[(i + shift) % n]
                val b = reference[i]
                val dx = a.x - b.x
                val dy = a.y - b.y
                score += dx * dx + dy * dy
            }
            if (score < bestScore) {
                bestScore = score
                bestShift = shift
            }
        }
        if (bestShift == 0) return ring
        return List(n) { i -> ring[(i + bestShift) % n] }
    }

    fun rotateToCanonicalStart(ring: List<OcrPoint>): List<OcrPoint> {
        if (ring.isEmpty()) return ring
        var best = 0
        for (i in 1 until ring.size) {
            val a = ring[i]
            val b = ring[best]
            if (a.x < b.x - 0.01f || (abs(a.x - b.x) <= 0.01f && a.y < b.y)) {
                best = i
            }
        }
        if (best == 0) return ring
        return List(ring.size) { i -> ring[(i + best) % ring.size] }
    }

    fun lerpAligned(from: List<OcrPoint>, to: List<OcrPoint>, t: Float): List<OcrPoint> {
        if (to.isEmpty()) return from
        if (from.isEmpty()) return to
        val n = CANONICAL_RING_COUNT
        val a = alignRing(from, count = n)
        val b = alignRing(to, reference = a, count = n)
        val u = t.coerceIn(0f, 1f)
        return List(n) { i ->
            OcrPoint(
                x = a[i].x + (b[i].x - a[i].x) * u,
                y = a[i].y + (b[i].y - a[i].y) * u,
            )
        }
    }

    fun centroid(points: List<OcrPoint>): OcrPoint {
        if (points.isEmpty()) return OcrPoint(0f, 0f)
        var sx = 0f
        var sy = 0f
        for (p in points) {
            sx += p.x
            sy += p.y
        }
        val n = points.size.toFloat()
        return OcrPoint(sx / n, sy / n)
    }

    fun centroidDistance(a: List<OcrPoint>, b: List<OcrPoint>): Float {
        if (a.isEmpty() || b.isEmpty()) return Float.POSITIVE_INFINITY
        val ca = centroid(a)
        val cb = centroid(b)
        return hypot(ca.x - cb.x, ca.y - cb.y)
    }

    /**
     * Mean Euclidean distance between correspondingly indexed vertices.
     * Rings must already be aligned ([alignRing] / [cyclicAlign]).
     */
    fun meanPointDistance(a: List<OcrPoint>, b: List<OcrPoint>): Float {
        if (a.isEmpty() || b.isEmpty() || a.size != b.size) return Float.POSITIVE_INFINITY
        var sum = 0f
        for (i in a.indices) {
            val dx = a[i].x - b[i].x
            val dy = a[i].y - b[i].y
            sum += hypot(dx, dy)
        }
        return sum / a.size
    }

    /** Max Euclidean distance between correspondingly indexed vertices. */
    fun maxPointDistance(a: List<OcrPoint>, b: List<OcrPoint>): Float {
        if (a.isEmpty() || b.isEmpty() || a.size != b.size) return Float.POSITIVE_INFINITY
        var best = 0f
        for (i in a.indices) {
            val dx = a[i].x - b[i].x
            val dy = a[i].y - b[i].y
            best = max(best, hypot(dx, dy))
        }
        return best
    }

    fun previewDiagonal(width: Float, height: Float): Float =
        hypot(width.coerceAtLeast(1f), height.coerceAtLeast(1f))

    fun aabb(points: List<OcrPoint>): OcrBox {
        if (points.isEmpty()) return OcrBox(0f, 0f, 0f, 0f)
        var minX = points[0].x
        var minY = points[0].y
        var maxX = points[0].x
        var maxY = points[0].y
        for (p in points) {
            minX = min(minX, p.x)
            minY = min(minY, p.y)
            maxX = max(maxX, p.x)
            maxY = max(maxY, p.y)
        }
        return OcrBox(minX, minY, maxX, maxY)
    }

    fun iou(a: OcrBox, b: OcrBox): Float {
        val left = max(a.left, b.left)
        val top = max(a.top, b.top)
        val right = min(a.right, b.right)
        val bottom = min(a.bottom, b.bottom)
        val iw = (right - left).coerceAtLeast(0f)
        val ih = (bottom - top).coerceAtLeast(0f)
        val inter = iw * ih
        val union = a.width * a.height + b.width * b.height - inter
        return if (union <= 1e-3f) 0f else inter / union
    }

    /**
     * Match new lines to previous overlay lines by text compatibility and
     * proximity/overlap. Returns, for each new line, the previous index or -1.
     */
    fun matchLines(
        previous: List<SmoothedLine>,
        nextCorners: List<List<OcrPoint>>,
        nextTexts: List<String>,
    ): IntArray {
        val assigned = IntArray(nextCorners.size) { -1 }
        if (previous.isEmpty() || nextCorners.isEmpty()) return assigned
        val usedPrev = BooleanArray(previous.size)
        data class Cand(val next: Int, val prev: Int, val score: Float)
        val cands = ArrayList<Cand>()
        for (ni in nextCorners.indices) {
            val nc = nextCorners[ni]
            if (nc.size < 2) continue
            val nBox = aabb(nc)
            val nCen = centroid(nc)
            val nFold = WineLabelNormalizer.fold(nextTexts.getOrElse(ni) { "" })
            for (pi in previous.indices) {
                val prev = previous[pi]
                if (prev.corners.size < 2) continue
                val pBox = aabb(prev.corners)
                val pCen = centroid(prev.corners)
                val dist = hypot(nCen.x - pCen.x, nCen.y - pCen.y)
                val overlap = iou(nBox, pBox)
                val pFold = WineLabelNormalizer.fold(prev.text)
                val textCompatible = nFold.isNotEmpty() && pFold.isNotEmpty() &&
                    (nFold == pFold || OcrFrameMerger.linesCompatible(nFold, pFold))
                val maxDist = if (textCompatible) LINE_MATCH_TEXT_DIST else LINE_MATCH_MAX_DIST
                if (dist > maxDist && overlap < 0.15f && !textCompatible) continue
                val textScore = when {
                    nFold.isEmpty() || pFold.isEmpty() -> 0.25f
                    textCompatible -> 1f
                    else -> 0f
                }
                // Prefer text + overlap; distance is a penalty.
                val score = textScore * 2f + overlap * 1.5f +
                    (1f - (dist / maxDist).coerceIn(0f, 1f))
                cands += Cand(ni, pi, score)
            }
        }
        cands.sortByDescending { it.score }
        val usedNext = BooleanArray(nextCorners.size)
        for (c in cands) {
            if (usedNext[c.next] || usedPrev[c.prev]) continue
            if (c.score < 0.55f) continue
            assigned[c.next] = c.prev
            usedNext[c.next] = true
            usedPrev[c.prev] = true
        }
        return assigned
    }

    /** Outline progress polyline: walk [progress] of the closed perimeter. */
    fun outlineProgressPoints(points: List<OcrPoint>, progress: Float): List<OcrPoint> {
        if (points.size < 2) return emptyList()
        val ring = points + points.first()
        val segLens = FloatArray(ring.size - 1)
        var total = 0f
        for (i in 0 until ring.size - 1) {
            val len = hypot(ring[i + 1].x - ring[i].x, ring[i + 1].y - ring[i].y)
            segLens[i] = len
            total += len
        }
        if (total < 1f) return listOf(points.first())
        var remaining = total * progress.coerceIn(0f, 1f)
        val out = ArrayList<OcrPoint>()
        out.add(ring[0])
        for (i in 0 until ring.size - 1) {
            if (remaining <= 0f) break
            val len = segLens[i]
            val a = ring[i]
            val b = ring[i + 1]
            if (remaining >= len) {
                out.add(b)
                remaining -= len
            } else {
                val t = remaining / len.coerceAtLeast(1e-3f)
                out.add(OcrPoint(a.x + (b.x - a.x) * t, a.y + (b.y - a.y) * t))
                remaining = 0f
            }
        }
        return out
    }
}
