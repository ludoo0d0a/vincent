package fr.geoking.vincent

import kotlin.test.Test
import kotlin.test.assertTrue
import kotlin.test.fail

/**
 * Compose Multiplatform string resources do not unescape Android-style `\'` or `\"`.
 * Those sequences must be written as a plain apostrophe or quote in composeResources.
 */
class ComposeStringEscapeTest {

    private fun composeStringsFiles(): List<java.io.File> {
        val roots = listOf(
            "composeApp/src/commonMain/composeResources",
            "src/commonMain/composeResources",
            "../composeApp/src/commonMain/composeResources",
            "../../composeApp/src/commonMain/composeResources",
        )
        for (root in roots) {
            val dir = java.io.File(root)
            if (!dir.isDirectory) continue
            val files = dir.walkTopDown()
                .filter { it.isFile && it.name == "strings.xml" }
                .toList()
            if (files.isNotEmpty()) return files
        }
        fail("Could not locate composeResources strings.xml (cwd=${java.io.File(".").absolutePath})")
    }

    @Test
    fun composeStringResourcesHaveNoEscapedQuotesOrApostrophes() {
        val files = composeStringsFiles()
        assertTrue(files.isNotEmpty())
        val offenders = mutableListOf<String>()
        for (file in files) {
            file.readLines(Charsets.UTF_8).forEachIndexed { index, line ->
                if ("\\'" in line || "\\\"" in line) {
                    offenders += "${file.path}:${index + 1}: $line"
                }
            }
        }
        assertTrue(
            offenders.isEmpty(),
            "Compose string resources must use plain ' and \", not \\' or \\\":\n" +
                offenders.joinToString("\n"),
        )
    }
}
