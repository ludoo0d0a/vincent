package fr.geoking.vincent.ai

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AutoCaptureGateTest {

    private fun metrics(
        sharp: Float = 0.5f,
        glare: Float = 0.02f,
    ) = FrameMetrics(
        sharpness = sharp,
        glareRatio = glare,
        lineCount = 5,
        brightness = 0.5f,
    )

    private val still = MotionMeasure(0.005f, geometric = true)
    private val moving = MotionMeasure(0.12f, geometric = true)

    @Test
    fun neverReadyWhenUnvalidated() {
        val d = AutoCaptureGate.evaluate(
            validatedReady = false,
            metrics = metrics(sharp = 0.9f),
            motion = still,
            qualitySteadyMs = AutoCaptureGate.MIN_STEADY_MS,
        )
        assertEquals(AutoCaptureDecision.WAIT_VALIDATION, d)
    }

    @Test
    fun validatedButBlurry_blocked() {
        val d = AutoCaptureGate.evaluate(
            validatedReady = true,
            metrics = metrics(sharp = 0.1f),
            motion = still,
            qualitySteadyMs = AutoCaptureGate.MIN_STEADY_MS,
        )
        assertEquals(AutoCaptureDecision.BLOCKED_BLUR, d)
    }

    @Test
    fun sharpButUnvalidated_waits() {
        val d = AutoCaptureGate.evaluate(
            validatedReady = false,
            metrics = metrics(sharp = 0.9f, glare = 0f),
            motion = still,
            qualitySteadyMs = AutoCaptureGate.MIN_STEADY_MS,
        )
        assertEquals(AutoCaptureDecision.WAIT_VALIDATION, d)
    }

    @Test
    fun steadyAndValidated_ready() {
        val d = AutoCaptureGate.evaluate(
            validatedReady = true,
            metrics = metrics(sharp = 0.5f, glare = 0.02f),
            motion = still,
            qualitySteadyMs = AutoCaptureGate.MIN_STEADY_MS,
        )
        assertEquals(AutoCaptureDecision.READY, d)
    }

    @Test
    fun glareAndMotion_block() {
        assertEquals(
            AutoCaptureDecision.BLOCKED_GLARE,
            AutoCaptureGate.evaluate(true, metrics(glare = 0.2f), still, AutoCaptureGate.MIN_STEADY_MS),
        )
        assertEquals(
            AutoCaptureDecision.BLOCKED_MOTION,
            AutoCaptureGate.evaluate(true, metrics(), moving, AutoCaptureGate.MIN_STEADY_MS),
        )
        assertEquals(
            AutoCaptureDecision.BLOCKED_MOTION,
            AutoCaptureGate.evaluate(true, metrics(), still, qualitySteadyMs = 50L),
        )
    }

    @Test
    fun tracker_requiresSteadyHold() {
        var now = 0L
        val tracker = AutoCaptureGate.Tracker(clock = { now })
        assertEquals(
            AutoCaptureDecision.BLOCKED_MOTION,
            tracker.onFrame(true, metrics(), still, now),
        )
        now = AutoCaptureGate.MIN_STEADY_MS
        assertEquals(
            AutoCaptureDecision.READY,
            tracker.onFrame(true, metrics(), still, now),
        )
        assertEquals(
            AutoCaptureDecision.WAIT_VALIDATION,
            tracker.onFrame(false, metrics(), still, now + 10),
        )
    }

    @Test
    fun validatedNoisyButSteady_afterLongAccumulation_reachesReady() {
        val dict = WineLabelDictionary(
            appellations = listOf(DictionaryAppellation("Bandol", "Provence")),
            grapes = emptyList(),
        )
        val session = LabelScanSession(dictionary = dict, minStableHits = 3, minFramesBeforeAutoFinish = 4)
        fun frame(domain: String) = OcrResult(
            fullText = "$domain\nBandol\n2018",
            lines = listOf(
                OcrLine(domain, OcrBox(10f, 10f, 200f, 40f), 1f, 0.9f),
                OcrLine("Bandol", OcrBox(10f, 50f, 120f, 70f), 0.5f, 0.9f),
                OcrLine("2018", OcrBox(10f, 80f, 80f, 100f), 0.4f, 0.9f),
            ),
            imageWidth = 400,
            imageHeight = 600,
        )
        val good = FrameMetrics(sharpness = 0.8f, glareRatio = 0f, textCoverage = 0.2f, lineCount = 3)
        // Long noisy accumulation (spelling jitter) while geometry stays put.
        val noisy = listOf("Domaine Tempier", "Domaine Templer", "Domaine Tempier", "Domaine Temp1er")
        var p = LabelScanProgress()
        repeat(8) { i -> p = session.acceptFrame(frame(noisy[i % noisy.size]), good) }
        repeat(5) { p = session.acceptFrame(frame("Domaine Tempier"), good) }
        assertTrue(p.validatedReady, "session should validate after clean frames: $p")
        assertFalse(p.finished)

        val outline = LabelOutline(
            listOf(OcrPoint(8f, 8f), OcrPoint(210f, 8f), OcrPoint(210f, 110f), OcrPoint(8f, 110f)),
            OutlineSource.TEXT_HULL,
        )
        var prev: CaptureMotionSample? = null
        var now = 0L
        val tracker = AutoCaptureGate.Tracker(clock = { now })
        var decision = AutoCaptureDecision.WAIT_VALIDATION
        repeat(4) { i ->
            val ocr = frame(if (i % 2 == 0) "Domaine Tempier" else "Domaine Templer")
            val sample = CaptureSteadiness.sample(outline, ocr.lines, ocr.fullText)
            val motion = CaptureSteadiness.measure(prev, sample, 400, 600)
            prev = sample
            now += 400L
            decision = tracker.onFrame(true, good, motion, now)
        }
        assertEquals(
            AutoCaptureDecision.READY,
            decision,
            "noisy but geometrically steady frames must reach READY",
        )
    }

    @Test
    fun movingPhone_doesNotReachReady() {
        var prev: CaptureMotionSample? = null
        var now = 0L
        val tracker = AutoCaptureGate.Tracker(clock = { now })
        val good = metrics(sharp = 0.8f)
        var decision = AutoCaptureDecision.WAIT_VALIDATION
        repeat(6) { i ->
            val dx = i * 40f
            val outline = LabelOutline(
                listOf(
                    OcrPoint(10f + dx, 10f),
                    OcrPoint(200f + dx, 10f),
                    OcrPoint(200f + dx, 100f),
                    OcrPoint(10f + dx, 100f),
                ),
                OutlineSource.TEXT_HULL,
            )
            val lines = listOf(
                OcrLine("Bandol", OcrBox(20f + dx, 40f, 80f + dx, 60f), 0.5f, 0.9f),
            )
            val sample = CaptureSteadiness.sample(outline, lines, "Bandol")
            val motion = CaptureSteadiness.measure(prev, sample, 400, 600)
            prev = sample
            now += 400L
            decision = tracker.onFrame(true, good, motion, now)
        }
        assertEquals(AutoCaptureDecision.BLOCKED_MOTION, decision)
    }

    @Test
    fun session_validatedReady_thenCaptureCompletes() {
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
        val blurry = AutoCaptureGate.evaluate(p.validatedReady, metrics(sharp = 0.05f), still, AutoCaptureGate.MIN_STEADY_MS)
        assertEquals(AutoCaptureDecision.BLOCKED_BLUR, blurry)
        val ready = AutoCaptureGate.evaluate(p.validatedReady, metrics(sharp = 0.6f), still, AutoCaptureGate.MIN_STEADY_MS)
        assertEquals(AutoCaptureDecision.READY, ready)
        val done = session.markCaptureComplete(byteArrayOf(9))
        assertTrue(done.finished)
        assertEquals(1, session.bestFrameJpeg?.size)
    }
}
