package fr.geoking.vincent.ai

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class BottleGrouperTest {

    private fun line(
        text: String,
        left: Float,
        top: Float,
        right: Float,
        bottom: Float,
        confidence: Float = 0.9f,
    ): OcrLine {
        val box = OcrBox(left, top, right, bottom)
        return OcrLine(
            text = text,
            box = box,
            relativeHeight = 1f,
            confidence = confidence,
        )
    }

    private fun ocr(vararg lines: OcrLine, w: Int = 1200, h: Int = 800): OcrResult =
        OcrResult(
            fullText = lines.joinToString("\n") { it.text },
            lines = lines.toList(),
            imageWidth = w,
            imageHeight = h,
        )

    /** Three side-by-side bottles with clear gaps. */
    private fun threeBottles(): OcrResult = ocr(
        // Bottle 1 (left)
        line("Chateau Latour", 40f, 80f, 220f, 120f),
        line("Pauillac", 60f, 140f, 180f, 170f),
        line("2015", 90f, 190f, 150f, 220f),
        // Bottle 2 (centre)
        line("Domaine Tempier", 420f, 75f, 620f, 115f),
        line("Bandol", 460f, 135f, 560f, 165f),
        line("2018", 480f, 185f, 540f, 215f),
        // Bottle 3 (right)
        line("Guigal", 820f, 85f, 980f, 120f),
        line("Cote Rotie", 800f, 140f, 1000f, 170f),
        line("2016", 870f, 190f, 940f, 220f),
    )

    @Test
    fun singleBottle_noExtraStep() {
        val result = BottleGrouper.group(
            ocr(
                line("Chateau Margaux", 100f, 80f, 400f, 130f),
                line("Margaux", 150f, 160f, 320f, 200f),
                line("2016", 200f, 230f, 280f, 270f),
                w = 500,
                h = 700,
            ),
        )
        assertEquals(1, result.groupCount)
        assertEquals(GroupingDecision.SINGLE, result.decision)
    }

    @Test
    fun emptyOcr_single() {
        val result = BottleGrouper.group(OcrResult(""))
        assertEquals(0, result.groupCount)
        assertEquals(GroupingDecision.SINGLE, result.decision)
    }

    @Test
    fun twoBottles_clearGap() {
        val result = BottleGrouper.group(
            ocr(
                line("Latour", 40f, 80f, 200f, 120f),
                line("2015", 70f, 150f, 140f, 185f),
                line("Tempier", 450f, 80f, 620f, 120f),
                line("2018", 490f, 150f, 560f, 185f),
            ),
        )
        assertEquals(2, result.groupCount)
        assertTrue(
            result.decision == GroupingDecision.MULTI ||
                result.decision == GroupingDecision.SUGGEST_MULTI,
            "expected multi suggestion, got ${result.decision}",
        )
        assertTrue(result.groups.all { it.confidence > 0.2f })
    }

    @Test
    fun threeBottles_clustersSeparately() {
        val result = BottleGrouper.group(threeBottles())
        assertEquals(3, result.groupCount)
        assertTrue(result.decision != GroupingDecision.SINGLE)
        val texts = result.groups.map { g ->
            g.lineIndices.map { threeBottles().lines[it].text }.joinToString(" ")
        }
        assertTrue(texts.any { it.contains("Latour", ignoreCase = true) })
        assertTrue(texts.any { it.contains("Tempier", ignoreCase = true) })
        assertTrue(texts.any { it.contains("Guigal", ignoreCase = true) })
    }

    @Test
    fun sixBottles_twoRows() {
        val result = BottleGrouper.group(
            ocr(
                // Row 1
                line("A1 Domaine", 40f, 40f, 200f, 70f),
                line("A1 2010", 70f, 90f, 150f, 115f),
                line("B1 Domaine", 420f, 40f, 580f, 70f),
                line("B1 2011", 450f, 90f, 530f, 115f),
                line("C1 Domaine", 800f, 40f, 960f, 70f),
                line("C1 2012", 830f, 90f, 910f, 115f),
                // Row 2 (clear vertical gap)
                line("A2 Domaine", 40f, 420f, 200f, 450f),
                line("A2 2013", 70f, 470f, 150f, 495f),
                line("B2 Domaine", 420f, 420f, 580f, 450f),
                line("B2 2014", 450f, 470f, 530f, 495f),
                line("C2 Domaine", 800f, 420f, 960f, 450f),
                line("C2 2015", 830f, 470f, 910f, 495f),
                h = 600,
            ),
        )
        assertEquals(6, result.groupCount)
        assertTrue(result.decision != GroupingDecision.SINGLE)
    }

    @Test
    fun slightTilt_stillClustersByCentreX() {
        // Bottles with mild vertical stagger (tilt / handheld).
        val result = BottleGrouper.group(
            ocr(
                line("Left Estate", 50f, 60f, 220f, 100f),
                line("2017", 80f, 130f, 150f, 160f),
                line("Right Estate", 480f, 90f, 680f, 130f),
                line("2019", 520f, 160f, 600f, 190f),
            ),
        )
        assertEquals(2, result.groupCount)
    }

    @Test
    fun unequalTextSize_sameBottleStaysTogether() {
        val result = BottleGrouper.group(
            ocr(
                line("CHATEAU", 60f, 40f, 280f, 110f), // tall title
                line("Petit texte legales", 70f, 130f, 250f, 150f), // small
                line("2014", 120f, 170f, 190f, 200f),
                line("Other Wine", 520f, 50f, 720f, 100f),
                line("2015", 560f, 140f, 640f, 175f),
            ),
        )
        assertEquals(2, result.groupCount)
        val left = result.groups.minBy { it.bounds.centerX }
        assertTrue(left.lineIndices.size >= 2, "tall+small should share a group")
    }

    @Test
    fun overlappingSpanningText_assignedWithoutMergingBottles() {
        val source = ocr(
            line("Latour", 40f, 80f, 200f, 120f),
            line("2015", 70f, 150f, 140f, 185f),
            // Wide line that touches both columns
            line("Grand Vin de Bordeaux", 100f, 30f, 520f, 60f, confidence = 0.6f),
            line("Tempier", 450f, 80f, 620f, 120f),
            line("2018", 490f, 150f, 560f, 185f),
        )
        val result = BottleGrouper.group(source)
        assertEquals(2, result.groupCount)
        assertTrue(
            result.groups.any { it.spanningLineIndices.isNotEmpty() } ||
                result.overallConfidence < 0.95f,
            "spanning text should reduce confidence or be flagged",
        )
    }

    @Test
    fun noiseLines_doNotCreateExtraBottle() {
        val result = BottleGrouper.group(
            ocr(
                line("Domaine X", 40f, 80f, 220f, 120f),
                line("2016", 80f, 150f, 150f, 180f),
                line("e", 300f, 400f, 315f, 412f, confidence = 0.2f), // tiny noise
                line("Domaine Y", 500f, 80f, 700f, 120f),
                line("2017", 550f, 150f, 620f, 180f),
            ),
        )
        assertEquals(2, result.groupCount)
    }

    @Test
    fun linesWithoutBoxes_ignoredForClustering() {
        val result = BottleGrouper.group(
            OcrResult(
                fullText = "plain\ntext",
                lines = listOf(
                    OcrLine("plain"),
                    OcrLine("text"),
                    line("Only Boxed", 40f, 40f, 200f, 80f),
                ),
                imageWidth = 400,
                imageHeight = 400,
            ),
        )
        assertEquals(1, result.groupCount)
        assertEquals(GroupingDecision.SINGLE, result.decision)
    }

    @Test
    fun parseLinesSubset_matchesGroupIndices() {
        val source = threeBottles()
        val result = BottleGrouper.group(source)
        assertEquals(3, result.groupCount)
        val mid = result.groups.sortedBy { it.bounds.centerX }[1]
        val parsed = WineLabelParser.parseLines(
            source.lines,
            lineIndices = mid.lineIndices.toIntArray(),
            dictionary = null,
        )
        assertTrue(
            parsed.domain.value.contains("Tempier", ignoreCase = true) ||
                parsed.rawText.contains("Tempier", ignoreCase = true) ||
                parsed.appellation.value.contains("Bandol", ignoreCase = true),
            "mid group parse: ${parsed.rawText}",
        )
    }

    @Test
    fun twoCloseBottles_rawLinesNotAssembledBeforeGrouping() {
        // Neighbouring bottles with same-band lines that would glue if assembleVisualLines
        // ran on the whole rack (gap small enough for side-by-side join).
        val raw = ocr(
            line("CHATEAU", 100f, 200f, 250f, 240f),
            line("A", 100f, 250f, 160f, 290f),
            line("DOMAINE", 270f, 205f, 420f, 245f),
            line("B", 270f, 255f, 330f, 295f),
        )
        val wouldGlue = OcrUprightNormalizer.areSideBySideFragments(raw.lines[0], raw.lines[2])
        assertTrue(
            wouldGlue,
            "fixture must be close enough that a global assemble would join bottle lines",
        )
        // Group photo must feed raw (unassembled) OCR to BottleGrouper.
        val grouped = BottleGrouper.group(raw)
        assertEquals(2, grouped.groupCount, grouped.groups.map { it.bounds }.toString())
        // Assembling first would collapse columns — prove the hazard.
        val assembled = OcrUprightNormalizer.assembleVisualLines(raw)
        val afterAssemble = BottleGrouper.group(assembled)
        assertTrue(
            afterAssemble.groupCount < 2 ||
                assembled.lines.any {
                    WineLabelNormalizer.fold(it.text).contains("chateau") &&
                        WineLabelNormalizer.fold(it.text).contains("domaine")
                },
            "assemble-before-group hazard: lines=${assembled.lines.map { it.text}} groups=${afterAssemble.groupCount}",
        )
    }

    @Test
    fun expandBounds_respectsImageEdges() {
        val box = OcrBox(10f, 10f, 100f, 100f)
        val expanded = BottleGrouper.expandBounds(box, margin = 40f, imageWidth = 120, imageHeight = 120)
        assertEquals(0f, expanded.left)
        assertEquals(0f, expanded.top)
        assertEquals(120f, expanded.right)
        assertEquals(120f, expanded.bottom)
    }
}
