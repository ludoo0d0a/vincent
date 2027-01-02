package fr.geoking.vincent.ai

/**
 * Confidence for a single extracted field.
 * [NONE] = empty / not attempted; [LOW] = weak heuristic; [MEDIUM] = dictionary or strong cue;
 * [HIGH] = clear match (prefix, dictionary exact, vintage regex, etc.).
 */
enum class FieldConfidence {
    NONE,
    LOW,
    MEDIUM,
    HIGH,
}

/**
 * One parsed label field with optional alternatives (e.g. domain ↔ cuvée swap).
 * [deduced] marks values inferred rather than read (e.g. colour from appellation).
 */
data class ParsedField(
    val value: String = "",
    val confidence: FieldConfidence = FieldConfidence.NONE,
    val alternatives: List<String> = emptyList(),
    val deduced: Boolean = false,
) {
    val isBlank: Boolean get() = value.isBlank()
    val needsReview: Boolean
        get() = value.isNotBlank() && confidence <= FieldConfidence.MEDIUM
}

/**
 * Best-effort wine fields from OCR lines or a voice transcript.
 * Per-field confidence replaces the old global [isConfident] gate.
 */
data class WineLabelFields(
    val domain: ParsedField = ParsedField(),
    val cuvee: ParsedField = ParsedField(),
    val appellation: ParsedField = ParsedField(),
    val region: ParsedField = ParsedField(),
    val vintage: ParsedField = ParsedField(value = "NM"),
    /** Token for colour mapping: rouge / blanc / rose / petillant (or empty). */
    val colorHint: ParsedField = ParsedField(),
    val categoryHint: String = "",
    val alcohol: Double = 0.0,
    val sugarHint: String = "",
    val grapes: List<String> = emptyList(),
    val grapesConfidence: FieldConfidence = FieldConfidence.NONE,
    val rawText: String = "",
    /** Geometry-aware lines when available (multi-frame / subset parse). */
    val sourceLines: List<OcrLine> = emptyList(),
) {
    /** True when enough signal exists to use the local parse without LLM. */
    val isConfident: Boolean
        get() {
            val strong = listOf(domain, appellation, vintage, colorHint, region, cuvee)
                .count { it.confidence >= FieldConfidence.MEDIUM && it.value.isNotBlank() && it.value != "NM" }
            val hasVintage = vintage.value.length == 4 && vintage.value != "NM"
            val hasAlcohol = alcohol > 0.0
            return (domain.value.isNotBlank() && (strong >= 2 || hasVintage || hasAlcohol)) ||
                (appellation.confidence >= FieldConfidence.HIGH && hasVintage)
        }

    /** Any non-empty extracted signal (partial prefill). */
    val hasAnySignal: Boolean
        get() = domain.value.isNotBlank() ||
            cuvee.value.isNotBlank() ||
            appellation.value.isNotBlank() ||
            (vintage.value.isNotBlank() && vintage.value != "NM") ||
            colorHint.value.isNotBlank() ||
            alcohol > 0.0 ||
            grapes.isNotEmpty() ||
            region.value.isNotBlank()

    /** Fields the UI should highlight for review (text/icon, not colour alone). */
    fun fieldsNeedingReview(): Set<String> = buildSet {
        if (domain.needsReview) add("domain")
        if (cuvee.needsReview) add("cuvee")
        if (appellation.needsReview) add("appellation")
        if (vintage.needsReview && vintage.value != "NM") add("vintage")
        if (colorHint.needsReview) add("color")
        if (region.needsReview) add("region")
        if (grapes.isNotEmpty() && grapesConfidence <= FieldConfidence.MEDIUM) add("grapes")
    }

    /** Query for catalogue TEXT_SEARCH. */
    val searchQuery: String
        get() = listOf(domain.value, cuvee.value, appellation.value, vintage.value.takeIf { it != "NM" })
            .mapNotNull { it?.trim()?.takeIf { s -> s.isNotEmpty() } }
            .distinct()
            .joinToString(" ")

    /** Convenience for callers that still expect plain strings. */
    fun domainText(): String = domain.value
    fun appellationText(): String = appellation.value
    fun regionText(): String = region.value
    fun vintageText(): String = vintage.value.ifBlank { "NM" }
    fun colorText(): String = colorHint.value
}

/**
 * Deterministic wine-label / voice-transcript parser (no network, no LLM).
 *
 * API is reusable for:
 * - plain text / voice ([parse])
 * - structured OCR lines ([parseLines])
 * - a subset of lines from a group photo (PR 3) via [lineIndices]
 * - merged multi-frame lines (PR 2) via [OcrResult.mergeFrames]
 */
object WineLabelParser {

    private const val A_CIRC = '\u00E2'
    private const val E_ACUTE = '\u00E9'
    private const val E_GRAVE = '\u00E8'
    private const val O_CIRC = '\u00F4'
    private const val I_CIRC = '\u00EE'

    private val vintageRe = Regex("""\b((?:19|20)\d{2})\b""")
    private val foundingYearRe = Regex(
        "(?i)\\b(?:depuis|desde|since|fond[${E_ACUTE}e]e?|founded|established|anno)\\b",
    )
    private val alcoholRe = Regex(
        """(?i)(\d{1,2}(?:[.,]\d{1,2})?)\s*%\s*(?:vol\.?|alc\.?)?|""" +
            """(?:alc\.?|alcohol|alcool)\.?\s*[:=]?\s*(\d{1,2}(?:[.,]\d{1,2})?)\s*%?""",
    )
    private val domainPrefixRe = Regex(
        "(?i)^(ch(?:[a${A_CIRC}]teau)|domaine|clos|maison|cave|mas|chateau|winery|estate|weingut|" +
            "bodega|tenuta|castello|fattoria|podere|herdade|quinta)\\b",
    )
    /** ASCII folded domain-prefix tokens (Android Pattern (?i) is not Unicode-aware). */
    private val domainPrefixFolded = listOf(
        "chateau", "domaine", "clos", "maison", "cave", "mas", "winery", "estate",
        "weingut", "bodega", "tenuta", "castello", "fattoria", "podere", "herdade", "quinta",
    )
    private val bottlingProducerRe = Regex(
        "(?i)mis\\s+en\\s+bouteille\\s+(?:au\\s+domaine|a${A_CIRC}?\\s+la\\s+propri[${E_ACUTE}e]t[${E_ACUTE}e]|par)\\s*(?:par\\s+)?(.+)",
    )
    private val noiseLineRe = Regex(
        "(?i)^(product of|produit de|produit en|contains sulphites|contient des sulfites|" +
            "france|italy|espagne|spain|germany|portugal|italia|" +
            "app[${E_ACUTE}e]llation|aoc\\b|aop\\b|igp\\b|vin de|" +
            "grand cru|grand vin|premier cru|1er cru|cru class[${E_ACUTE}e]|mill[${E_ACUTE}e]sime|vintage|" +
            "famille\\b|family\\b|propri[${E_ACUTE}e]t[${E_ACUTE}e]|owner|" +
            "estate bottled|bottled by|eleve(?:e|é)? en|élevé en|" +
            "\\d+\\s*ml|\\d+\\s*cl|e\\s*\\d+|lot\\b|l\\.\\s*\\d|" +
            "www\\.|http|qr\\s*code|scannez|scan here).*\$",
    )
    private val legalMentionRe = Regex(
        "(?i)estate\\s+bottled|mis\\s+en\\s+bouteille|bottled\\s+by|contains\\s+sulf|" +
            "contient\\s+des\\s+sulf|product\\s+of|produit\\s+de|alcool|alcohol|%\\s*vol",
    )

    private val colorRules = listOf(
        "p${E_ACUTE}tillant" to listOf(
            "p${E_ACUTE}tillant", "petillant", "sparkling", "mousseux",
            "cr${E_ACUTE}mant", "cremant", "champagne", "cava", "prosecco",
        ),
        "ros${E_ACUTE}" to listOf("ros${E_ACUTE}", "rose", "rosato", "blush"),
        "blanc" to listOf("blanc", "white", "bianco", "weisswein", "weiss"),
        "rouge" to listOf("rouge", "rosso", "rotwein"),
    )
    // "red" alone is too short / substring-prone — only as whole word via normalizer.

    private val sugarRules = listOf(
        "moelleux" to listOf("moelleux", "liquoreux", "doux", "sweet", "dessert"),
        "demi-sec" to listOf("demi-sec", "demi sec", "off-dry", "off dry", "semi-dry"),
        "sec" to listOf("sec", "dry", "brut", "extra brut"),
    )

    fun parse(raw: String, dictionary: WineLabelDictionary? = WineLabelDictionary.peek()): WineLabelFields {
        val ocr = OcrResult.fromPlainText(raw)
        return parseLines(ocr.lines, dictionary = dictionary, rawFallback = raw)
    }

    /**
     * Parse structured OCR lines. Optional [lineIndices] selects a subset (group-photo crop).
     */
    fun parseLines(
        lines: List<OcrLine>,
        lineIndices: IntArray? = null,
        dictionary: WineLabelDictionary? = WineLabelDictionary.peek(),
        rawFallback: String = "",
    ): WineLabelFields {
        val selected = if (lineIndices == null) {
            lines
        } else {
            buildList {
                for (i in lineIndices) {
                    lines.getOrNull(i)?.let { add(it) }
                }
            }
        }
        val textLines = selected
            .map { it.text.trim().replace(Regex("""\s+"""), " ") }
            .filter { it.isNotEmpty() }
        if (textLines.isEmpty()) {
            return WineLabelFields(rawText = rawFallback.trim(), sourceLines = selected)
        }

        val blob = textLines.joinToString("\n")
        val dict = dictionary ?: fallbackDictionary()

        val vintage = extractVintage(textLines, blob)
        val alcohol = extractAlcohol(blob)
        val sugarHint = sugarRules.firstOrNull { (_, keys) ->
            keys.any { WineLabelNormalizer.containsWords(blob, it) }
        }?.first.orEmpty()

        val appellationHit = findBestAppellation(textLines, dict)
        val appellation = appellationHit?.let {
            ParsedField(it.first.name, it.second, deduced = false)
        } ?: ParsedField()

        val regionFromApp = appellationHit?.first?.region.orEmpty()
        val region = when {
            regionFromApp.isNotBlank() -> ParsedField(regionFromApp, FieldConfidence.HIGH, deduced = true)
            else -> ParsedField()
        }

        val grapes = dict.findGrapes(blob)
        // Do not treat a short cuvée-like token as a grape via aggressive fuzzy alone:
        // dictionary matching already requires whole words / cautious fuzzy on ≥5 letters.
        val grapesConf = when {
            grapes.isEmpty() -> FieldConfidence.NONE
            grapes.any { WineLabelNormalizer.containsWords(blob, it) } -> FieldConfidence.HIGH
            else -> FieldConfidence.MEDIUM
        }

        val color = extractColor(blob, appellation.value, grapes)

        val usable = textLines.mapIndexed { idx, t -> idx to t }
            .filter { (_, t) -> !isNoiseLine(t) && !isMostlyNumeric(t) }

        val bottlingHint = textLines.firstNotNullOfOrNull { line ->
            bottlingProducerRe.find(line)?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.length in 3..80 }
        }

        val producer = pickProducer(usable, selected, textLines, bottlingHint, dict, appellation.value)
        val cuvee = pickCuvee(usable, selected, producer.value, appellation.value, grapes)

        // Offer swap when both present and sizes suggest possible inversion.
        val domainAlts = buildList {
            if (cuvee.value.isNotBlank() && producer.value.isNotBlank()) add(cuvee.value)
            bottlingHint?.let { if (!it.equals(producer.value, true)) add(cleanName(it)) }
        }.distinct()
        val cuveeAlts = buildList {
            if (producer.value.isNotBlank() && cuvee.value.isNotBlank()) add(producer.value)
        }

        val domainField = producer.copy(alternatives = domainAlts)
        // Same estate name must never be both domaine and cuvée.
        val cuveeField = if (
            cuvee.value.isNotBlank() &&
            producer.value.isNotBlank() &&
            WineLabelNormalizer.fuzzyMatch(cuvee.value, producer.value)
        ) {
            ParsedField()
        } else {
            cuvee.copy(alternatives = cuveeAlts)
        }

        return WineLabelFields(
            domain = domainField,
            cuvee = cuveeField,
            appellation = appellation,
            region = region,
            vintage = vintage,
            colorHint = color,
            categoryHint = region.value,
            alcohol = alcohol,
            sugarHint = sugarHint,
            grapes = grapes,
            grapesConfidence = grapesConf,
            rawText = blob.ifBlank { rawFallback.trim() },
            sourceLines = selected,
        )
    }

    /** Merge [back] into [front]: fill empty fields only (never overwrite user/front values). */
    fun mergeBackLabel(front: WineLabelFields, back: WineLabelFields): WineLabelFields {
        fun merge(a: ParsedField, b: ParsedField): ParsedField =
            if (a.value.isNotBlank()) a else b

        return front.copy(
            domain = merge(front.domain, back.domain),
            cuvee = merge(front.cuvee, back.cuvee),
            appellation = merge(front.appellation, back.appellation),
            region = merge(front.region, back.region),
            vintage = if (front.vintage.value.isNotBlank() && front.vintage.value != "NM") {
                front.vintage
            } else {
                back.vintage
            },
            colorHint = merge(front.colorHint, back.colorHint),
            categoryHint = front.categoryHint.ifBlank { back.categoryHint },
            alcohol = if (front.alcohol > 0.0) front.alcohol else back.alcohol,
            sugarHint = front.sugarHint.ifBlank { back.sugarHint },
            grapes = front.grapes.ifEmpty { back.grapes },
            grapesConfidence = if (front.grapes.isNotEmpty()) front.grapesConfidence else back.grapesConfidence,
            rawText = listOf(front.rawText, back.rawText).filter { it.isNotBlank() }.joinToString("\n"),
            sourceLines = front.sourceLines + back.sourceLines,
        )
    }

    private fun extractVintage(lines: List<String>, blob: String): ParsedField {
        // Reject founding-year contexts: "Depuis 1965", "Desde 1943", "Since", "Fondé en".
        // Prefer years that are alone on a line (typical millésime) over years next to founding verbs.
        data class Cand(val year: String, val alone: Boolean, val index: Int)
        val candidates = mutableListOf<Cand>()
        for ((li, line) in lines.withIndex()) {
            for (m in vintageRe.findAll(line)) {
                val year = m.groupValues[1]
                val y = year.toIntOrNull() ?: continue
                if (y !in 1950..2035) continue
                if (foundingYearRe.containsMatchIn(line)) continue
                // Preceding line is only a founding phrase (e.g. "Depuis" then "1965").
                val prev = lines.getOrNull(li - 1).orEmpty()
                if (prev.isNotBlank() && foundingYearRe.containsMatchIn(prev) &&
                    vintageRe.findAll(prev).none()
                ) {
                    continue
                }
                val alone = line.trim().equals(year, ignoreCase = true) ||
                    line.trim().matches(Regex("""(?i)^(?:mill[${E_ACUTE}e]sime|vintage)?\s*$year\s*$"""))
                candidates += Cand(year, alone, li)
            }
        }
        // Fallback: scan blob when years only appear mid-sentence without founding cues.
        if (candidates.isEmpty()) {
            for (m in vintageRe.findAll(blob)) {
                val year = m.groupValues[1]
                val y = year.toIntOrNull() ?: continue
                if (y !in 1950..2035) continue
                val start = (m.range.first - 28).coerceAtLeast(0)
                val ctx = blob.substring(start, (m.range.last + 1).coerceAtMost(blob.length))
                if (foundingYearRe.containsMatchIn(ctx)) continue
                candidates += Cand(year, alone = false, index = 0)
            }
        }
        val year = candidates.firstOrNull { it.alone }?.year
            ?: candidates.maxByOrNull { it.index }?.year // prefer later lines (vintage often near bottom)
            ?: candidates.firstOrNull()?.year
        return if (year != null) {
            ParsedField(year, FieldConfidence.HIGH)
        } else {
            ParsedField("NM", FieldConfidence.NONE)
        }
    }

    private fun extractAlcohol(blob: String): Double {
        val m = alcoholRe.find(blob) ?: return 0.0
        val n = m.groupValues.drop(1).firstOrNull { it.isNotBlank() } ?: return 0.0
        return n.replace(',', '.').toDoubleOrNull()?.takeIf { it in 5.0..22.0 } ?: 0.0
    }

    private fun extractColor(blob: String, appellation: String, grapes: List<String>): ParsedField {
        // Whole-word colour tokens only (never substring "red" in a name).
        for ((token, keys) in colorRules) {
            if (keys.any { WineLabelNormalizer.containsWords(blob, it) }) {
                return ParsedField(token, FieldConfidence.HIGH)
            }
        }
        if (WineLabelNormalizer.containsWords(blob, "red")) {
            return ParsedField("rouge", FieldConfidence.HIGH)
        }
        // Deduce only when unambiguous from grapes / sparkling appellation.
        val sparklingApps = listOf("champagne", "cava", "prosecco", "crémant", "cremant")
        if (sparklingApps.any { WineLabelNormalizer.containsWords(appellation, it) || WineLabelNormalizer.containsWords(blob, it) }) {
            return ParsedField("p${E_ACUTE}tillant", FieldConfidence.MEDIUM, deduced = true)
        }
        val whiteGrapes = listOf(
            "chardonnay", "sauvignon", "viognier", "riesling", "chenin", "sémillon", "semillon",
            "aligoté", "aligote", "gewurz", "muscat", "vermentino", "picpoul", "melon",
        )
        val redGrapes = listOf(
            "merlot", "cabernet", "syrah", "shiraz", "pinot noir", "grenache", "malbec",
            "tempranillo", "sangiovese", "nebbiolo", "gamay", "carignan", "mourvedre", "alicante",
        )
        val gFold = grapes.map { WineLabelNormalizer.fold(it) }
        val white = gFold.any { g -> whiteGrapes.any { w -> g.contains(w) } }
        val red = gFold.any { g -> redGrapes.any { w -> g.contains(w) } }
        return when {
            white && !red -> ParsedField("blanc", FieldConfidence.MEDIUM, deduced = true)
            red && !white -> ParsedField("rouge", FieldConfidence.MEDIUM, deduced = true)
            else -> ParsedField()
        }
    }

    private fun findBestAppellation(
        lines: List<String>,
        dict: WineLabelDictionary,
    ): Pair<DictionaryAppellation, FieldConfidence>? {
        // Prefer longer dictionary hits; scan each line then the full blob.
        var best: Pair<DictionaryAppellation, FieldConfidence>? = null
        fun consider(text: String, conf: FieldConfidence) {
            val hit = dict.findAppellation(text) ?: return
            val cur = best
            if (cur == null || hit.name.length > cur.first.name.length ||
                (hit.name.length == cur.first.name.length && conf > cur.second)
            ) {
                best = hit to conf
            }
        }
        for (line in lines) {
            if (isNoiseLine(line) && !line.contains("IGP", true) && !line.contains("AOC", true) &&
                !line.contains("AOP", true) && !line.contains("DOC", true)
            ) {
                continue
            }
            consider(line, FieldConfidence.HIGH)
        }
        if (best == null) consider(lines.joinToString(" "), FieldConfidence.MEDIUM)
        return best
    }

    private fun pickProducer(
        usable: List<Pair<Int, String>>,
        ocrLines: List<OcrLine>,
        allTextLines: List<String>,
        bottlingHint: String?,
        dictionary: WineLabelDictionary,
        appellation: String,
    ): ParsedField {
        // Join multi-line producer: "DOMAINE DE" + "PECOULAS".
        // "Estate Bottled" starts with the word Estate — never treat bottling lines as producers.
        val prefixIdx = usable.indexOfFirst { (_, t) ->
            hasDomainPrefix(t) && !isBottlingOrLegal(t)
        }
        if (prefixIdx >= 0) {
            val joined = joinProducerLines(usable, prefixIdx, dictionary, appellation)
            if (joined.isNotBlank() && !isBottlingOrLegal(joined)) {
                return ParsedField(cleanName(joined), FieldConfidence.HIGH)
            }
        }

        bottlingHint?.takeIf { it.length in 3..80 && !isBottlingOrLegal(it) }?.let {
            return ParsedField(cleanName(it), FieldConfidence.MEDIUM)
        }

        // Largest text that looks like a producer prefix fragment, else largest non-appellation line
        // is often the cuvée — do NOT blindly take tallest as domain.
        val bySize = ocrLines
            .mapIndexed { i, line -> i to line }
            .filter { (_, l) -> l.text.isNotBlank() && !isNoiseLine(l.text) && !isMostlyNumeric(l.text) }
            .filter { (_, l) -> !isBottlingOrLegal(l.text) }
            .sortedByDescending { (_, l) ->
                val h = if (l.relativeHeight > 0f) l.relativeHeight else l.text.length / 40f
                h
            }

        for ((_, line) in bySize) {
            if (hasDomainPrefix(line.text) && !isBottlingOrLegal(line.text)) {
                return ParsedField(cleanName(line.text), FieldConfidence.HIGH)
            }
        }

        // Spoken / single-line titles: "Domaine Tempier Bandol rouge 2018"
        val first = allTextLines.firstOrNull().orEmpty()
        if (hasDomainPrefix(first) && !isBottlingOrLegal(first)) {
            val cut = first
                .replace(vintageRe, " ")
                .replace(alcoholRe, " ")
                .replace(Regex("(?i)\\b(rouge|blanc|ros[${E_ACUTE}e]|red|white|sparkling|p[${E_ACUTE}e]tillant)\\b"), " ")
                .replace(Regex("""\s+"""), " ")
                .trim()
            val head = cut.split(Regex("""\s+""")).take(4).joinToString(" ")
            if (head.length in 3..80) return ParsedField(cleanName(head), FieldConfidence.MEDIUM)
        }

        // No prefix: only infer a low-confidence domain from geometry (multi-frame / ML Kit
        // boxes). Without relative heights, leave empty rather than inventing from plain text.
        val hasGeometry = ocrLines.any { it.relativeHeight > 0f || it.box != null }
        if (hasGeometry) {
            val nameLike = bySize.map { it.second.text }.filter { t ->
                t.count { it.isLetter() } >= 3 && t.length in 3..60 &&
                    !vintageRe.matches(t.trim()) && !isBottlingOrLegal(t)
            }
            if (nameLike.size >= 2) {
                return ParsedField(cleanName(nameLike[1]), FieldConfidence.LOW)
            }
        }

        return ParsedField()
    }

    private fun joinProducerLines(
        usable: List<Pair<Int, String>>,
        start: Int,
        dictionary: WineLabelDictionary,
        appellation: String,
    ): String {
        val first = usable[start].second
        // If the prefix line is already long enough ("Domaine Tempier"), keep it.
        val words = first.trim().split(Regex("""\s+"""))
        if (words.size >= 3 && first.length >= 12) return first
        // Incomplete: "DOMAINE DE" / "Château" → join following name lines
        // ("LA" then "LOUVIÈRE" on a curved bottle).
        val parts = mutableListOf(first)
        var i = start + 1
        val appFold = WineLabelNormalizer.fold(appellation)
        while (i < usable.size && parts.size < 4) {
            val next = usable[i].second
            if (isNoiseLine(next) || isMostlyNumeric(next) || isBottlingOrLegal(next)) break
            if (hasDomainPrefix(next)) break
            if (vintageRe.matches(next.trim())) break
            val nextFold = WineLabelNormalizer.fold(next)
            if (nextFold in setOf("rouge", "blanc", "rose", "red", "white")) break
            // Stop before appellation / "Grand Vin" style lines once we have a name.
            if (parts.size >= 2 && next.length > 18 && nextFold.contains("vin")) break
            if (parts.size >= 2 && looksLikeAppellationLine(next, dictionary, appFold)) break
            parts += next
            i++
            // Enough estate name after prefix (e.g. Château + La Louvière).
            val joined = parts.joinToString(" ")
            if (WineLabelNormalizer.foldWords(joined).size >= 3 && joined.length >= 14) break
            // Château + one name token ("LOUVIERE") is enough; do not swallow the next line.
            if (parts.size >= 2 && WineLabelNormalizer.foldWords(joined).size >= 2 &&
                joined.length >= 12
            ) {
                break
            }
        }
        return parts.joinToString(" ")
    }

    private fun looksLikeAppellationLine(
        text: String,
        dictionary: WineLabelDictionary,
        appellationFold: String,
    ): Boolean {
        val f = WineLabelNormalizer.fold(text)
        if (f.isBlank()) return false
        if (appellationFold.isNotBlank() && (f == appellationFold || appellationFold.contains(f) && f.length >= 5)) {
            return true
        }
        return dictionary.appellations.any {
            val n = WineLabelNormalizer.fold(it.name)
            n == f || (f.length >= 6 && n.contains(f)) || (n.length >= 6 && f.contains(n))
        }
    }

    private fun pickCuvee(
        usable: List<Pair<Int, String>>,
        ocrLines: List<OcrLine>,
        domain: String,
        appellation: String,
        grapes: List<String>,
    ): ParsedField {
        if (domain.isBlank() && ocrLines.isEmpty() && usable.isEmpty()) return ParsedField()

        val grapeFolds = grapes.map { WineLabelNormalizer.fold(it) }.toSet()
        val domainFold = WineLabelNormalizer.fold(domain)
        val appFold = WineLabelNormalizer.fold(appellation)

        fun isCandidate(text: String): Boolean {
            val t = text.trim()
            if (t.length !in 2..60) return false
            if (isNoiseLine(t) || isMostlyNumeric(t) || isBottlingOrLegal(t)) return false
            if (hasDomainPrefix(t)) return false
            val f = WineLabelNormalizer.fold(t)
            if (f.isBlank()) return false
            // Producer / family / "grand vin" lines on Bordeaux labels are not a cuvée.
            val words = WineLabelNormalizer.foldWords(t)
            val cuveeNoise = setOf(
                "famille", "tamille", "andre", "lurton", "propriete", "vignobles",
                "grand", "grnd", "vin", "vins", "bordeaux", "bordetux", "mis", "bouteille",
            )
            if (words.any { it in cuveeNoise }) return false
            // Lone château / domaine token without a name is the estate prefix, not a cuvée.
            if (words.size == 1 && words[0] in domainPrefixFolded) return false
            if (words.size == 1 && WineLabelNormalizer.foldOcr(words[0]) in
                domainPrefixFolded.map { WineLabelNormalizer.foldOcr(it) }.toSet()
            ) {
                return false
            }
            if (domainFold.isNotBlank()) {
                // Truncated estate fragments ("LA LOUI", "OUVERE", "CHATEAV") must not
                // become a cuvée when they are the same name as the domaine.
                if (f == domainFold) return false
                if (WineLabelNormalizer.fuzzyMatch(t, domain)) return false
                if (f.length >= 4 && (domainFold.contains(f) || f.contains(domainFold))) return false
                val dCompact = domainFold.replace(" ", "")
                val fCompact = f.replace(" ", "")
                if (fCompact.length >= 4 && (
                        dCompact.contains(fCompact) ||
                            fCompact.contains(dCompact) ||
                            dCompact.take(6) == fCompact.take(6)
                        )
                ) {
                    return false
                }
                // Token overlap with the domaine (CHATEAU / OUVERE vs CHATEAU LA LOUVIERE).
                val dWords = WineLabelNormalizer.foldWords(domain).filter { it.length >= 3 }
                if (dWords.isNotEmpty() && words.any { w ->
                        dWords.any { dw ->
                            w == dw ||
                                WineLabelNormalizer.fuzzyMatch(w, dw) ||
                                WineLabelNormalizer.foldOcr(w) == WineLabelNormalizer.foldOcr(dw) ||
                                (w.length >= 5 && dw.length >= 5 &&
                                    estateTokenDistance(WineLabelNormalizer.foldOcr(w), WineLabelNormalizer.foldOcr(dw)) <= 2)
                        }
                    }
                ) {
                    return false
                }
            }
            if (appFold.isNotBlank() && f == appFold) return false
            // Exact grape name alone is not a cuvée (but "Chardo" must NOT become Chardonnay).
            if (f in grapeFolds) return false
            if (vintageRe.matches(t)) return false
            return t.count { it.isLetter() } >= 2
        }

        val hasGeometry = ocrLines.any { it.relativeHeight > 0f || it.box != null }

        // Prefer largest geometric line that isn't the domain. Without geometry, only
        // propose a cuvée when a producer prefix already anchored the domain — never invent
        // a cuvée from arbitrary plain text / voice noise.
        val ranked = ocrLines
            .filter { isCandidate(it.text) }
            .filter { line ->
                // Background fridge / paper lines are small and low-confidence.
                if (!hasGeometry) return@filter true
                line.relativeHeight <= 0f || line.relativeHeight >= 0.30f || line.confidence >= 0.85f
            }
            .sortedByDescending {
                val h = if (it.relativeHeight > 0f) it.relativeHeight * 100 else it.text.length.toFloat()
                h
            }

        val best = when {
            hasGeometry -> ranked.firstOrNull { !it.text.equals(domain, ignoreCase = true) }?.text
            domain.isNotBlank() -> usable.map { it.second }
                .firstOrNull { isCandidate(it) && !it.equals(domain, ignoreCase = true) }
            else -> null
        }

        return if (best != null) {
            val conf = when {
                hasGeometry && (ranked.firstOrNull()?.relativeHeight ?: 0f) >= 0.7f -> FieldConfidence.MEDIUM
                hasGeometry -> FieldConfidence.LOW
                else -> FieldConfidence.LOW
            }
            ParsedField(cleanName(best), conf)
        } else {
            ParsedField()
        }
    }

    /** Small Levenshtein for estate token OCR (OUVERE ≈ LOUVIERE). Caps at 2. */
    private fun estateTokenDistance(a: String, b: String): Int {
        if (a == b) return 0
        if (a.isEmpty()) return b.length
        if (b.isEmpty()) return a.length
        if (kotlin.math.abs(a.length - b.length) > 2) return 99
        val prev = IntArray(b.length + 1) { it }
        val cur = IntArray(b.length + 1)
        for (i in 1..a.length) {
            cur[0] = i
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                cur[j] = minOf(cur[j - 1] + 1, prev[j] + 1, prev[j - 1] + cost)
            }
            for (j in prev.indices) prev[j] = cur[j]
        }
        return prev[b.length]
    }

    private fun isNoiseLine(line: String): Boolean = noiseLineRe.containsMatchIn(line.trim())

    /** Domain-prefix check that works for accented CHÂTEAU under Android's ASCII (?i). */
    private fun hasDomainPrefix(line: String): Boolean {
        if (domainPrefixRe.containsMatchIn(line)) return true
        val words = WineLabelNormalizer.foldWords(line)
        if (words.isEmpty()) return false
        return words.first() in domainPrefixFolded
    }

    private fun isBottlingOrLegal(line: String): Boolean {
        val t = line.trim()
        if (legalMentionRe.containsMatchIn(t)) return true
        val f = WineLabelNormalizer.fold(t)
        val compact = f.replace(" ", "")
        return f == "estate bottled" || f.startsWith("estate bottled") ||
            compact == "estatebottled" || "estatebottled" in compact
    }

    private fun isMostlyNumeric(line: String): Boolean {
        val letters = line.count { it.isLetter() }
        val digits = line.count { it.isDigit() }
        return letters == 0 || (digits > letters && line.length < 12)
    }

    private fun cleanName(s: String): String =
        s.trim().trim('\u00B7', '-', '\u2013', '\u2014', ',', '.', ':', ';')
            .replace(Regex("""\s+"""), " ")

    /**
     * Minimal built-in dictionary when the bundled JSON is not yet loaded
     * (e.g. unit tests that do not call [WineLabelDictionary.load]).
     */
    private fun fallbackDictionary(): WineLabelDictionary {
        val grapes = listOf(
            DictionaryGrape("Cabernet Sauvignon"),
            DictionaryGrape("Cabernet Franc"),
            DictionaryGrape("Merlot"),
            DictionaryGrape("Pinot Noir"),
            DictionaryGrape("Pinot Gris", listOf("Pinot Grigio")),
            DictionaryGrape("Chardonnay"),
            DictionaryGrape("Sauvignon Blanc", listOf("Sauvignon")),
            DictionaryGrape("Syrah", listOf("Shiraz")),
            DictionaryGrape("Grenache", listOf("Garnacha")),
            DictionaryGrape("Mourv${E_GRAVE}dre", listOf("Mourvedre")),
            DictionaryGrape("Tempranillo"),
            DictionaryGrape("Sangiovese"),
            DictionaryGrape("Nebbiolo"),
            DictionaryGrape("Riesling"),
            DictionaryGrape("Viognier"),
            DictionaryGrape("Chenin Blanc", listOf("Chenin")),
            DictionaryGrape("S${E_ACUTE}millon", listOf("Semillon")),
            DictionaryGrape("Malbec"),
            DictionaryGrape("Gamay"),
            DictionaryGrape("Carignan"),
            DictionaryGrape("Cinsault"),
            DictionaryGrape("Muscat", listOf("Moscato")),
            DictionaryGrape("Vermentino"),
            DictionaryGrape("Aligot${E_ACUTE}", listOf("Aligote")),
            DictionaryGrape("Alicante", listOf("Alicante Bouschet")),
            DictionaryGrape("Gew\u00FCrztraminer", listOf("Gewurztraminer")),
        )

        val apps = listOf(
            DictionaryAppellation("Margaux", "Bordeaux"),
            DictionaryAppellation("Pauillac", "Bordeaux"),
            DictionaryAppellation("Saint-Julien", "Bordeaux"),
            DictionaryAppellation("Saint-${E_ACUTE}milion", "Bordeaux", listOf("Saint-Emilion")),
            DictionaryAppellation("Sauternes", "Bordeaux"),
            DictionaryAppellation("Bordeaux", "Bordeaux"),
            DictionaryAppellation("Chablis", "Bourgogne"),
            DictionaryAppellation("Meursault", "Bourgogne"),
            DictionaryAppellation("Bourgogne", "Bourgogne", listOf("Burgundy")),
            DictionaryAppellation("Beaujolais", "Bourgogne"),
            DictionaryAppellation("C${O_CIRC}te-R${O_CIRC}tie", "Rh${O_CIRC}ne", listOf("Cote-Rotie")),
            DictionaryAppellation("Hermitage", "Rh${O_CIRC}ne"),
            DictionaryAppellation("Ch${A_CIRC}teauneuf-du-Pape", "Rh${O_CIRC}ne", listOf("Chateauneuf-du-Pape")),
            DictionaryAppellation("C${O_CIRC}tes du Rh${O_CIRC}ne", "Rh${O_CIRC}ne", listOf("Cotes du Rhone")),
            DictionaryAppellation("Coteaux de l'Ard${E_GRAVE}che", "Rh${O_CIRC}ne", listOf("Coteaux de l'Ardeche")),
            DictionaryAppellation("Bandol", "Provence"),
            DictionaryAppellation("C${O_CIRC}tes de Provence", "Provence", listOf("Cotes de Provence")),
            DictionaryAppellation("Sancerre", "Loire"),
            DictionaryAppellation("Vouvray", "Loire"),
            DictionaryAppellation("Muscadet", "Loire"),
            DictionaryAppellation("Pouilly-Fum${E_ACUTE}", "Loire", listOf("Pouilly-Fume")),
            DictionaryAppellation("Champagne", "Champagne"),
            DictionaryAppellation("Alsace", "Alsace"),
            DictionaryAppellation("Rioja", "Rioja"),
            DictionaryAppellation("Chianti", "Toscana"),
            DictionaryAppellation("Barolo", "Piemonte"),
            DictionaryAppellation("Prosecco", "Veneto"),
            DictionaryAppellation("Cava", "Catalunya"),
            DictionaryAppellation("Douro", "Douro"),
            DictionaryAppellation("Napa Valley", "Napa Valley", listOf("Napa")),
        )
        return WineLabelDictionary(apps, grapes)
    }
}
