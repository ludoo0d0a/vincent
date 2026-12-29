package fr.geoking.vincent.ai

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Temporal sequences: missing lines, noise, and background text must not blink
 * zones, hints, or field colours every frame.
 */
class LiveScanFlickerTest {

    private fun square(cx: Float, cy: Float, half: Float = 16f) = listOf(
        OcrPoint(cx - half, cy - half),
        OcrPoint(cx + half, cy - half),
        OcrPoint(cx + half, cy + half),
        OcrPoint(cx - half, cy + half),
    )

    private fun target(text: String, cx: Float, cy: Float, kind: OverlayLineKind = OverlayLineKind.NEUTRAL) =
        OverlayLineTarget(
            corners = square(cx, cy),
            text = text,
            kind = kind,
            field = null,
            displayText = text,
        )

    @Test
    fun missingLine_doesNotBlinkOtherZones() {
        val s = OverlaySmoother(fadeMs = 200L, minGraceMs = 400L, clock = { 0L })
        s.submit(
            null,
            listOf(
                target("CHÂTEAU", 40f, 40f, OverlayLineKind.TO_CONFIRM),
                target("LA LOUVIÈRE", 40f, 90f, OverlayLineKind.TO_CONFIRM),
                target("PESSAC-LÉOGNAN", 40f, 140f, OverlayLineKind.VALIDATED),
            ),
            nowMs = 0L,
        )
        // Next OCR drops CHÂTEAU but keeps the other two.
        s.submit(
            null,
            listOf(
                target("LA LOUVIÈRE", 42f, 92f, OverlayLineKind.TO_CONFIRM),
                target("PESSAC-LÉOGNAN", 41f, 141f, OverlayLineKind.VALIDATED),
            ),
            nowMs = 450L,
        )
        val mid = s.animate(500L)
        val louvi = mid.lines.first { it.text.contains("LOUV") }
        val pessac = mid.lines.first { it.text.contains("PESSAC") }
        assertEquals(1f, louvi.alpha, "kept line must stay full alpha")
        assertEquals(1f, pessac.alpha)
        // Orphan CHÂTEAU still visible while fading, not instantly gone.
        val chateau = mid.lines.firstOrNull { it.text.contains("CHÂ") }
        assertTrue(chateau == null || chateau.alpha > 0.2f)
    }

    @Test
    fun hint_hysteresis_ignoresSingleFrameFlip() {
        var now = 0L
        val g = ScanGuidance(minHoldMs = 500L, clock = { now }, confirmFrames = 3)
        val base = FrameMetrics(
            brightness = 0.5f,
            glareRatio = 0f,
            sharpness = 0.6f,
            meanRelativeHeight = 0.4f,
            lineCount = 5,
            textCoverage = 0.15f,
        )
        assertEquals(ScanHint.NONE, g.update(base, now))
        now = 100L
        val far = base.copy(textCoverage = 0.02f, meanRelativeHeight = 0.2f)
        // First non-NONE hint applies immediately.
        assertEquals(ScanHint.TOO_FAR, g.update(far, now))
        // A one-frame flip back to NONE must not clear the held hint yet.
        now = 200L
        assertEquals(ScanHint.TOO_FAR, g.update(base, now))
        now = 250L
        assertEquals(ScanHint.TOO_FAR, g.update(base, now))
        // Hold not elapsed (minHoldMs=500 from t=100) → still TOO_FAR.
        now = 400L
        assertEquals(ScanHint.TOO_FAR, g.update(base, now))
        // After hold + confirmFrames consecutive NONE proposes → clear.
        now = 700L
        assertEquals(ScanHint.NONE, g.update(base, now))
    }

    @Test
    fun fieldDisplay_stickyAcrossNoisyFrames() {
        val dict = WineLabelDictionary(
            appellations = listOf(DictionaryAppellation("Pessac-Léognan", "Bordeaux")),
            grapes = emptyList(),
        )
        val session = LabelScanSession(dictionary = dict, minStableHits = 3, minFramesBeforeAutoFinish = 4)
        val good = OcrResult(
            fullText = "CHÂTEAU\nLA LOUVIÈRE\nPESSAC-LÉOGNAN\n2024",
            lines = listOf(
                OcrLine("CHÂTEAU", OcrBox(20f, 40f, 160f, 70f), 0.5f, 0.9f),
                OcrLine("LA LOUVIÈRE", OcrBox(20f, 90f, 280f, 150f), 1f, 0.9f),
                OcrLine("PESSAC-LÉOGNAN", OcrBox(20f, 170f, 260f, 200f), 0.4f, 0.9f),
                OcrLine("2024", OcrBox(20f, 10f, 80f, 35f), 0.3f, 0.9f),
            ),
            imageWidth = 400,
            imageHeight = 600,
        )
        val metrics = FrameMetrics(sharpness = 0.7f, glareRatio = 0f, textCoverage = 0.2f, lineCount = 4)
        repeat(4) { session.acceptFrame(good, metrics) }
        val before = session.progress().domain.value
        // Noisy frame with background fridge text + truncated estate.
        val noisy = OcrResult(
            fullText = "MILK\nLA LOUVI\n2024\nPESSAC-LÉOGNAN",
            lines = listOf(
                OcrLine("MILK 2%", OcrBox(500f, 40f, 600f, 70f), 0.2f, 0.5f),
                OcrLine("LA LOUVI", OcrBox(20f, 90f, 180f, 140f), 0.9f, 0.7f),
                OcrLine("2024", OcrBox(20f, 10f, 80f, 35f), 0.3f, 0.9f),
                OcrLine("PESSAC-LÉOGNAN", OcrBox(20f, 170f, 260f, 200f), 0.4f, 0.9f),
            ),
            imageWidth = 400,
            imageHeight = 600,
        )
        session.acceptFrame(noisy, metrics)
        val after = session.progress().domain.value
        assertTrue(
            WineLabelNormalizer.fold(after).contains("louviere") ||
                WineLabelNormalizer.fold(before).contains("louviere"),
            "domain must not flip to garbage: before=$before after=$after",
        )
        assertEquals(
            WineLabelNormalizer.fold(before),
            WineLabelNormalizer.fold(after),
            "sticky display must not blink on one noisy frame",
        )
    }

    @Test
    fun alternatingSubsetsAndFieldReadings_doNotBlinkDisplay() {
        val dict = WineLabelDictionary(
            appellations = listOf(DictionaryAppellation("Pessac-Léognan", "Bordeaux")),
            grapes = emptyList(),
        )
        val session = LabelScanSession(dictionary = dict, minStableHits = 3, minFramesBeforeAutoFinish = 4)
        val smoother = OverlaySmoother(fadeMs = 200L, minGraceMs = 500L, clock = { 0L })
        val guidance = ScanGuidance(minHoldMs = 400L, clock = { 0L }, confirmFrames = 3)
        val metrics = FrameMetrics(
            sharpness = 0.7f, glareRatio = 0f, textCoverage = 0.2f, lineCount = 4,
            brightness = 0.55f, meanRelativeHeight = 0.45f,
        )
        fun frame(vararg texts: Pair<String, OcrBox>) = OcrResult(
            fullText = texts.joinToString("\n") { it.first },
            lines = texts.map { (t, b) -> OcrLine(t, b, relativeHeight = b.height / 80f, confidence = 0.9f) },
            imageWidth = 400,
            imageHeight = 600,
        )
        val full = frame(
            "CHÂTEAU" to OcrBox(20f, 40f, 160f, 70f),
            "LA LOUVIÈRE" to OcrBox(20f, 90f, 280f, 150f),
            "PESSAC-LÉOGNAN" to OcrBox(20f, 170f, 260f, 200f),
            "2024" to OcrBox(20f, 10f, 80f, 35f),
        )
        val subset = frame(
            "LA LOUVIÈRE" to OcrBox(22f, 92f, 278f, 148f),
            "PESSAC-LÉOGNAN" to OcrBox(20f, 170f, 260f, 200f),
            "2024" to OcrBox(20f, 10f, 80f, 35f),
        )
        val noisy = frame(
            "CHÂTEAU X" to OcrBox(20f, 40f, 180f, 70f),
            "LA LOUVI" to OcrBox(20f, 90f, 200f, 140f),
            "PESSAC-LÉOGNAN" to OcrBox(20f, 170f, 260f, 200f),
            "2024" to OcrBox(20f, 10f, 80f, 35f),
            "MILK" to OcrBox(500f, 40f, 600f, 70f),
        )
        val domainPanel = mutableListOf<String>()
        val hints = mutableListOf<ScanHint>()
        val zoneTexts = mutableListOf<String>()
        var now = 0L
        repeat(15) { i ->
            val ocr = when (i % 3) {
                0 -> full
                1 -> subset
                else -> noisy
            }
            val p = session.acceptFrame(ocr, metrics, nowMs = now)
            val hint = guidance.update(metrics, now)
            hints += hint
            domainPanel += p.domain.value
            val readings = ScanOverlayLinker.readingsFromProgress(p)
            val styles = ScanOverlayLinker.link(ocr.lines, readings)
            val labels = ScanOverlayLinker.displayTexts(ocr.lines, styles, readings)
            val targets = ocr.lines.mapIndexed { idx, line ->
                OverlayLineTarget(
                    corners = listOf(
                        OcrPoint(line.box!!.left, line.box!!.top),
                        OcrPoint(line.box!!.right, line.box!!.top),
                        OcrPoint(line.box!!.right, line.box!!.bottom),
                        OcrPoint(line.box!!.left, line.box!!.bottom),
                    ),
                    text = line.text,
                    kind = styles[idx].kind,
                    field = styles[idx].field,
                    displayText = labels[idx],
                )
            }
            smoother.submit(null, targets, nowMs = now)
            val snap = smoother.animate(now + 20L)
            // One zone carries the cleaned field value; ignore sibling OCR text.
            snap.lines
                .filter { it.field == StableField.DOMAIN && it.visible }
                .maxByOrNull { it.displayText.length }
                ?.let { zoneTexts += it.displayText }
            now += 90L
        }
        val domainFlips = domainPanel.filter { it.isNotBlank() }.zipWithNext().count { (a, b) ->
            WineLabelNormalizer.fold(a) != WineLabelNormalizer.fold(b)
        }
        assertTrue(domainFlips <= 2, "top panel domain blink ($domainFlips): $domainPanel")
        val hintFlips = hints.zipWithNext().count { (a, b) -> a != b }
        assertTrue(hintFlips <= 2, "hint blink ($hintFlips): $hints")
        val zoneFlips = zoneTexts.filter { it.isNotBlank() }.zipWithNext().count { (a, b) ->
            WineLabelNormalizer.fold(a) != WineLabelNormalizer.fold(b)
        }
        assertTrue(zoneFlips <= 3, "zone text blink ($zoneFlips): $zoneTexts")
    }

    @Test
    fun dominantCluster_ignoresBackgroundFridgeText() {
        val label = listOf(
            OcrLine("CHÂTEAU", OcrBox(100f, 200f, 300f, 240f), 0.5f, 0.9f),
            OcrLine("LA LOUVIÈRE", OcrBox(80f, 260f, 340f, 330f), 1f, 0.9f),
            OcrLine("PESSAC-LÉOGNAN", OcrBox(100f, 360f, 320f, 400f), 0.4f, 0.9f),
        )
        val fridge = listOf(
            OcrLine("YAOURT", OcrBox(700f, 50f, 900f, 90f), 0.3f, 0.6f),
            OcrLine("02/2027", OcrBox(700f, 100f, 850f, 130f), 0.2f, 0.5f),
        )
        val cluster = LabelOutlineDetector.dominantLineCluster(
            label + fridge,
            imageWidth = 1000,
            imageHeight = 800,
        )
        assertTrue(cluster.all { WineLabelNormalizer.fold(it.text).let { f ->
            f.contains("chateau") || f.contains("louviere") || f.contains("pessac")
        } }, cluster.map { it.text }.toString())
        assertFalse(cluster.any { it.text.contains("YAOURT") })
        val outline = LabelOutlineDetector.detect(label + fridge, 1000, 800)
        assertFalse(outline.isEmpty)
        // Hull must not stretch to the fridge cluster on the right.
        assertTrue(outline.points.maxOf { it.x } < 500f, outline.points.toString())
    }

    private fun assertFalse(condition: Boolean, message: String = "") {
        kotlin.test.assertFalse(condition, message)
    }
}
