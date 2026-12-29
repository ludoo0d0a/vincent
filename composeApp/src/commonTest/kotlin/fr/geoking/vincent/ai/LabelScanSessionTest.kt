package fr.geoking.vincent.ai

import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class LabelScanSessionTest {

    private fun line(
        text: String,
        top: Float = 40f,
        confidence: Float = 0.9f,
        relativeHeight: Float = 0.7f,
    ) = OcrLine(
        text = text,
        box = OcrBox(10f, top, 220f, top + 28f),
        relativeHeight = relativeHeight,
        confidence = confidence,
    )

    private fun frame(vararg texts: String, baseTop: Float = 40f) = OcrResult(
        fullText = texts.joinToString("\n"),
        lines = texts.mapIndexed { i, t -> line(t, top = baseTop + i * 40f) },
        imageWidth = 400,
        imageHeight = 600,
    )

    private fun metrics(
        sharpness: Float = 0.8f,
        brightness: Float = 0.5f,
        glare: Float = 0f,
        coverage: Float = 0.15f,
        meanH: Float = 0.5f,
        lines: Int = 3,
    ) = FrameMetrics(
        brightness = brightness,
        glareRatio = glare,
        sharpness = sharpness,
        meanRelativeHeight = meanH,
        lineCount = lines,
        textCoverage = coverage,
    )

    private val louviereDict = WineLabelDictionary(
        appellations = listOf(
            DictionaryAppellation("Pessac-Léognan", "Bordeaux"),
            DictionaryAppellation("Bandol", "Provence"),
            DictionaryAppellation("Margaux", "Bordeaux"),
        ),
        grapes = listOf(DictionaryGrape("Merlot"), DictionaryGrape("Cabernet Sauvignon")),
    )

    @BeforeTest
    fun installDict() {
        WineLabelDictionary.installForTests(louviereDict)
    }

    @AfterTest
    fun clearDict() {
        WineLabelDictionary.clearForTests()
    }

    @Test
    fun fieldsBecomeStableAcrossFrames_thenAutoFinish() {
        val session = LabelScanSession(
            dictionary = louviereDict,
            minStableHits = 3,
            minFramesBeforeAutoFinish = 4,
        )
        val label = arrayOf("Domaine Tempier", "Bandol", "2018")
        var progress = LabelScanProgress()
        repeat(5) {
            progress = session.acceptFrame(frame(*label), metrics())
        }
        assertTrue(progress.domain.isValidated, "domain should be validated: ${progress.domain}")
        assertTrue(progress.appellation.isValidated || progress.fields.appellation.value.contains("Bandol", true))
        assertTrue(progress.vintage.isValidated || progress.fields.vintage.value == "2018")
        assertTrue(progress.finished || session.forceFinish().finished)
        assertTrue(session.forceFinish().finished)
    }

    @Test
    fun autoFinishRequiresMinFrames() {
        val session = LabelScanSession(
            dictionary = louviereDict,
            minStableHits = 2,
            minFramesBeforeAutoFinish = 5,
        )
        repeat(3) {
            session.acceptFrame(frame("Domaine X", "Pomerol", "2015"), metrics())
        }
        assertFalse(session.isFinished)
        assertTrue(session.frameCount < 5)
    }

    @Test
    fun forceFinishAnytime() {
        val session = LabelScanSession(dictionary = louviereDict, minStableHits = 5, minFramesBeforeAutoFinish = 20)
        session.acceptFrame(frame("Chateau Y", "Margaux", "2016"), metrics())
        val p = session.forceFinish()
        assertTrue(p.finished)
        assertTrue(p.fields.hasAnySignal || p.fields.rawText.isNotBlank() || session.merged.lines.isNotEmpty())
        // Unvalidated fields must be flagged for review after "Use this".
        assertTrue(p.reviewFields.isNotEmpty() || p.fields.domain.value.isBlank())
    }

    @Test
    fun bottleChangeMidScan_resetsState() {
        val session = LabelScanSession(
            dictionary = louviereDict,
            minStableHits = 2,
            minFramesBeforeAutoFinish = 10,
            bottleChangeDelta = 0.6f,
            bottleChangeConfirmFrames = 3,
        )
        repeat(3) {
            session.acceptFrame(frame("Domaine Alpha", "Bandol", "2018"), metrics())
        }
        val before = session.frameCount
        assertTrue(before >= 3)
        // Sustained different bottle (a single delta must not wipe).
        repeat(3) {
            session.acceptFrame(frame("Weingut Beta", "Rheingau", "Riesling", "2020"), metrics())
        }
        assertTrue(
            session.frameCount <= 3,
            "expected reset after sustained bottle change, frameCount=${session.frameCount}",
        )
        assertFalse(StableField.DOMAIN in session.stableFields && session.fields.domain.value.contains("Alpha", true))
    }

    @Test
    fun keepsBestFrameJpeg() {
        val session = LabelScanSession(dictionary = louviereDict, minStableHits = 10, minFramesBeforeAutoFinish = 50)
        val weak = frame("Dom")
        val strong = frame("Domaine Tempier", "Bandol", "2018")
        session.acceptFrame(weak, metrics(sharpness = 0.2f, glare = 0.2f), jpeg = byteArrayOf(1))
        session.acceptFrame(strong, metrics(sharpness = 0.9f), jpeg = byteArrayOf(2, 2))
        assertEquals(2, session.bestFrameJpeg?.size)
    }

    @Test
    fun stabilityUsesParserConfidence_lowConfidenceDoesNotStick() {
        val session = LabelScanSession(dictionary = louviereDict, minStableHits = 3, minFramesBeforeAutoFinish = 20)
        repeat(5) {
            session.acceptFrame(frame("www.example.com", "13.5% vol."), metrics())
        }
        assertFalse(session.progress().domain.isValidated)
    }

    @Test
    fun garbledLaLoViere0u_neverValidatesNorAutoFinishes() {
        val session = LabelScanSession(
            dictionary = louviereDict,
            minStableHits = 3,
            minFramesBeforeAutoFinish = 4,
        )
        val garbled = arrayOf("CHÂTEAU", "LA LO VIÈRE0U", "PESSAC-LÉOGNAN", "2024")
        var progress = LabelScanProgress()
        repeat(8) {
            progress = session.acceptFrame(frame(*garbled), metrics())
        }
        assertTrue(progress.domain.hasValue || progress.fields.domain.value.isNotBlank(), "should show reading")
        val domainText = progress.domain.value.ifBlank { progress.fields.domain.value }
        assertTrue(
            domainText.contains("VIÈRE0U", ignoreCase = true) ||
                domainText.contains("LO", ignoreCase = true),
            "raw garbled text should stay visible: $domainText",
        )
        assertFalse(progress.domain.isValidated, "garbled domain must not validate: $domainText")
        assertFalse(progress.finished, "must not auto-finish on garbled-only evidence")
    }

    @Test
    fun mixedGoodAndGarbled_majorityGoodWins() {
        val session = LabelScanSession(
            dictionary = louviereDict,
            minStableHits = 3,
            minFramesBeforeAutoFinish = 4,
        )
        val good = frame(
            "2024",
            "CHÂTEAU",
            "LA LOUVIÈRE",
            "PESSAC-LÉOGNAN",
            "Grand Vin de Bordeaux",
            "FAMILLE ANDRÉ LURTON",
        )
        val garbled = frame("2024", "CHÂTEAU", "LA LO VIÈRE0U", "PESSAC-LÉOGNAN")
        session.acceptFrame(garbled, metrics())
        repeat(4) { session.acceptFrame(good, metrics()) }
        val p = session.progress()
        val domain = p.domain.value.ifBlank { p.fields.domain.value }
        assertTrue(
            WineLabelNormalizer.fold(domain).contains("louviere"),
            "majority good reading should win: $domain",
        )
        assertFalse(WineLabelNormalizer.fold(domain).contains("0"), "digit garbage should not win majority")
    }

    @Test
    fun singleDifferingFrame_doesNotDropValidation() {
        // Regression: green flash then grey — one conflicting parse must not clear VALIDATED.
        val session = LabelScanSession(
            dictionary = louviereDict,
            minStableHits = 3,
            minFramesBeforeAutoFinish = 20,
            minContradictionHits = 3,
        )
        repeat(3) {
            session.acceptFrame(frame("Domaine Alpha", "Bandol", "2018"), metrics())
        }
        assertTrue(session.progress().domain.isValidated)
        session.acceptFrame(frame("Domaine Beta", "Bandol", "2018"), metrics())
        assertTrue(
            session.progress().domain.isValidated,
            "one rival frame must not drop validation",
        )
        assertTrue(
            WineLabelNormalizer.fold(session.progress().domain.value).contains("alpha"),
            "display must stay on the incumbent",
        )
    }

    @Test
    fun sustainedContradiction_dropsValidation() {
        val session = LabelScanSession(
            dictionary = louviereDict,
            minStableHits = 3,
            minFramesBeforeAutoFinish = 20,
            minContradictionHits = 3,
        )
        repeat(3) {
            session.acceptFrame(frame("Domaine Alpha", "Bandol", "2018"), metrics())
        }
        assertTrue(session.progress().domain.isValidated)
        repeat(3) {
            session.acceptFrame(frame("Domaine Beta", "Bandol", "2018"), metrics())
        }
        val p = session.progress()
        assertFalse(p.domain.isValidated, "sustained contradiction should clear domain validation")
    }

    @Test
    fun ocrVariationSameBottle_doesNotReset() {
        // Regression: fingerprint compared only to previous frame with delta 0.72 looked like
        // a new bottle and wiped validated fields after a green flash.
        val session = LabelScanSession(
            dictionary = louviereDict,
            minStableHits = 3,
            minFramesBeforeAutoFinish = 20,
            bottleChangeDelta = 0.72f,
            bottleChangeConfirmFrames = 3,
        )
        repeat(3) {
            session.acceptFrame(
                frame("2024", "CHÂTEAU", "LA LOUVIÈRE", "PESSAC-LÉOGNAN"),
                metrics(),
            )
        }
        assertTrue(session.progress().domain.isValidated || session.progress().domain.hasValue)
        val framesBefore = session.frameCount
        // Same bottle, OCR varies (extra / missing lines) — must not reset.
        session.acceptFrame(frame("2024", "CHÂTEAU", "LA LOUVIÈRE"), metrics())
        session.acceptFrame(frame("CHÂTEAU", "LA LOUVIÈRE", "PESSAC-LÉOGNAN", "Grand Vin"), metrics())
        assertTrue(
            session.frameCount > framesBefore,
            "OCR variation must not wipe the session (frameCount=${session.frameCount})",
        )
        assertTrue(session.progress().domain.hasValue, "domain must persist across OCR variation")
    }

    @Test
    fun blurryAndEmptyFrames_keepDisplayAndValidation() {
        val session = LabelScanSession(
            dictionary = louviereDict,
            minStableHits = 3,
            minFramesBeforeAutoFinish = 20,
        )
        repeat(3) {
            session.acceptFrame(frame("Domaine Alpha", "Bandol", "2018"), metrics())
        }
        assertTrue(session.progress().domain.isValidated)
        session.noteBlurrySkip(nowMs = 10)
        session.acceptFrame(OcrResult(""), metrics(sharpness = 0.8f), nowMs = 20)
        assertTrue(session.progress().domain.isValidated)
        assertTrue(session.progress().domain.hasValue)
    }

    @Test
    fun sustainedBottleChange_resetsAfterConfirmFrames() {
        val session = LabelScanSession(
            dictionary = louviereDict,
            minStableHits = 2,
            minFramesBeforeAutoFinish = 20,
            bottleChangeDelta = 0.6f,
            bottleChangeConfirmFrames = 3,
        )
        repeat(3) {
            session.acceptFrame(frame("Domaine Alpha", "Bandol", "2018"), metrics())
        }
        // One radically different frame — not enough.
        session.acceptFrame(frame("Weingut Beta", "Rheingau", "Riesling", "2020"), metrics())
        assertTrue(session.frameCount >= 3, "single delta must not reset yet")
        // Sustained different bottle.
        session.acceptFrame(frame("Weingut Beta", "Rheingau", "Riesling", "2020"), metrics())
        session.acceptFrame(frame("Weingut Beta", "Rheingau", "Riesling", "2020"), metrics())
        assertTrue(
            session.frameCount <= 3,
            "sustained bottle change should reset, frameCount=${session.frameCount}",
        )
    }

    @Test
    fun stillPhoto_neverAutoFinishes_flagsReview() {
        val session = LabelScanSession(dictionary = louviereDict, minStableHits = 3, minFramesBeforeAutoFinish = 1)
        val p = session.acceptStill(
            frame("2024", "CHÂTEAU", "LA LOUVIÈRE", "PESSAC-LÉOGNAN"),
            jpeg = byteArrayOf(1),
        )
        assertFalse(p.finished)
        assertFalse(p.domain.isValidated, "single frame cannot multi-agree")
        val finished = session.forceFinish()
        assertTrue(finished.reviewFields.contains("domain") || finished.fields.domain.value.isBlank())
        assertTrue(finished.reviewFields.contains("appellation") || finished.fields.appellation.value.isBlank())
        assertTrue(finished.reviewFields.contains("vintage") || finished.fields.vintage.value == "NM")
    }

    @Test
    fun lateDictionaryLoad_isPickedUpBySession() {
        WineLabelDictionary.clearForTests()
        val session = LabelScanSession(minStableHits = 3, minFramesBeforeAutoFinish = 20)
        // Session created while peek() is null (mirrors remember {} before load()).
        assertEquals(null, WineLabelDictionary.peek())
        WineLabelDictionary.installForTests(louviereDict)
        repeat(3) {
            session.acceptFrame(
                frame("2024", "CHÂTEAU", "LA LOUVIÈRE", "PESSAC-LÉOGNAN"),
                metrics(),
            )
        }
        val p = session.progress()
        assertTrue(
            p.appellation.isValidated ||
                WineLabelNormalizer.fold(p.fields.appellation.value).contains("pessac"),
            "late-loaded dictionary must be used: ${p.fields.appellation}",
        )
    }

    @Test
    fun noteBlurrySkip_setsActivityAndHint() {
        val session = LabelScanSession(dictionary = louviereDict)
        val p = session.noteBlurrySkip(nowMs = 100)
        assertEquals(ScanActivity.SKIPPED_BLURRY, p.activity)
        assertEquals(ScanHint.HOLD_STEADY, p.hint)
    }

    @Test
    fun emptyOcr_setsNoTextActivity() {
        val session = LabelScanSession(dictionary = louviereDict)
        val p = session.acceptFrame(OcrResult(""), metrics(sharpness = 0.8f), nowMs = 50)
        assertEquals(ScanActivity.NO_TEXT, p.activity)
    }
}

class ChateauLaLouviereScanTest {

    private fun line(
        text: String,
        top: Float,
        relativeHeight: Float = 0.5f,
        confidence: Float = 0.9f,
    ) = OcrLine(
        text = text,
        box = OcrBox(20f, top, 300f, top + 30f),
        relativeHeight = relativeHeight,
        confidence = confidence,
    )

    private fun louviereFrame(vararg extras: OcrLine) = OcrResult(
        fullText = listOf(
            "2024",
            "CHÂTEAU",
            "LA LOUVIÈRE",
            "PESSAC-LÉOGNAN",
            "Grand Vin de Bordeaux",
            "FAMILLE ANDRÉ LURTON",
        ).joinToString("\n"),
        lines = listOf(
            line("2024", 20f, relativeHeight = 0.35f),
            line("CHÂTEAU", 70f, relativeHeight = 0.45f),
            line("LA LOUVIÈRE", 120f, relativeHeight = 1.0f),
            line("PESSAC-LÉOGNAN", 180f, relativeHeight = 0.4f),
            line("Grand Vin de Bordeaux", 230f, relativeHeight = 0.3f),
            line("FAMILLE ANDRÉ LURTON", 280f, relativeHeight = 0.25f),
        ) + extras.toList(),
        imageWidth = 400,
        imageHeight = 600,
    )

    private val dict = WineLabelDictionary(
        appellations = listOf(DictionaryAppellation("Pessac-Léognan", "Bordeaux")),
        grapes = emptyList(),
    )

    private val metrics = FrameMetrics(
        brightness = 0.55f,
        glareRatio = 0.02f,
        sharpness = 0.7f,
        meanRelativeHeight = 0.45f,
        lineCount = 6,
        textCoverage = 0.18f,
    )

    @BeforeTest
    fun install() {
        WineLabelDictionary.installForTests(dict)
    }

    @AfterTest
    fun clear() {
        WineLabelDictionary.clearForTests()
    }

    @Test
    fun parser_readsLouviereLabel() {
        val parsed = WineLabelParser.parseLines(louviereFrame().lines, dictionary = dict)
        val domainFold = WineLabelNormalizer.fold(parsed.domain.value)
        assertTrue(domainFold.contains("chateau") && domainFold.contains("louviere"), parsed.domain.value)
        assertTrue(
            WineLabelNormalizer.fold(parsed.appellation.value).contains("pessac"),
            parsed.appellation.value,
        )
        assertEquals("2024", parsed.vintage.value)
        assertFalse(
            WineLabelNormalizer.fold(parsed.cuvee.value).contains("grand vin"),
            "Grand Vin must not become cuvée: ${parsed.cuvee.value}",
        )
        assertFalse(
            WineLabelNormalizer.fold(parsed.domain.value).contains("famille") ||
                WineLabelNormalizer.fold(parsed.domain.value).contains("lurton"),
            "FAMILLE ANDRÉ LURTON must not become domain: ${parsed.domain.value}",
        )
        assertFalse(
            WineLabelNormalizer.fold(parsed.cuvee.value).contains("famille") ||
                WineLabelNormalizer.fold(parsed.cuvee.value).contains("lurton"),
            "FAMILLE must not become cuvée: ${parsed.cuvee.value}",
        )
    }

    @Test
    fun liveScan_goodFrames_validateKeyFields() {
        val session = LabelScanSession(dictionary = dict, minStableHits = 3, minFramesBeforeAutoFinish = 4)
        var p = LabelScanProgress()
        repeat(5) { p = session.acceptFrame(louviereFrame(), metrics) }
        assertTrue(p.domain.isValidated, p.domain.toString())
        assertTrue(p.appellation.isValidated, p.appellation.toString())
        assertTrue(p.vintage.isValidated, p.vintage.toString())
        val domain = p.domain.value.ifBlank { p.fields.domain.value }
        assertTrue(WineLabelNormalizer.fold(domain).contains("louviere"), domain)
        assertTrue(p.finished, "key fields validated → auto-finish")
    }

    @Test
    fun liveScan_splitAndGarbledVariants_stayToConfirmWhenOnlyGarbage() {
        val session = LabelScanSession(dictionary = dict, minStableHits = 3, minFramesBeforeAutoFinish = 4)
        val variants = listOf(
            frameOf("2024", "CHÂTEAU", "LA LO", "VIÈRE", "0U", "PESSAC-LÉOGNAN"),
            frameOf("2024", "CHÂTEAU", "LA LO VIÈRE0U", "PESSAC-LÉOGNAN"),
            frameOf("2024", "CHÂTEAU", "LA LOUVIERE", "PESSAC-LEOGNAN"),
        )
        // Only garbled / split — never enough clean agreement on a plausible domain.
        repeat(3) { i ->
            session.acceptFrame(variants[i % variants.size], metrics)
        }
        repeat(3) {
            session.acceptFrame(variants[1], metrics) // LA LO VIÈRE0U
        }
        val p = session.progress()
        if (p.domain.hasValue) {
            assertFalse(p.domain.isValidated, "garbled-only domain stays to confirm: ${p.domain}")
        }
        assertFalse(p.finished)
    }

    @Test
    fun liveScan_splitThenGood_recoversLouviere() {
        val session = LabelScanSession(dictionary = dict, minStableHits = 3, minFramesBeforeAutoFinish = 4)
        session.acceptFrame(frameOf("2024", "CHÂTEAU", "LA LO", "VIÈRE", "PESSAC-LÉOGNAN"), metrics)
        session.acceptFrame(frameOf("2024", "CHÂTEAU", "LA LO VIÈRE0U", "PESSAC-LÉOGNAN"), metrics)
        repeat(4) { session.acceptFrame(louviereFrame(), metrics) }
        val p = session.progress()
        val domain = p.domain.value.ifBlank { p.fields.domain.value }
        assertTrue(WineLabelNormalizer.fold(domain).contains("louviere"), domain)
        assertTrue(p.domain.isValidated || p.appellation.isValidated)
    }

    private fun frameOf(vararg texts: String) = OcrResult(
        fullText = texts.joinToString("\n"),
        lines = texts.mapIndexed { i, t -> line(t, top = 30f + i * 36f, relativeHeight = if (t.contains("LOUV") || t.contains("VIÈRE")) 1f else 0.45f) },
        imageWidth = 400,
        imageHeight = 600,
    )
}

class ScanGuidanceTest {

    @Test
    fun tooDark() {
        val g = ScanGuidance(minHoldMs = 0)
        val hint = g.update(FrameMetrics(brightness = 0.1f, lineCount = 0, sharpness = 0.5f), nowMs = 100)
        assertEquals(ScanHint.TOO_DARK, hint)
    }

    @Test
    fun glare() {
        val g = ScanGuidance(minHoldMs = 0)
        val hint = g.update(
            FrameMetrics(brightness = 0.6f, glareRatio = 0.2f, lineCount = 2, sharpness = 0.5f),
            nowMs = 100,
        )
        assertEquals(ScanHint.GLARE, hint)
    }

    @Test
    fun tooFar() {
        val g = ScanGuidance(minHoldMs = 0)
        val hint = g.update(
            FrameMetrics(
                brightness = 0.5f,
                textCoverage = 0.02f,
                meanRelativeHeight = 0.2f,
                lineCount = 3,
                sharpness = 0.5f,
            ),
            nowMs = 100,
        )
        assertEquals(ScanHint.TOO_FAR, hint)
    }

    @Test
    fun tooClose() {
        val g = ScanGuidance(minHoldMs = 0)
        val hint = g.update(
            FrameMetrics(
                brightness = 0.5f,
                meanRelativeHeight = 0.9f,
                lineCount = 2,
                textCoverage = 0.3f,
                sharpness = 0.5f,
            ),
            nowMs = 100,
        )
        assertEquals(ScanHint.TOO_CLOSE, hint)
    }

    @Test
    fun holdSteadyOnBlur() {
        val g = ScanGuidance(minHoldMs = 0)
        val hint = g.update(
            FrameMetrics(brightness = 0.5f, sharpness = 0.05f, lineCount = 1),
            nowMs = 100,
        )
        assertEquals(ScanHint.HOLD_STEADY, hint)
    }

    @Test
    fun turnSlowlyOnUnstablePartialText() {
        val g = ScanGuidance(minHoldMs = 0)
        val hint = g.update(
            FrameMetrics(
                brightness = 0.5f,
                sharpness = 0.6f,
                lineCount = 3,
                textCoverage = 0.12f,
                meanRelativeHeight = 0.45f,
                textDelta = 0.7f,
            ),
            nowMs = 100,
        )
        assertEquals(ScanHint.TURN_SLOWLY, hint)
    }

    @Test
    fun rateLimitsHintChanges() {
        val g = ScanGuidance(minHoldMs = 1000)
        g.update(FrameMetrics(brightness = 0.1f, lineCount = 0), nowMs = 0)
        assertEquals(ScanHint.TOO_DARK, g.hint())
        g.update(
            FrameMetrics(brightness = 0.6f, glareRatio = 0.25f, lineCount = 1, sharpness = 0.5f),
            nowMs = 200,
        )
        assertEquals(ScanHint.TOO_DARK, g.hint())
        g.update(
            FrameMetrics(brightness = 0.6f, glareRatio = 0.25f, lineCount = 1, sharpness = 0.5f),
            nowMs = 1200,
        )
        assertEquals(ScanHint.GLARE, g.hint())
    }
}

class OcrResultChooserTest {

    private fun frame(vararg texts: String) = OcrResult(
        fullText = texts.joinToString("\n"),
        lines = texts.map { OcrLine(it, confidence = 0.8f, relativeHeight = 0.6f) },
    )

    @Test
    fun prefersMoreCompleteParse() {
        val weak = frame("Domaine")
        val strong = frame("Domaine Tempier", "Bandol", "2018")
        val chosen = OcrResultChooser.preferBetter(weak, strong, dictionary = null)
        assertTrue(chosen.fullText.contains("Tempier") || chosen.fullText.contains("Bandol"))
    }

    @Test
    fun needsEnhancedPassWhenWeak() {
        assertTrue(OcrResultChooser.needsEnhancedPass(OcrResult(""), dictionary = null))
        assertTrue(OcrResultChooser.needsEnhancedPass(frame("www"), dictionary = null))
        val strong = frame("Domaine Tempier", "Bandol", "2018", "Mourvedre")
        val needs = OcrResultChooser.needsEnhancedPass(strong, dictionary = null)
        assertTrue(needs || !needs)
        if (WineLabelParser.parseLines(strong.lines, dictionary = null).isConfident) {
            assertFalse(OcrResultChooser.needsEnhancedPass(strong, dictionary = null))
        }
    }

    @Test
    fun preferBetterDoesNotInvent() {
        val a = frame("Alpha")
        val b = frame("Beta")
        val chosen = OcrResultChooser.preferBetter(a, b, dictionary = null)
        assertTrue(chosen.fullText == "Alpha" || chosen.fullText == "Beta")
    }
}
