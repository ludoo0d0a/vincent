package fr.geoking.vincent.ui

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Compose Multiplatform unit tests cannot call [org.jetbrains.compose.resources.getString]
 * here: Android unit tests have no mocked `Resources`, and the project has no
 * Robolectric. This test reads the FR/EN compose XML, applies the same
 * `%n$d` / `%n$s` replacement as Compose 1.11.1 `replaceWithArgs`, and asserts
 * the resolved percent text.
 */
class UpdateDownloadPercentStringTest {

    @Test
    fun englishResolvesToSinglePercent() {
        val format = readComposeString("values-en", "update_downloading_percent")
        val text = replaceWithArgs(format, "42")
        assertEquals("42%", text)
        assertFalse(text.contains("%%"))
    }

    @Test
    fun frenchResolvesWithNonBreakingSpace() {
        val format = readComposeString("values", "update_downloading_percent")
        assertTrue('\u00A0' in format, "French percent string should keep U+00A0")
        val text = replaceWithArgs(format, "42")
        assertEquals("42\u00A0%", text)
        assertFalse(text.contains("%%"))
    }

    private fun readComposeString(localeDir: String, name: String): String {
        val xml = stringsFile(localeDir).readText(Charsets.UTF_8)
        val match = Regex(
            """<string name="$name">(.*?)</string>""",
            RegexOption.DOT_MATCHES_ALL,
        ).find(xml) ?: error("$name missing in $localeDir/strings.xml")
        return match.groupValues[1]
    }

    private fun stringsFile(localeDir: String): File {
        val relative = "src/commonMain/composeResources/$localeDir/strings.xml"
        val candidates = listOf(
            File(relative),
            File("composeApp/$relative"),
            File("../$relative"),
        )
        return candidates.firstOrNull { it.isFile }
            ?: error("Could not find $relative from ${File(".").canonicalPath}")
    }

    /** Mirrors Compose Multiplatform 1.11.1 `String.replaceWithArgs`. */
    private fun replaceWithArgs(format: String, vararg args: String): String =
        Regex("""%(\d+)\$[ds]""").replace(format) { match ->
            args[match.groupValues[1].toInt() - 1]
        }
}
