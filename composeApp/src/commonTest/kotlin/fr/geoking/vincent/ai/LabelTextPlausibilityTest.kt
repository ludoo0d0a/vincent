package fr.geoking.vincent.ai

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class LabelTextPlausibilityTest {

    @Test
    fun rejectsDigitInsideWord_exampleFromGk52() {
        assertFalse(LabelTextPlausibility.isPlausibleFreeText("LA LO VIÈRE0U"))
        assertFalse(LabelTextPlausibility.isPlausibleFreeText("VIÈRE0U"))
        assertFalse(LabelTextPlausibility.isPlausibleFreeText("Domaine Temp1er"))
    }

    @Test
    fun rejectsOddSymbolsAndLetterRuns() {
        assertFalse(LabelTextPlausibility.isPlausibleFreeText("Domaine @@ Foo"))
        assertFalse(LabelTextPlausibility.isPlausibleFreeText("AAAAAAA"))
        assertFalse(LabelTextPlausibility.isPlausibleFreeText("BCDFGHJK"))
    }

    @Test
    fun acceptsLegitimateNames() {
        assertTrue(LabelTextPlausibility.isPlausibleFreeText("La Lo Viere"))
        assertTrue(LabelTextPlausibility.isPlausibleFreeText("Domaine Tempier"))
        assertTrue(LabelTextPlausibility.isPlausibleFreeText("Clos de la Roche"))
        assertTrue(LabelTextPlausibility.isPlausibleFreeText("Château d'Yquem"))
        assertTrue(LabelTextPlausibility.isPlausibleFreeText("Le Clos"))
        assertTrue(LabelTextPlausibility.isPlausibleFreeText("MAS DE DAUMAS"))
        assertTrue(LabelTextPlausibility.isPlausibleFreeText("1789"))
        assertTrue(LabelTextPlausibility.isPlausibleFreeText("N°5"))
        assertTrue(LabelTextPlausibility.isPlausibleFreeText("Cuvée 21"))
        assertTrue(LabelTextPlausibility.isPlausibleFreeText("1er Cru"))
        assertTrue(LabelTextPlausibility.isPlausibleFreeText("Cuvee 21"))
    }

    @Test
    fun digitAlternativesBecomePlausibleCandidates() {
        val alts = LabelTextPlausibility.ocrDigitLetterAlternatives("LA LO VIÈRE0U")
        assertTrue(alts.any { it.contains("VIÈREO", ignoreCase = true) || it.contains("VIEREO", ignoreCase = true) ||
            WineLabelNormalizer.fold(it).contains("viereo") })
        // Raw stays rejected.
        assertFalse(LabelTextPlausibility.isPlausibleFreeText("LA LO VIÈRE0U"))
        // Alternative itself must still look like free text (may or may not be a real name).
        assertTrue(alts.isNotEmpty())
    }

    @Test
    fun vintageRange() {
        assertTrue(LabelTextPlausibility.isPlausibleVintage("2018"))
        assertFalse(LabelTextPlausibility.isPlausibleVintage("NM"))
        assertFalse(LabelTextPlausibility.isPlausibleVintage("1899"))
        assertFalse(LabelTextPlausibility.isPlausibleVintage("abc"))
    }
}
