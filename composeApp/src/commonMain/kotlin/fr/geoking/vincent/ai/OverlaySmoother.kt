package fr.geoking.vincent.ai

import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min

/**
 * Interpolates overlay geometry between detections and fades when lost.
 * Avoids flicker and stale outlines: after grace + fade without a hit, geometry clears.
 *
 * [submit] stores targets (analysis / Main). [animate] eases displayed geometry
 * toward those targets on every display frame (time-based).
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
    val text: String = "",
) {
    val visible: Boolean get() = alpha > 0.02f && corners.size >= 2
}

data class OverlayLineTarget(
    val corners: List<OcrPoint>,
    val text: String,
    val kind: OverlayLineKind,
    val field: StableField?,
)

data class SmoothedOverlay(
    val outline: SmoothedOutline = SmoothedOutline(),
    val lines: List<SmoothedLine> = emptyList(),
)

/**
 * Overlay animation confined to the caller (Main in production).
 * Grace stays longer than the measured detection cadence so alpha does not
 * pulse between OCR ticks.
 */
class OverlaySmoother(
    private val tauMs: Float = 90f,
    private val fadeMs: Long = FADE_MS,
    private val minGraceMs: Long = MIN_GRACE_MS,
    private val clock: () -> Long = { 0L },
) {
    companion object {
        const val FADE_MS = 280L
        const val MIN_GRACE_MS = 900L
        const val CADENCE_SMOOTH = 0.65f
    }

    private var displayedOutline: List<OcrPoint> = emptyList()
    private var targetOutline: List<OcrPoint> = emptyList()
    private var outlineAlpha: Float = 0f
    private var outlineSource: OutlineSource = OutlineSource.NONE
    private var outlineCutOff: Boolean = false
    private var lastOutlineMs: Long = -1L

    private var displayedLines: MutableList<SmoothedLine> = mutableListOf()
    private var targetLines: List<OverlayLineTarget> = emptyList()
    private var lastLinesMs: Long = -1L

    private var captureProgress: Float = 0f
    private var holdVisible: Boolean = false

    private var lastSubmitMs: Long = -1L
    private var cadenceMs: Float = -1f
    private var lastAnimateMs: Long = -1L

    fun snapshot(): SmoothedOverlay = SmoothedOverlay(
        outline = SmoothedOutline(
            points = displayedOutline,
            alpha = outlineAlpha,
            source = outlineSource,
            cutOff = outlineCutOff,
            captureProgress = captureProgress,
        ),
        lines = displayedLines.toList(),
    )

    fun graceMs(): Long {
        // Until two detections arrive, [minGraceMs] is the full-alpha window.
        // After that, stay above the measured cadence so the overlay does not pulse.
        if (cadenceMs <= 0f) return minGraceMs
        return max(minGraceMs, (cadenceMs * 1.45f + 80f).toLong())
    }

    /**
     * Store a new detection. [nowMs] must be the time the detection is delivered
     * (after OCR), not the timestamp captured before OCR started.
     */
    fun submit(
        outline: LabelOutline?,
        lines: List<OverlayLineTarget>,
        nowMs: Long = clock(),
    ): SmoothedOverlay {
        if (lastSubmitMs >= 0L) {
            val interval = (nowMs - lastSubmitMs).toFloat().coerceAtLeast(1f)
            cadenceMs = if (cadenceMs < 0f) {
                interval
            } else {
                cadenceMs * CADENCE_SMOOTH + interval * (1f - CADENCE_SMOOTH)
            }
        }
        lastSubmitMs = nowMs

        if (outline != null && !outline.isEmpty) {
            val aligned = OverlayGeometry.alignRing(
                outline.points,
                reference = if (displayedOutline.size == OverlayGeometry.CANONICAL_RING_COUNT) {
                    displayedOutline
                } else {
                    emptyList()
                },
            )
            targetOutline = aligned
            if (displayedOutline.isEmpty()) displayedOutline = aligned
            outlineAlpha = 1f
            outlineSource = outline.source
            outlineCutOff = outline.cutOff
            lastOutlineMs = nowMs
        }

        if (lines.isNotEmpty()) {
            val match = OverlayGeometry.matchLines(
                displayedLines,
                lines.map { it.corners },
                lines.map { it.text },
            )
            val nextDisplayed = ArrayList<SmoothedLine>(lines.size)
            for (i in lines.indices) {
                val t = lines[i]
                if (t.corners.size < 2) continue
                val prevIdx = match[i]
                val prev = if (prevIdx >= 0) displayedLines.getOrNull(prevIdx) else null
                val start = prev?.corners?.takeIf { it.size >= 2 } ?: t.corners
                nextDisplayed += SmoothedLine(
                    corners = start,
                    kind = t.kind,
                    field = t.field,
                    alpha = 1f,
                    text = t.text,
                )
            }
            displayedLines = nextDisplayed
            targetLines = lines
            lastLinesMs = nowMs
        }

        return animate(nowMs)
    }

    /** Ease displayed geometry toward targets and apply grace/fade. */
    fun animate(nowMs: Long = clock()): SmoothedOverlay {
        val dt = if (lastAnimateMs < 0L) 16L else (nowMs - lastAnimateMs).coerceAtLeast(0L)
        lastAnimateMs = nowMs
        val step = if (dt <= 0L) {
            0f
        } else {
            (1f - exp(-dt.toFloat() / tauMs.coerceAtLeast(1f))).coerceIn(0f, 1f)
        }

        if (targetOutline.size >= 3 && displayedOutline.size >= 3) {
            displayedOutline = OverlayGeometry.lerpAligned(displayedOutline, targetOutline, step)
        } else if (targetOutline.size >= 3 && displayedOutline.isEmpty()) {
            displayedOutline = targetOutline
        }

        // After submit(), displayedLines and targetLines share the same order.
        if (targetLines.isNotEmpty() && displayedLines.size == targetLines.size) {
            displayedLines = displayedLines.mapIndexed { i, line ->
                val target = targetLines[i]
                line.copy(
                    corners = lerpCorners(line.corners, target.corners, step),
                    kind = target.kind,
                    field = target.field,
                    text = target.text,
                )
            }.toMutableList()
        }

        applyFade(nowMs)
        return snapshot()
    }

    fun setCaptureProgress(progress: Float) {
        captureProgress = progress.coerceIn(0f, 1f)
    }

    /** During the hold-still phase keep the outline fully visible. */
    fun setHoldVisible(hold: Boolean) {
        holdVisible = hold
        if (hold) {
            outlineAlpha = 1f
            displayedLines = displayedLines.map { it.copy(alpha = 1f) }.toMutableList()
        }
    }

    fun reset() {
        displayedOutline = emptyList()
        targetOutline = emptyList()
        outlineAlpha = 0f
        outlineSource = OutlineSource.NONE
        outlineCutOff = false
        lastOutlineMs = -1L
        displayedLines = mutableListOf()
        targetLines = emptyList()
        lastLinesMs = -1L
        captureProgress = 0f
        holdVisible = false
        lastSubmitMs = -1L
        cadenceMs = -1f
        lastAnimateMs = -1L
    }

    private fun applyFade(nowMs: Long) {
        if (holdVisible) {
            outlineAlpha = if (displayedOutline.size >= 3) 1f else outlineAlpha
            displayedLines = displayedLines.map { it.copy(alpha = 1f) }.toMutableList()
            return
        }
        val grace = graceMs()
        if (lastOutlineMs >= 0L) {
            val age = nowMs - lastOutlineMs
            when {
                age <= grace -> outlineAlpha = 1f
                age >= grace + fadeMs -> {
                    displayedOutline = emptyList()
                    targetOutline = emptyList()
                    outlineAlpha = 0f
                    outlineSource = OutlineSource.NONE
                    outlineCutOff = false
                    lastOutlineMs = -1L
                }
                else -> {
                    val t = (age - grace).toFloat() / fadeMs.toFloat()
                    outlineAlpha = (1f - t).coerceIn(0f, 1f)
                }
            }
        }
        if (lastLinesMs >= 0L) {
            val age = nowMs - lastLinesMs
            when {
                age <= grace -> {
                    displayedLines = displayedLines.map { it.copy(alpha = 1f) }.toMutableList()
                }
                age >= grace + fadeMs -> {
                    displayedLines = mutableListOf()
                    targetLines = emptyList()
                    lastLinesMs = -1L
                }
                else -> {
                    val a = (1f - (age - grace).toFloat() / fadeMs.toFloat()).coerceIn(0f, 1f)
                    displayedLines = displayedLines.map { it.copy(alpha = min(it.alpha, a)) }.toMutableList()
                }
            }
        }
    }

    private fun lerpCorners(from: List<OcrPoint>, to: List<OcrPoint>, t: Float): List<OcrPoint> {
        if (to.isEmpty()) return from
        if (from.isEmpty()) return to
        val n = max(from.size, to.size).coerceAtLeast(4)
        val a = OverlayGeometry.resampleClosed(from, n)
        val b = OverlayGeometry.resampleClosed(
            OverlayGeometry.cyclicAlign(
                OverlayGeometry.resampleClosed(to, n),
                a,
            ),
            n,
        )
        val u = t.coerceIn(0f, 1f)
        return List(n) { i ->
            OcrPoint(
                x = a[i].x + (b[i].x - a[i].x) * u,
                y = a[i].y + (b[i].y - a[i].y) * u,
            )
        }
    }
}
