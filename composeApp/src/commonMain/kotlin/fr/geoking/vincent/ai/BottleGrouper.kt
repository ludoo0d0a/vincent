package fr.geoking.vincent.ai

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Decision for the Add flow after grouping OCR lines on a still / gallery photo.
 *
 * - [SINGLE]: one bottle (or empty) -- keep today's single-bottle path, no extra step.
 * - [SUGGEST_MULTI]: likely several bottles but gaps are soft -- offer the split, do not force.
 * - [MULTI]: clear multi-bottle layout -- open the correction screen.
 */
enum class GroupingDecision {
    SINGLE,
    SUGGEST_MULTI,
    MULTI,
}

/**
 * One bottle cluster from OCR line geometry.
 *
 * [lineIndices] index into the source [OcrResult.lines].
 * [bounds] is the axis-aligned union of member boxes (no margin).
 * [confidence] is 0..1 for this cluster alone.
 */
data class BottleGroup(
    val id: String,
    val lineIndices: List<Int>,
    val bounds: OcrBox,
    val confidence: Float,
    val spanningLineIndices: List<Int> = emptyList(),
) {
    fun linesOf(ocr: OcrResult): List<OcrLine> =
        lineIndices.mapNotNull { ocr.lines.getOrNull(it) }
}

/**
 * Result of clustering OCR lines into bottle groups.
 * Does not assume a fixed bottle count; caps at [BottleGrouper.MAX_GROUPS].
 */
data class GroupingResult(
    val groups: List<BottleGroup>,
    val decision: GroupingDecision,
    val overallConfidence: Float,
    val capped: Boolean = false,
) {
    val groupCount: Int get() = groups.size
}

/**
 * Pure, testable grouping of OCR lines into one cluster per bottle on a group photo.
 *
 * Clusters by horizontal position with gaps relative to text size; supports two rows,
 * unequal line heights, slight tilt (AABB centres), and text that spans two bottles.
 */
object BottleGrouper {

    /** Soft upper bound -- beyond this the UI shows a clear cap message. */
    const val MAX_GROUPS = 12

    /** Gap between column centres, in multiples of median line height. */
    private const val COL_GAP_HEIGHT_FACTOR = 2.2f

    /** Absolute gap as a fraction of image width (when known). */
    private const val COL_GAP_WIDTH_FRACTION = 0.08f

    /** Vertical gap between rows, in multiples of median line height. */
    private const val ROW_GAP_HEIGHT_FACTOR = 3.5f

    /** A line wider than this × median column width is treated as spanning. */
    private const val SPAN_WIDTH_FACTOR = 1.65f

    fun group(ocr: OcrResult): GroupingResult =
        group(ocr.lines, ocr.imageWidth, ocr.imageHeight)

    fun group(
        lines: List<OcrLine>,
        imageWidth: Int = 0,
        imageHeight: Int = 0,
    ): GroupingResult {
        val indexed = lines.mapIndexedNotNull { i, line ->
            val box = line.box ?: return@mapIndexedNotNull null
            if (box.width <= 0f && box.height <= 0f) return@mapIndexedNotNull null
            if (line.text.isBlank()) return@mapIndexedNotNull null
            IndexedLine(i, line, box)
        }
        if (indexed.isEmpty()) {
            return GroupingResult(
                groups = emptyList(),
                decision = GroupingDecision.SINGLE,
                overallConfidence = 1f,
            )
        }
        if (indexed.size == 1) {
            val only = indexed.first()
            return GroupingResult(
                groups = listOf(
                    BottleGroup(
                        id = "g0",
                        lineIndices = listOf(only.index),
                        bounds = only.box,
                        confidence = only.line.confidence.coerceIn(0.4f, 1f),
                    ),
                ),
                decision = GroupingDecision.SINGLE,
                overallConfidence = 1f,
            )
        }

        val medianH = median(indexed.map { it.box.height }.filter { it > 0f }) ?: 20f
        val medianW = median(indexed.map { it.box.width }.filter { it > 0f }) ?: (medianH * 4f)

        val rows = splitRows(indexed, medianH, imageHeight)
        val rawClusters = mutableListOf<List<IndexedLine>>()
        val deferredSpans = mutableListOf<IndexedLine>()
        for (row in rows) {
            // Hold out unusually wide lines so they do not glue adjacent bottles together.
            val (normal, wide) = row.partition { line ->
                !isLikelySpanning(line.box.width, medianW, imageWidth)
            }
            deferredSpans += wide
            if (normal.isEmpty()) {
                // Degenerate: everything looked wide -- fall back to clustering all.
                rawClusters += splitColumns(row, medianH, imageWidth)
            } else {
                rawClusters += splitColumns(normal, medianH, imageWidth)
            }
        }

        // Merge tiny orphan clusters into the nearest neighbour when they look like noise.
        val cleaned = absorbNoiseClusters(rawClusters, medianH)

        val withSpans = assignSpanningLines(cleaned, medianW, imageWidth, deferredSpans)
        var groups = withSpans.mapIndexed { i, cluster ->
            toGroup(id = "g$i", members = cluster.members, spanning = cluster.spanning, medianH = medianH)
        }

        var capped = false
        if (groups.size > MAX_GROUPS) {
            capped = true
            groups = groups.take(MAX_GROUPS)
        }

        if (groups.isEmpty()) {
            return GroupingResult(emptyList(), GroupingDecision.SINGLE, 1f)
        }
        if (groups.size == 1) {
            return GroupingResult(
                groups = groups,
                decision = GroupingDecision.SINGLE,
                overallConfidence = groups.first().confidence,
                capped = capped,
            )
        }

        val overall = overallConfidence(groups, rows.size, medianH, imageWidth)
        val decision = when {
            overall >= 0.72f && groups.all { it.confidence >= 0.55f } -> GroupingDecision.MULTI
            overall >= 0.45f -> GroupingDecision.SUGGEST_MULTI
            // Soft evidence of a split -- still suggest rather than force single silently.
            groups.size >= 2 -> GroupingDecision.SUGGEST_MULTI
            else -> GroupingDecision.SINGLE
        }
        return GroupingResult(
            groups = groups,
            decision = decision,
            overallConfidence = overall,
            capped = capped,
        )
    }

    /**
     * Re-cluster only the lines inside [bounds] (e.g. after the user draws a new frame).
     * Indices refer to the full [lines] list.
     */
    fun linesInside(lines: List<OcrLine>, bounds: OcrBox, minOverlap: Float = 0.35f): List<Int> {
        return lines.mapIndexedNotNull { i, line ->
            val box = line.box ?: return@mapIndexedNotNull null
            if (overlapRatio(box, bounds) >= minOverlap || bounds.containsCenter(box)) i else null
        }
    }

    fun unionBounds(boxes: List<OcrBox>): OcrBox? {
        if (boxes.isEmpty()) return null
        return OcrBox(
            left = boxes.minOf { it.left },
            top = boxes.minOf { it.top },
            right = boxes.maxOf { it.right },
            bottom = boxes.maxOf { it.bottom },
        )
    }

    fun expandBounds(box: OcrBox, margin: Float, imageWidth: Int, imageHeight: Int): OcrBox {
        val m = margin.coerceAtLeast(0f)
        val maxR = if (imageWidth > 0) imageWidth.toFloat() else box.right + m
        val maxB = if (imageHeight > 0) imageHeight.toFloat() else box.bottom + m
        return OcrBox(
            left = (box.left - m).coerceAtLeast(0f),
            top = (box.top - m).coerceAtLeast(0f),
            right = (box.right + m).coerceAtMost(maxR),
            bottom = (box.bottom + m).coerceAtMost(maxB),
        )
    }

    // --- internals ---

    private data class IndexedLine(val index: Int, val line: OcrLine, val box: OcrBox)

    private data class SpanCluster(
        val members: List<IndexedLine>,
        val spanning: List<Int>,
    )

    private fun splitRows(
        lines: List<IndexedLine>,
        medianH: Float,
        imageHeight: Int,
    ): List<List<IndexedLine>> {
        if (lines.size < 4) return listOf(lines)
        val sorted = lines.sortedBy { it.box.centerY }
        val gapThreshold = max(
            medianH * ROW_GAP_HEIGHT_FACTOR,
            if (imageHeight > 0) imageHeight * 0.18f else 0f,
        )
        val bands = mutableListOf<MutableList<IndexedLine>>()
        var current = mutableListOf(sorted.first())
        for (i in 1 until sorted.size) {
            val prev = sorted[i - 1]
            val next = sorted[i]
            val gap = next.box.top - prev.box.bottom
            // Also consider centre gap when boxes slightly overlap in Y (tilt / tall titles).
            val centreGap = next.box.centerY - prev.box.centerY
            if (gap >= gapThreshold || centreGap >= gapThreshold * 1.15f) {
                bands += current
                current = mutableListOf(next)
            } else {
                current += next
            }
        }
        bands += current
        // A "two rows" layout needs at least two non-trivial bands.
        return if (bands.size >= 2 && bands.all { it.size >= 2 }) bands else listOf(lines)
    }

    private fun splitColumns(
        lines: List<IndexedLine>,
        medianH: Float,
        imageWidth: Int,
    ): List<List<IndexedLine>> {
        if (lines.size <= 1) return listOf(lines)
        val sorted = lines.sortedBy { it.box.centerX }
        val widthGap = if (imageWidth > 0) imageWidth * COL_GAP_WIDTH_FRACTION else 0f
        val gapThreshold = max(medianH * COL_GAP_HEIGHT_FACTOR, widthGap)

        val clusters = mutableListOf<MutableList<IndexedLine>>()
        var current = mutableListOf(sorted.first())
        for (i in 1 until sorted.size) {
            val prev = current.last()
            val next = sorted[i]
            val centreGap = next.box.centerX - prev.box.centerX
            val edgeGap = next.box.left - prev.box.right
            // New column when centres jump and boxes do not heavily overlap horizontally.
            val overlaps = horizontalOverlapRatio(prev.box, next.box) > 0.35f
            if (!overlaps && (centreGap >= gapThreshold || edgeGap >= gapThreshold * 0.85f)) {
                clusters += current
                current = mutableListOf(next)
            } else {
                current += next
            }
        }
        clusters += current
        return clusters
    }

    private fun absorbNoiseClusters(
        clusters: List<List<IndexedLine>>,
        medianH: Float,
    ): List<List<IndexedLine>> {
        if (clusters.size <= 1) return clusters
        val mutable = clusters.map { it.toMutableList() }.toMutableList()
        var i = 0
        while (i < mutable.size) {
            val c = mutable[i]
            val isNoise = c.size == 1 && c.first().box.height < medianH * 0.55f &&
                c.first().line.text.length <= 3
            if (isNoise && mutable.size > 1) {
                val alone = c.first()
                val target = mutable.indices
                    .filter { it != i }
                    .minByOrNull { abs(mutable[it].map { m -> m.box.centerX }.average() - alone.box.centerX) }
                if (target != null) {
                    mutable[target].add(alone)
                    mutable.removeAt(i)
                    continue
                }
            }
            i++
        }
        return mutable
    }

    private fun assignSpanningLines(
        clusters: List<List<IndexedLine>>,
        medianW: Float,
        imageWidth: Int,
        deferredSpans: List<IndexedLine> = emptyList(),
    ): List<SpanCluster> {
        if (clusters.isEmpty()) {
            if (deferredSpans.isEmpty()) return emptyList()
            return listOf(SpanCluster(deferredSpans, deferredSpans.map { it.index }))
        }
        if (clusters.size == 1 && deferredSpans.isEmpty()) {
            return listOf(SpanCluster(clusters.first(), emptyList()))
        }

        val colBounds = clusters.map { col ->
            unionBounds(col.map { it.box })!!
        }
        val medianColW = median(colBounds.map { it.width }) ?: medianW

        val members = clusters.map { it.toMutableList() }
        val spanning = List(clusters.size) { mutableListOf<Int>() }
        val claimed = mutableSetOf<Int>()

        fun attachSpan(line: IndexedLine) {
            if (line.index in claimed) return
            val overlaps = colBounds.mapIndexedNotNull { oi, b ->
                val r = horizontalOverlapRatio(line.box, b)
                if (r > 0.15f) oi to r else null
            }
            val best = when {
                overlaps.isNotEmpty() -> overlaps.maxBy { it.second }.first
                else -> colBounds.indices.minByOrNull { oi ->
                    abs(colBounds[oi].centerX - line.box.centerX)
                } ?: 0
            }
            members[best].add(line)
            spanning[best].add(line.index)
            claimed += line.index
        }

        // Hold-outs from the wide-line filter.
        for (line in deferredSpans) attachSpan(line)

        // Also flag any remaining intra-cluster lines that still look spanning.
        for ((ci, col) in clusters.withIndex()) {
            for (line in col) {
                if (line.index in claimed) continue
                val spanWide = isLikelySpanning(line.box.width, medianColW, imageWidth)
                val overlaps = colBounds.mapIndexedNotNull { oi, b ->
                    val r = horizontalOverlapRatio(line.box, b)
                    if (r > 0.2f) oi to r else null
                }
                if (spanWide && overlaps.size >= 2) {
                    members.forEach { it.removeAll { m -> m.index == line.index } }
                    attachSpan(line)
                } else {
                    claimed += line.index
                }
            }
        }

        return members.mapIndexed { i, m ->
            SpanCluster(m.sortedBy { it.box.centerY }, spanning[i].distinct())
        }.filter { it.members.isNotEmpty() }
    }

    private fun toGroup(
        id: String,
        members: List<IndexedLine>,
        spanning: List<Int>,
        medianH: Float,
    ): BottleGroup {
        val boxes = members.map { it.box }
        val bounds = unionBounds(boxes)!!
        val meanConf = members.map { it.line.confidence }.average().toFloat()
        val lineBonus = (members.size / 6f).coerceAtMost(0.2f)
        val heightConsistency = run {
            val heights = members.map { it.box.height }
            val med = median(heights) ?: medianH
            val varSum = heights.sumOf { abs(it - med).toDouble() }.toFloat() / heights.size
            (1f - (varSum / (med + 1f)).coerceAtMost(1f)) * 0.15f
        }
        val spanPenalty = if (spanning.isNotEmpty()) 0.18f else 0f
        val compactPenalty = run {
            val xs = members.map { it.box.centerX }
            val spread = (xs.maxOrNull()!! - xs.minOrNull()!!)
            if (spread > medianH * 6f) 0.1f else 0f
        }
        val conf = (0.45f + meanConf * 0.35f + lineBonus + heightConsistency - spanPenalty - compactPenalty)
            .coerceIn(0.15f, 0.98f)
        return BottleGroup(
            id = id,
            lineIndices = members.map { it.index }.distinct(),
            bounds = bounds,
            confidence = conf,
            spanningLineIndices = spanning,
        )
    }

    private fun overallConfidence(
        groups: List<BottleGroup>,
        rowCount: Int,
        medianH: Float,
        imageWidth: Int,
    ): Float {
        if (groups.size <= 1) return groups.firstOrNull()?.confidence ?: 1f
        val mean = groups.map { it.confidence }.average().toFloat()
        // Reward clear horizontal separation between adjacent groups.
        val ordered = groups.sortedBy { it.bounds.centerX }
        var gapScore = 0f
        var gapN = 0
        for (i in 1 until ordered.size) {
            val gap = ordered[i].bounds.left - ordered[i - 1].bounds.right
            val good = gap >= medianH * 0.8f ||
                (imageWidth > 0 && gap >= imageWidth * 0.03f)
            if (good) gapScore += 1f
            gapN++
        }
        val separation = if (gapN == 0) 0.5f else gapScore / gapN
        val rowBonus = if (rowCount >= 2) 0.05f else 0f
        return (mean * 0.55f + separation * 0.4f + rowBonus).coerceIn(0f, 1f)
    }

    private fun isLikelySpanning(width: Float, medianRefW: Float, imageWidth: Int): Boolean {
        if (width >= medianRefW * SPAN_WIDTH_FACTOR) return true
        // Absolute image fraction only when also clearly wider than typical label text.
        if (imageWidth > 0 && width >= imageWidth * 0.35f && width >= medianRefW * 1.25f) return true
        return false
    }

    private fun horizontalOverlapRatio(a: OcrBox, b: OcrBox): Float {
        val overlap = min(a.right, b.right) - max(a.left, b.left)
        if (overlap <= 0f) return 0f
        val denom = min(a.width, b.width).coerceAtLeast(1f)
        return (overlap / denom).coerceIn(0f, 1f)
    }

    private fun overlapRatio(a: OcrBox, b: OcrBox): Float {
        val ox = min(a.right, b.right) - max(a.left, b.left)
        val oy = min(a.bottom, b.bottom) - max(a.top, b.top)
        if (ox <= 0f || oy <= 0f) return 0f
        val inter = ox * oy
        val areaA = a.width * a.height
        return if (areaA <= 0f) 0f else (inter / areaA).coerceIn(0f, 1f)
    }

    private fun OcrBox.containsCenter(other: OcrBox): Boolean =
        other.centerX in left..right && other.centerY in top..bottom

    private fun median(values: List<Float>): Float? {
        if (values.isEmpty()) return null
        val sorted = values.sorted()
        val mid = sorted.size / 2
        return if (sorted.size % 2 == 0) {
            (sorted[mid - 1] + sorted[mid]) / 2f
        } else {
            sorted[mid]
        }
    }
}
