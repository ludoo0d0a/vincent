package fr.geoking.vincent.ai.e2e

import fr.geoking.vincent.ai.FieldConfidence
import fr.geoking.vincent.ai.WineLabelFields
import fr.geoking.vincent.ai.WineLabelNormalizer
import java.util.Calendar

object LabelScanE2eMatcher {

    private val FIELD_KEYS = listOf("domain", "cuvee", "appellation", "grape", "vintage")

    /** Marketing line that must never be classified as domain or cuvée. */
    private val GRAND_VIN_DE_BORDEAUX = "Grand Vin de Bordeaux"

    /** Appellation names that must never land in domain. */
    private val APPELLATIONS_NEVER_DOMAIN = listOf(
        "Pessac-Léognan",
        "Montagne-Saint-Émilion",
    )

    /**
     * Four-digit tokens that look like years but are volume / alcohol / capsule founding /
     * barcode debris — never a vintage.
     */
    private val IMPLAUSIBLE_VINTAGE_YEARS = setOf(
        750, 7500, // volume “750 ml”
        1300, 1400, 1314, 1414, // alcohol % debris
        1588, // capsule founding-style year on some Bordeaux bottles
    )

    fun foundMap(fields: WineLabelFields): Map<String, String?> = mapOf(
        "domain" to fields.domain.value.trim().ifBlank { null },
        "cuvee" to fields.cuvee.value.trim().ifBlank { null },
        "appellation" to fields.appellation.value.trim().ifBlank { null },
        "grape" to fields.grapes.joinToString(", ").ifBlank { null },
        "vintage" to fields.vintage.value.trim()
            .takeIf { it.isNotBlank() && it != "NM" },
    )

    /** Per-field value + confidence for the report (“what OCR was classified as”). */
    fun fieldClassification(fields: WineLabelFields): Map<String, String> {
        fun fmt(name: String, value: String, conf: FieldConfidence): String {
            val v = value.trim().ifBlank { "—" }
            return "$name=`$v` ($conf)"
        }
        return linkedMapOf(
            "domain" to fmt("domain", fields.domain.value, fields.domain.confidence),
            "cuvee" to fmt("cuvee", fields.cuvee.value, fields.cuvee.confidence),
            "appellation" to fmt(
                "appellation",
                fields.appellation.value,
                fields.appellation.confidence,
            ),
            "grape" to fmt(
                "grape",
                fields.grapes.joinToString(", "),
                fields.grapesConfidence,
            ),
            "vintage" to fmt("vintage", fields.vintage.value, fields.vintage.confidence),
            "region" to fmt("region", fields.region.value, fields.region.confidence),
            "alcohol" to "alcohol=${fields.alcohol.takeIf { it > 0.0 } ?: "—"}",
        )
    }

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
            val confidence = when (field) {
                "domain" -> fields.domain.confidence.name
                "cuvee" -> fields.cuvee.confidence.name
                "appellation" -> fields.appellation.confidence.name
                "grape" -> fields.grapesConfidence.name
                "vintage" -> fields.vintage.confidence.name
                else -> null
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
                confidence = confidence,
            )
        }
    }

    /**
     * Explicit negative / misclassification asserts stressed by the owner:
     * producer ≠ domain, Grand Vin de Bordeaux ≠ domain/cuvée, appellation ≠ domain,
     * implausible 4-digit numbers ≠ vintage.
     */
    fun classificationChecks(
        label: ExpectedLabel,
        fields: WineLabelFields,
        allowlisted: Set<String>,
        extraProducer: String? = null,
    ): List<ClassificationCheck> {
        val out = mutableListOf<ClassificationCheck>()
        val domain = fields.domain.value.trim()
        val cuvee = fields.cuvee.value.trim()
        val appellation = fields.appellation.value.trim()
        val vintage = fields.vintage.value.trim().takeIf { it.isNotBlank() && it != "NM" }

        val producer = label.producer?.takeIf { it.isNotBlank() } ?: extraProducer
        if (!producer.isNullOrBlank()) {
            val bad = producerMistakenAsDomain(producer, fields)
            val key = "producer_as_domain"
            out += ClassificationCheck(
                rule = key,
                ok = !bad,
                detail = if (bad) {
                    "'$producer' classified as domain=`${domain.ifBlank { "—" }}` " +
                        "and/or cuvee=`${cuvee.ifBlank { "—" }}` (must not)"
                } else {
                    "'$producer' not mistaken as domain/cuvee (ok)"
                },
                allowlisted = bad && (key in allowlisted || "producer" in allowlisted),
            )
        }

        // Grand Vin de Bordeaux must never be domain or cuvée.
        // Require the classified value itself to look like that marketing line —
        // do not treat short OCR debris (e.g. "rdeaux") as a match.
        for ((fieldName, value) in listOf("domain" to domain, "cuvee" to cuvee)) {
            if (value.isBlank()) continue
            val hit = fieldLooksLikeMarketingLine(GRAND_VIN_DE_BORDEAUX, value)
            val key = "grand_vin_as_$fieldName"
            out += ClassificationCheck(
                rule = key,
                ok = !hit,
                detail = if (hit) {
                    "'$GRAND_VIN_DE_BORDEAUX' classified as $fieldName=`$value` (must not)"
                } else {
                    "'$GRAND_VIN_DE_BORDEAUX' not used as $fieldName (ok)"
                },
                allowlisted = hit && key in allowlisted,
            )
        }

        // Owner rule: Pessac-Léognan / Montagne-Saint-Émilion go to appellation, never domain.
        val apps = APPELLATIONS_NEVER_DOMAIN
        for (app in apps) {
            if (domain.isBlank()) {
                out += ClassificationCheck(
                    rule = "appellation_as_domain",
                    ok = true,
                    detail = "appellation '$app' not present in domain (ok)",
                )
                continue
            }
            val domainIsApp = domainIsAppellation(app, domain)
            val domainIsExpectedEstate = !label.domain.isNullOrBlank() &&
                valuesMatch(label.domain, domain, "domain")
            val bad = domainIsApp && !domainIsExpectedEstate
            val key = "appellation_as_domain"
            out += ClassificationCheck(
                rule = key,
                ok = !bad,
                detail = if (bad) {
                    "appellation '$app' classified as domain=`$domain` " +
                        "(must stay in appellation=`${appellation.ifBlank { "—" }}`)"
                } else {
                    "appellation '$app' not used as domain (ok)"
                },
                allowlisted = bad && key in allowlisted,
            )
        }

        // Implausible 4-digit “vintages” (750 ml, 13/14% vol, 1588 capsule, barcode debris).
        if (vintage != null) {
            val year = vintage.filter { it.isDigit() }.toIntOrNull()
            val maxYear = Calendar.getInstance().get(Calendar.YEAR) + 1
            val implausible = when {
                year == null -> false
                year in IMPLAUSIBLE_VINTAGE_YEARS -> true
                year == 1588 -> true
                year in 700..799 -> true // 750 ml neighbourhood
                year in 10..99 -> true // alcohol % debris
                year !in 1900..maxYear -> true // barcode / founding debris
                else -> false
            }
            val key = "implausible_vintage"
            out += ClassificationCheck(
                rule = key,
                ok = !implausible,
                detail = if (implausible) {
                    "vintage=`$vintage` is not a plausible wine year " +
                        "(reject 750 ml / alc% / 1588 / barcode-like numbers)"
                } else {
                    "vintage=`$vintage` looks like a plausible year (ok)"
                },
                allowlisted = implausible && key in allowlisted,
            )
        } else {
            out += ClassificationCheck(
                rule = "implausible_vintage",
                ok = true,
                detail = "no vintage classified (ok for implausible-year gate)",
            )
        }

        return out
    }

    /** True when [value] is essentially the marketing line (not a short substring). */
    private fun fieldLooksLikeMarketingLine(needle: String, value: String): Boolean {
        val nf = WineLabelNormalizer.fold(needle)
        val vf = WineLabelNormalizer.fold(value)
        if (vf.isBlank() || nf.isBlank()) return false
        if (vf == nf) return true
        if (WineLabelNormalizer.fuzzyMatch(needle, value)) return true
        // Value must carry the distinctive tokens, not merely be contained by the needle.
        if (vf.length >= 8 && (vf.contains(nf) || WineLabelNormalizer.containsWords(value, needle))) {
            return true
        }
        return false
    }

    /**
     * Domain is the appellation itself (or a clear OCR fragment of it such as "PESSAC"),
     * not a longer wrong slogan that merely mentions the region.
     */
    private fun domainIsAppellation(app: String, domain: String): Boolean {
        val af = WineLabelNormalizer.fold(app)
        val df = WineLabelNormalizer.fold(domain)
        if (df.isBlank() || af.isBlank()) return false
        if (df == af) return true
        if (WineLabelNormalizer.fuzzyMatch(app, domain)) return true
        val appToks = af.split(' ').filter { it.length >= 3 }.toSet()
        val domToks = df.split(' ').filter { it.length >= 3 }
        if (domToks.isEmpty() || appToks.isEmpty()) return false
        // Domain tokens are a non-empty subset of the appellation (PESSAC / LEOGNAN / …).
        return domToks.all { tok ->
            tok in appToks || appToks.any { a -> a.startsWith(tok) || tok.startsWith(a) }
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
