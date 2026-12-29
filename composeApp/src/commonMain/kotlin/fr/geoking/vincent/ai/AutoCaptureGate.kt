package fr.geoking.vincent.ai

/**
 * Decides when the live scan may take the label photo by itself.
 *
 * Never auto-captures an unvalidated label. Quality uses the same FrameMetrics
 * signals as [ScanGuidance] (sharpness, glare, text stability) — no network, no LLM.
 */
enum class AutoCaptureDecision {
    /** Key fields not yet validated under GK-52 rules. */
    WAIT_VALIDATION,
    /** Validated but image still blurry. */
    BLOCKED_BLUR,
    /** Validated but glare too high. */
    BLOCKED_GLARE,
    /** Validated but text / phone still moving. */
    BLOCKED_MOTION,
    /** Validated and quality OK — safe to start the hold-still capture. */
    READY,
}

/**
 * Pure gate evaluated on the analysis thread (or in tests).
 *
 * [validatedReady] comes from [LabelScanSession] (estate + appellation/grape, etc.).
 * [steadyHoldMs] is how long quality has already been acceptable; the UI may require
 * a short additional hold before firing ImageCapture.
 */
object AutoCaptureGate {
    /** Minimum sharpness (laplacian-style 0..1) to capture. */
    const val MIN_SHARPNESS = 0.28f
    /** Maximum glare ratio tolerated at capture. */
    const val MAX_GLARE = 0.10f
    /** Maximum OCR text delta vs previous frame (0 = identical). */
    const val MAX_TEXT_DELTA = 0.28f
    /** How long quality must stay good before READY (ms). */
    const val MIN_STEADY_MS = 350L

    fun evaluate(
        validatedReady: Boolean,
        metrics: FrameMetrics,
        qualitySteadyMs: Long = MIN_STEADY_MS,
    ): AutoCaptureDecision {
        if (!validatedReady) return AutoCaptureDecision.WAIT_VALIDATION
        if (metrics.sharpness < MIN_SHARPNESS) return AutoCaptureDecision.BLOCKED_BLUR
        if (metrics.glareRatio >= MAX_GLARE) return AutoCaptureDecision.BLOCKED_GLARE
        if (metrics.textDelta >= MAX_TEXT_DELTA) return AutoCaptureDecision.BLOCKED_MOTION
        if (qualitySteadyMs < MIN_STEADY_MS) return AutoCaptureDecision.BLOCKED_MOTION
        return AutoCaptureDecision.READY
    }

    /**
     * Tracks consecutive good-quality time for [evaluate]'s [qualitySteadyMs].
     * Call [onFrame] every analysed frame; reset when validation drops.
     */
    class Tracker(
        private val clock: () -> Long = { 0L },
    ) {
        private var goodSinceMs: Long = -1L
        private var lastDecision: AutoCaptureDecision = AutoCaptureDecision.WAIT_VALIDATION

        fun lastDecision(): AutoCaptureDecision = lastDecision

        fun onFrame(validatedReady: Boolean, metrics: FrameMetrics, nowMs: Long = clock()): AutoCaptureDecision {
            if (!validatedReady) {
                goodSinceMs = -1L
                lastDecision = AutoCaptureDecision.WAIT_VALIDATION
                return lastDecision
            }
            val qualityOk = metrics.sharpness >= MIN_SHARPNESS &&
                metrics.glareRatio < MAX_GLARE &&
                metrics.textDelta < MAX_TEXT_DELTA
            if (!qualityOk) {
                goodSinceMs = -1L
                lastDecision = evaluate(true, metrics, qualitySteadyMs = 0L)
                return lastDecision
            }
            if (goodSinceMs < 0L) goodSinceMs = nowMs
            val steady = (nowMs - goodSinceMs).coerceAtLeast(0L)
            lastDecision = evaluate(true, metrics, qualitySteadyMs = steady)
            return lastDecision
        }

        fun reset() {
            goodSinceMs = -1L
            lastDecision = AutoCaptureDecision.WAIT_VALIDATION
        }
    }
}
