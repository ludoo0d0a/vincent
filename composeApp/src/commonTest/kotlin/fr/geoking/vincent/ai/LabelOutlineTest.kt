package fr.geoking.vincent.ai

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class LabelOutlineTest {

    @Test
    fun convexHull_simpleSquare() {
        val pts = listOf(
            OcrPoint(0f, 0f),
            OcrPoint(10f, 0f),
            OcrPoint(10f, 10f),
            OcrPoint(0f, 10f),
            OcrPoint(5f, 5f), // interior
        )
        val hull = LabelOutlineDetector.convexHull(pts)
        assertEquals(4, hull.size)
        assertTrue(hull.none { it.x == 5f && it.y == 5f })
    }

    @Test
    fun paddedHullFromBoxes_expandsAndReportsSource() {
        val boxes = listOf(
            OcrBox(100f, 100f, 300f, 130f),
            OcrBox(120f, 150f, 280f, 180f),
            OcrBox(140f, 200f, 260f, 230f),
        )
        val outline = LabelOutlineDetector.paddedHullFromBoxes(boxes, 800, 1200)
        assertFalse(outline.isEmpty)
        assertEquals(OutlineSource.TEXT_HULL, outline.source)
        assertTrue(outline.points.size >= 3)
        // Padded hull should extend beyond the tight AABB a bit.
        val minY = outline.points.minOf { it.y }
        assertTrue(minY < 100f, "pad should shrink minY below 100, got $minY")
    }

    @Test
    fun cutOff_whenTouchesBorder() {
        val nearEdge = listOf(
            OcrPoint(2f, 50f),
            OcrPoint(100f, 50f),
            OcrPoint(100f, 150f),
            OcrPoint(2f, 150f),
        )
        assertTrue(LabelOutlineDetector.isCutOff(nearEdge, 400, 600))
        val centred = listOf(
            OcrPoint(100f, 100f),
            OcrPoint(300f, 100f),
            OcrPoint(300f, 400f),
            OcrPoint(100f, 400f),
        )
        assertFalse(LabelOutlineDetector.isCutOff(centred, 400, 600))
    }

    @Test
    fun detect_fromCorners_prefersTextHull() {
        val lines = listOf(
            OcrLine(
                text = "CHATEAU",
                box = OcrBox(50f, 40f, 200f, 70f),
                corners = listOf(
                    OcrPoint(50f, 42f),
                    OcrPoint(200f, 40f),
                    OcrPoint(198f, 70f),
                    OcrPoint(52f, 72f),
                ),
                relativeHeight = 0.6f,
            ),
            OcrLine(
                text = "LA LOUVIERE",
                box = OcrBox(40f, 90f, 220f, 140f),
                corners = listOf(
                    OcrPoint(40f, 95f),
                    OcrPoint(220f, 90f),
                    OcrPoint(218f, 140f),
                    OcrPoint(42f, 145f),
                ),
                relativeHeight = 1f,
            ),
        )
        val outline = LabelOutlineDetector.detect(lines, 400, 600)
        assertEquals(OutlineSource.TEXT_HULL, outline.source)
        assertTrue(outline.points.size >= 3)
    }

    @Test
    fun detect_emptyWithoutGeometry() {
        val outline = LabelOutlineDetector.detect(
            listOf(OcrLine("hello")),
            imageWidth = 400,
            imageHeight = 600,
        )
        assertTrue(outline.isEmpty)
        assertEquals(OutlineSource.NONE, outline.source)
    }
}
