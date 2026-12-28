package fr.geoking.vincent.data

import fr.geoking.vincent.model.SampleData
import fr.geoking.vincent.model.WineCategory
import fr.geoking.vincent.model.WineColor
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ValuedCsvExportTest {

    private val base = SampleData.bottles.first()
    private val cellar = listOf(
        base.copy(id = "a", domain = "Domaine A", price = 20, quantity = 2, color = WineColor.RED, category = WineCategory.BORDEAUX),
        base.copy(id = "b", domain = "Domaine B", price = 60, quantity = 1, color = WineColor.WHITE, category = WineCategory.BOURGOGNE),
        base.copy(id = "c", domain = "Domaine C", price = 0, quantity = 1),
        base.copy(id = "d", domain = "Domaine D", price = 500, quantity = 0),
    )

    @Test
    fun valuationBreakdown() {
        val v = CellarValuation.of(cellar)
        assertEquals(100, v.totalEur)
        assertEquals(4, v.bottles)
        assertEquals(3, v.references)
        assertEquals(33, v.averageEur)
        assertEquals(20, v.medianEur)
        assertEquals(1, v.unpricedReferences)
        assertEquals("b", v.topBottle?.id)
        assertEquals(listOf(WineColor.WHITE, WineColor.RED), v.byColor.map { it.key })
        assertEquals(0, CellarValuation.of(emptyList()).averageEur)
    }

    @Test
    fun csvHasHeaderLineValuesAndSummary() {
        val lines = ValuedCsvExport.toCsv(cellar).lines()
        assertTrue(lines.first().contains("valeur_ligne_eur"))
        assertTrue(lines[1].startsWith("Domaine B,"))
        assertTrue(lines[1].contains(",60,1,60,60.0,"))
        assertTrue("total,4,100" in lines)
        assertTrue("couleur_RED,2,40" in lines)
        assertTrue(lines.none { it.startsWith("Domaine D,") })
    }
}
