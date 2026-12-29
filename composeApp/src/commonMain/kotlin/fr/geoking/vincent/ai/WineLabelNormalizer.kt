package fr.geoking.vincent.ai

/**
 * Accent- and case-folding helpers for offline label matching.
 * Keeps word-boundary semantics; does not invent tokens.
 */
object WineLabelNormalizer {

    private val ACCENTS = mapOf(
        'à' to 'a', 'á' to 'a', 'â' to 'a', 'ã' to 'a', 'ä' to 'a', 'å' to 'a',
        'ç' to 'c',
        'è' to 'e', 'é' to 'e', 'ê' to 'e', 'ë' to 'e',
        'ì' to 'i', 'í' to 'i', 'î' to 'i', 'ï' to 'i',
        'ñ' to 'n',
        'ò' to 'o', 'ó' to 'o', 'ô' to 'o', 'õ' to 'o', 'ö' to 'o',
        'ù' to 'u', 'ú' to 'u', 'û' to 'u', 'ü' to 'u',
        'ý' to 'y', 'ÿ' to 'y',
    )

    /** Lowercase + strip accents; œ/æ expand to two letters; apostrophes ? space. */
    fun fold(s: String): String {
        if (s.isEmpty()) return s
        val out = StringBuilder(s.length)
        for (ch in s) {
                when (val c = ch.lowercaseChar()) {
                'œ' -> out.append("oe")
                'æ' -> out.append("ae")
                '\'' -> out.append(' ')
                '\u2019' -> out.append(' ')
                '\u2018' -> out.append(' ')
                else -> out.append(ACCENTS[c] ?: c)
            }
        }
        return out.toString().replace(Regex("""\s+"""), " ").trim()
    }

    fun foldWords(s: String): List<String> =
        fold(s)
            .replace(Regex("""[^a-z0-9]+"""), " ")
            .trim()
            .split(Regex("""\s+"""))
            .filter { it.isNotEmpty() }

    /**
     * Word-boundary contains: [needle] must match whole words inside [haystack]
     * (both folded). Rejects substring hits such as "red" inside a name.
     */
    fun containsWords(haystack: String, needle: String): Boolean {
        val n = foldWords(needle)
        if (n.isEmpty()) return false
        val h = foldWords(haystack)
        if (n.size > h.size) return false
        outer@ for (i in 0..(h.size - n.size)) {
            for (j in n.indices) {
                if (h[i + j] != n[j]) continue@outer
            }
            return true
        }
        return false
    }

    /**
     * Cautious fuzzy equality for OCR noise / cut edges.
     * Short names (?4 letters after fold) require exact folded equality.
     * Longer names allow small Levenshtein distance or shared prefix/suffix cut.
     */
    fun fuzzyMatch(a: String, b: String): Boolean {
        val fa = fold(a).replace(Regex("""[^a-z0-9]"""), "")
        val fb = fold(b).replace(Regex("""[^a-z0-9]"""), "")
        if (fa.isEmpty() || fb.isEmpty()) return false
        if (fa == fb) return true
        val minLen = minOf(fa.length, fb.length)
        if (minLen <= 4) return false
        if (fa.startsWith(fb) || fb.startsWith(fa) || fa.endsWith(fb) || fb.endsWith(fa)) {
            val longer = maxOf(fa.length, fb.length)
            val shorter = minLen
            if (longer - shorter <= 2 && shorter >= 5) return true
        }
        val maxDist = when {
            minLen >= 10 -> 2
            minLen >= 7 -> 1
            else -> 0
        }
        if (maxDist == 0) return false
        if (kotlin.math.abs(fa.length - fb.length) > maxDist) return false
        return levenshtein(fa, fb) <= maxDist
    }

    private fun levenshtein(a: String, b: String): Int {
        if (a == b) return 0
        if (a.isEmpty()) return b.length
        if (b.isEmpty()) return a.length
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
}
