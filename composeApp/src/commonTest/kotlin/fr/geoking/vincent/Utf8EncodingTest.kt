package fr.geoking.vincent

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.test.fail

/**
 * Spot-checks bundled compose resources and fixtures for valid UTF-8 and no U+FFFD.
 * Full-repo coverage lives in scripts/check-utf8.sh (CI).
 */
class Utf8EncodingTest {

    private fun readUtf8File(vararg relativeCandidates: String): String? {
        for (path in relativeCandidates) {
            val file = java.io.File(path)
            if (file.isFile) {
                val bytes = file.readBytes()
                return bytes.toString(Charsets.UTF_8).also { text ->
                    if ('\uFFFD' in text && bytes.isNotEmpty()) {
                        // Charset.UTF_8 decoder replaces malformed input with U+FFFD.
                        // Distinguish true content from decode replacement via strict check.
                        try {
                            java.nio.charset.Charset.forName("UTF-8").newDecoder()
                                .onMalformedInput(java.nio.charset.CodingErrorAction.REPORT)
                                .onUnmappableCharacter(java.nio.charset.CodingErrorAction.REPORT)
                                .decode(java.nio.ByteBuffer.wrap(bytes))
                        } catch (e: Exception) {
                            fail("$path is not valid UTF-8: $e")
                        }
                    }
                }
            }
        }
        return null
    }

    private fun assertValidUtf8NoReplacement(pathHint: String, text: String) {
        assertFalse('\uFFFD' in text, "$pathHint contains U+FFFD")
    }

    @Test
    fun grapesAndOriginsJsonAreValidUtf8() {
        val grapes = readUtf8File(
            "composeApp/src/commonMain/composeResources/files/grapes-popular.json",
            "src/commonMain/composeResources/files/grapes-popular.json",
            "../composeApp/src/commonMain/composeResources/files/grapes-popular.json",
        ) ?: return
        assertValidUtf8NoReplacement("grapes-popular.json", grapes)
        assertTrue("Mourvèdre" in grapes)
        assertTrue("Sémillon" in grapes)

        val origins = readUtf8File(
            "composeApp/src/commonMain/composeResources/files/origin-centroids.json",
            "src/commonMain/composeResources/files/origin-centroids.json",
            "../composeApp/src/commonMain/composeResources/files/origin-centroids.json",
        ) ?: return
        assertValidUtf8NoReplacement("origin-centroids.json", origins)
        assertTrue("Rhône" in origins)
    }

    @Test
    fun wikidataFixturesAreValidUtf8() {
        val fixtures = listOf(
            "wikidata-enrich-q531.json",
            "wikidata-regions-fr.json",
            "wikidata-search-margaux.json",
        )
        var checked = 0
        for (name in fixtures) {
            val text = readUtf8File(
                "composeApp/src/commonTest/resources/$name",
                "src/commonTest/resources/$name",
                "../composeApp/src/commonTest/resources/$name",
            ) ?: continue
            assertValidUtf8NoReplacement(name, text)
            checked++
        }
        assertTrue(checked >= 1, "Expected at least one Wikidata fixture on disk")
    }
}
