package fr.geoking.vincent.data

import fr.geoking.vincent.model.AddSource
import fr.geoking.vincent.model.Bottle
import fr.geoking.vincent.model.SugarLevel
import fr.geoking.vincent.model.WineCategory
import fr.geoking.vincent.model.WineColor
import kotlin.test.Test
import kotlin.test.assertTrue

class ValuedCsvExportTest {

    @Test
    fun includesSummaryAndLineValues() {
        val bottles = listOf(
            Bottle(
                id = "a",
                domain = "Domaine A",
                appellation = "AOC",
                color = WineColor.RED,
                category = WineCategory.OTHER,
                vintage = "2018",
                price = 20,
                quantity = 2,
                rating = 0.0,
                cellarSpot = "",
                provenance = "",
                merchant = "—",
                purchaseDate = "",
                occasion = "",
                alcoholLevel = 0.0,
                sugarLevel = SugarLevel.SEC,
                favorite = false,
                pairings = emptyList(),
                drinkFrom = 0,
                drinkTo = 0,
                drinkNow = 0f,
                agingPotential = 0,
                tastingNotes = "",
                source = AddSource.MANUAL,
                addedLabel = "",
                addedAt = 0L,
            ),
        )
        val csv = ValuedCsvExport.toCsv(bottles)
        assertTrue(csv.contains("# estimated_value_eur=40"))
        assertTrue(csv.contains("line_value_eur"))
        assertTrue(csv.contains(",40,"))
    }
}
