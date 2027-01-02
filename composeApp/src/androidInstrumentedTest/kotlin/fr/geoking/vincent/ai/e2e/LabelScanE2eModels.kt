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
    /** Producer printed on the label; must NOT be parsed as domain. */
    val producer: String? = null,
    /** Capsule / no-label fixture: all wine fields must stay empty. */
    val negative: Boolean = false,
    val notes: String? = null,
)

@Serializable
data class ExpectedGroup(
    val width: Int? = null,
    val height: Int? = null,
    val labels: List<ExpectedLabel> = emptyList(),
)

@Serializable
data class ExpectedSequenceCombined(
    val domain: String? = null,
    val cuvee: String? = null,
    val appellation: String? = null,
    val grape: String? = null,
    val vintage: String? = null,
)

@Serializable
data class ExpectedSequence(
    val description: String = "",
    val images: List<String> = emptyList(),
    val combined: ExpectedSequenceCombined = ExpectedSequenceCombined(),
    val producer: String? = null,
    val additionalImages: List<String> = emptyList(),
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
    /** Parser confidence for the classified field, when available. */
    val confidence: String? = null,
)

/** Explicit misclassification / negative-field assert (domain vs producer vs appellation…). */
@Serializable
data class ClassificationCheck(
    val rule: String,
    val ok: Boolean,
    val detail: String,
    val allowlisted: Boolean = false,
)

@Serializable
data class ImageVariantReport(
    val variant: String,
    val required: Boolean,
    val ocrEngine: String,
    val rawOcrLines: List<String>,
    val found: Map<String, String?>,
    /** Human-readable “OCR → classified field” summary for the report. */
    val fieldClassification: Map<String, String> = emptyMap(),
    val fieldChecks: List<FieldCheck>,
    val classificationChecks: List<ClassificationCheck> = emptyList(),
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
data class SequenceReport(
    val name: String,
    val frames: List<String>,
    val fieldChecks: List<FieldCheck>,
    val classificationChecks: List<ClassificationCheck> = emptyList(),
    val requiredPassed: Int,
    val requiredFailed: Int,
    val requiredAllowlisted: Int,
    val found: Map<String, String?>,
    val fieldClassification: Map<String, String> = emptyMap(),
    /** Distinct merged OCR lines across sequence frames (for ML Kit score packs). */
    val rawOcrLines: List<String> = emptyList(),
    val catalogTopId: String? = null,
    val catalogTopScore: Float? = null,
    val catalogExpectedId: String? = null,
    val catalogOk: Boolean = false,
    val notes: List<String> = emptyList(),
)

@Serializable
data class BarcodeReport(
    val image: String,
    val expectedEan: String,
    val foundEan: String?,
    val match: Boolean,
    val allowlisted: Boolean = false,
)

@Serializable
data class E2eScanReport(
    val generatedAtEpochMs: Long,
    val ocrEnginePrimary: String,
    val ocrEngineFallbackUsed: Boolean,
    val ocrFallbackReason: String? = null,
    val images: List<ImageReport>,
    val sequences: List<SequenceReport> = emptyList(),
    val barcodes: List<BarcodeReport> = emptyList(),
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
    val sequences: Int = 0,
    val barcodes: Int = 0,
    val barcodesMatched: Int = 0,
    val catalogSequencesOk: Int = 0,
)

/** known-failures.json: image → list of required field names that may soft-fail. */
typealias KnownFailures = Map<String, List<String>>
