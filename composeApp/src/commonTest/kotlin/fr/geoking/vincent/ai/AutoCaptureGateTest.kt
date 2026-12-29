package fr.geoking.vincent.ai

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AutoCaptureGateTest {

    private fun metrics(
        sharp: Float = 0.5f,
        glare: Float = 0.02f,
        delta: Float = 0.05f,
    ) = FrameMetrics(
        sharpness = sharp,
        glareRatio = glare,
        textDelta = delta,
        lineCount = 5,
        brightness = 0.5f,
    )

    @Test
    fun neverReadyWhenUnvalidated() {
        val d = AutoCaptureGate.evaluate(
            validatedReady = false,
            metrics = metrics(sharp = 0.9f),
            qualitySteadyMs = AutoCaptureGate.MIN_STEADY_MS,
        )
        assertEquals(AutoCaptureDecision.WAIT_VALIDATION, d)
    }

    @Test
    fun validatedButBlurry_blocked() {
        val d = AutoCaptureGate.evaluate(
            validatedReady = true,
            metrics = metrics(sharp = 0.1f),
            qualitySteadyMs = AutoCaptureGate.MIN_STEADY_MS,
        )
        assertEquals(AutoCaptureDecision.BLOCKED_BLUR, d)
    }

    @Test
    fun sharpButUnvalidated_waits() {
        val d = AutoCaptureGate.evaluate(
            validatedReady = false,
            metrics = metrics(sharp = 0.9f, glare = 0f, delta = 0f),
            qualitySteadyMs = AutoCaptureGate.MIN_STEADY_MS,
        )
        assertEquals(AutoCaptureDecision.WAIT_VALIDATION, d)
    }

    @Test
    fun steadyAndValidated_ready() {
        val d = AutoCaptureGate.evaluate(
            validatedReady = true,
            metrics = metrics(sharp = 0.5f, glare = 0.02f, delta = 0.05f),
            qualitySteadyMs = AutoCaptureGate.MIN_STEADY_MS,
        )
        assertEquals(AutoCaptureDecision.READY, d)
    }

    @Test
    fun glareAndMotion_block() {
        assertEquals(
            AutoCaptureDecision.BLOCKED_GLARE,
            AutoCaptureGate.evaluate(true, metrics(glare = 0.2f), AutoCaptureGate.MIN_STEADY_MS),
        )
        assertEquals(
            AutoCaptureDecision.BLOCKED_MOTION,
            AutoCaptureGate.evaluate(true, metrics(delta = 0.5f), AutoCaptureGate.MIN_STEADY_MS),
        )
        assertEquals(
            AutoCaptureDecision.BLOCKED_MOTION,
            AutoCaptureGate.evaluate(true, metrics(), qualitySteadyMs = 50L),
        )
    }

    @Test
    fun tracker_requiresSteadyHold() {
        var now = 0L
        val tracker = AutoCaptureGate.Tracker(clock = { now })
        assertEquals(
            AutoCaptureDecision.BLOCKED_MOTION,
            tracker.onFrame(true, metrics(), now),
        )
        now = AutoCaptureGate.MIN_STEADY_MS
        assertEquals(
            AutoCaptureDecision.READY,
            tracker.onFrame(true, metrics(), now),
        )
        // Validation drop resets.
        assertEquals(
            AutoCaptureDecision.WAIT_VALIDATION,
            tracker.onFrame(false, metrics(), now + 10),
        )
    }

    @Test
    fun session_validatedReady_thenCaptureCompletes() {
        // Synthetic dictionary so appellation validates.
        val dict = WineLabelDictionary(
            appellations = listOf(DictionaryAppellation("Bandol", "Provence")),
            grapes = emptyList(),
        )
        val session = LabelScanSession(dictionary = dict, minStableHits = 3, minFramesBeforeAutoFinish = 4)
        val frame = OcrResult(
            fullText = "Domaine Tempier\nBandol\n2018",
            lines = listOf(
                OcrLine("Domaine Tempier", OcrBox(10f, 10f, 200f, 40f), 1f, 0.9f),
                OcrLine("Bandol", OcrBox(10f, 50f, 120f, 70f), 0.5f, 0.9f),
                OcrLine("2018", OcrBox(10f, 80f, 80f, 100f), 0.4f, 0.9f),
            ),
            imageWidth = 400,
            imageHeight = 600,
        )
        val good = FrameMetrics(sharpness = 0.8f, glareRatio = 0f, textCoverage = 0.2f, lineCount = 3)
        var p = LabelScanProgress()
        repeat(5) { p = session.acceptFrame(frame, good) }
        assertTrue(p.validatedReady)
        assertFalse(p.finished)
        // Blurry metrics must not flip finished by themselves.
        val blurry = AutoCaptureGate.evaluate(p.validatedReady, metrics(sharp = 0.05f), AutoCaptureGate.MIN_STEADY_MS)
        assertEquals(AutoCaptureDecision.BLOCKED_BLUR, blurry)
        val ready = AutoCaptureGate.evaluate(p.validatedReady, metrics(sharp = 0.6f), AutoCaptureGate.MIN_STEADY_MS)
        assertEquals(AutoCaptureDecision.READY, ready)
        val done = session.markCaptureComplete(byteArrayOf(9))
        assertTrue(done.finished)
        assertEquals(1, session.bestFrameJpeg?.size)
    }
}
