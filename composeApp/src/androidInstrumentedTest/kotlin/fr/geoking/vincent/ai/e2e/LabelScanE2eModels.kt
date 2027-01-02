package fr.geoking.vincent.ai.e2e

import kotlinx.serialization.Serializable

/** One expected bottle label (single image or one entry inside a group). */
@Serializable
data class ExpectedLabel(
    val bottle: Int? = null,
    val domain: String? = null,
    val cuvee: String? = null,
    val appellation: String? = null,
    val grape: String? = null,
    val vintage: String? = null,
    val optional: List<String> = emptyList(),
    val reliable: List<String> = emptyList(),
    val file: String? = null,
    val box: List<Float>? = null,
    val optionalReasons: Map<String, String> = emptyMap(),
    val width: Int? = null,
    val height: Int? = null,
)

@Serializable
data class ExpectedGroup(
    val width: Int? = null,
    val height: Int? = null,
    val labels: List<ExpectedLabel> = emptyList(),
)

/** Per-field comparison outcome written into the e2e report. */
@Serializable
data class FieldCheck(
    val field: String,
    val expected: String?,
    val found: String?,
    val required: Boolean,
    val optional: Boolean,
    val match: Boolean,
    val inventedNull: Boolean = false,
    val allowlisted: Boolean = false,
    val status: String,
)

@Serializable
data class ImageVariantReport(
    val variant: String,
    val required: Boolean,
    val ocrEngine: String,
    val rawOcrLines: List<String>,
    val found: Map<String, String?>,
    val fieldChecks: List<FieldCheck>,
    val requiredPassed: Int,
    val requiredFailed: Int,
    val requiredAllowlisted: Int,
    val optionalReported: Int,
    val notes: List<String> = emptyList(),
)

@Serializable
data class ImageReport(
    val image: String,
    val kind: String,
    val baseline: ImageVariantReport,
    val robustness: List<ImageVariantReport> = emptyList(),
    val groupBottles: List<GroupBottleReport> = emptyList(),
)

@Serializable
data class GroupBottleReport(
    val expectedBottle: Int?,
    val matchedBy: String,
    val baseline: ImageVariantReport,
)

@Serializable
data class E2eScanReport(
    val generatedAtEpochMs: Long,
    val ocrEnginePrimary: String,
    val ocrEngineFallbackUsed: Boolean,
    val ocrFallbackReason: String? = null,
    val images: List<ImageReport>,
    val summary: ReportSummary,
)

@Serializable
data class ReportSummary(
    val images: Int,
    val requiredChecks: Int,
    val requiredPassed: Int,
    val requiredFailedHard: Int,
    val requiredAllowlisted: Int,
    val robustnessVariants: Int,
    val robustnessPassed: Int,
)

/** known-failures.json: image → list of required field names that may soft-fail. */
typealias KnownFailures = Map<String, List<String>>
