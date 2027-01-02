package fr.geoking.vincent.ai.e2e

import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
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

    private lateinit var knownFailures: KnownFailures
    private val imageReports = mutableListOf<ImageReport>()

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
            for ((fileName, element) in expectedRoot) {
                val allow = knownFailures[fileName].orEmpty().toSet()
                if (element is JsonObject && element.containsKey("labels")) {
                    val group = json.decodeFromJsonElement<ExpectedGroup>(element)
                    val report = evaluateGroup(fileName, group, allow, hardFailures)
                    imageReports += report
                } else {
                    val label = json.decodeFromJsonElement<ExpectedLabel>(element)
                    val report = evaluateSingle(fileName, label, allow, hardFailures)
                    imageReports += report
                }
            }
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
    ): ImageReport {
        val jpeg = LabelScanE2eHarness.jpegFromAssets(
            InstrumentationRegistry.getInstrumentation().context,
            fileName,
        )
        val (ocr, fields) = LabelScanE2eHarness.runSingleLabel(jpeg)
        val baseline = toVariantReport(
            variant = "baseline",
            requiredVariant = true,
            ocrLines = ocr.lines.map { it.text },
            fields = fields,
            expected = expected,
            allow = allow,
            imageKey = fileName,
            hardFailures = hardFailures,
        )

        val robustness = listOf(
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

        return ImageReport(
            image = fileName,
            kind = "single",
            baseline = baseline,
            robustness = robustness,
        )
    }

    private suspend fun evaluateGroup(
        fileName: String,
        group: ExpectedGroup,
        allow: Set<String>,
        hardFailures: MutableList<String>,
    ): ImageReport {
        val jpeg = LabelScanE2eHarness.jpegFromAssets(
            InstrumentationRegistry.getInstrumentation().context,
            fileName,
        )
        val (ocr, session) = LabelScanE2eHarness.runGroup(jpeg)
        val drafts = session.drafts()
        val notes = mutableListOf<String>()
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
                // No geometric group matched — try whole-image session parse as diagnostic only.
                val fallbackFields = LabelScanE2eHarness.parseViaSession(ocr, jpeg)
                val checks = LabelScanE2eMatcher.compare(expected, fallbackFields, bottleAllow)
                recordHardFailures(fileName, expected.bottle, checks, hardFailures)
                bottleReports += GroupBottleReport(
                    expectedBottle = expected.bottle,
                    matchedBy = "unmatched_group_fallback_whole_image",
                    baseline = ImageVariantReport(
                        variant = "baseline",
                        required = true,
                        ocrEngine = LabelScanE2eHarness.engineState.active,
                        rawOcrLines = ocr.lines.map { it.text },
                        found = LabelScanE2eMatcher.foundMap(fallbackFields),
                        fieldChecks = checks,
                        requiredPassed = checks.count { it.required && it.match },
                        requiredFailed = checks.count { it.required && !it.match && !it.allowlisted },
                        requiredAllowlisted = checks.count { it.allowlisted },
                        optionalReported = checks.count { it.optional },
                        notes = notes + "No BottleGrouper draft matched bottle ${expected.bottle}",
                    ),
                )
                continue
            }
            usedDraftIds += best.id
            val checks = LabelScanE2eMatcher.compare(expected, best.fields, bottleAllow)
            recordHardFailures(fileName, expected.bottle, checks, hardFailures)
            bottleReports += GroupBottleReport(
                expectedBottle = expected.bottle,
                matchedBy = "draft:${best.id}",
                baseline = ImageVariantReport(
                    variant = "baseline",
                    required = true,
                    ocrEngine = LabelScanE2eHarness.engineState.active,
                    rawOcrLines = best.ocr.lines.map { it.text },
                    found = LabelScanE2eMatcher.foundMap(best.fields),
                    fieldChecks = checks,
                    requiredPassed = checks.count { it.required && it.match },
                    requiredFailed = checks.count { it.required && !it.match && !it.allowlisted },
                    requiredAllowlisted = checks.count { it.allowlisted },
                    optionalReported = checks.count { it.optional },
                    notes = notes,
                ),
            )
        }

        // Aggregate baseline for the image-level summary table.
        val allChecks = bottleReports.flatMap { it.baseline.fieldChecks }
        val aggregate = ImageVariantReport(
            variant = "baseline",
            required = true,
            ocrEngine = LabelScanE2eHarness.engineState.active,
            rawOcrLines = ocr.lines.map { it.text },
            found = emptyMap(),
            fieldChecks = allChecks,
            requiredPassed = allChecks.count { it.required && it.match },
            requiredFailed = allChecks.count { it.required && !it.match && !it.allowlisted },
            requiredAllowlisted = allChecks.count { it.allowlisted },
            optionalReported = allChecks.count { it.optional },
            notes = notes,
        )

        // Informational robustness on the whole group frame (not required).
        val robustness = listOf(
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

        return ImageReport(
            image = fileName,
            kind = "group",
            baseline = aggregate,
            robustness = robustness,
            groupBottles = bottleReports,
        )
    }

    private fun toVariantReport(
        variant: String,
        requiredVariant: Boolean,
        ocrLines: List<String>,
        fields: WineLabelFields,
        expected: ExpectedLabel,
        allow: Set<String>,
        imageKey: String,
        hardFailures: MutableList<String>?,
    ): ImageVariantReport {
        val checks = LabelScanE2eMatcher.compare(expected, fields, allow)
        if (requiredVariant && hardFailures != null) {
            recordHardFailures(imageKey, expected.bottle, checks, hardFailures)
        }
        return ImageVariantReport(
            variant = variant,
            required = requiredVariant,
            ocrEngine = LabelScanE2eHarness.engineState.active,
            rawOcrLines = ocrLines,
            found = LabelScanE2eMatcher.foundMap(fields),
            fieldChecks = checks,
            requiredPassed = checks.count { it.required && it.match },
            requiredFailed = checks.count { it.required && !it.match && !it.allowlisted },
            requiredAllowlisted = checks.count { it.allowlisted },
            optionalReported = checks.count { it.optional },
        )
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
        val requiredChecks = imageReports.sumOf { it.baseline.fieldChecks.count { c -> c.required } }
        val requiredPassed = imageReports.sumOf { it.baseline.requiredPassed }
        val requiredFailedHard = imageReports.sumOf { it.baseline.requiredFailed }
        val requiredAllowlisted = imageReports.sumOf { it.baseline.requiredAllowlisted }
        val robustness = imageReports.flatMap { it.robustness }
        val report = E2eScanReport(
            generatedAtEpochMs = System.currentTimeMillis(),
            ocrEnginePrimary = engine.primary,
            ocrEngineFallbackUsed = engine.fallbackUsed,
            ocrFallbackReason = engine.fallbackReason,
            images = imageReports.toList(),
            summary = ReportSummary(
                images = imageReports.size,
                requiredChecks = requiredChecks,
                requiredPassed = requiredPassed,
                requiredFailedHard = requiredFailedHard,
                requiredAllowlisted = requiredAllowlisted,
                robustnessVariants = robustness.size,
                robustnessPassed = robustness.count { it.requiredFailed == 0 && it.fieldChecks.any { c -> c.required } },
            ),
        )

        val dir = reportDir()
        dir.mkdirs()
        val jsonFile = File(dir, "e2e-scan-report.json")
        val mdFile = File(dir, "e2e-scan-report.md")
        jsonFile.writeText(json.encodeToString(report))
        mdFile.writeText(renderMarkdown(report))
        // Also mirror under external files for easy adb pull.
        context.getExternalFilesDir(null)?.let { ext ->
            File(ext, "e2e-scan-report.json").writeText(jsonFile.readText())
            File(ext, "e2e-scan-report.md").writeText(mdFile.readText())
        }
        Log.i(TAG, "Wrote e2e reports to ${jsonFile.absolutePath}")
    }

    private fun reportDir(): File {
        // Prefer a world-pullable location on emulators (no run-as required when using
        // external storage of the target app).
        val ext = context.getExternalFilesDir(null)
        if (ext != null) return ext
        return context.filesDir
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
        appendLine(
            "- Summary: required ${report.summary.requiredPassed}/" +
                "${report.summary.requiredChecks} passed; " +
                "hard fails ${report.summary.requiredFailedHard}; " +
                "allowlisted ${report.summary.requiredAllowlisted}",
        )
        appendLine()
        appendLine("## Per-image required fields")
        appendLine()
        appendLine("| Image | Kind | Required pass | Required fail | Allowlisted | Notes |")
        appendLine("|---|---|---:|---:|---:|---|")
        for (img in report.images) {
            val notes = img.baseline.notes.joinToString("; ").ifBlank { "—" }
            appendLine(
                "| `${img.image}` | ${img.kind} | ${img.baseline.requiredPassed} | " +
                    "${img.baseline.requiredFailed} | ${img.baseline.requiredAllowlisted} | $notes |",
            )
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
            appendLine("| Bottle | Field | Expected | Found | Status |")
            appendLine("|---|---|---|---|---|")
            for ((bottle, c) in checks) {
                appendLine(
                    "| ${bottle ?: "—"} | ${c.field} | ${c.expected ?: "null"} | " +
                        "${c.found ?: "—"} | `${c.status}` |",
                )
            }
            appendLine()
            appendLine("Raw OCR lines (baseline):")
            appendLine()
            appendLine("```")
            val lines = when {
                img.kind == "group" -> img.baseline.rawOcrLines
                else -> img.baseline.rawOcrLines
            }
            if (lines.isEmpty()) appendLine("(none)") else lines.forEach { appendLine(it) }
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
    }
}
