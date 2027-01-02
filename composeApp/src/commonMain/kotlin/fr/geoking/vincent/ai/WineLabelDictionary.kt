package fr.geoking.vincent.ai

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.jetbrains.compose.resources.ExperimentalResourceApi
import vincent.composeapp.generated.resources.Res

@Serializable
data class DictionaryAppellation(
    @SerialName("n") val name: String,
    @SerialName("r") val region: String = "",
    @SerialName("als") val aliases: List<String> = emptyList(),
)

@Serializable
data class DictionaryGrape(
    @SerialName("n") val name: String,
    @SerialName("als") val aliases: List<String> = emptyList(),
)

@Serializable
private data class DictionaryFile(
    val version: Int = 1,
    val appellations: List<DictionaryAppellation> = emptyList(),
    val grapes: List<DictionaryGrape> = emptyList(),
)

data class WineLabelDictionary(
    val appellations: List<DictionaryAppellation>,
    val grapes: List<DictionaryGrape>,
) {
    /** Folded name/alias -> canonical appellation. Longer keys first for matching. */
    val appellationIndex: List<Pair<String, DictionaryAppellation>> by lazy {
        buildList {
            for (a in appellations) {
                add(WineLabelNormalizer.fold(a.name) to a)
                for (alias in a.aliases) add(WineLabelNormalizer.fold(alias) to a)
            }
        }.filter { it.first.isNotBlank() }
            .distinctBy { it.first }
            .sortedByDescending { it.first.length }
    }

    val grapeIndex: List<Pair<String, DictionaryGrape>> by lazy {
        buildList {
            for (g in grapes) {
                add(WineLabelNormalizer.fold(g.name) to g)
                for (alias in g.aliases) add(WineLabelNormalizer.fold(alias) to g)
            }
        }.filter { it.first.isNotBlank() }
            .distinctBy { it.first }
            .sortedByDescending { it.first.length }
    }

    fun findAppellation(text: String): DictionaryAppellation? {
        val folded = WineLabelNormalizer.fold(text)
        if (folded.isBlank()) return null
        // Exact / contains on word boundaries using pre-folded keys against folded text words.
        // Also try the raw line alone (single-token appellations like "Bandol").
        val words = WineLabelNormalizer.foldWords(text)
        if (words.isEmpty()) return null
        val joined = words.joinToString(" ")
        for ((key, app) in appellationIndex) {
            // Keys are folded (accents/apostrophes normalized); re-tokenize like foldWords.
            val keyWords = WineLabelNormalizer.foldWords(key)
            if (keyWords.isEmpty()) continue
            val keyJoined = keyWords.joinToString(" ")
            if (keyWords.size == 1) {
                // Single-token: require whole-word match (avoid "red" style false hits via fold).
                if (words.any { it == keyWords[0] || (keyWords[0].length >= 5 && WineLabelNormalizer.fuzzyMatch(it, keyWords[0])) }) {
                    return app
                }
            } else if (joined.contains(keyJoined) || sequenceContains(words, keyWords)) {
                return app
            } else if (keyWords.size >= 2 && keyJoined.length >= 8) {
                // Fuzzy last token for OCR cut edges on long multi-word names.
                val head = keyWords.dropLast(1)
                val last = keyWords.last()
                if (sequenceContains(words, head)) {
                    val after = words.drop(indexOfSequence(words, head) + head.size).firstOrNull()
                    if (after != null && WineLabelNormalizer.fuzzyMatch(after, last)) return app
                }
            }
        }
        return null
    }

    fun findGrapes(text: String): List<String> {
        val words = WineLabelNormalizer.foldWords(text)
        if (words.isEmpty()) return emptyList()
        val found = linkedMapOf<String, String>()
        for ((key, grape) in grapeIndex) {
            val keyWords = key.split(Regex("""\s+""")).filter { it.isNotEmpty() }
            if (keyWords.isEmpty()) continue
            val hit = when {
                keyWords.size == 1 -> words.any { w ->
                    w == keyWords[0] || (keyWords[0].length >= 5 && WineLabelNormalizer.fuzzyMatch(w, keyWords[0]))
                }
                else -> sequenceContains(words, keyWords)
            }
            if (hit) found.putIfAbsent(WineLabelNormalizer.fold(grape.name), grape.name)
        }
        return found.values.toList()
    }

    companion object {
        private val mutex = Mutex()
        @Volatile private var cached: WineLabelDictionary? = null

        private val json = Json { ignoreUnknownKeys = true }

        /** Load bundled dictionary off the main thread; cached after first success. */
        @OptIn(ExperimentalResourceApi::class)
        suspend fun load(): WineLabelDictionary = withContext(Dispatchers.Default) {
            cached?.let { return@withContext it }
            mutex.withLock {
                cached?.let { return@withLock it }
                val loaded = runCatching {
                    val bytes = Res.readBytes("files/wine-label-dictionary.json")
                    val file = json.decodeFromString(DictionaryFile.serializer(), bytes.decodeToString())
                    WineLabelDictionary(file.appellations, file.grapes)
                }.getOrElse { WineLabelDictionary(emptyList(), emptyList()) }
                cached = loaded
                loaded
            }
        }

        /** Synchronous access for tests / already-warmed dictionary. */
        fun peek(): WineLabelDictionary? = cached

        fun installForTests(dictionary: WineLabelDictionary) {
            cached = dictionary
        }

        fun clearForTests() {
            cached = null
        }

        private fun sequenceContains(hay: List<String>, needle: List<String>): Boolean {
            if (needle.isEmpty() || needle.size > hay.size) return false
            return indexOfSequence(hay, needle) >= 0
        }

        private fun indexOfSequence(hay: List<String>, needle: List<String>): Int {
            outer@ for (i in 0..(hay.size - needle.size)) {
                for (j in needle.indices) {
                    if (hay[i + j] != needle[j]) continue@outer
                }
                return i
            }
            return -1
        }
    }
}
