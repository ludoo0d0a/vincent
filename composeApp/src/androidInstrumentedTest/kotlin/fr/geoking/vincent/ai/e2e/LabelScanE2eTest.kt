package fr.geoking.vincent.ai.e2e

import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import fr.geoking.vincent.ai.CatalogMatchCandidate
import fr.geoking.vincent.ai.CatalogMatchIndex
import fr.geoking.vincent.ai.EanCodes
import fr.geoking.vincent.ai.FrameMetrics
import fr.geoking.vincent.ai.LabelScanSession
import fr.geoking.vincent.ai.OcrUprightNormalizer
import fr.geoking.vincent.ai.WineLabelDictionary
import fr.geoking.vincent.ai.WineLabelFields
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.decodeFromJsonElement
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * End-to-end label scan against real JPEG fixtures using production ML Kit OCR +
 * LabelScanSession / GroupPhotoSession parsing.
 *
 * Required field failures listed in assets/e2e-labels/known-failures.json are soft
 * (job stays green; report still shows the miss). Expectations are not weakened.
 */
@RunWith(AndroidJUnit4::class)
class LabelScanE2eTest {

    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
        encodeDefaults = true
    }

    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val assets get() = InstrumentationRegistry.getInstrumentation().context.assets
    private val assetContext get() = InstrumentationRegistry.getInstrumentation().context

    private lateinit var knownFailures: KnownFailures
    private val imageReports = mutableListOf<ImageReport>()
    private val sequenceReports = mutableListOf<SequenceReport>()
    private val barcodeReports = mutableListOf<BarcodeReport>()
    private val catalogIndex by lazy { CatalogMatchIndex.build(E2eFixtureCatalog.entries()) }

    @Before
    fun setUp() = runBlocking {
        knownFailures = loadKnownFailures()
        LabelScanE2eHarness.ensureOcrReady(context)
    }

    @Test
    fun labelScan_realFixtures_matchExpectedFields() = runBlocking {
        val hardFailures = mutableListOf<String>()
        try {
            val expectedRoot = loadExpectedRoot()
            val sequencesElement = expectedRoot["sequence"]
            val rawElement = expectedRoot["raw"]
            for ((fileName, element) in expectedRoot) {
                // Non-image metadata keys — not crop fixtures.
                if (fileName in NON_IMAGE_KEYS) continue
                val allow = knownFailures[fileName].orEmpty().toSet()
                if (element is JsonObject && element.containsKey("labels")) {
                    val group = json.decodeFromJsonElement<ExpectedGroup>(element)
                    imageReports += evaluateGroup(fileName, group, allow, hardFailures)
                } else {
                    val label = json.decodeFromJsonElement<ExpectedLabel>(element)
                    imageReports += evaluateSingle(fileName, label, allow, hardFailures)
                }
            }
            if (sequencesElement is JsonObject) {
                val sequences = json.decodeFromJsonElement<Map<String, ExpectedSequence>>(sequencesElement)
                for ((name, seq) in sequences) {
                    sequenceReports += evaluateSequence(name, seq, hardFailures)
                }
            }
            if (rawElement is JsonObject) {
                for ((rawName, element) in rawElement) {
                    val allow = knownFailures[rawName].orEmpty().toSet()
                    if (element is JsonObject && element.containsKey("labels")) {
                        val group = json.decodeFromJsonElement<ExpectedGroup>(element)
                        imageReports += evaluateGroup(
                            fileName = rawName,
                            group = group,
                            allow = allow,
                            hardFailures = hardFailures,
                            kindOverride = "raw-group",
                        )
                    } else {
                        val label = json.decodeFromJsonElement<ExpectedLabel>(element)
                        imageReports += evaluateSingle(
                            fileName = rawName,
                            expected = label,
                            allow = allow,
                            hardFailures = hardFailures,
                            kindOverride = if (label.negative) "raw-negative" else "raw",
                        )
                    }
                }
            }
            // GK-60: Lestage back-label EAN via bundled ML Kit barcode path.
            evaluateLestageBarcodes(hardFailures)
        } finally {
            writeReports()
        }

        assertTrue(
            "Unexpected required field failures (not in known-failures.json):\n" +
                hardFailures.joinToString("\n") +
                "\nSee e2e-scan-report.md / e2e-scan-report.json artifacts.",
            hardFailures.isEmpty(),
        )
    }

    private suspend fun evaluateSingle(
        fileName: String,
        expected: ExpectedLabel,
        allow: Set<String>,
        hardFailures: MutableList<String>,
        kindOverride: String? = null,
    ): ImageReport {
        val jpeg = LabelScanE2eHarness.jpegFromAssets(assetContext, fileName)
        val (ocr, fields) = LabelScanE2eHarness.runSingleLabel(jpeg)
        val notes = mutableListOf<String>()
        if (fileName.startsWith("raw/")) {
            notes += "raw full-scene photo (unmasked); small labels — most fields optional"
        }
        if (expected.negative) notes += "negative fixture (no label fields expected)"
        if (!expected.notes.isNullOrBlank()) notes += expected.notes

        val baseline = toVariantReport(
            variant = "baseline",
            requiredVariant = true,
            ocrLines = ocr.lines.map { it.text },
            fields = fields,
            expected = expected,
            allow = allow,
            imageKey = fileName,
            hardFailures = hardFailures,
            extraNotes = notes,
        )

        // Robustness only on the original bottle/group crop set to keep emulator time bounded.
        val robustness = if (shouldRunRobustness(fileName)) {
            listOf(
                "rotate_7deg" to LabelScanE2eHarness.rotateJpeg(jpeg, 7f),
                "downscale_1280x720" to LabelScanE2eHarness.downscaleToFrame(jpeg),
                "mild_blur" to LabelScanE2eHarness.mildBlurJpeg(jpeg),
            ).map { (name, bytes) ->
                val (rOcr, rFields) = LabelScanE2eHarness.runSingleLabel(bytes)
                toVariantReport(
                    variant = name,
                    requiredVariant = false,
                    ocrLines = rOcr.lines.map { it.text },
                    fields = rFields,
                    expected = expected,
                    allow = emptySet(),
                    imageKey = fileName,
                    hardFailures = null,
                )
            }
        } else {
            emptyList()
        }

        return ImageReport(
            image = fileName,
            kind = kindOverride ?: when {
                expected.negative -> "negative"
                else -> "single"
            },
            baseline = baseline,
            robustness = robustness,
        )
    }

    private suspend fun evaluateSequence(
        name: String,
        seq: ExpectedSequence,
        hardFailures: MutableList<String>,
    ): SequenceReport {
        val allow = knownFailures["sequence:$name"].orEmpty().toSet() +
            knownFailures[name].orEmpty().toSet()
        val dict = WineLabelDictionary.peek()
        val session = LabelScanSession(dictionary = dict, minStableHits = 2, minFramesBeforeAutoFinish = 3)
        val notes = mutableListOf<String>()
        val allLines = mutableListOf<String>()
        val frameOcrTexts = mutableListOf<String>()
        for ((idx, frameName) in seq.images.withIndex()) {
            val jpeg = LabelScanE2eHarness.jpegFromAssets(assetContext, frameName)
            val ocr = LabelScanE2eHarness.recognizeJpeg(jpeg)
            val upright = OcrUprightNormalizer.forReading(ocr)
            val frameText = upright.lines.joinToString("\n") { it.text }
            frameOcrTexts += frameText
            allLines += "[$frameName] " + upright.lines.joinToString(" | ") { it.text }
            val metrics = FrameMetrics(
                brightness = 0.55f,
                glareRatio = 0.02f,
                sharpness = 0.95f,
                meanRelativeHeight = upright.lines.map { it.relativeHeight }.let { list ->
                    if (list.isEmpty()) 0f else list.sum() / list.size
                },
                lineCount = upright.lines.size,
                textCoverage = 0.25f,
            )
            session.acceptFrame(upright, metrics, jpeg, nowMs = idx * 50L)
        }
        session.forceFinish()
        val fields = session.fields
        val expected = LabelScanE2eMatcher.combinedAsLabel(seq.combined).copy(producer = seq.producer)
        val checks = LabelScanE2eMatcher.compare(expected, fields, allow)
        recordHardFailures("sequence:$name", null, checks, hardFailures)
        val classChecks = LabelScanE2eMatcher.classificationChecks(
            label = expected,
            fields = fields,
            allowlisted = allow,
            extraProducer = seq.producer,
        )
        recordClassificationFailures("sequence:$name", classChecks, hardFailures)
        notes += classChecks.map { c ->
            if (c.ok) c.detail else if (c.allowlisted) "allowlisted ${c.rule}: ${c.detail}" else c.detail
        }
        notes += "fed ${seq.images.size} frames in rotation order into LabelScanSession"

        // CatalogMatch top-1 among decoys, using merged sequence OCR (not a single
        // producer-only frame, which can outscore the estate name).
        val expectedCatalogId = E2eFixtureCatalog.expectedSequenceId(name)
        val uniqueMerged = frameOcrTexts
            .flatMap { it.lines() }
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .joinToString("\n")
        val catalogQuery = listOf(uniqueMerged, fields.rawText)
            .filter { it.isNotBlank() }
            .joinToString("\n")
        // Rank merged OCR and each frame; take the best score per catalog id.
        // threshold=0 so a noisy bag still yields a top-1 among decoys (default
        // 0.28 can drop every candidate on garbled ML Kit sequence OCR).
        val queries = (listOf(catalogQuery) + frameOcrTexts)
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
        val bestById = linkedMapOf<String, CatalogMatchCandidate>()
        for (q in queries) {
            for (c in catalogIndex.rank(
                ocrText = q,
                limit = 5,
                threshold = 0f,
                dictionary = WineLabelDictionary.peek(),
            )) {
                val prev = bestById[c.entry.id]
                if (prev == null || c.score > prev.score) {
                    bestById[c.entry.id] = c
                }
            }
        }
        val ranked = bestById.values.sortedByDescending { it.score }.take(5)
        val top = ranked.firstOrNull()
        val catalogOk = top?.entry?.id == expectedCatalogId
        val catalogAllow = "catalog_top1" in allow
        notes += "catalog top=${top?.entry?.id ?: "—"} score=${top?.score} " +
            "expected=$expectedCatalogId " +
            "ranked=${ranked.joinToString { "${it.entry.id}=${"%.3f".format(it.score)}" }}"
        if (!catalogOk && !catalogAllow) {
            hardFailures += "sequence:$name catalog_top1 expected=$expectedCatalogId " +
                "found=${top?.entry?.id} score=${top?.score}"
        } else if (!catalogOk && catalogAllow) {
            notes += "allowlisted catalog_top1"
        }

        val mergedOcrLines = frameOcrTexts
            .flatMap { it.lines() }
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
        return SequenceReport(
            name = name,
            frames = seq.images,
            fieldChecks = checks,
            classificationChecks = classChecks,
            requiredPassed = checks.count { it.required && it.match },
            requiredFailed = checks.count { it.required && !it.match && !it.allowlisted },
            requiredAllowlisted = checks.count { it.allowlisted },
            found = LabelScanE2eMatcher.foundMap(fields),
            fieldClassification = LabelScanE2eMatcher.fieldClassification(fields),
            rawOcrLines = mergedOcrLines,
            catalogTopId = top?.entry?.id,
            catalogTopScore = top?.score,
            catalogExpectedId = expectedCatalogId,
            catalogOk = catalogOk,
            notes = notes + allLines.take(12),
        )
    }

    private fun evaluateLestageBarcodes(hardFailures: MutableList<String>) {
        val expected = E2eFixtureCatalog.LESTAGE_EAN
        require(EanCodes.isValidEan13(expected)) { "fixture EAN must be valid EAN-13" }
        for (fileName in E2eFixtureCatalog.LESTAGE_BACK_VIEWS) {
            val allow = knownFailures[fileName].orEmpty().toSet()
            val jpeg = LabelScanE2eHarness.jpegFromAssets(assetContext, fileName)
            val found = LabelScanE2eHarness.scanBarcode(jpeg)
            val match = found == expected
            val allowlisted = !match && ("barcode" in allow || "ean" in allow)
            barcodeReports += BarcodeReport(
                image = fileName,
                expectedEan = expected,
                foundEan = found,
                match = match,
                allowlisted = allowlisted,
            )
            if (!match && !allowlisted) {
                hardFailures += "$fileName barcode expected=$expected found=${found ?: "null"}"
            }
        }
        // Also try raw back views when present (same EAN, harder scene).
        for (fileName in E2eFixtureCatalog.LESTAGE_BACK_VIEWS.map { "raw/$it" }) {
            val allow = knownFailures[fileName].orEmpty().toSet()
            val jpeg = runCatching {
                LabelScanE2eHarness.jpegFromAssets(assetContext, fileName)
            }.getOrNull() ?: continue
            val found = LabelScanE2eHarness.scanBarcode(jpeg)
            val match = found == expected
            val allowlisted = !match && ("barcode" in allow || "ean" in allow)
            barcodeReports += BarcodeReport(
                image = fileName,
                expectedEan = expected,
                foundEan = found,
                match = match,
                allowlisted = allowlisted,
            )
            if (!match && !allowlisted) {
                hardFailures += "$fileName barcode expected=$expected found=${found ?: "null"}"
            }
        }
    }

    private suspend fun evaluateGroup(
        fileName: String,
        group: ExpectedGroup,
        allow: Set<String>,
        hardFailures: MutableList<String>,
        kindOverride: String? = null,
    ): ImageReport {
        val jpeg = LabelScanE2eHarness.jpegFromAssets(assetContext, fileName)
        val (ocr, session) = LabelScanE2eHarness.runGroup(jpeg)
        val drafts = session.drafts()
        val notes = mutableListOf<String>()
        if (fileName.startsWith("raw/")) {
            notes += "raw full-scene group photo (unmasked)"
        }
        if (drafts.isEmpty()) {
            notes += "GroupPhotoSession produced 0 bottle drafts from BottleGrouper"
        }
        if (drafts.size != group.labels.size) {
            notes += "Grouped ${drafts.size} bottle(s); expected ${group.labels.size} (order-independent match)"
        }

        val usedDraftIds = mutableSetOf<String>()
        val bottleReports = mutableListOf<GroupBottleReport>()

        for (expected in group.labels) {
            val bottleAllow = allowForBottle(allow, expected.bottle)
            val best = drafts
                .filter { it.id !in usedDraftIds }
                .maxByOrNull { LabelScanE2eMatcher.scoreOverlap(expected, it.fields) }
            if (best == null || LabelScanE2eMatcher.scoreOverlap(expected, best.fields) <= 0) {
                val fallbackFields = LabelScanE2eHarness.parseViaSession(ocr, jpeg)
                bottleReports += GroupBottleReport(
                    expectedBottle = expected.bottle,
                    matchedBy = "unmatched_group_fallback_whole_image",
                    baseline = toVariantReport(
                        variant = "baseline",
                        requiredVariant = true,
                        ocrLines = ocr.lines.map { it.text },
                        fields = fallbackFields,
                        expected = expected,
                        allow = bottleAllow,
                        imageKey = fileName,
                        hardFailures = hardFailures,
                        extraNotes = notes + "No BottleGrouper draft matched bottle ${expected.bottle}",
                    ),
                )
                continue
            }
            usedDraftIds += best.id
            bottleReports += GroupBottleReport(
                expectedBottle = expected.bottle,
                matchedBy = "draft:${best.id}",
                baseline = toVariantReport(
                    variant = "baseline",
                    requiredVariant = true,
                    ocrLines = best.ocr.lines.map { it.text },
                    fields = best.fields,
                    expected = expected,
                    allow = bottleAllow,
                    imageKey = fileName,
                    hardFailures = hardFailures,
                    extraNotes = notes,
                ),
            )
        }

        val allChecks = bottleReports.flatMap { it.baseline.fieldChecks }
        val allClass = bottleReports.flatMap { it.baseline.classificationChecks }
        val aggregate = ImageVariantReport(
            variant = "baseline",
            required = true,
            ocrEngine = LabelScanE2eHarness.engineState.active,
            rawOcrLines = ocr.lines.map { it.text },
            found = emptyMap(),
            fieldClassification = emptyMap(),
            fieldChecks = allChecks,
            classificationChecks = allClass,
            requiredPassed = allChecks.count { it.required && it.match },
            requiredFailed = allChecks.count { it.required && !it.match && !it.allowlisted },
            requiredAllowlisted = allChecks.count { it.allowlisted },
            optionalReported = allChecks.count { it.optional },
            notes = notes,
        )

        val robustness = if (shouldRunRobustness(fileName)) {
            listOf(
                "rotate_7deg" to LabelScanE2eHarness.rotateJpeg(jpeg, 7f),
                "downscale_1280x720" to LabelScanE2eHarness.downscaleToFrame(jpeg),
                "mild_blur" to LabelScanE2eHarness.mildBlurJpeg(jpeg),
            ).map { (name, bytes) ->
                val (rOcr, rSession) = LabelScanE2eHarness.runGroup(bytes)
                val draftFields = rSession.drafts().map { it.fields }
                val checks = group.labels.flatMap { exp ->
                    val best = draftFields.maxByOrNull { LabelScanE2eMatcher.scoreOverlap(exp, it) }
                        ?: WineLabelFields()
                    LabelScanE2eMatcher.compare(exp, best, emptySet())
                }
                ImageVariantReport(
                    variant = name,
                    required = false,
                    ocrEngine = LabelScanE2eHarness.engineState.active,
                    rawOcrLines = rOcr.lines.map { it.text },
                    found = emptyMap(),
                    fieldChecks = checks,
                    requiredPassed = checks.count { it.required && it.match },
                    requiredFailed = checks.count { it.required && !it.match },
                    requiredAllowlisted = 0,
                    optionalReported = checks.count { it.optional },
                    notes = listOf("group robustness — informational only"),
                )
            }
        } else {
            emptyList()
        }

        return ImageReport(
            image = fileName,
            kind = kindOverride ?: "group",
            baseline = aggregate,
            robustness = robustness,
            groupBottles = bottleReports,
        )
    }

    private fun shouldRunRobustness(fileName: String): Boolean =
        !fileName.startsWith("raw/") &&
            (fileName.startsWith("bottle") || fileName.startsWith("group"))

    private fun toVariantReport(
        variant: String,
        requiredVariant: Boolean,
        ocrLines: List<String>,
        fields: WineLabelFields,
        expected: ExpectedLabel,
        allow: Set<String>,
        imageKey: String,
        hardFailures: MutableList<String>?,
        extraNotes: List<String> = emptyList(),
    ): ImageVariantReport {
        val checks = LabelScanE2eMatcher.compare(expected, fields, allow)
        val classChecks = LabelScanE2eMatcher.classificationChecks(expected, fields, allow)
        if (requiredVariant && hardFailures != null) {
            recordHardFailures(imageKey, expected.bottle, checks, hardFailures)
            recordClassificationFailures(imageKey, classChecks, hardFailures)
        }
        val classNotes = classChecks.map { c ->
            when {
                c.ok -> c.detail
                c.allowlisted -> "allowlisted ${c.rule}: ${c.detail}"
                else -> "FAIL ${c.rule}: ${c.detail}"
            }
        }
        return ImageVariantReport(
            variant = variant,
            required = requiredVariant,
            ocrEngine = LabelScanE2eHarness.engineState.active,
            rawOcrLines = ocrLines,
            found = LabelScanE2eMatcher.foundMap(fields),
            fieldClassification = LabelScanE2eMatcher.fieldClassification(fields),
            fieldChecks = checks,
            classificationChecks = classChecks,
            requiredPassed = checks.count { it.required && it.match },
            requiredFailed = checks.count { it.required && !it.match && !it.allowlisted },
            requiredAllowlisted = checks.count { it.allowlisted },
            optionalReported = checks.count { it.optional },
            notes = extraNotes + classNotes,
        )
    }

    private fun recordClassificationFailures(
        image: String,
        checks: List<ClassificationCheck>,
        hardFailures: MutableList<String>,
    ) {
        for (c in checks) {
            if (!c.ok && !c.allowlisted) {
                hardFailures += "$image classification ${c.rule}: ${c.detail}"
            }
        }
    }

    /** Allowlist entries may be `field` or `bottle:field` (e.g. `3:domain`). */
    private fun allowForBottle(allow: Set<String>, bottle: Int?): Set<String> {
        if (bottle == null) return allow
        return buildSet {
            for (entry in allow) {
                val parts = entry.split(':', limit = 2)
                when {
                    parts.size == 1 -> add(parts[0])
                    parts[0] == bottle.toString() -> add(parts[1])
                }
            }
        }
    }

    private fun recordHardFailures(
        image: String,
        bottle: Int?,
        checks: List<FieldCheck>,
        hardFailures: MutableList<String>,
    ) {
        for (c in checks) {
            if (c.required && !c.match && !c.allowlisted) {
                hardFailures += "$image bottle=${bottle ?: "-"} field=${c.field} " +
                    "expected=${c.expected} found=${c.found}"
            }
        }
    }

    private fun writeReports() {
        val engine = LabelScanE2eHarness.engineState
        val imageRequired = imageReports.sumOf { it.baseline.fieldChecks.count { c -> c.required } }
        val seqRequired = sequenceReports.sumOf { it.fieldChecks.count { c -> c.required } }
        val requiredPassed = imageReports.sumOf { it.baseline.requiredPassed } +
            sequenceReports.sumOf { it.requiredPassed }
        val requiredFailedHard = imageReports.sumOf { it.baseline.requiredFailed } +
            sequenceReports.sumOf { it.requiredFailed }
        val requiredAllowlisted = imageReports.sumOf { it.baseline.requiredAllowlisted } +
            sequenceReports.sumOf { it.requiredAllowlisted }
        val robustness = imageReports.flatMap { it.robustness }
        val report = E2eScanReport(
            generatedAtEpochMs = System.currentTimeMillis(),
            ocrEnginePrimary = engine.primary,
            ocrEngineFallbackUsed = engine.fallbackUsed,
            ocrFallbackReason = engine.fallbackReason,
            images = imageReports.toList(),
            sequences = sequenceReports.toList(),
            barcodes = barcodeReports.toList(),
            summary = ReportSummary(
                images = imageReports.size,
                requiredChecks = imageRequired + seqRequired,
                requiredPassed = requiredPassed,
                requiredFailedHard = requiredFailedHard,
                requiredAllowlisted = requiredAllowlisted,
                robustnessVariants = robustness.size,
                robustnessPassed = robustness.count {
                    it.requiredFailed == 0 && it.fieldChecks.any { c -> c.required }
                },
                sequences = sequenceReports.size,
                barcodes = barcodeReports.size,
                barcodesMatched = barcodeReports.count { it.match },
                catalogSequencesOk = sequenceReports.count { it.catalogOk },
            ),
        )

        val jsonText = json.encodeToString(report)
        val mdText = renderMarkdown(report)
        // Always write to internal filesDir so `adb shell run-as … cat files/…` works.
        val internal = context.filesDir.also { it.mkdirs() }
        File(internal, "e2e-scan-report.json").writeText(jsonText)
        File(internal, "e2e-scan-report.md").writeText(mdText)
        context.getExternalFilesDir(null)?.let { ext ->
            ext.mkdirs()
            File(ext, "e2e-scan-report.json").writeText(jsonText)
            File(ext, "e2e-scan-report.md").writeText(mdText)
            Log.i(TAG, "Wrote e2e reports to ${ext.absolutePath}")
        }
        // Device path passed via testInstrumentationRunnerArguments (pulled by CI script).
        runCatching {
            val extra = InstrumentationRegistry.getArguments().getString("additionalTestOutputDir")
            if (!extra.isNullOrBlank()) {
                val extraDir = File(extra).also { it.mkdirs() }
                File(extraDir, "e2e-scan-report.json").writeText(jsonText)
                File(extraDir, "e2e-scan-report.md").writeText(mdText)
                Log.i(TAG, "Wrote e2e reports to additionalTestOutputDir ${extraDir.absolutePath}")
            }
        }.onFailure {
            Log.w(TAG, "additionalTestOutputDir write failed: ${it.message}")
        }
        // Best-effort world-readable mirror (may fail without storage permission on API 30+).
        runCatching {
            val publicDir = File("/sdcard/Download/vincent-e2e")
            publicDir.mkdirs()
            File(publicDir, "e2e-scan-report.json").writeText(jsonText)
            File(publicDir, "e2e-scan-report.md").writeText(mdText)
            Log.i(TAG, "Also wrote e2e reports to ${publicDir.absolutePath}")
        }.onFailure {
            Log.w(TAG, "Could not mirror e2e reports to /sdcard/Download: ${it.message}")
        }
        // Logcat mirror so CI can recover the report even when adb pull misses.
        dumpReportToLogcat(jsonText)
        Log.i(TAG, "Wrote e2e reports to ${internal.absolutePath}")
    }

    private fun dumpReportToLogcat(jsonText: String) {
        val marker = "E2E_SCAN_REPORT_B64"
        val encoded = android.util.Base64.encodeToString(
            jsonText.toByteArray(Charsets.UTF_8),
            android.util.Base64.NO_WRAP,
        )
        val chunk = 3000
        val total = (encoded.length + chunk - 1) / chunk
        Log.i(TAG, "$marker BEGIN chunks=$total bytes=${jsonText.length}")
        var i = 0
        var part = 0
        while (i < encoded.length) {
            val end = minOf(i + chunk, encoded.length)
            Log.i(TAG, "$marker $part/$total ${encoded.substring(i, end)}")
            i = end
            part++
        }
        Log.i(TAG, "$marker END chunks=$total")
    }

    private fun renderMarkdown(report: E2eScanReport): String = buildString {
        appendLine("# Vincent label-scan e2e report")
        appendLine()
        appendLine("- OCR primary: `${report.ocrEnginePrimary}`")
        appendLine("- OCR active: `${LabelScanE2eHarness.engineState.active}`")
        appendLine("- Fallback used: ${report.ocrEngineFallbackUsed}")
        if (report.ocrFallbackReason != null) {
            appendLine("- Fallback reason: ${report.ocrFallbackReason}")
        }
        val cropImages = report.images.filter { !it.image.startsWith("raw/") }
        val rawImages = report.images.filter { it.image.startsWith("raw/") }
        appendLine(
            "- Summary: required ${report.summary.requiredPassed}/" +
                "${report.summary.requiredChecks} passed; " +
                "hard fails ${report.summary.requiredFailedHard}; " +
                "allowlisted ${report.summary.requiredAllowlisted}; " +
                "sequences ${report.summary.sequences}; " +
                "raw photos ${rawImages.size}; " +
                "barcodes ${report.summary.barcodesMatched}/${report.summary.barcodes}; " +
                "catalog top-1 ${report.summary.catalogSequencesOk}/${report.summary.sequences}",
        )
        appendLine()
        appendLine("## Crop fixtures")
        appendLine()
        appendLine("| Image | Kind | Required pass | Required fail | Allowlisted | Notes |")
        appendLine("|---|---|---:|---:|---:|---|")
        for (img in cropImages) {
            val notes = img.baseline.notes.joinToString("; ").ifBlank { "—" }
            appendLine(
                "| `${img.image}` | ${img.kind} | ${img.baseline.requiredPassed} | " +
                    "${img.baseline.requiredFailed} | ${img.baseline.requiredAllowlisted} | $notes |",
            )
        }
        if (rawImages.isNotEmpty()) {
            appendLine()
            appendLine("## Raw full-scene photos")
            appendLine()
            appendLine("| Image | Kind | Required pass | Required fail | Allowlisted | Notes |")
            appendLine("|---|---|---:|---:|---:|---|")
            for (img in rawImages) {
                val notes = img.baseline.notes.joinToString("; ").ifBlank { "—" }
                appendLine(
                    "| `${img.image}` | ${img.kind} | ${img.baseline.requiredPassed} | " +
                        "${img.baseline.requiredFailed} | ${img.baseline.requiredAllowlisted} | $notes |",
                )
            }
        }
        if (report.sequences.isNotEmpty()) {
            appendLine()
            appendLine("## Rotation sequences")
            appendLine()
            appendLine("| Sequence | Frames | Required pass | Required fail | Allowlisted | Found |")
            appendLine("|---|---:|---:|---:|---:|---|")
            for (s in report.sequences) {
                val found = s.found.entries.joinToString(", ") { "${it.key}=${it.value ?: "—"}" }
                appendLine(
                    "| `${s.name}` | ${s.frames.size} | ${s.requiredPassed} | " +
                        "${s.requiredFailed} | ${s.requiredAllowlisted} | $found |",
                )
                appendLine(
                    "- CatalogMatch top-1: `${s.catalogTopId ?: "—"}` " +
                        "(score=${s.catalogTopScore}) expected=`${s.catalogExpectedId}` " +
                        "ok=${s.catalogOk}",
                )
                if (s.fieldClassification.isNotEmpty()) {
                    appendLine()
                    appendLine("Classification for `${s.name}`: " +
                        s.fieldClassification.values.joinToString("; "))
                }
                if (s.classificationChecks.isNotEmpty()) {
                    for (c in s.classificationChecks) {
                        appendLine(
                            "- `${c.rule}` ok=${c.ok} allowlisted=${c.allowlisted}: ${c.detail}",
                        )
                    }
                }
            }
        }
        if (report.barcodes.isNotEmpty()) {
            appendLine()
            appendLine("## Barcodes (Lestage back labels → EAN ${E2eFixtureCatalog.LESTAGE_EAN})")
            appendLine()
            appendLine("| Image | Expected | Found | Match | Allowlisted |")
            appendLine("|---|---|---|---|---|")
            for (b in report.barcodes) {
                appendLine(
                    "| `${b.image}` | `${b.expectedEan}` | `${b.foundEan ?: "—"}` | " +
                        "${b.match} | ${b.allowlisted} |",
                )
            }
        }
        appendLine()
        for (img in report.images) {
            appendLine("### `${img.image}`")
            appendLine()
            val checks = if (img.kind == "group") {
                img.groupBottles.flatMap { b ->
                    b.baseline.fieldChecks.map { c -> b.expectedBottle to c }
                }
            } else {
                img.baseline.fieldChecks.map { null to it }
            }
            appendLine("| Bottle | Field | Expected | Found (classified) | Confidence | Status |")
            appendLine("|---|---|---|---|---|---|")
            for ((bottle, c) in checks) {
                appendLine(
                    "| ${bottle ?: "—"} | ${c.field} | ${c.expected ?: "null"} | " +
                        "${c.found ?: "—"} | ${c.confidence ?: "—"} | `${c.status}` |",
                )
            }
            if (img.baseline.fieldClassification.isNotEmpty()) {
                appendLine()
                appendLine("Field classification (parser assignment):")
                appendLine()
                for ((k, v) in img.baseline.fieldClassification) {
                    appendLine("- $v")
                }
            }
            val classChecks = if (img.kind.contains("group")) {
                img.groupBottles.flatMap { it.baseline.classificationChecks }
            } else {
                img.baseline.classificationChecks
            }
            if (classChecks.isNotEmpty()) {
                appendLine()
                appendLine("Classification / negative asserts:")
                appendLine()
                appendLine("| Rule | OK | Allowlisted | Detail |")
                appendLine("|---|---|---|---|")
                for (c in classChecks) {
                    appendLine(
                        "| `${c.rule}` | ${c.ok} | ${c.allowlisted} | ${c.detail} |",
                    )
                }
            }
            if (img.baseline.notes.isNotEmpty()) {
                appendLine()
                appendLine("Notes: " + img.baseline.notes.joinToString("; "))
            }
            appendLine()
            appendLine("Raw OCR lines (baseline) — what ML Kit read:")
            appendLine()
            appendLine("```")
            if (img.baseline.rawOcrLines.isEmpty()) appendLine("(none)")
            else img.baseline.rawOcrLines.forEach { appendLine(it) }
            appendLine("```")
            appendLine()
            if (img.robustness.isNotEmpty()) {
                appendLine("Robustness (informational, not required):")
                appendLine()
                appendLine("| Variant | Required-equivalent pass | Misses |")
                appendLine("|---|---:|---|")
                for (r in img.robustness) {
                    val misses = r.fieldChecks
                        .filter { it.required && !it.match }
                        .joinToString(", ") { "${it.field}=${it.found ?: "∅"}" }
                        .ifBlank { "—" }
                    val pass = r.fieldChecks.count { it.required && it.match }
                    val total = r.fieldChecks.count { it.required }
                    appendLine("| ${r.variant} | $pass/$total | $misses |")
                }
                appendLine()
            }
        }
    }

    private fun loadExpectedRoot(): Map<String, kotlinx.serialization.json.JsonElement> {
        val text = assets.open("e2e-labels/expected.json").bufferedReader().use { it.readText() }
        return json.decodeFromString(text)
    }

    private fun loadKnownFailures(): KnownFailures {
        return try {
            val text = assets.open("e2e-labels/known-failures.json").bufferedReader().use { it.readText() }
            json.decodeFromString(text)
        } catch (_: Exception) {
            emptyMap()
        }
    }

    companion object {
        private const val TAG = "LabelScanE2e"
        private val NON_IMAGE_KEYS = setOf("sequence", "raw")
    }
}
