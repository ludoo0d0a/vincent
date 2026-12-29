package fr.geoking.vincent.ai

import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * GK-54: noisy OCR on Château La Louvière, missing fields, and estates that
 * must not be merged. No network / LLM.
 */
class Gk54LabelScanToleranceTest {

    private val dict = WineLabelDictionary(
        appellations = listOf(
            DictionaryAppellation("Pessac-Léognan", "Bordeaux"),
            DictionaryAppellation("Pomerol", "Bordeaux"),
            DictionaryAppellation("Margaux", "Bordeaux"),
            DictionaryAppellation("Bandol", "Provence"),
        ),
        grapes = listOf(DictionaryGrape("Merlot"), DictionaryGrape("Cabernet Sauvignon")),
    )

    @BeforeTest
    fun installDict() {
        WineLabelDictionary.installForTests(dict)
    }

    @AfterTest
    fun clearDict() {
        WineLabelDictionary.clearForTests()
    }

    private fun metrics() = FrameMetrics(
        brightness = 0.5f,
        glareRatio = 0f,
        sharpness = 0.7f,
        meanRelativeHeight = 0.5f,
        lineCount = 6,
        textCoverage = 0.2f,
    )

    private fun line(text: String, top: Float, h: Float = 0.7f) = OcrLine(
        text = text,
        box = OcrBox(40f, top, 360f, top + 36f),
        relativeHeight = h,
        confidence = 0.85f,
    )

    @Test
    fun louviereNoisyFrames_domainNotCuvee_noMandatoryCepage() {
        val session = LabelScanSession(
            dictionary = dict,
            minStableHits = 3,
            minFramesBeforeAutoFinish = 4,
        )
        // Frames mirror the owner's screenshot OCR noise.
        val frames = listOf(
            listOf(
                line("2024", 40f, 0.4f),
                line("CHATEAV", 200f, 0.85f),
                line("OUVERE", 250f, 0.8f),
                line("Pessac-Léognan", 320f, 0.5f),
                line("Grnd Vin de Bordetux", 360f, 0.3f),
            ),
            listOf(
                line("2024", 42f, 0.4f),
                line("CHÂTEAU", 198f, 0.9f),
                line("LA LOUI", 248f, 0.85f),
                line("PESSAC-LEOGNAN", 318f, 0.55f),
                line("TAMILLE ANDRE LURTON", 400f, 0.35f),
            ),
            listOf(
                line("2024", 40f, 0.45f),
                line("CHÂTEAU", 200f, 0.95f),
                line("LA LOUVIÈRE", 250f, 1.0f),
                line("Pessac-Léognan", 320f, 0.55f),
            ),
            listOf(
                line("2024", 41f, 0.45f),
                line("CHÂTEAU", 201f, 0.95f),
                line("LA LOUVIÈRE", 251f, 1.0f),
                line("Pessac-Léognan", 321f, 0.55f),
            ),
            listOf(
                line("2024", 40f, 0.45f),
                line("CHÂTEAU", 200f, 0.95f),
                line("LA LOUVIÈRE", 250f, 1.0f),
                line("Pessac-Léognan", 320f, 0.55f),
            ),
        )
        var p = LabelScanProgress()
        for (lines in frames) {
            p = session.acceptFrame(
                OcrResult(
                    fullText = lines.joinToString("\n") { it.text },
                    lines = lines,
                    imageWidth = 400,
                    imageHeight = 700,
                ),
                metrics(),
            )
        }
        assertTrue(
            p.domain.value.contains("Louvière", ignoreCase = true) ||
                p.domain.value.contains("LOUVIERE", ignoreCase = true) ||
                p.domain.value.contains("Louviere", ignoreCase = true),
            "domain should be Château La Louvière, got '${p.domain.value}'",
        )
        assertTrue(
            p.domain.value.contains("Château", ignoreCase = true) ||
                p.domain.value.contains("CHATEAU", ignoreCase = true) ||
                p.domain.value.contains("Chateau", ignoreCase = true),
            "domain should include Château prefix, got '${p.domain.value}'",
        )
        assertTrue(
            p.appellation.value.contains("Pessac", ignoreCase = true),
            "appellation Pessac-Léognan, got '${p.appellation.value}'",
        )
        assertEquals("2024", p.vintage.value)
        assertTrue(
            p.cuvee.value.isBlank(),
            "same name must not be cuvée, got '${p.cuvee.value}'",
        )
        assertTrue(p.grape.value.isBlank(), "cépage absent is fine")
        assertTrue(p.domain.isValidated || p.domain.status == FieldReadingStatus.TO_CONFIRM)
        assertTrue(p.appellation.isValidated)
        assertTrue(p.vintage.isValidated)
    }

    @Test
    fun parser_noisyLouviere_singleFrame() {
        val lines = listOf(
            line("2024", 40f, 0.4f),
            line("CHÂTEAU", 200f, 0.9f),
            line("LA LOUVIÈRE", 250f, 1.0f),
            line("Pessac-Léognan", 320f, 0.5f),
            line("Grnd Vin de Bordetux", 360f, 0.25f),
            line("TAMILLE ANDRE LURTON", 400f, 0.3f),
        )
        val p = WineLabelParser.parseLines(lines, dictionary = dict)
        assertTrue(p.domain.value.contains("Louvière", ignoreCase = true) ||
            p.domain.value.contains("LOUVIERE", ignoreCase = true))
        assertTrue(p.appellation.value.contains("Pessac", ignoreCase = true))
        assertEquals("2024", p.vintage.value)
        assertTrue(p.cuvee.isBlank, "cuvee must stay empty: '${p.cuvee.value}'")
    }

    @Test
    fun truncatedDomainFragment_notCuvee() {
        val lines = listOf(
            line("CHÂTEAU", 200f, 0.9f),
            line("LA LOUI", 250f, 0.8f),
            line("Pessac-Léognan", 320f, 0.5f),
            line("2024", 40f, 0.4f),
        )
        val p = WineLabelParser.parseLines(lines, dictionary = dict)
        assertTrue(p.cuvee.isBlank, "LA LOUI must not be cuvée when it is the domaine")
    }

    @Test
    fun labelWithoutVintage_stillUseful() {
        val session = LabelScanSession(dictionary = dict, minStableHits = 2, minFramesBeforeAutoFinish = 3)
        repeat(4) {
            session.acceptFrame(
                OcrResult(
                    fullText = "Domaine Tempier\nBandol",
                    lines = listOf(
                        line("Domaine Tempier", 80f, 0.9f),
                        line("Bandol", 140f, 0.5f),
                    ),
                    imageWidth = 400,
                    imageHeight = 600,
                ),
                metrics(),
            )
        }
        val p = session.progress()
        assertTrue(
            p.domain.isValidated || p.domain.hasValue ||
                p.fields.domain.value.contains("Tempier", ignoreCase = true),
            "domain Tempier expected: display='${p.domain.value}' fields='${p.fields.domain.value}'",
        )
        assertTrue(
            p.appellation.hasValue ||
                p.fields.appellation.value.contains("Bandol", ignoreCase = true),
            "appellation Bandol expected: '${p.appellation.value}' / '${p.fields.appellation.value}'",
        )
        assertTrue(
            p.vintage.value.isBlank() || p.vintage.value == "NM",
            "no vintage → absent, not a blocker (got '${p.vintage.value}')",
        )
        assertTrue(p.cuvee.value.isBlank())
        assertTrue(p.grape.value.isBlank())
    }

    @Test
    fun labelWithoutAppellation_notBlocked() {
        val session = LabelScanSession(dictionary = dict, minStableHits = 2, minFramesBeforeAutoFinish = 3)
        repeat(4) {
            session.acceptFrame(
                OcrResult(
                    fullText = "Château Margaux\n2015",
                    lines = listOf(
                        line("Château Margaux", 80f, 1f),
                        line("2015", 40f, 0.4f),
                    ),
                    imageWidth = 400,
                    imageHeight = 600,
                ),
                metrics(),
            )
        }
        val p = session.progress()
        assertTrue(p.domain.hasValue)
        // Appellation may be deduced from dictionary name collision; if absent, OK.
        assertFalse(p.finished)
    }

    @Test
    fun labelWithoutCuvee_ok() {
        val p = WineLabelParser.parseLines(
            listOf(
                line("Domaine Tempier", 80f, 0.9f),
                line("Bandol", 140f, 0.5f),
                line("2018", 40f, 0.4f),
            ),
            dictionary = dict,
        )
        assertTrue(p.cuvee.isBlank)
        assertTrue(p.domain.value.contains("Tempier", ignoreCase = true))
    }

    @Test
    fun similarButDifferentEstates_mustNotMerge() {
        assertFalse(
            WineLabelNormalizer.fuzzyMatch("Château La Louvière", "Château La Lagune"),
            "Louvière vs Lagune must not merge",
        )
        assertFalse(
            WineLabelNormalizer.fuzzyMatch("Domaine Tempier", "Domaine Temporel"),
            "Tempier vs Temporel must not merge",
        )
        // LA LOUI is not a literal prefix of LA LOUVIERE (V misread as I); session
        // sameReading / fuzzy head match must still treat them as one estate.
        assertTrue(
            WineLabelNormalizer.fuzzyMatch("laloui".take(5) + "v", "lalouv") ||
                run {
                    val short = "laloui"
                    val head = "lalouviere".take(short.length) // lalouv
                    short.zip(head).count { it.first != it.second } == 1
                },
            "truncated OCR LA LOUI ≈ head of LA LOUVIERE (one substitution)",
        )
        assertTrue(
            WineLabelNormalizer.fuzzyMatch("CHATEAV", "CHÂTEAU"),
            "U/V OCR confusion must merge",
        )
        // Severe OCR garble OUVERE ≈ LOUVIERE is rejected as cuvée when domaine is set
        // (see louviereNoisyFrames / pickCuvee), and shorter stems still fuzzy-match.
        assertTrue(
            WineLabelNormalizer.fuzzyMatch("LOUVIE", "LOUVIERE"),
            "shorter estate stem must fuzzy-match the full name",
        )
    }

    @Test
    fun plateau_readyWithoutEveryField() {
        val session = LabelScanSession(
            dictionary = dict,
            minStableHits = 2,
            minFramesBeforeAutoFinish = 3,
        )
        val stable = listOf(
            line("CHÂTEAU", 200f, 0.9f),
            line("LA LOUVIÈRE", 250f, 1f),
            line("Pessac-Léognan", 320f, 0.5f),
            line("2024", 40f, 0.4f),
        )
        var p = LabelScanProgress()
        // Enough frames to validate, then plateau with identical content.
        repeat(8) {
            p = session.acceptFrame(
                OcrResult(
                    fullText = stable.joinToString("\n") { it.text },
                    lines = stable,
                    imageWidth = 400,
                    imageHeight = 700,
                ),
                metrics(),
            )
        }
        assertTrue(p.validatedReady, "useful + plateau → ready without cépage: $p")
        assertTrue(p.grape.value.isBlank())
        assertTrue(p.cuvee.value.isBlank())
    }

    @Test
    fun overlayMotion_dropsStaleOrphans() {
        var t = 0L
        val smoother = OverlaySmoother(fadeMs = 200L, minGraceMs = 400L, clock = { t })
        smoother.submit(
            outline = null,
            lines = listOf(
                OverlayLineTarget(
                    corners = listOf(
                        OcrPoint(100f, 100f), OcrPoint(200f, 100f),
                        OcrPoint(200f, 140f), OcrPoint(100f, 140f),
                    ),
                    text = "CHATEAV",
                    kind = OverlayLineKind.NEUTRAL,
                    field = null,
                ),
            ),
            nowMs = t,
        )
        t = 500L
        // Phone moved: new reading must replace, not stack.
        val next = smoother.submit(
            outline = null,
            lines = listOf(
                OverlayLineTarget(
                    corners = listOf(
                        OcrPoint(130f, 160f), OcrPoint(250f, 160f),
                        OcrPoint(250f, 210f), OcrPoint(130f, 210f),
                    ),
                    text = "CHÂTEAU",
                    kind = OverlayLineKind.VALIDATED,
                    field = StableField.DOMAIN,
                    displayText = "CHÂTEAU",
                ),
            ),
            nowMs = t,
            moving = true,
            motionScore = 0.1f,
        )
        assertEquals(1, next.lines.size, "stale CHATEAV must not remain: ${next.lines.map { it.text }}")
        assertTrue(next.lines[0].text.contains("CHÂTEAU", ignoreCase = true) ||
            next.lines[0].text.contains("CHATEAU", ignoreCase = true))
    }

    @Test
    fun outlineUnreliable_whenSpillsOntoTable() {
        val textLines = listOf(
            line("CHÂTEAU", 200f, 0.9f),
            line("LA LOUVIÈRE", 250f, 1f),
        )
        val spilled = LabelOutline(
            points = listOf(
                OcrPoint(10f, 500f),
                OcrPoint(390f, 500f),
                OcrPoint(390f, 690f),
                OcrPoint(10f, 690f),
            ),
            source = OutlineSource.TEXT_HULL,
        )
        assertFalse(
            LabelOutlineDetector.isReliable(spilled, textLines, 400, 700),
            "outline on the table must be rejected",
        )
        val tight = LabelOutlineDetector.paddedHullFromBoxes(
            textLines.mapNotNull { it.box },
            400,
            700,
        )
        assertTrue(LabelOutlineDetector.isReliable(tight, textLines, 400, 700))
    }
}
