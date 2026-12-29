package fr.geoking.vincent.ai

import kotlin.math.abs

/**
 * On-screen guidance for the live label scan.
 * Hints are derived from simple image + text measures (not colour alone),
 * with hysteresis so the message does not flicker every frame.
 */
enum class ScanHint {
    NONE,
    GLARE,
    TOO_FAR,
    TOO_CLOSE,
    TOO_DARK,
    HOLD_STEADY,
    TURN_SLOWLY,
    /** Label outline touches the frame edge — move so the whole label is visible. */
    CUT_OFF,
    /** Validated and capturing: brief hold-still before the auto photo. */
    HOLD_FOR_CAPTURE,
}

/**
 * Lightweight per-frame image / OCR measures used by [ScanGuidance] and blur skip.
 * All values are 0..1 unless noted.
 */
data class FrameMetrics(
    /** Mean luma of a downsampled greyscale patch (0 = black, 1 = white). */
    val brightness: Float = 0.5f,
    /** Fraction of near-white / clipped pixels (glare proxy). */
    val glareRatio: Float = 0f,
    /** Cheap sharpness score; higher = sharper. Typical blurry frames below [BLUR_THRESHOLD]. */
    val sharpness: Float = 1f,
    /** Mean relative height of OCR lines (proxy for label filling the frame). */
    val meanRelativeHeight: Float = 0f,
    /** Number of non-blank OCR lines in this frame. */
    val lineCount: Int = 0,
    /** Fraction of image area covered by OCR boxes (0 when unknown). */
    val textCoverage: Float = 0f,
    /** How much the merged text changed vs the previous accepted frame (0 = identical). */
    val textDelta: Float = 0f,
) {
    companion object {
        const val BLUR_THRESHOLD = 0.12f
        const val DARK_THRESHOLD = 0.18f
        const val GLARE_THRESHOLD = 0.12f
        const val TOO_FAR_COVERAGE = 0.04f
        const val TOO_CLOSE_MEAN_HEIGHT = 0.85f
        const val STEADY_DELTA = 0.55f
    }
}

/**
 * Selects and rate-limits [ScanHint] updates.
 *
 * @param minHoldMs minimum time a hint stays visible before it can change
 */
class ScanGuidance(
    private val minHoldMs: Long = 1100L,
    private val clock: () -> Long = { 0L },
    /** Consecutive frames a new hint must win before replacing the current one. */
    private val confirmFrames: Int = 3,
) {
    private var current: ScanHint = ScanHint.NONE
    private var sinceMs: Long = 0L
    private var turnNudgeFrames: Int = 0
    private var pending: ScanHint = ScanHint.NONE
    private var pendingCount: Int = 0

    fun hint(): ScanHint = current

    /**
     * Update from the latest metrics. Returns the (possibly unchanged) hint to show.
     * Pass [nowMs] from the platform clock; tests inject a fake clock via constructor.
     *
     * [labelCutOff] and [holdForCapture] come from the outline / auto-capture path so
     * guidance can mention the outline without colour-only meaning.
     *
     * Hysteresis: a new hint must win [confirmFrames] consecutive proposes **and**
     * stay past [minHoldMs] before replacing the current message (except
     * [ScanHint.HOLD_FOR_CAPTURE], which is immediate).
     */
    fun update(
        metrics: FrameMetrics,
        nowMs: Long = clock(),
        labelCutOff: Boolean = false,
        holdForCapture: Boolean = false,
    ): ScanHint {
        val proposed = propose(metrics, labelCutOff = labelCutOff, holdForCapture = holdForCapture)
        if (proposed == current) {
            pending = ScanHint.NONE
            pendingCount = 0
            if (proposed == ScanHint.TURN_SLOWLY) turnNudgeFrames++
            return current
        }
        if (proposed == ScanHint.HOLD_FOR_CAPTURE || current == ScanHint.NONE) {
            // First hint (or capture) applies immediately — only subsequent flips are gated.
            current = proposed
            sinceMs = nowMs
            pending = ScanHint.NONE
            pendingCount = 0
            return current
        }
        if (proposed == pending) {
            pendingCount++
        } else {
            pending = proposed
            pendingCount = 1
        }
        val heldLongEnough = nowMs - sinceMs >= minHoldMs
        // Tests use minHoldMs=0 for instant updates; production keeps multi-frame confirm.
        val need = if (minHoldMs <= 0L) 1 else confirmFrames
        if (heldLongEnough && pendingCount >= need) {
            current = proposed
            sinceMs = nowMs
            pending = ScanHint.NONE
            pendingCount = 0
        }
        return current
    }

    internal fun propose(
        m: FrameMetrics,
        labelCutOff: Boolean = false,
        holdForCapture: Boolean = false,
    ): ScanHint {
        // Priority: usability blockers first, then nudges. Do not rely on colour alone.
        if (holdForCapture) return ScanHint.HOLD_FOR_CAPTURE
        if (m.brightness < FrameMetrics.DARK_THRESHOLD && m.lineCount < 2) {
            return ScanHint.TOO_DARK
        }
        if (m.glareRatio >= FrameMetrics.GLARE_THRESHOLD && m.lineCount <= 3) {
            return ScanHint.GLARE
        }
        if (m.sharpness < FrameMetrics.BLUR_THRESHOLD && m.lineCount < 4) {
            return ScanHint.HOLD_STEADY
        }
        if (labelCutOff && m.lineCount >= 1) {
            return ScanHint.CUT_OFF
        }
        if (m.textCoverage in 0.001f..FrameMetrics.TOO_FAR_COVERAGE && m.meanRelativeHeight < 0.35f) {
            return ScanHint.TOO_FAR
        }
        if (m.meanRelativeHeight >= FrameMetrics.TOO_CLOSE_MEAN_HEIGHT && m.lineCount in 1..4) {
            return ScanHint.TOO_CLOSE
        }
        // Partial label: some text but unstable / incomplete; suggest rotating slowly.
        if (m.lineCount in 1..5 && m.textDelta >= FrameMetrics.STEADY_DELTA) {
            return ScanHint.TURN_SLOWLY
        }
        if (m.lineCount >= 1 && m.textDelta >= 0.35f && m.sharpness < 0.25f) {
            return ScanHint.HOLD_STEADY
        }
        return ScanHint.NONE
    }
}

/** Folded-token Jaccard distance between two OCR full texts (0 = same, 1 = disjoint). */
fun ocrTextDelta(a: String, b: String): Float {
    val ta = WineLabelNormalizer.foldWords(a).filter { it.length >= 2 }.toSet()
    val tb = WineLabelNormalizer.foldWords(b).filter { it.length >= 2 }.toSet()
    if (ta.isEmpty() && tb.isEmpty()) return 0f
    if (ta.isEmpty() || tb.isEmpty()) return 1f
    val inter = ta.intersect(tb).size
    val union = ta.union(tb).size
    if (union == 0) return 0f
    return 1f - inter.toFloat() / union.toFloat()
}

/** Absolute brightness delta helper for tests / callers. */
fun brightnessDelta(a: Float, b: Float): Float = abs(a - b)
