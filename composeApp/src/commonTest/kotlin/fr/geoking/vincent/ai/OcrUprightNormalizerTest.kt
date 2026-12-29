package fr.geoking.vincent.ai

import kotlin.math.cos
import kotlin.math.sin
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Geometry / reading-order regressions for GK-53 phone failure.
 * Boxes are coordinates only — no private screenshot image.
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

    /** Exact upright boxes from a real OCR of the owner's label (1080×1920). */
    private fun ownerUprightBoxes(
        scale: Float = 1f,
        tiltDeg: Float = 0f,
    ): OcrResult {
        fun line(text: String, l: Float, t: Float, r: Float, b: Float): OcrLine {
            val box = tiltBox(OcrBox(l * scale, t * scale, r * scale, b * scale), tiltDeg)
            return OcrLine(
                text = text,
                box = box,
                relativeHeight = box.height,
                confidence = 0.9f,
                corners = listOf(
                    OcrPoint(box.left, box.top),
                    OcrPoint(box.right, box.top),
                    OcrPoint(box.right, box.bottom),
                    OcrPoint(box.left, box.bottom),
                ),
            )
        }
        val lines = listOf(
            line("2024", 607f, 537f, 719f, 580f),
            line("CHATEAU", 534f, 929f, 728f, 981f),
            line("LOUVIERE", 494f, 958f, 815f, 1046f),
            line("PESSAC-LEOGNAN", 554f, 1050f, 733f, 1091f),
        )
        val maxH = lines.maxOf { it.box!!.height }
        return OcrResult(
            fullText = lines.joinToString("\n") { it.text },
            lines = lines.map { it.copy(relativeHeight = it.box!!.height / maxH) },
            imageWidth = (1080 * scale).toInt().coerceAtLeast(1),
            imageHeight = (1920 * scale).toInt().coerceAtLeast(1),
        )
    }

    private fun tiltBox(box: OcrBox, deg: Float): OcrBox {
        if (deg == 0f) return box
        val rad = deg * Math.PI.toFloat() / 180f
        val cx = box.centerX
        val cy = box.centerY
        fun rot(x: Float, y: Float): OcrPoint {
            val dx = x - cx
            val dy = y - cy
            return OcrPoint(
                cx + dx * cos(rad) - dy * sin(rad),
                cy + dx * sin(rad) + dy * cos(rad),
            )
        }
        val pts = listOf(
            rot(box.left, box.top),
            rot(box.right, box.top),
            rot(box.right, box.bottom),
            rot(box.left, box.bottom),
        )
        return OcrBox(
            left = pts.minOf { it.x },
            top = pts.minOf { it.y },
            right = pts.maxOf { it.x },
            bottom = pts.maxOf { it.y },
        )
    }

    private fun splitLouviereFragments(scale: Float = 1f, tiltDeg: Float = 0f): OcrResult {
        fun line(text: String, l: Float, t: Float, r: Float, b: Float): OcrLine {
            val box = tiltBox(OcrBox(l * scale, t * scale, r * scale, b * scale), tiltDeg)
            return OcrLine(
                text = text,
                box = box,
                relativeHeight = box.height,
                confidence = 0.9f,
            )
        }
        // Side-by-side fragments of LA LOUVIÈRE (curved bottle), plus stacked CHÂTEAU.
        val lines = listOf(
            line("2024", 607f, 537f, 719f, 580f),
            line("CHATEAU", 534f, 929f, 728f, 981f),
            line("LA", 494f, 968f, 560f, 1038f),
            line("LOUVI", 570f, 965f, 700f, 1040f),
            line("ÈRE", 710f, 970f, 815f, 1042f),
            line("PESSAC-LEOGNAN", 554f, 1050f, 733f, 1091f),
        )
        val maxH = lines.maxOf { it.box!!.height }
        return OcrResult(
            fullText = lines.joinToString("\n") { it.text },
            lines = lines.map { it.copy(relativeHeight = it.box!!.height / maxH) },
            imageWidth = (1080 * scale).toInt().coerceAtLeast(1),
            imageHeight = (1920 * scale).toInt().coerceAtLeast(1),
        )
    }

    @Test
    fun ownerBoxes_chateauAndLouviere_areNotSideBySide() {
        val ocr = ownerUprightBoxes()
        val chateau = ocr.lines.first { it.text == "CHATEAU" }
        val louviere = ocr.lines.first { it.text == "LOUVIERE" }
        assertFalse(
            OcrUprightNormalizer.areSideBySideFragments(chateau, louviere),
            "stacked CHATEAU / LOUVIERE must not join",
        )
        val assembled = OcrUprightNormalizer.assembleVisualLines(ocr)
        assertFalse(
            assembled.lines.any {
                val f = WineLabelNormalizer.fold(it.text)
                f.contains("louviere") && f.contains("chateau")
            },
            "got ${assembled.lines.map { it.text }}",
        )
    }

    @Test
    fun ownerBoxes_splitLouviere_joinsLeftToRight() {
        val assembled = OcrUprightNormalizer.assembleVisualLines(splitLouviereFragments())
        val louvi = assembled.lines.firstOrNull {
            WineLabelNormalizer.fold(it.text).contains("louvi")
        }
        assertTrue(louvi != null, assembled.lines.map { it.text }.toString())
        val fold = WineLabelNormalizer.fold(louvi!!.text)
        assertTrue(fold.contains("la"), louvi.text)
        assertTrue(fold.contains("louvi"), louvi.text)
        assertTrue(fold.indexOf("la") < fold.indexOf("louvi"), louvi.text)
        assertFalse(
            assembled.lines.any {
                WineLabelNormalizer.fold(it.text).contains("chateau") &&
                    WineLabelNormalizer.fold(it.text).contains("louvi")
            },
        )
    }

    @Test
    fun ownerBoxes_tiltAndHalfScale_validateEstate() {
        for (tilt in listOf(-10f, 0f, 10f)) {
            for (scale in listOf(1f, 0.5f)) {
                val base = splitLouviereFragments(scale = scale, tiltDeg = tilt)
                // Reading copy may join fragments; display size unchanged.
                val reading = OcrUprightNormalizer.forReading(base)
                assertEquals(base.imageWidth, reading.imageWidth)
                assertEquals(base.imageHeight, reading.imageHeight)
                val session = LabelScanSession(
                    dictionary = dict,
                    minStableHits = 3,
                    minFramesBeforeAutoFinish = 4,
                )
                var p = LabelScanProgress()
                repeat(5) { p = session.acceptFrame(reading, metrics) }
                val domain = WineLabelNormalizer.fold(p.domain.value.ifBlank { p.fields.domain.value })
                assertTrue(
                    domain.contains("chateau") && domain.contains("louviere") &&
                        !domain.contains("pessac"),
                    "tilt=$tilt scale=$scale domain=$domain lines=${reading.lines.map { it.text }}",
                )
                assertTrue(
                    WineLabelNormalizer.fold(
                        p.appellation.value.ifBlank { p.fields.appellation.value },
                    ).contains("pessac"),
                    "tilt=$tilt scale=$scale",
                )
                assertEquals("2024", p.vintage.value.ifBlank { p.fields.vintage.value })
            }
        }
    }

    @Test
    fun noisyThirtyFrames_ownerBoxes_validateFields() {
        val clean = splitLouviereFragments()
        val session = LabelScanSession(
            dictionary = dict,
            minStableHits = 3,
            minFramesBeforeAutoFinish = 4,
        )
        var p = LabelScanProgress()
        repeat(30) { i ->
            val frame = when (i % 5) {
                0 -> clean
                1 -> clean.copy(
                    lines = clean.lines.filterNot {
                        WineLabelNormalizer.fold(it.text).contains("pessac")
                    },
                )
                2 -> {
                    // Background fridge text far from label cluster.
                    val noise = OcrLine(
                        "MILK 2%",
                        OcrBox(40f, 1600f, 180f, 1640f),
                        relativeHeight = 0.2f,
                        confidence = 0.4f,
                    )
                    clean.copy(lines = clean.lines + noise, fullText = clean.fullText + "\nMILK 2%")
                }
                3 -> clean.copy(
                    lines = clean.lines.map {
                        if (it.text == "LOUVI") it.copy(text = "LOUV") else it
                    },
                )
                else -> OcrUprightNormalizer.forReading(clean)
            }
            p = session.acceptFrame(OcrUprightNormalizer.forReading(frame), metrics)
        }
        val domain = WineLabelNormalizer.fold(p.domain.value.ifBlank { p.fields.domain.value })
        assertTrue(domain.contains("chateau") && domain.contains("louviere"), "domain=$domain")
        assertFalse(domain.contains("pessac"), "appellation must not glue into estate: $domain")
        assertTrue(
            WineLabelNormalizer.fold(p.appellation.value.ifBlank { p.fields.appellation.value })
                .contains("pessac"),
        )
        assertEquals("2024", p.vintage.value.ifBlank { p.fields.vintage.value })
        assertTrue(p.domain.isValidated, p.domain.toString())
        assertTrue(p.appellation.isValidated, p.appellation.toString())
        assertTrue(p.vintage.isValidated, p.vintage.toString())
        assertFalse(WineLabelNormalizer.fold(p.cuvee.value).contains("louvi"), p.cuvee.value)
        assertFalse(WineLabelNormalizer.fold(p.cuvee.value).contains("milk"), p.cuvee.value)
    }

    @Test
    fun exactOwnerBoxes_thirtyNoisyFrames_validateEstateWithoutAppellationGlue() {
        val clean = ownerUprightBoxes()
        val reading = OcrUprightNormalizer.forReading(clean)
        assertEquals(
            listOf("2024", "CHATEAU", "LOUVIERE", "PESSAC-LEOGNAN"),
            reading.lines.map { it.text },
        )
        val session = LabelScanSession(dictionary = dict, minStableHits = 3, minFramesBeforeAutoFinish = 4)
        var p = LabelScanProgress()
        repeat(30) { i ->
            val frame = when (i % 5) {
                0 -> clean
                1 -> clean.copy(lines = clean.lines.filterNot { WineLabelNormalizer.fold(it.text).contains("pessac") })
                2 -> clean.copy(
                    lines = clean.lines + OcrLine("MILK 2%", OcrBox(40f, 1600f, 180f, 1640f), 0.2f, 0.4f),
                )
                3 -> clean.copy(
                    lines = clean.lines.map { if (it.text == "LOUVIERE") it.copy(text = "LOUVIER") else it },
                )
                else -> clean.copy(lines = clean.lines.shuffled())
            }
            p = session.acceptFrame(OcrUprightNormalizer.forReading(frame), metrics)
        }
        val domain = WineLabelNormalizer.fold(p.domain.value.ifBlank { p.fields.domain.value })
        assertTrue(domain.contains("chateau") && domain.contains("louvi"), "domain=$domain")
        assertFalse(domain.contains("pessac"), "domain=$domain")
        assertTrue(
            WineLabelNormalizer.fold(p.appellation.value.ifBlank { p.fields.appellation.value })
                .contains("pessac"),
        )
        assertEquals("2024", p.vintage.value.ifBlank { p.fields.vintage.value })
        assertFalse(WineLabelNormalizer.fold(p.cuvee.value).contains("milk"), p.cuvee.value)
    }

    @Test
    fun lyingBottle_verticalText_notRotated() {
        // Tall boxes for truly vertical text on a lying bottle — correct in image space.
        val ocr = OcrResult(
            fullText = "CHATEAU\nX",
            lines = listOf(
                OcrLine(
                    "CHATEAU",
                    OcrBox(400f, 200f, 460f, 500f),
                    relativeHeight = 1f,
                    confidence = 0.9f,
                    corners = listOf(
                        OcrPoint(400f, 200f),
                        OcrPoint(460f, 200f),
                        OcrPoint(460f, 500f),
                        OcrPoint(400f, 500f),
                    ),
                ),
                OcrLine(
                    "X",
                    OcrBox(500f, 220f, 540f, 400f),
                    relativeHeight = 0.6f,
                    confidence = 0.8f,
                ),
            ),
            imageWidth = 1080,
            imageHeight = 1920,
        )
        val reading = OcrUprightNormalizer.forReading(ocr)
        assertEquals(1080, reading.imageWidth)
        assertEquals(1920, reading.imageHeight)
        assertTrue(reading.lines.any { it.box!!.height > it.box!!.width })
        assertFalse(
            OcrUprightNormalizer.areSideBySideFragments(ocr.lines[0], ocr.lines[1]),
            "vertically oriented neighbours must not glue as one line",
        )
    }

    @Test
    fun remapBufferSpace_usesKnownBufferSize() {
        // Buffer 1920×1080, rotation 90 → upright 1080×1920.
        val buffer = OcrResult(
            fullText = "A",
            lines = listOf(
                OcrLine("A", OcrBox(100f, 200f, 140f, 400f), 1f, 0.9f),
            ),
            imageWidth = 1920,
            imageHeight = 1080,
        )
        val upright = OcrUprightNormalizer.remapBufferSpaceToUpright(buffer, 1920, 1080, 90)
        assertEquals(1080, upright.imageWidth)
        assertEquals(1920, upright.imageHeight)
        val box = upright.lines.first().box!!
        // 90°: (x,y) → (h-y, x) with h=1080 → left edge maps near top of upright.
        assertTrue(box.width > 0f && box.height > 0f)
    }

    @Test
    fun displayTexts_fieldValueOnceOnMainLine() {
        val lines = listOf(
            OcrLine("CHATEAU", OcrBox(100f, 100f, 200f, 140f), 0.5f, 0.9f),
            OcrLine("LA LOUVIERE", OcrBox(100f, 150f, 300f, 220f), 1f, 0.9f),
        )
        val readings = mapOf(
            StableField.DOMAIN to FieldReading(
                status = FieldReadingStatus.TO_CONFIRM,
                value = "Château La Louvière",
            ),
        )
        val styles = ScanOverlayLinker.link(lines, readings)
        val texts = ScanOverlayLinker.displayTexts(lines, styles, readings)
        val cleanedCount = texts.count { WineLabelNormalizer.fold(it).contains("chateau") &&
            WineLabelNormalizer.fold(it).contains("louviere") &&
            it.contains(" ") }
        assertEquals(1, cleanedCount, texts.toString())
        assertTrue(texts.any { it == "CHATEAU" || it == "LA LOUVIERE" }, texts.toString())
    }
}
