package fr.geoking.vincent.ai

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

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
    fun fillCenter_noCrop_identityLikeWhenAspectMatches() {
        // Analysis upright 1080x1920, view same aspect → scale may still FILL.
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
            ),
        )
        assertNear(1f, mapping.scale, 0.01f)
        assertNear(0f, mapping.offsetX, 0.01f)
        assertNear(0f, mapping.offsetY, 0.01f)
        val p = mapping.mapPoint(100f, 200f)
        assertNear(100f, p.x)
        assertNear(200f, p.y)
    }

    @Test
    fun fillCenter_cropOnBothAxes_letterboxOffsetsNegative() {
        // Wide analysis into tall view: scale by height, crop left/right.
        val mapping = ScanCoordinateMapper.compute(
            ScanMappingInput(
                bufferWidth = 1920,
                bufferHeight = 1080,
                rotationDegrees = 0,
                cropLeft = 0,
                cropTop = 0,
                cropRight = 1920,
                cropBottom = 1080,
                viewWidth = 400f,
                viewHeight = 800f,
            ),
        )
        // scale = max(400/1920, 800/1080) = 800/1080
        val expectedScale = 800f / 1080f
        assertNear(expectedScale, mapping.scale, 0.01f)
        assertTrue(mapping.offsetX < 0f, "horizontal crop → negative offsetX=${mapping.offsetX}")
        assertNear(0f, mapping.offsetY, 0.5f)
    }

    @Test
    fun fillCenter_cropVertical_whenViewWider() {
        val mapping = ScanCoordinateMapper.compute(
            ScanMappingInput(
                bufferWidth = 1080,
                bufferHeight = 1920,
                rotationDegrees = 0,
                cropLeft = 0,
                cropTop = 0,
                cropRight = 1080,
                cropBottom = 1920,
                viewWidth = 900f,
                viewHeight = 400f,
            ),
        )
        val expectedScale = 900f / 1080f
        assertNear(expectedScale, mapping.scale, 0.01f)
        assertNear(0f, mapping.offsetX, 0.5f)
        assertTrue(mapping.offsetY < 0f, "vertical crop → negative offsetY=${mapping.offsetY}")
    }

    @Test
    fun rotation90_mapsCropAndPoint() {
        // Buffer 1920x1080, rot 90 → upright 1080x1920. Full crop.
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
            ),
        )
        assertEquals(90, mapping.rotationDegrees)
        assertNear(1080f, mapping.uprightWidth, 0.1f)
        assertNear(1920f, mapping.uprightHeight, 0.1f)
        // Centre of upright image → centre of view (same aspect 9:16).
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
                ),
            )
            assertEquals(rot, mapping.rotationDegrees)
            assertTrue(mapping.scale > 0f)
            val box = mapping.mapBox(OcrBox(10f, 20f, 110f, 80f))
            assertTrue(box.width > 0f && box.height > 0f, "rot=$rot box=$box")
        }
    }

    @Test
    fun partialCrop_differentAnalysisVsViewRatio() {
        // Viewport crop leaves a centre band in buffer space.
        val mapping = ScanCoordinateMapper.compute(
            ScanMappingInput(
                bufferWidth = 1920,
                bufferHeight = 1080,
                rotationDegrees = 0,
                cropLeft = 240,
                cropTop = 0,
                cropRight = 1680,
                cropBottom = 1080,
                viewWidth = 720f,
                viewHeight = 1080f,
            ),
        )
        // Crop is 1440x1080; view 720x1080 → scale = max(0.5, 1) = 1, offsetX negative.
        assertNear(1f, mapping.scale, 0.01f)
        assertTrue(mapping.offsetX < 0f)
        // Point at crop origin maps near view x=offset.
        val origin = mapping.mapPoint(240f, 0f)
        assertNear(mapping.offsetX, origin.x, 1f)
        assertNear(0f, origin.y, 1f)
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
}
