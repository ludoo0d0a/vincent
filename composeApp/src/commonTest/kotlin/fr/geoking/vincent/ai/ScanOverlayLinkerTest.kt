package fr.geoking.vincent.ai

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ScanOverlayLinkerTest {

    private fun line(text: String) = OcrLine(
        text = text,
        box = OcrBox(0f, 0f, 100f, 20f),
        confidence = 0.9f,
        relativeHeight = 0.5f,
    )

    @Test
    fun linksValidatedAndToConfirmFromEvidence_notGuesswork() {
        val lines = listOf(
            line("CHATEAU LA LOUVIERE"),
            line("PESSAC-LEOGNAN"),
            line("2024"),
            line("Grand Vin de Bordeaux"),
            line("13.5% vol."),
        )
        val readings = mapOf(
            StableField.DOMAIN to FieldReading(FieldReadingStatus.VALIDATED, "Château La Louvière"),
            StableField.APPELLATION to FieldReading(FieldReadingStatus.TO_CONFIRM, "Pessac-Léognan"),
            StableField.VINTAGE to FieldReading(FieldReadingStatus.VALIDATED, "2024"),
            StableField.CUVEE to FieldReading(),
            StableField.GRAPE to FieldReading(),
        )
        val styles = ScanOverlayLinker.link(lines, readings)
        assertEquals(5, styles.size)
        assertEquals(OverlayLineKind.VALIDATED, styles[0].kind)
        assertEquals(StableField.DOMAIN, styles[0].field)
        assertEquals(OverlayLineKind.TO_CONFIRM, styles[1].kind)
        assertEquals(StableField.APPELLATION, styles[1].field)
        assertEquals(OverlayLineKind.VALIDATED, styles[2].kind)
        assertEquals(StableField.VINTAGE, styles[2].field)
        assertEquals(OverlayLineKind.NEUTRAL, styles[3].kind)
        assertNull(styles[3].field)
        assertEquals(OverlayLineKind.NEUTRAL, styles[4].kind)
    }

    @Test
    fun searchingOrEmpty_staysNeutral() {
        val lines = listOf(line("Domaine Tempier"), line("Bandol"))
        val readings = mapOf(
            StableField.DOMAIN to FieldReading(FieldReadingStatus.SEARCHING, ""),
            StableField.APPELLATION to FieldReading(FieldReadingStatus.SEARCHING, ""),
            StableField.VINTAGE to FieldReading(),
            StableField.CUVEE to FieldReading(),
            StableField.GRAPE to FieldReading(),
        )
        val styles = ScanOverlayLinker.link(lines, readings)
        assertTrue(styles.all { it.kind == OverlayLineKind.NEUTRAL })
    }

    @Test
    fun validatedWinsOverToConfirmOnSameLine() {
        // Same text could match both if mis-assigned; prefer VALIDATED.
        val lines = listOf(line("Bandol"))
        val readings = mapOf(
            StableField.DOMAIN to FieldReading(FieldReadingStatus.TO_CONFIRM, "Bandol"),
            StableField.APPELLATION to FieldReading(FieldReadingStatus.VALIDATED, "Bandol"),
            StableField.VINTAGE to FieldReading(),
            StableField.CUVEE to FieldReading(),
            StableField.GRAPE to FieldReading(),
        )
        val styles = ScanOverlayLinker.link(lines, readings)
        assertEquals(OverlayLineKind.VALIDATED, styles[0].kind)
        assertEquals(StableField.APPELLATION, styles[0].field)
    }
}
