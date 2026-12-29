package fr.geoking.vincent.screens

import kotlin.test.Test
import kotlin.test.assertTrue
import kotlin.test.fail

/**
 * Guards the FR/EN copy for Casiers vintage and price filter chips.
 * Labels are resolved via compose string resources at runtime; this test
 * reads the XML sources so CI catches drift without a device.
 */
class CellarFilterLabelsTest {

    private fun readStringsXml(localeFolder: String): String {
        val leaf = "$localeFolder/strings.xml"
        val roots = listOf(
            "composeApp/src/commonMain/composeResources",
            "src/commonMain/composeResources",
            "../composeApp/src/commonMain/composeResources",
            "../../composeApp/src/commonMain/composeResources",
        )
        for (root in roots) {
            val file = java.io.File("$root/$leaf")
            if (file.isFile) return file.readText(Charsets.UTF_8)
        }
        val loader = this::class.java.classLoader
        val stream = loader?.getResourceAsStream("composeResources/$leaf")
            ?: loader?.getResourceAsStream(leaf)
        if (stream != null) return stream.bufferedReader().readText()
        fail("Could not locate $leaf (cwd=${java.io.File(".").absolutePath})")
    }

    @Test
    fun frenchFilterLabelsAreClear() {
        val xml = readStringsXml("values")
        assertTrue("Avant 2016" in xml)
        assertTrue("2016 à 2019" in xml)
        assertTrue("Depuis 2020" in xml)
        assertTrue("Jusqu'à 25 €" in xml)
        assertTrue("Jusqu\\'à 25 €" !in xml)
        assertTrue("25 à 50 €" in xml)
        assertTrue("Plus de 50 €" in xml)
        assertTrue("? 2015" !in xml)
        assertTrue("2016–19" !in xml)
    }

    @Test
    fun englishFilterLabelsAreClear() {
        val xml = readStringsXml("values-en")
        assertTrue("Before 2016" in xml)
        assertTrue("2016 to 2019" in xml)
        assertTrue("Since 2020" in xml)
        assertTrue("Up to €25" in xml)
        assertTrue("€25 to €50" in xml)
        assertTrue("Over €50" in xml)
    }
}
