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
    fun lumaSampling_rotation90And270_asymmetricLabel() {
        // Unrotated buffer 200×100. Bright paper occupies buffer x=20..70, y=10..40.
        val bufW = 200
        val bufH = 100
        val luma = ByteArray(bufW * bufH) { 20 }
        for (y in 10 until 40) {
            for (x in 20 until 70) {
                luma[y * bufW + x] = 230.toByte()
            }
        }
        // rot 90: upright (ux,uy) ← buffer (uy, bufH-ux) wait: (bx,by) → (bufH-by, bx)
        // buffer (40, 20) → rot90 upright (80, 40)
        val u90 = ScanCoordinateMapper.rotateBufferPointToUpright(40f, 20f, bufW, bufH, 90)
        val bright90 = LabelOutlineDetector.sampleUprightLuma(
            u90.x, u90.y, luma, bufW, bufH, 90, bufW, bufH,
        )
        assertTrue(bright90 > 200f, "rot90 must sample the bright paper, got $bright90 at $u90")
        // Without inverse rotation, treating upright as buffer would sample a dark pixel.
        val wrong90 = (luma[u90.y.toInt().coerceIn(0, bufH - 1) * bufW + u90.x.toInt().coerceIn(0, bufW - 1)].toInt() and 0xFF)
        assertTrue(wrong90 < 80, "unrotated sample of upright coords should miss the paper, got $wrong90")

        val u270 = ScanCoordinateMapper.rotateBufferPointToUpright(40f, 20f, bufW, bufH, 270)
        val bright270 = LabelOutlineDetector.sampleUprightLuma(
            u270.x, u270.y, luma, bufW, bufH, 270, bufW, bufH,
        )
        assertTrue(bright270 > 200f, "rot270 must sample the bright paper, got $bright270 at $u270")

        // Asymmetric label in upright space sitting on that paper, then refine.
        val lines90 = listOf(
            OcrLine(
                "CHATEAU",
                box = OcrBox(u90.x - 8f, u90.y - 6f, u90.x + 18f, u90.y + 10f),
                corners = listOf(
                    OcrPoint(u90.x - 8f, u90.y - 6f),
                    OcrPoint(u90.x + 18f, u90.y - 4f),
                    OcrPoint(u90.x + 16f, u90.y + 10f),
                    OcrPoint(u90.x - 6f, u90.y + 8f),
                ),
            ),
        )
        val uprightW = bufH
        val uprightH = bufW
        val outline90 = LabelOutlineDetector.detect(
            lines90, uprightW, uprightH, luma, bufW, bufH,
            rotationDegrees = 90, bufferWidth = bufW, bufferHeight = bufH,
        )
        assertFalse(outline90.isEmpty)
        assertTrue(outline90.points.size >= 3)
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
