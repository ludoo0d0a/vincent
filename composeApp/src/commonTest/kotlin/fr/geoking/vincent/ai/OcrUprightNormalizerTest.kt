package fr.geoking.vincent.ai

import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Regression for the phone bug: ML Kit boxes arrived as tall vertical strips for
 * horizontal label text (quarter-turn relative to upright preview). Previous tests
 * built synthetic geometry that already matched the code's upright assumption, so
 * they could not catch this.
 */
class OcrUprightNormalizerTest {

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

    /**
     * Screenshot geometry: OCR boxes are tall thin strips (buffer / unrotated space)
     * while imageWidth×Height claim upright portrait. Horizontal strip order matches
     * the label's vertical line order. LA LOUVIÈRE is split. centerY values are
     * deliberately jittered the way a quarter-turn mis-map scrambles reading order
     * for [OcrFrameMerger] (sort by centerY then left).
     */
    private fun quarterTurnScreenshotGeometry(): OcrResult {
        fun strip(
            text: String,
            left: Float,
            width: Float,
            top: Float,
            bottom: Float,
        ) = OcrLine(
            text = text,
            box = OcrBox(left, top, left + width, bottom),
            // Wrong axis: treat strip width as "height" signal (what main did with tall AABBs).
            relativeHeight = width / 55f,
            confidence = 0.9f,
            corners = listOf(
                OcrPoint(left, top),
                OcrPoint(left + width, top),
                OcrPoint(left + width, bottom),
                OcrPoint(left, bottom),
            ),
        )
        // Jittered tops so centerY order ≠ left-to-right reading order (phone symptom).
        return OcrResult(
            fullText = "2024\nCHÂTEAU\nLA\nLOUVIÈRE\nPESSAC-LÉOGNAN\nGrand Vin\nFAMILLE",
            lines = listOf(
                strip("2024", 200f, 22f, 500f, 900f),
                strip("CHÂTEAU", 250f, 30f, 480f, 920f),
                strip("LOUVIÈRE", 360f, 55f, 200f, 950f), // centerY lower → sorts BEFORE "LA"
                strip("LA", 310f, 40f, 600f, 980f),
                strip("PESSAC-LÉOGNAN", 440f, 28f, 450f, 910f),
                strip("Grand Vin", 500f, 20f, 520f, 880f),
                strip("FAMILLE ANDRÉ LURTON", 550f, 18f, 540f, 860f),
            ),
            imageWidth = 1080,
            imageHeight = 1920,
        )
    }

    @Test
    fun quarterTurn_withoutNormalize_failsEstateReading() {
        val raw = quarterTurnScreenshotGeometry()
        assertTrue(OcrUprightNormalizer.tallBoxFraction(raw.lines) >= 0.55f)
        // Merger on raw geometry: centerY sort puts LOUVIÈRE before LA → "LOUVIÈRE LA".
        val merged = OcrFrameMerger.merge(listOf(raw, raw, raw))
        val domainish = merged.lines
            .filter {
                val f = WineLabelNormalizer.fold(it.text)
                f.contains("louvi") || f.contains("chateau") || f == "la"
            }
            .joinToString(" ") { it.text }
        val parsed = WineLabelParser.parseLines(merged.lines, dictionary = dict)
        val domain = WineLabelNormalizer.fold(parsed.domain.value)
        val ok = domain.contains("chateau") && domain.contains("louviere") &&
            domain.indexOf("chateau") < domain.indexOf("louviere")
        assertFalse(
            ok,
            "fixture must break without normalize; domain='${parsed.domain.value}' merged='$domainish'",
        )
    }

    @Test
    fun quarterTurn_afterNormalize_validatesLouviereEstate() {
        val upright = OcrUprightNormalizer.ensureUpright(quarterTurnScreenshotGeometry())
        assertTrue(
            OcrUprightNormalizer.tallBoxFraction(upright.lines) < 0.4f,
            "lines should be wide after normalize",
        )
        // LA + LOUVIÈRE should sit on one visual band and join.
        assertTrue(
            upright.lines.any {
                val f = WineLabelNormalizer.fold(it.text)
                f.contains("louviere") || (f.contains("la") && f.contains("louvi"))
            },
            "expected Louvière line in ${upright.lines.map { it.text }}",
        )

        val session = LabelScanSession(dictionary = dict, minStableHits = 3, minFramesBeforeAutoFinish = 4)
        var p = LabelScanProgress()
        repeat(5) { p = session.acceptFrame(upright, metrics) }
        val domain = p.domain.value.ifBlank { p.fields.domain.value }
        val domainFold = WineLabelNormalizer.fold(domain)
        assertTrue(domainFold.contains("chateau"), "domain=$domain")
        assertTrue(domainFold.contains("louviere"), "domain=$domain")
        assertTrue(
            WineLabelNormalizer.fold(p.appellation.value.ifBlank { p.fields.appellation.value })
                .contains("pessac"),
            p.appellation.toString(),
        )
        assertEquals("2024", p.vintage.value.ifBlank { p.fields.vintage.value })
        assertTrue(p.domain.isValidated, p.domain.toString())
        assertTrue(p.appellation.isValidated, p.appellation.toString())
        assertTrue(p.vintage.isValidated, p.vintage.toString())
        assertFalse(
            WineLabelNormalizer.fold(p.cuvee.value).contains("louvi"),
            "truncated estate must not be cuvée: ${p.cuvee.value}",
        )
    }

    @Test
    fun assembleVisualLines_joinsGapFragmentsLeftToRight() {
        val ocr = OcrResult(
            fullText = "CHÂTEAU\nLA LOUVIÈRE",
            lines = listOf(
                OcrLine(
                    "CHÂTEAU",
                    OcrBox(40f, 100f, 160f, 140f),
                    relativeHeight = 0.5f,
                    confidence = 0.9f,
                ),
                OcrLine(
                    "LA",
                    OcrBox(40f, 160f, 90f, 220f),
                    relativeHeight = 0.9f,
                    confidence = 0.9f,
                ),
                OcrLine(
                    "LOUVIÈRE",
                    OcrBox(100f, 158f, 260f, 222f),
                    relativeHeight = 1f,
                    confidence = 0.9f,
                ),
            ),
            imageWidth = 400,
            imageHeight = 600,
        )
        val assembled = OcrUprightNormalizer.assembleVisualLines(ocr)
        val louvi = assembled.lines.firstOrNull {
            WineLabelNormalizer.fold(it.text).contains("louvi")
        }
        assertTrue(louvi != null, assembled.lines.map { it.text }.toString())
        assertTrue(
            WineLabelNormalizer.fold(louvi!!.text).contains("la") &&
                WineLabelNormalizer.fold(louvi.text).contains("louviere"),
            louvi.text,
        )
    }

    @Test
    fun rotatePoint_roundTrip90() {
        val p = OcrPoint(10f, 20f)
        val r = OcrUprightNormalizer.rotatePoint(p.x, p.y, 100f, 50f, 90)
        val back = OcrUprightNormalizer.rotatePoint(r.x, r.y, 50f, 100f, 270)
        assertEquals(10f, back.x, 0.01f)
        assertEquals(20f, back.y, 0.01f)
    }
}
