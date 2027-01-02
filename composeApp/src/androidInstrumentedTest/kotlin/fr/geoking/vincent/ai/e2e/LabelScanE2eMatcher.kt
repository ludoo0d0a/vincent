package fr.geoking.vincent.ai.e2e

import fr.geoking.vincent.ai.WineLabelFields
import fr.geoking.vincent.ai.WineLabelNormalizer

object LabelScanE2eMatcher {

    private val FIELD_KEYS = listOf("domain", "cuvee", "appellation", "grape", "vintage")

    fun foundMap(fields: WineLabelFields): Map<String, String?> = mapOf(
        "domain" to fields.domain.value.trim().ifBlank { null },
        "cuvee" to fields.cuvee.value.trim().ifBlank { null },
        "appellation" to fields.appellation.value.trim().ifBlank { null },
        "grape" to fields.grapes.joinToString(", ").ifBlank { null },
        "vintage" to fields.vintage.value.trim()
            .takeIf { it.isNotBlank() && it != "NM" },
    )

    fun expectedValue(label: ExpectedLabel, field: String): String? = when (field) {
        "domain" -> label.domain
        "cuvee" -> label.cuvee
        "appellation" -> label.appellation
        "grape" -> label.grape
        "vintage" -> label.vintage
        else -> null
    }

    fun isOptional(label: ExpectedLabel, field: String): Boolean =
        field in label.optional

    fun isRequired(label: ExpectedLabel, field: String): Boolean {
        val expected = expectedValue(label, field)
        if (expected == null) return false
        if (isOptional(label, field)) return false
        return if (label.reliable.isNotEmpty()) field in label.reliable else true
    }

    fun valuesMatch(expected: String?, found: String?, field: String): Boolean {
        if (expected == null) return found.isNullOrBlank()
        if (found.isNullOrBlank()) return false
        if (field == "grape") return grapesMatch(expected, found)
        if (field == "vintage") {
            val e = expected.filter { it.isDigit() }
            val f = found.filter { it.isDigit() }
            return e.isNotEmpty() && e == f
        }
        if (WineLabelNormalizer.fuzzyMatch(expected, found)) return true
        val ef = WineLabelNormalizer.fold(expected)
        val ff = WineLabelNormalizer.fold(found)
        if (ef == ff) return true
        // Containment of folded words (OCR may drop a prefix like "Domaine de").
        if (ef.length >= 5 && (ff.contains(ef) || ef.contains(ff))) return true
        return WineLabelNormalizer.containsWords(found, expected) ||
            WineLabelNormalizer.containsWords(expected, found)
    }

    private fun grapesMatch(expected: String, found: String): Boolean {
        val expectedParts = expected.split(',', '/', ';')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        if (expectedParts.isEmpty()) return found.isBlank()
        val foundParts = found.split(',', '/', ';')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        // Every expected grape must match at least one found grape (order-independent).
        return expectedParts.all { exp ->
            foundParts.any { got -> valuesMatch(exp, got, "domain") } ||
                WineLabelNormalizer.containsWords(found, exp) ||
                WineLabelNormalizer.fuzzyMatch(exp, found)
        }
    }

    fun compare(
        label: ExpectedLabel,
        fields: WineLabelFields,
        allowlistedFields: Set<String>,
    ): List<FieldCheck> {
        val found = foundMap(fields)
        return FIELD_KEYS.map { field ->
            val expected = expectedValue(label, field)
            val got = found[field]
            val optional = isOptional(label, field)
            val inventedNull = expected == null && !got.isNullOrBlank()
            // Negative fixtures (capsule-only): inventing any field is a required failure.
            val required = if (label.negative && inventedNull) {
                true
            } else {
                isRequired(label, field)
            }
            val match = when {
                expected == null -> !inventedNull
                else -> valuesMatch(expected, got, field)
            }
            val allowlisted = required && !match && field in allowlistedFields
            val status = when {
                label.negative && inventedNull && allowlisted -> "negative_invented_allowlisted"
                label.negative && inventedNull -> "negative_invented_fail"
                label.negative && expected == null -> "negative_empty_ok"
                expected == null && inventedNull -> "invented_null_reported"
                expected == null -> "null_ok"
                match && required -> "required_pass"
                match && optional -> "optional_pass"
                match -> "pass"
                allowlisted -> "required_fail_allowlisted"
                required -> "required_fail"
                optional -> "optional_miss"
                else -> "miss"
            }
            FieldCheck(
                field = field,
                expected = expected,
                found = got,
                required = required,
                optional = optional,
                match = match || (expected == null && !inventedNull),
                inventedNull = inventedNull,
                allowlisted = allowlisted,
                status = status,
            )
        }
    }

    /** True when [producer] was wrongly taken as the domain (or cuvée). */
    fun producerMistakenAsDomain(producer: String?, fields: WineLabelFields): Boolean {
        if (producer.isNullOrBlank()) return false
        val domain = fields.domain.value
        val cuvee = fields.cuvee.value
        return valuesMatch(producer, domain, "domain") ||
            valuesMatch(producer, cuvee, "cuvee") ||
            WineLabelNormalizer.containsWords(domain, producer) ||
            WineLabelNormalizer.containsWords(cuvee, producer)
    }

    fun combinedAsLabel(combined: ExpectedSequenceCombined): ExpectedLabel = ExpectedLabel(
        domain = combined.domain,
        cuvee = combined.cuvee,
        appellation = combined.appellation,
        grape = combined.grape,
        vintage = combined.vintage,
        optional = emptyList(),
        reliable = listOfNotNull(
            combined.domain?.let { "domain" },
            combined.appellation?.let { "appellation" },
            combined.vintage?.let { "vintage" },
        ),
    )

    fun scoreOverlap(expected: ExpectedLabel, fields: WineLabelFields): Int {
        var score = 0
        for (field in FIELD_KEYS) {
            val exp = expectedValue(expected, field) ?: continue
            val got = foundMap(fields)[field]
            if (valuesMatch(exp, got, field)) score += if (isRequired(expected, field)) 3 else 1
        }
        return score
    }
}
