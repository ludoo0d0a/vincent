package fr.geoking.vincent.model

import kotlin.test.Test
import kotlin.test.assertEquals

class WineCategoryFromTextTest {

    @Test
    fun mapsKnownFrenchMacroRegions() {
        assertEquals(WineCategory.BORDEAUX, wineCategoryFromText("Saint-Julien, FR"))
        assertEquals(WineCategory.BOURGOGNE, wineCategoryFromText("Chablis"))
        assertEquals(WineCategory.RHONE, wineCategoryFromText("Châteauneuf-du-Pape"))
        assertEquals(WineCategory.PROVENCE, wineCategoryFromText("Bandol"))
        assertEquals(WineCategory.LOIRE, wineCategoryFromText("Vallée de la Loire, France"))
        assertEquals(WineCategory.CHAMPAGNE, wineCategoryFromText("Reims"))
    }

    @Test
    fun unknownAndBlankDefaultToOtherNotBordeaux() {
        assertEquals(WineCategory.OTHER, wineCategoryFromText(""))
        assertEquals(WineCategory.OTHER, wineCategoryFromText("   "))
        assertEquals(WineCategory.OTHER, wineCategoryFromText("Alsace"))
        assertEquals(WineCategory.OTHER, wineCategoryFromText("Languedoc"))
        assertEquals(WineCategory.OTHER, wineCategoryFromText("Rioja, Espagne"))
        assertEquals(WineCategory.OTHER, wineCategoryFromText("Toscane"))
        assertEquals(WineCategory.OTHER, wineCategoryFromText("Jura"))
    }

    @Test
    fun pouillyFuisseIsBourgogneBeforeGenericPouilly() {
        assertEquals(WineCategory.BOURGOGNE, wineCategoryFromText("Pouilly-Fuissé"))
        assertEquals(WineCategory.LOIRE, wineCategoryFromText("Pouilly-Fumé"))
    }
}
