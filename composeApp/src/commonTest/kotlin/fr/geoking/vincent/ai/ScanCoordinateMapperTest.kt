package fr.geoking.vincent.ai

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Mapping tests go through the **same** transform used on device: analysis-image
 * coordinates (with crop rect, rotation, scale type) → overlay on screen.
 * Fabricated overlay-space positions alone are not enough (GK-54).
 */
class ScanCoordinateMapperTest {

    private fun assertNear(expected: Float, actual: Float, eps: Float = 0.75f, msg: String = "") {
        assertTrue(
            abs(expected - actual) <= eps,
            "$msg expected=$expected actual=$actual",
        )
    }

    @Test
    fun uprightSize_rotations() {
        assertEquals(1920 to 1080, ScanCoordinateMapper.uprightSize(1920, 1080, 0))
        assertEquals(1080 to 1920, ScanCoordinateMapper.uprightSize(1920, 1080, 90))
        assertEquals(1920 to 1080, ScanCoordinateMapper.uprightSize(1920, 1080, 180))
        assertEquals(1080 to 1920, ScanCoordinateMapper.uprightSize(1920, 1080, 270))
    }

    @Test
    fun exactCrop_identityWhenAspectMatches_uprightCropSpace() {
        // ViewPort crop already matches view aspect → scaleX == scaleY, offsets 0.
        val mapping = ScanCoordinateMapper.compute(
            ScanMappingInput(
                bufferWidth = 1080,
                bufferHeight = 1920,
                rotationDegrees = 0,
                cropLeft = 0,
                cropTop = 0,
                cropRight = 1080,
                cropBottom = 1920,
                viewWidth = 1080f,
                viewHeight = 1920f,
                ocrSpace = OcrSpace.UPRIGHT_CROP,
            ),
        )
        assertNear(1f, mapping.scaleX, 0.01f)
        assertNear(1f, mapping.scaleY, 0.01f)
        assertNear(0f, mapping.offsetX, 0.01f)
        assertNear(0f, mapping.offsetY, 0.01f)
        assertEquals("EXACT_CROP", mapping.scaleType)
        val p = mapping.mapPoint(100f, 200f)
        assertNear(100f, p.x)
        assertNear(200f, p.y)
    }

    @Test
    fun phone1264x2780_analysis1920x1080_rot90_cropMatchesViewAspect() {
        // Real screenshot size from GK-54. Analysis 1920×1080 @ 90° → upright 1080×1920.
        // ViewPort FILL_CENTER crops width so upright crop aspect == view aspect.
        val viewW = 1264f
        val viewH = 2780f
        val bufferW = 1920
        val bufferH = 1080
        val rot = 90
        // Upright is 1080×1920. Crop width = viewAspect * uprightH.
        val uprightH = 1920f
        val cropWUpright = viewW / viewH * uprightH // ≈ 873.4
        // In buffer space (before rot 90): upright x = h - bufferY → crop in buffer…
        // Easier: set crop in buffer so rotateCropToUpright yields the desired upright crop.
        // For rot 90: upright (x,y) = (h - bufY, bufX). Full upright = 1080×1920.
        // Centre crop in upright: left = (1080 - cropW)/2.
        val uprightCropLeft = ((1080f - cropWUpright) / 2f).toInt()
        val uprightCropRight = uprightCropLeft + cropWUpright.toInt()
        // Inverse: buffer point from upright.
        // upright (L, 0) → buffer: rotateUpright→buffer for 90: (y, h-x) = (0, 1080-L)
        // Actually build crop from upright corners via inverse.
        val c0 = ScanCoordinateMapper.rotateUprightPointToBuffer(
            uprightCropLeft.toFloat(), 0f, bufferW, bufferH, rot,
        )
        val c1 = ScanCoordinateMapper.rotateUprightPointToBuffer(
            uprightCropRight.toFloat(), 0f, bufferW, bufferH, rot,
        )
        val c2 = ScanCoordinateMapper.rotateUprightPointToBuffer(
            uprightCropRight.toFloat(), uprightH, bufferW, bufferH, rot,
        )
        val c3 = ScanCoordinateMapper.rotateUprightPointToBuffer(
            uprightCropLeft.toFloat(), uprightH, bufferW, bufferH, rot,
        )
        val cropLeft = listOf(c0.x, c1.x, c2.x, c3.x).minOrNull()!!.toInt()
        val cropTop = listOf(c0.y, c1.y, c2.y, c3.y).minOrNull()!!.toInt()
        val cropRight = listOf(c0.x, c1.x, c2.x, c3.x).maxOrNull()!!.toInt()
        val cropBottom = listOf(c0.y, c1.y, c2.y, c3.y).maxOrNull()!!.toInt()

        val mapping = ScanCoordinateMapper.compute(
            ScanMappingInput(
                bufferWidth = bufferW,
                bufferHeight = bufferH,
                rotationDegrees = rot,
                cropLeft = cropLeft,
                cropTop = cropTop,
                cropRight = cropRight,
                cropBottom = cropBottom,
                viewWidth = viewW,
                viewHeight = viewH,
                ocrSpace = OcrSpace.UPRIGHT_CROP,
            ),
        )
        // Exact fit: crop centre → view centre.
        val cx = mapping.uprightCropWidth / 2f
        val cy = mapping.uprightCropHeight / 2f
        val centre = mapping.mapPoint(cx, cy)
        assertNear(viewW / 2f, centre.x, 2f, "centre x")
        assertNear(viewH / 2f, centre.y, 2f, "centre y")
        // Corners of upright crop → view corners.
        val tl = mapping.mapPoint(0f, 0f)
        assertNear(0f, tl.x, 2f)
        assertNear(0f, tl.y, 2f)
        val br = mapping.mapPoint(mapping.uprightCropWidth, mapping.uprightCropHeight)
        assertNear(viewW, br.x, 2f)
        assertNear(viewH, br.y, 2f)
        // Must NOT inflate by ~full/crop (~1.2): a box at mid-label stays mid-preview.
        val midLabel = mapping.mapPoint(cx, mapping.uprightCropHeight * 0.35f)
        assertNear(viewW / 2f, midLabel.x, 3f)
        assertNear(viewH * 0.35f, midLabel.y, 3f)
    }

    @Test
    fun uprightCrop_matches_cameraX_polyToPoly_forSamePixel() {
        // Prove upright-crop exact-fit ≡ CameraX buffer cropRect → view poly-to-poly.
        val bufferW = 1920
        val bufferH = 1080
        val rot = 90
        val cropLeft = 0
        val cropTop = 100
        val cropRight = 1920
        val cropBottom = 980
        val viewW = 800f
        val viewH = 1600f

        val mapping = ScanCoordinateMapper.compute(
            ScanMappingInput(
                bufferWidth = bufferW,
                bufferHeight = bufferH,
                rotationDegrees = rot,
                cropLeft = cropLeft,
                cropTop = cropTop,
                cropRight = cropRight,
                cropBottom = cropBottom,
                viewWidth = viewW,
                viewHeight = viewH,
                ocrSpace = OcrSpace.UPRIGHT_CROP,
            ),
        )
        // Sample a few upright-crop points, convert to buffer, map both ways.
        val samples = listOf(
            10f to 20f,
            mapping.uprightCropWidth * 0.5f to mapping.uprightCropHeight * 0.5f,
            mapping.uprightCropWidth * 0.8f to mapping.uprightCropHeight * 0.3f,
        )
        for ((ux, uy) in samples) {
            val viaCrop = mapping.mapPoint(ux, uy)
            val buf = ScanCoordinateMapper.uprightCropToBuffer(
                ux, uy, bufferW, bufferH,
                cropLeft, cropTop, cropRight, cropBottom, rot,
            )
            val viaPoly = ScanCoordinateMapper.mapBufferCropToView(
                buf.x, buf.y,
                cropLeft, cropTop, cropRight, cropBottom,
                viewW, viewH, rot,
            )
            assertNear(viaPoly.x, viaCrop.x, 2.5f, "poly x ux=$ux uy=$uy")
            assertNear(viaPoly.y, viaCrop.y, 2.5f, "poly y ux=$ux uy=$uy")
        }
    }

    @Test
    fun wrongFillCenterOnFullBuffer_inflatesLikeGk54_whenCropIsNarrower() {
        // Reproduce the ~1.2 scale bug: OCR coords treated as full upright buffer
        // while the visible FOV is a narrower ViewPort crop, then FILL_CENTER.
        val viewW = 1264f
        val viewH = 2780f
        val bufferW = 1080
        val bufferH = 1920
        val rot = 0
        // Crop ~20% of width (full/crop ≈ 1.25).
        val cropLeft = 108
        val cropRight = 972 // width 864; 1080/864 = 1.25
        val buggy = ScanCoordinateMapper.computeFillCenter(
            ScanMappingInput(
                bufferWidth = bufferW,
                bufferHeight = bufferH,
                rotationDegrees = rot,
                cropLeft = cropLeft,
                cropTop = 0,
                cropRight = cropRight,
                cropBottom = bufferH,
                viewWidth = viewW,
                viewHeight = viewH,
                ocrSpace = OcrSpace.UPRIGHT_FULL,
            ),
        )
        // A point that sits at the crop centre in full-buffer space.
        val cropCx = (cropLeft + cropRight) / 2f
        val cropCy = bufferH / 2f
        val mapped = buggy.mapPoint(cropCx, cropCy)
        // FILL_CENTER of the crop alone would put crop centre at view centre.
        // If we had wrongly used full-buffer FILL_CENTER without crop, centre would drift.
        assertNear(viewW / 2f, mapped.x, 8f)

        // Correct path: OCR in upright-crop space → exact fit, no 1.25× inflation.
        val correct = ScanCoordinateMapper.compute(
            ScanMappingInput(
                bufferWidth = bufferW,
                bufferHeight = bufferH,
                rotationDegrees = rot,
                cropLeft = cropLeft,
                cropTop = 0,
                cropRight = cropRight,
                cropBottom = bufferH,
                viewWidth = viewW,
                viewHeight = viewH,
                ocrSpace = OcrSpace.UPRIGHT_CROP,
            ),
        )
        // Point at 50% of crop height maps to 50% of view — not 50% * 1.25.
        val mid = correct.mapPoint(correct.uprightCropWidth / 2f, correct.uprightCropHeight * 0.5f)
        assertNear(viewW / 2f, mid.x, 2f)
        assertNear(viewH * 0.5f, mid.y, 2f)
        // Box width in crop space of 100px → view width = 100 * (viewW/cropW), not *1.25 extra.
        val box = correct.mapBox(OcrBox(0f, 0f, 100f, 40f))
        val expectedW = 100f * (viewW / correct.uprightCropWidth)
        assertNear(expectedW, box.width, 1f)
    }

    @Test
    fun cameraMotion_staleFullBufferBox_mustNotMatchLiveCropMapping() {
        // Closer-frame box expressed in full-buffer pixels, wrongly fed to an
        // upright-crop mapper, vs the same physical centre in crop space.
        val viewW = 900f
        val viewH = 1600f
        val cropLeft = 90
        val cropRight = 990
        val input = ScanMappingInput(
            bufferWidth = 1080,
            bufferHeight = 1920,
            rotationDegrees = 0,
            cropLeft = cropLeft,
            cropTop = 0,
            cropRight = cropRight,
            cropBottom = 1920,
            viewWidth = viewW,
            viewHeight = viewH,
            ocrSpace = OcrSpace.UPRIGHT_CROP,
        )
        val live = ScanCoordinateMapper.compute(input)
        val cropW = (cropRight - cropLeft).toFloat()
        // Physical centre of the visible crop, in full-buffer coords.
        val fullCx = (cropLeft + cropRight) / 2f
        val fullCy = 960f
        // Correct: same point relative to crop origin.
        val correct = live.mapPoint(fullCx - cropLeft, fullCy)
        assertNear(viewW / 2f, correct.x, 3f)
        assertNear(viewH / 2f, correct.y, 3f)
        // Stale: fed full-buffer coords into the crop mapper (as #72 did when OCR
        // used the full buffer). Lands away from the preview centre.
        val wronglyAsCrop = live.mapPoint(fullCx, fullCy)
        val drift = abs(wronglyAsCrop.x - correct.x) + abs(wronglyAsCrop.y - correct.y)
        assertTrue(
            drift > 30f,
            "stale full-buffer coords must not align: drift=$drift wrong=$wronglyAsCrop correct=$correct cropW=$cropW",
        )
    }

    @Test
    fun rotation90_mapsCropAndPoint() {
        val mapping = ScanCoordinateMapper.compute(
            ScanMappingInput(
                bufferWidth = 1920,
                bufferHeight = 1080,
                rotationDegrees = 90,
                cropLeft = 0,
                cropTop = 0,
                cropRight = 1920,
                cropBottom = 1080,
                viewWidth = 540f,
                viewHeight = 960f,
                ocrSpace = OcrSpace.UPRIGHT_CROP,
            ),
        )
        assertEquals(90, mapping.rotationDegrees)
        assertNear(1080f, mapping.uprightCropWidth, 0.1f)
        assertNear(1920f, mapping.uprightCropHeight, 0.1f)
        val centre = mapping.mapPoint(540f, 960f)
        assertNear(270f, centre.x, 2f)
        assertNear(480f, centre.y, 2f)
    }

    @Test
    fun rotation180_and_270() {
        for (rot in listOf(180, 270)) {
            val mapping = ScanCoordinateMapper.compute(
                ScanMappingInput(
                    bufferWidth = 800,
                    bufferHeight = 600,
                    rotationDegrees = rot,
                    cropLeft = 0,
                    cropTop = 0,
                    cropRight = 800,
                    cropBottom = 600,
                    viewWidth = 400f,
                    viewHeight = 300f,
                    ocrSpace = OcrSpace.UPRIGHT_CROP,
                ),
            )
            assertEquals(rot, mapping.rotationDegrees)
            assertTrue(mapping.scale > 0f)
            val box = mapping.mapBox(OcrBox(10f, 20f, 110f, 80f))
            assertTrue(box.width > 0f && box.height > 0f, "rot=$rot box=$box")
        }
    }

    @Test
    fun rotateBufferPoint_roundTripCorners() {
        val w = 100
        val h = 50
        val p = OcrPoint(10f, 5f)
        val r90 = ScanCoordinateMapper.rotateBufferPointToUpright(p.x, p.y, w, h, 90)
        assertNear(h - 5f, r90.x)
        assertNear(10f, r90.y)
        val r180 = ScanCoordinateMapper.rotateBufferPointToUpright(p.x, p.y, w, h, 180)
        assertNear(w - 10f, r180.x)
        assertNear(h - 5f, r180.y)
        val r270 = ScanCoordinateMapper.rotateBufferPointToUpright(p.x, p.y, w, h, 270)
        assertNear(5f, r270.x)
        assertNear(w - 10f, r270.y)
        for (rot in listOf(0, 90, 180, 270)) {
            val up = ScanCoordinateMapper.rotateBufferPointToUpright(p.x, p.y, w, h, rot)
            val back = ScanCoordinateMapper.rotateUprightPointToBuffer(up.x, up.y, w, h, rot)
            assertNear(p.x, back.x, msg = "inverse rot=$rot x")
            assertNear(p.y, back.y, msg = "inverse rot=$rot y")
        }
    }

    @Test
    fun wideSensor_tallPhone_and_squarePreview() {
        data class Case(val bufW: Int, val bufH: Int, val rot: Int, val viewW: Float, val viewH: Float)
        val cases = listOf(
            Case(1920, 1080, 90, 1264f, 2780f),
            Case(1440, 1080, 90, 1080f, 1920f),
            Case(1280, 720, 0, 720f, 720f),
            Case(4032, 3024, 90, 1080f, 2400f),
        )
        for (c in cases) {
            val (uw, uh) = ScanCoordinateMapper.uprightSize(c.bufW, c.bufH, c.rot)
            val viewAspect = c.viewW / c.viewH
            val uprightAspect = uw.toFloat() / uh.toFloat()
            // Simulate ViewPort crop in upright space.
            val (cropW, cropH) = if (uprightAspect > viewAspect) {
                (uh * viewAspect).toInt() to uh
            } else {
                uw to (uw / viewAspect).toInt()
            }
            val cropLeftU = (uw - cropW) / 2
            val cropTopU = (uh - cropH) / 2
            val corners = listOf(
                cropLeftU to cropTopU,
                cropLeftU + cropW to cropTopU,
                cropLeftU + cropW to cropTopU + cropH,
                cropLeftU to cropTopU + cropH,
            ).map { (x, y) ->
                ScanCoordinateMapper.rotateUprightPointToBuffer(
                    x.toFloat(), y.toFloat(), c.bufW, c.bufH, c.rot,
                )
            }
            val cropLeft = corners.minOf { it.x }.toInt()
            val cropTop = corners.minOf { it.y }.toInt()
            val cropRight = corners.maxOf { it.x }.toInt()
            val cropBottom = corners.maxOf { it.y }.toInt()
            val mapping = ScanCoordinateMapper.compute(
                ScanMappingInput(
                    bufferWidth = c.bufW,
                    bufferHeight = c.bufH,
                    rotationDegrees = c.rot,
                    cropLeft = cropLeft,
                    cropTop = cropTop,
                    cropRight = cropRight,
                    cropBottom = cropBottom,
                    viewWidth = c.viewW,
                    viewHeight = c.viewH,
                    ocrSpace = OcrSpace.UPRIGHT_CROP,
                ),
            )
            val tl = mapping.mapPoint(0f, 0f)
            val br = mapping.mapPoint(mapping.uprightCropWidth, mapping.uprightCropHeight)
            assertNear(0f, tl.x, 3f, "tl.x ${c}")
            assertNear(0f, tl.y, 3f, "tl.y ${c}")
            assertNear(c.viewW, br.x, 3f, "br.x ${c}")
            assertNear(c.viewH, br.y, 3f, "br.y ${c}")
        }
    }
}
