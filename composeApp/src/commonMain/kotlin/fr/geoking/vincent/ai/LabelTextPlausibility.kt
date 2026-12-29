package fr.geoking.vincent.ai

/**
 * Pure offline plausibility checks for free-text label readings (domain, cuvée, …).
 *
 * Rejects OCR garbage that must never be auto-validated (digits inside words,
 * odd symbols, implausible letter runs, suspicious split fragments) while
 * accepting real wine naming: short articles, hyphens, apostrophes, accents,
 * all-caps, and numeric cuvées such as "1789", "N°5", "Cuvée 21", "1er Cru".
 *
 * Never invents or silently corrects text — callers may use [ocrDigitLetterAlternatives]
 * as separate candidates that still need independent confirmation.
 *
 * Note: avoids Unicode property escapes (`\p{L}`) in Regex static initializers —
 * Android unit-test Pattern rejects some of them with ExceptionInInitializerError.
 */
object LabelTextPlausibility {

    private val ODD_SYMBOL_CHARS = setOf('#', '$', '%', '&', '=', '<', '>', '@', '\\', '^', '*', '~', '`', '|', '{', '}')
    private val VOWELS = setOf('a', 'e', 'i', 'o', 'u', 'y')

    /** Small wine / French particles that are fine alone or as fragments. */
    private val OK_SHORT = setOf(
        "la", "le", "les", "du", "de", "des", "d", "l", "au", "aux",
        "clos", "mas", "cru", "vin", "premiers", "premier", "1er", "ier",
        "chateau", "domaine", "maison", "cave", "bodega", "tenuta",
        "n", "no", "nr",
    )

    /**
     * True when [text] is coherent enough to be a candidate for validation
     * (still requires multi-frame agreement / dictionary elsewhere).
     */
    fun isPlausibleFreeText(text: String): Boolean {
        val t = text.trim()
        if (t.isEmpty() || t == "NM") return false
        if (t.length > 80) return false
        if (t.any { it in ODD_SYMBOL_CHARS }) return false

        if (isLegitimateNumericName(t)) return true

        val tokens = tokenize(t)
        if (tokens.isEmpty()) return false
        if (looksLikeSuspiciousFragments(tokens)) return false

        for (tok in tokens) {
            if (!isPlausibleToken(tok)) return false
        }
        return true
    }

    /**
     * Alternate readings where OCR digit/letter confusions inside words are fixed
     * (0→O, 1→I/l, 5→S). Returns candidates different from [text]; never mutates
     * the raw reading itself.
     */
    fun ocrDigitLetterAlternatives(text: String): List<String> {
        val t = text.trim()
        if (t.isEmpty() || t.none { it.isDigit() }) return emptyList()
        val mapped = buildString(t.length) {
            for (i in t.indices) {
                val ch = t[i]
                append(
                    when {
                        ch == '0' && digitTouchesLetter(t, i) -> 'O'
                        ch == '1' && digitTouchesLetter(t, i) -> 'I'
                        ch == '5' && digitTouchesLetter(t, i) -> 'S'
                        ch == '8' && digitTouchesLetter(t, i) -> 'B'
                        else -> ch
                    },
                )
            }
        }
        if (mapped == t) return emptyList()
        return listOf(mapped).filter { isPlausibleFreeText(it) }
    }

    fun isPlausibleVintage(year: String): Boolean {
        val y = year.trim()
        if (y == "NM" || y.isEmpty()) return false
        val n = y.toIntOrNull() ?: return false
        return n in 1950..2035
    }

    fun hasDigitInsideWord(text: String): Boolean {
        val t = text.trim()
        for (i in t.indices) {
            val ch = t[i]
            if (ch.isDigit() && digitTouchesLetter(t, i)) return true
        }
        return false
    }

    private fun isLegitimateNumericName(t: String): Boolean {
        val compact = t.replace(Regex("""\s+"""), " ").trim()
        if (compact.matches(Regex("""\d{1,4}"""))) return true
        if (compact.matches(Regex("""(?i)n[°º.]?\s*\d{1,3}"""))) return true
        if (compact.matches(Regex("""(?i)\d{1,2}(?:er|e|ème|eme)?(?:\s+cru)?"""))) return true
        return false
    }

    private fun isPlausibleToken(raw: String): Boolean {
        val tok = raw.trim()
        if (tok.isEmpty()) return false
        val fold = WineLabelNormalizer.fold(tok).replace(" ", "")
        if (fold.isEmpty()) return true
        if (fold in OK_SHORT) return true
        if (fold.matches(Regex("""\d{1,4}"""))) return true
        if (fold.matches(Regex("""\d{1,2}(?:er|e|eme)?"""))) return true
        if (fold.matches(Regex("""n\d{1,3}"""))) return true

        if (hasDigitInsideWord(tok)) return false
        if (tok.any { it.isDigit() } && tok.any { it.isLetter() }) return false
        if (hasIdenticalRun(fold, 5)) return false
        if (fold.length >= 6 && fold.all { it.isLetter() } && fold.none { it in VOWELS }) return false
        if (fold.length == 1 && fold[0].isLetter()) return fold in OK_SHORT
        if (fold.length >= 4 && fold.all { it.isLetter() } && fold.none { it in VOWELS }) return false
        return true
    }

    private fun looksLikeSuspiciousFragments(tokens: List<String>): Boolean {
        if (tokens.size < 3) return false
        val folds = tokens.map { WineLabelNormalizer.fold(it).replace(" ", "") }
        val unknownShort = folds.count { it.length in 1..2 && it !in OK_SHORT && it.any { ch -> ch.isLetter() } }
        if (unknownShort >= 3 && unknownShort.toFloat() / tokens.size >= 0.6f) return true
        return false
    }

    private fun tokenize(t: String): List<String> =
        t.split(Regex("""[\s/]+"""))
            .map { it.trim().trim(',', '.', ';', ':', '·') }
            .filter { it.isNotEmpty() }

    private fun digitTouchesLetter(s: String, index: Int): Boolean {
        val prev = s.getOrNull(index - 1)
        val next = s.getOrNull(index + 1)
        return (prev != null && prev.isLetter()) || (next != null && next.isLetter())
    }

    private fun hasIdenticalRun(s: String, minLen: Int): Boolean {
        if (s.length < minLen) return false
        var run = 1
        for (i in 1 until s.length) {
            run = if (s[i].equals(s[i - 1], ignoreCase = true)) run + 1 else 1
            if (run >= minLen) return true
        }
        return false
    }
}
