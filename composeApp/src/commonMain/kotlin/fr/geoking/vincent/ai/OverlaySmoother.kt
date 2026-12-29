package fr.geoking.vincent.ai

import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.min

/**
 * Interpolates overlay geometry between detections and fades when lost.
 * Avoids flicker and stale outlines: after [FADE_MS] without a hit, geometry clears.
 */
data class SmoothedOutline(
    val points: List<OcrPoint> = emptyList(),
    val alpha: Float = 0f,
    val source: OutlineSource = OutlineSource.NONE,
    val cutOff: Boolean = false,
    val captureProgress: Float = 0f,
) {
    val visible: Boolean get() = alpha > 0.02f && points.size >= 3
}

data class SmoothedLine(
    val corners: List<OcrPoint> = emptyList(),
    val kind: OverlayLineKind = OverlayLineKind.NEUTRAL,
    val field: StableField? = null,
    val alpha: Float = 0f,
) {
    val visible: Boolean get() = alpha > 0.02f && corners.size >= 2
}

data class SmoothedOverlay(
    val outline: SmoothedOutline = SmoothedOutline(),
    val lines: List<SmoothedLine> = emptyList(),
)

/**
 * Exponential smoothing for label outline + text-line quads.
 * Call [update] from the analysis path with new detections; call [tick] so fade-out
 * continues without OCR. Designed to avoid per-draw allocation spikes: geometry is
 * replaced only on detection updates.
 */
class OverlaySmoother(
    private val lerpFactor: Float = 0.42f,
    private val fadeMs: Long = FADE_MS,
    private val clock: () -> Long = { 0L },
) {
    companion object {
        const val FADE_MS = 380L
        const val MAX_POINT_DELTA = 4
    }

    private var outlinePoints: List<OcrPoint> = emptyList()
    private var outlineAlpha: Float = 0f
    private var outlineSource: OutlineSource = OutlineSource.NONE
    private var outlineCutOff: Boolean = false
    private var lastOutlineMs: Long = -1L

    private var lines: MutableList<SmoothedLine> = mutableListOf()
    private var lastLinesMs: Long = -1L

    private var captureProgress: Float = 0f

    fun snapshot(): SmoothedOverlay = SmoothedOverlay(
        outline = SmoothedOutline(
            points = outlinePoints,
            alpha = outlineAlpha,
            source = outlineSource,
            cutOff = outlineCutOff,
            captureProgress = captureProgress,
        ),
        lines = lines.toList(),
    )

    /**
     * Feed a new detection. Empty outline / lines starts fading without a hard clear.
     */
    fun update(
        outline: LabelOutline?,
        lineCornersIn: List<List<OcrPoint>>,
        lineStyles: List<OverlayLineStyle>,
        nowMs: Long = clock(),
        captureProgress: Float = this.captureProgress,
    ): SmoothedOverlay {
        this.captureProgress = captureProgress.coerceIn(0f, 1f)
        if (outline != null && !outline.isEmpty) {
            outlinePoints = lerpPolygon(outlinePoints, outline.points)
            outlineAlpha = 1f
            outlineSource = outline.source
            outlineCutOff = outline.cutOff
            lastOutlineMs = nowMs
        }

        val n = min(lineCornersIn.size, lineStyles.size)
        if (n > 0) {
            val nextLines = ArrayList<SmoothedLine>(n)
            for (i in 0 until n) {
                val corners = lineCornersIn[i]
                if (corners.size < 2) continue
                val prev = lines.getOrNull(i)?.corners.orEmpty()
                val style = lineStyles[i]
                nextLines += SmoothedLine(
                    corners = lerpPolygon(prev, corners),
                    kind = style.kind,
                    field = style.field,
                    alpha = 1f,
                )
            }
            lines = nextLines
            lastLinesMs = nowMs
        }

        return tick(nowMs)
    }

    /** Advance fade without a new detection. */
    fun tick(nowMs: Long = clock()): SmoothedOverlay {
        if (lastOutlineMs >= 0L) {
            val age = nowMs - lastOutlineMs
            if (age >= fadeMs) {
                outlinePoints = emptyList()
                outlineAlpha = 0f
                outlineSource = OutlineSource.NONE
                outlineCutOff = false
                lastOutlineMs = -1L
            } else if (age > 0L) {
                outlineAlpha = (1f - age.toFloat() / fadeMs.toFloat()).coerceIn(0f, 1f)
            }
        }
        if (lastLinesMs >= 0L) {
            val age = nowMs - lastLinesMs
            if (age >= fadeMs) {
                lines = mutableListOf()
                lastLinesMs = -1L
            } else if (age > 0L && lines.isNotEmpty()) {
                val a = (1f - age.toFloat() / fadeMs.toFloat()).coerceIn(0f, 1f)
                lines = lines.map { it.copy(alpha = min(it.alpha, a)) }.toMutableList()
            }
        }
        return snapshot()
    }

    fun setCaptureProgress(progress: Float) {
        captureProgress = progress.coerceIn(0f, 1f)
    }

    fun reset() {
        outlinePoints = emptyList()
        outlineAlpha = 0f
        outlineSource = OutlineSource.NONE
        outlineCutOff = false
        lastOutlineMs = -1L
        lines = mutableListOf()
        lastLinesMs = -1L
        captureProgress = 0f
    }

    /**
     * Lerp two polygons. If vertex counts differ a lot, replace; otherwise resample
     * the shorter ring onto the longer one's count for a stable morph.
     */
    internal fun lerpPolygon(from: List<OcrPoint>, to: List<OcrPoint>): List<OcrPoint> {
        if (to.isEmpty()) return from
        if (from.isEmpty()) return to
        if (abs(from.size - to.size) > MAX_POINT_DELTA) return to
        val n = maxOf(from.size, to.size)
        val a = resampleClosed(from, n)
        val b = resampleClosed(to, n)
        val t = lerpFactor.coerceIn(0.05f, 1f)
        return List(n) { i ->
            OcrPoint(
                x = a[i].x + (b[i].x - a[i].x) * t,
                y = a[i].y + (b[i].y - a[i].y) * t,
            )
        }
    }

    /** Resample a closed ring to [count] vertices by arc-length. */
    internal fun resampleClosed(points: List<OcrPoint>, count: Int): List<OcrPoint> {
        if (points.isEmpty() || count <= 0) return emptyList()
        if (points.size == count) return points
        if (points.size == 1) return List(count) { points[0] }
        val ring = points + points.first()
        val segLens = FloatArray(ring.size - 1)
        var total = 0f
        for (i in 0 until ring.size - 1) {
            val dx = ring[i + 1].x - ring[i].x
            val dy = ring[i + 1].y - ring[i].y
            val len = hypot(dx, dy)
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
}
