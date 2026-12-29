package fr.geoking.vincent.ai

/**
 * Accent- and case-folding helpers for offline label matching.
 * Keeps word-boundary semantics; does not invent tokens.
 *
 * Accented characters in this file use Unicode escapes so the source stays
 * ASCII-safe and cannot be corrupted by Latin-1 / Windows-1252 saves.
 */
object WineLabelNormalizer {

    // Keys are lowercase accented letters; values are ASCII base letters.
    private val ACCENTS = mapOf(
        '\u00E0' to 'a', '\u00E1' to 'a', '\u00E2' to 'a', '\u00E3' to 'a', '\u00E4' to 'a', '\u00E5' to 'a',
        '\u00E7' to 'c',
        '\u00E8' to 'e', '\u00E9' to 'e', '\u00EA' to 'e', '\u00EB' to 'e',
        '\u00EC' to 'i', '\u00ED' to 'i', '\u00EE' to 'i', '\u00EF' to 'i',
        '\u00F1' to 'n',
        '\u00F2' to 'o', '\u00F3' to 'o', '\u00F4' to 'o', '\u00F5' to 'o', '\u00F6' to 'o',
        '\u00F9' to 'u', '\u00FA' to 'u', '\u00FB' to 'u', '\u00FC' to 'u',
        '\u00FD' to 'y', '\u00FF' to 'y',
    )

    /** Lowercase + strip accents; oe/ae ligatures expand to two letters; apostrophes become spaces. */
    fun fold(s: String): String {
        if (s.isEmpty()) return s
        val out = StringBuilder(s.length)
        for (ch in s) {
            when (val c = ch.lowercaseChar()) {
                '\u0153' -> out.append("oe") // oe ligature
                '\u00E6' -> out.append("ae") // ae ligature
                '\'' -> out.append(' ')
                '\u2019' -> out.append(' ') // right single quotation mark
                '\u2018' -> out.append(' ') // left single quotation mark
                '-' -> out.append(' ') // hyphenated appellations (Cote-Rotie vs COTE ROTIE)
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
     * Short names (length <= 4 after fold) require exact folded equality.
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
