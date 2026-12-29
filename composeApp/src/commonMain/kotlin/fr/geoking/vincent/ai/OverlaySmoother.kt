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
    val displayText: String = "",
    /** Last time this individual line was refreshed by a detection. */
    val lastSeenMs: Long = -1L,
) {
    val visible: Boolean get() = alpha > 0.02f && corners.size >= 2
}

data class OverlayLineTarget(
    val corners: List<OcrPoint>,
    val text: String,
    val kind: OverlayLineKind,
    val field: StableField?,
    /** Cleaned field value when linked and reliable; else [text]. Drawn on the zone. */
    val displayText: String = text,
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
     *
     * When [moving] is true, previous unmatched lines are dropped immediately —
     * an outdated box must never sit on a moved camera image. Near-identical
     * readings (edit distance / OCR confusions) replace each other via
     * [OverlayGeometry.matchLines] instead of piling up.
     */
    fun submit(
        outline: LabelOutline?,
        lines: List<OverlayLineTarget>,
        nowMs: Long = clock(),
        moving: Boolean = false,
        motionScore: Float = 0f,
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

        if (moving) {
            // Snap to the new frame; do not lerp from stale closer-frame boxes.
            displayedOutline = emptyList()
            targetOutline = emptyList()
            outlineAlpha = 0f
            displayedLines = mutableListOf()
            targetLines = emptyList()
            lastOutlineMs = -1L
            lastLinesMs = -1L
        }

        if (outline != null && !outline.isEmpty) {
            val aligned = OverlayGeometry.alignRing(
                outline.points,
                reference = if (displayedOutline.size == OverlayGeometry.CANONICAL_RING_COUNT) {
                    displayedOutline
                } else {
                    emptyList()
                },
            )
            // Reject hull jumps from a sudden background cluster (large centroid leap).
            // Small label motion between detections must still be accepted.
            val accept = moving || displayedOutline.size < 3 ||
                OverlayGeometry.centroidDistance(displayedOutline, aligned) <
                OverlayGeometry.aabb(displayedOutline).let { max(it.width, it.height) * 1.25f + 120f }
            if (accept) {
                targetOutline = aligned
                if (displayedOutline.isEmpty() || moving) displayedOutline = aligned
                outlineAlpha = 1f
                outlineSource = outline.source
                outlineCutOff = outline.cutOff
                lastOutlineMs = nowMs
            }
        }

        if (lines.isNotEmpty()) {
            val match = OverlayGeometry.matchLines(
                displayedLines,
                lines.map { it.corners },
                lines.map { it.text },
            )
            val usedPrev = BooleanArray(displayedLines.size)
            val nextDisplayed = ArrayList<SmoothedLine>(lines.size + displayedLines.size)
            val nextTargets = ArrayList<OverlayLineTarget>(lines.size + displayedLines.size)
            for (i in lines.indices) {
                val t = lines[i]
                if (t.corners.size < 2) continue
                val prevIdx = match[i]
                val prev = if (prevIdx >= 0) {
                    usedPrev[prevIdx] = true
                    displayedLines.getOrNull(prevIdx)
                } else {
                    null
                }
                // Prefer the longer coherent OCR reading when replacing a near-match.
                val displayText = when {
                    prev != null &&
                        OcrFrameMerger.linesCompatible(
                            WineLabelNormalizer.fold(prev.text),
                            WineLabelNormalizer.fold(t.text),
                        ) &&
                        prev.displayText.length > t.displayText.length + 1 -> {
                        prev.displayText
                    }
                    else -> t.displayText.ifBlank { t.text }
                }
                val start = if (moving) {
                    t.corners
                } else {
                    prev?.corners?.takeIf { it.size >= 2 } ?: t.corners
                }
                nextDisplayed += SmoothedLine(
                    corners = start,
                    kind = t.kind,
                    field = t.field,
                    alpha = 1f,
                    text = if (
                        prev != null &&
                        displayText == prev.displayText &&
                        prev.text.length > t.text.length
                    ) {
                        prev.text
                    } else {
                        t.text
                    },
                    displayText = displayText,
                    lastSeenMs = nowMs,
                )
                nextTargets += t.copy(displayText = displayText)
            }
            // Keep unmatched previous lines only while the phone is still —
            // otherwise they pile up as CHATEAV / OUVERE next to fresh readings.
            if (!moving) {
                for (pi in displayedLines.indices) {
                    if (usedPrev[pi]) continue
                    val orphan = displayedLines[pi]
                    if (!orphan.visible) continue
                    // Drop orphans that are near-identical to a fresh line (same field
                    // of view, truncated / confused OCR) — they must replace, not stack.
                    val orphanFold = WineLabelNormalizer.fold(orphan.text)
                    val replaced = lines.any { t ->
                        OcrFrameMerger.linesCompatible(orphanFold, WineLabelNormalizer.fold(t.text))
                    }
                    if (replaced) continue
                    nextDisplayed += orphan
                    nextTargets += OverlayLineTarget(
                        corners = orphan.corners,
                        text = orphan.text,
                        kind = orphan.kind,
                        field = orphan.field,
                        displayText = orphan.displayText.ifBlank { orphan.text },
                    )
                }
            }
            displayedLines = nextDisplayed
            targetLines = nextTargets
            lastLinesMs = nowMs
        }

        return animate(nowMs)
    }

    /** Clear displayed geometry when the phone moved and no fresh detection arrived. */
    fun invalidateForMotion(nowMs: Long = clock()): SmoothedOverlay {
        displayedOutline = emptyList()
        targetOutline = emptyList()
        outlineAlpha = 0f
        outlineSource = OutlineSource.NONE
        outlineCutOff = false
        lastOutlineMs = -1L
        displayedLines = mutableListOf()
        targetLines = emptyList()
        lastLinesMs = -1L
        lastAnimateMs = nowMs
        return snapshot()
    }

    /** Ease displayed geometry toward targets and apply grace/fade. */
    fun animate(nowMs: Long = clock()): SmoothedOverlay {
        val dt = if (lastAnimateMs < 0L) 16L else (nowMs - lastAnimateMs).coerceAtLeast(0L)
        // Skip work when already settled and within grace (no fade / no motion).
        if (dt > 0L && lastAnimateMs >= 0L && isSettled(nowMs)) {
            lastAnimateMs = nowMs
            return snapshot()
        }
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

        if (targetLines.isNotEmpty() && displayedLines.size == targetLines.size) {
            displayedLines = displayedLines.mapIndexed { i, line ->
                val target = targetLines[i]
                // Orphans (lastSeen in the past) hold geometry while fading.
                val moving = line.lastSeenMs < 0L || nowMs - line.lastSeenMs <= graceMs()
                line.copy(
                    corners = if (moving) {
                        lerpCorners(line.corners, target.corners, step)
                    } else {
                        line.corners
                    },
                    kind = if (moving) target.kind else line.kind,
                    field = if (moving) target.field else line.field,
                    text = if (moving) target.text else line.text,
                    displayText = if (moving) {
                        target.displayText.ifBlank { target.text }
                    } else {
                        line.displayText.ifBlank { line.text }
                    },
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
        // Per-line fade: each zone keeps its own lifetime so a missing OCR line
        // does not blink every other line off.
        if (displayedLines.isNotEmpty()) {
            val kept = ArrayList<SmoothedLine>(displayedLines.size)
            val keptTargets = ArrayList<OverlayLineTarget>(displayedLines.size)
            for (i in displayedLines.indices) {
                val line = displayedLines[i]
                val seen = if (line.lastSeenMs >= 0L) line.lastSeenMs else lastLinesMs
                if (seen < 0L) continue
                val age = nowMs - seen
                val alpha = when {
                    holdVisible || age <= grace -> 1f
                    age >= grace + fadeMs -> 0f
                    else -> (1f - (age - grace).toFloat() / fadeMs.toFloat()).coerceIn(0f, 1f)
                }
                if (alpha <= 0.02f) continue
                kept += line.copy(alpha = min(line.alpha, alpha).let { if (age <= grace) 1f else it })
                val t = targetLines.getOrNull(i)
                if (t != null) keptTargets += t
            }
            displayedLines = kept
            targetLines = keptTargets
            if (kept.isEmpty()) lastLinesMs = -1L
        }
    }

    private fun isSettled(nowMs: Long): Boolean {
        val grace = graceMs()
        if (holdVisible) return true
        if (lastOutlineMs >= 0L && nowMs - lastOutlineMs > grace) return false
        if (displayedLines.any { line ->
                val seen = if (line.lastSeenMs >= 0L) line.lastSeenMs else lastLinesMs
                seen >= 0L && nowMs - seen > grace
            }
        ) {
            return false
        }
        if (targetOutline.size >= 3 && displayedOutline.size >= 3) {
            val d = OverlayGeometry.centroidDistance(displayedOutline, targetOutline)
            if (d > 1.5f) return false
        }
        if (targetLines.isNotEmpty() && displayedLines.size == targetLines.size) {
            for (i in displayedLines.indices) {
                val a = displayedLines[i].corners
                val b = targetLines[i].corners
                if (a.size != b.size) return false
                if (OverlayGeometry.centroidDistance(a, b) > 1.5f) return false
                if (displayedLines[i].displayText != targetLines[i].displayText) return false
                if (displayedLines[i].kind != targetLines[i].kind) return false
            }
        }
        return true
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
