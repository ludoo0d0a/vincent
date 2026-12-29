package fr.geoking.vincent.ai

/**
 * Hold-still phase before ImageCapture. Analysis keeps running; if the phone
 * moves or quality drops, the hold cancels and live scan resumes.
 */
enum class CaptureHoldEvent {
    CONTINUE,
    CANCEL,
    FIRE,
}

class CaptureHoldController(
    private val holdMs: Long = HOLD_MS,
) {
    companion object {
        const val HOLD_MS = 480L
    }

    private var startedAtMs: Long = -1L
    private var active: Boolean = false

    val isActive: Boolean get() = active

    fun start(nowMs: Long) {
        startedAtMs = nowMs
        active = true
    }

    fun progress(nowMs: Long): Float {
        if (!active || startedAtMs < 0L) return 0f
        return ((nowMs - startedAtMs).toFloat() / holdMs.toFloat()).coerceIn(0f, 1f)
    }

    fun onCheck(steady: Boolean, nowMs: Long): CaptureHoldEvent {
        if (!active) return CaptureHoldEvent.CANCEL
        if (!steady) {
            active = false
            return CaptureHoldEvent.CANCEL
        }
        if (nowMs - startedAtMs >= holdMs) {
            active = false
            return CaptureHoldEvent.FIRE
        }
        return CaptureHoldEvent.CONTINUE
    }

    fun reset() {
        startedAtMs = -1L
        active = false
    }
}
