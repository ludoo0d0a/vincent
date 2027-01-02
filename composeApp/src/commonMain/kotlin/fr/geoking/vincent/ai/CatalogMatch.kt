package fr.geoking.vincent.ai

/**
 * Local wine identity used for barcode + bag-of-words matching.
 * Built from cellar bottles and optional injectable catalog entries (tests / future packs).
 */
data class WineCatalogEntry(
    val id: String,
    val domain: String,
    val appellation: String = "",
    val cuvee: String = "",
    val vintage: String = "",
    val grapes: List<String> = emptyList(),
    /** Canonical EAN-13 / EAN-8 when known. */
    val ean: String = "",
    /** "cellar" | "catalog" | "sample" — for UI/debug only. */
    val source: String = "catalog",
) {
    fun displayLabel(): String = buildString {
        append(domain.ifBlank { cuvee }.ifBlank { "—" })
        if (appellation.isNotBlank()) append(" · ").append(appellation)
        val v = vintage.trim()
        if (v.isNotBlank() && !v.equals("NM", ignoreCase = true)) append(" · ").append(v)
    }
}

data class CatalogMatchCandidate(
    val entry: WineCatalogEntry,
    /** Similarity in 0..1 before bonuses; final score may exceed 1 slightly from bonuses. */
    val score: Float,
    val trigramScore: Float,
    val vintageBonus: Float = 0f,
    val appellationBonus: Float = 0f,
)

/**
 * Precomputed character-trigram index over [WineCatalogEntry] rows.
 * Fast enough for a few thousand cellar/catalog wines on device.
 */
class CatalogMatchIndex private constructor(
    private val entries: List<IndexedEntry>,
    private val byEan: Map<String, WineCatalogEntry>,
) {
    private data class IndexedEntry(
        val entry: WineCatalogEntry,
        val bag: String,
        val trigrams: Set<String>,
        val vintageFold: String,
        val appellationFold: String,
    )

    fun findByEan(raw: String?): WineCatalogEntry? {
        val ean = EanCodes.normalize(raw) ?: return null
        byEan[ean]?.let { return it }
        // Also try without leading zero (UPC-A stored as 12 digits).
        if (ean.length == 13 && ean.startsWith("0")) {
            byEan[ean.drop(1)]?.let { return it }
        }
        return null
    }

    /**
     * Rank catalog/cellar entries against joined OCR text.
     * Returns at most [limit] candidates at or above [threshold], best first.
     */
    fun rank(
        ocrText: String,
        limit: Int = 3,
        threshold: Float = DEFAULT_THRESHOLD,
        dictionary: WineLabelDictionary? = WineLabelDictionary.peek(),
    ): List<CatalogMatchCandidate> {
        val queryBag = CatalogText.normalizeBag(ocrText)
        if (queryBag.isBlank() || entries.isEmpty()) return emptyList()
        val queryTrigrams = CatalogText.trigrams(queryBag)
        if (queryTrigrams.isEmpty()) return emptyList()

        val queryVintage = CatalogText.extractVintage(ocrText)
        val queryAppellations = CatalogText.matchedAppellations(ocrText, dictionary)

        val scored = ArrayList<CatalogMatchCandidate>(entries.size.coerceAtMost(64))
        for (indexed in entries) {
            val trigramScore = CatalogText.trigramSimilarity(queryTrigrams, indexed.trigrams)
            if (trigramScore < threshold * 0.5f) continue // cheap reject before bonuses
            var vintageBonus = 0f
            if (queryVintage != null && indexed.vintageFold == queryVintage) {
                vintageBonus = VINTAGE_BONUS
            }
            var appellationBonus = 0f
            if (indexed.appellationFold.isNotBlank() &&
                queryAppellations.any { it == indexed.appellationFold }
            ) {
                appellationBonus = APPELLATION_BONUS
            }
            val score = trigramScore + vintageBonus + appellationBonus
            if (score >= threshold) {
                scored += CatalogMatchCandidate(
                    entry = indexed.entry,
                    score = score,
                    trigramScore = trigramScore,
                    vintageBonus = vintageBonus,
                    appellationBonus = appellationBonus,
                )
            }
        }
        return scored.sortedByDescending { it.score }.take(limit)
    }

    companion object {
        const val DEFAULT_THRESHOLD = 0.28f
        const val VINTAGE_BONUS = 0.12f
        const val APPELLATION_BONUS = 0.10f

        fun build(entries: List<WineCatalogEntry>): CatalogMatchIndex {
            val indexed = entries.map { e ->
                val bag = CatalogText.entryBag(e)
                IndexedEntry(
                    entry = e,
                    bag = bag,
                    trigrams = CatalogText.trigrams(bag),
                    vintageFold = CatalogText.foldVintage(e.vintage).orEmpty(),
                    appellationFold = WineLabelNormalizer.fold(e.appellation),
                )
            }
            val byEan = LinkedHashMap<String, WineCatalogEntry>()
            for (e in entries) {
                val n = EanCodes.normalize(e.ean) ?: continue
                byEan.putIfAbsent(n, e)
                if (n.length == 13 && n.startsWith("0")) {
                    byEan.putIfAbsent(n.drop(1), e)
                }
            }
            return CatalogMatchIndex(indexed, byEan)
        }
    }
}

/**
 * OCR / catalog text normalization for bag-of-words matching.
 */
object CatalogText {
    /** Legal / bottling noise that should not drive identity matching. */
    private val STOP_PHRASES = listOf(
        "mis en bouteille",
        "mise en bouteille",
        "mis en bouteille au chateau",
        "mis en bouteille au domaine",
        "contient des sulfites",
        "contient sulphites",
        "contains sulphites",
        "contains sulfites",
        "produit de france",
        "produit de l union europeenne",
        "product of france",
        "appellation d origine controlee",
        "appellation d origine protegee",
        "appellation controlee",
        "vin de france",
        "indique les allergenes",
        "a consommer de preference",
        "a conserver",
        "a l abri",
        "ne pas laisser",
        "service",
        "degustation",
    )

    private val STOP_TOKENS = setOf(
        "ml", "cl", "l", "vol", "alc", "alcool", "alcohol", "abv",
        "contains", "contient", "sulfites", "sulphites", "allergenes",
        "produit", "product", "france", "fr", "ue", "eu",
        "mis", "mise", "bouteille", "bouteilles",
        "et", "des", "du", "les", "aux",
        "par", "pour", "sur", "avec", "sans", "the", "and", "of",
        "aoc", "aop", "igp", "vin", "wine", "rouge", "blanc", "rose",
        "red", "white", "cm", "kg", "g", "www", "http", "https", "com",
    )

    fun normalizeBag(raw: String): String {
        var s = WineLabelNormalizer.fold(raw)
        for (phrase in STOP_PHRASES) {
            s = s.replace(phrase, " ")
        }
        // Drop percent / volume noise: "14,5 % vol", "750 ml"
        s = s.replace(Regex("""\b\d+([.,]\d+)?\s*%(\s*vol\.?)?"""), " ")
        s = s.replace(Regex("""\b\d+([.,]\d+)?\s*(ml|cl|l)\b"""), " ")
        val tokens = s
            .replace(Regex("""[^a-z0-9]+"""), " ")
            .trim()
            .split(Regex("""\s+"""))
            .filter { tok ->
                if (tok.isEmpty()) return@filter false
                if (tok in STOP_TOKENS) return@filter false
                // Keep years and meaningful tokens (incl. chateau / domaine).
                if (tok.all { it.isDigit() }) return@filter tok.length == 4
                tok.length >= 2
            }
        return tokens.joinToString(" ")
    }

    fun entryBag(entry: WineCatalogEntry): String = normalizeBag(
        listOf(entry.domain, entry.cuvee, entry.appellation, entry.vintage)
            .filter { it.isNotBlank() && !it.equals("NM", ignoreCase = true) }
            .joinToString(" ") + " " + entry.grapes.joinToString(" "),
    )

    fun trigrams(bag: String): Set<String> {
        val compact = bag.replace(" ", "")
        if (compact.length < 3) {
            return if (compact.isEmpty()) emptySet() else setOf(compact)
        }
        val out = LinkedHashSet<String>(compact.length)
        for (i in 0..compact.length - 3) {
            out += compact.substring(i, i + 3)
        }
        return out
    }

    /** Jaccard similarity over character trigrams. */
    fun trigramSimilarity(a: Set<String>, b: Set<String>): Float {
        if (a.isEmpty() || b.isEmpty()) return 0f
        var inter = 0
        val smaller = if (a.size <= b.size) a else b
        val larger = if (a.size <= b.size) b else a
        for (t in smaller) if (t in larger) inter++
        val union = a.size + b.size - inter
        return if (union <= 0) 0f else inter.toFloat() / union.toFloat()
    }

    fun extractVintage(raw: String): String? {
        val years = Regex("""\b(19[5-9]\d|20[0-2]\d)\b""").findAll(raw).map { it.value }.toList()
        return years.lastOrNull()?.let { foldVintage(it) }
    }

    fun foldVintage(raw: String): String? {
        val t = raw.trim()
        if (t.isEmpty() || t.equals("NM", ignoreCase = true)) return null
        val m = Regex("""(19[5-9]\d|20[0-2]\d)""").find(t) ?: return null
        return m.value
    }

    fun matchedAppellations(raw: String, dictionary: WineLabelDictionary?): Set<String> {
        if (dictionary == null) return emptySet()
        val hit = dictionary.findAppellation(raw) ?: return emptySet()
        return setOf(WineLabelNormalizer.fold(hit.name))
    }
}

/** Resolve identity for a finished scan: barcode first, then bag-of-words. */
object ScanIdentityMatcher {
    fun match(
        ocrText: String,
        ean: String?,
        index: CatalogMatchIndex,
        parserFallback: WineLabelFields,
        dictionary: WineLabelDictionary? = WineLabelDictionary.peek(),
        limit: Int = 3,
        threshold: Float = CatalogMatchIndex.DEFAULT_THRESHOLD,
    ): ScanIdentityResult {
        val barcodeHit = index.findByEan(ean)
        if (barcodeHit != null) {
            return ScanIdentityResult(
                ean = EanCodes.normalize(ean),
                candidates = listOf(
                    CatalogMatchCandidate(
                        entry = barcodeHit,
                        score = 1f,
                        trigramScore = 1f,
                    ),
                ),
                matchedByBarcode = true,
                fields = fieldsFromEntry(barcodeHit),
                usedParserFallback = false,
            )
        }
        val ranked = index.rank(ocrText, limit = limit, threshold = threshold, dictionary = dictionary)
        if (ranked.isEmpty()) {
            return ScanIdentityResult(
                ean = EanCodes.normalize(ean),
                candidates = emptyList(),
                matchedByBarcode = false,
                fields = parserFallback,
                usedParserFallback = true,
            )
        }
        return ScanIdentityResult(
            ean = EanCodes.normalize(ean),
            candidates = ranked,
            matchedByBarcode = false,
            // Do not auto-apply top-1 — user confirms — but expose fields for convenience.
            fields = parserFallback,
            usedParserFallback = false,
        )
    }

    fun fieldsFromEntry(entry: WineCatalogEntry): WineLabelFields {
        fun pf(v: String, conf: FieldConfidence = FieldConfidence.HIGH) =
            if (v.isBlank()) ParsedField() else ParsedField(v, conf)
        return WineLabelFields(
            domain = pf(entry.domain),
            cuvee = pf(entry.cuvee),
            appellation = pf(entry.appellation),
            vintage = pf(
                entry.vintage.ifBlank { "NM" },
                if (entry.vintage.isBlank() || entry.vintage == "NM") FieldConfidence.NONE else FieldConfidence.HIGH,
            ),
            grapes = entry.grapes,
            grapesConfidence = if (entry.grapes.isEmpty()) FieldConfidence.NONE else FieldConfidence.HIGH,
            rawText = entry.displayLabel(),
        )
    }
}

data class ScanIdentityResult(
    val ean: String? = null,
    val candidates: List<CatalogMatchCandidate> = emptyList(),
    val matchedByBarcode: Boolean = false,
    val fields: WineLabelFields = WineLabelFields(),
    val usedParserFallback: Boolean = false,
)
