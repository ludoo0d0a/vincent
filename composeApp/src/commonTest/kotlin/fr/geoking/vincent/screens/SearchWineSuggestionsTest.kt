package fr.geoking.vincent.screens

import fr.geoking.vincent.data.Cellar
import fr.geoking.vincent.model.AddSource
import fr.geoking.vincent.model.Bottle
import fr.geoking.vincent.model.WineCategory
import fr.geoking.vincent.model.WineColor
import kotlinx.coroutines.runBlocking
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SearchWineSuggestionsTest {

    @BeforeTest
    fun setUp() = runBlocking {
        Cellar.clearAll()
        Cellar.addBottle(
            Bottle(
                id = "test-chateau-local",
                domain = "Château Test Local",
                appellation = "Margaux",
                color = WineColor.RED,
                category = WineCategory.BORDEAUX,
                vintage = "2018",
                price = 42,
                quantity = 1,
                rating = 0.0,
                agingPotential = 10,
                alcoholLevel = 13.0,
                cellarSpot = "A1",
                provenance = "Bordeaux",
                merchant = "—",
                purchaseDate = "—",
                occasion = "",
                source = AddSource.MANUAL,
                addedLabel = "test",
            ),
        )
    }

    @AfterTest
    fun tearDown() = runBlocking {
        Cellar.clearAll()
    }

    @Test
    fun localOnlySkipsOnlineCatalog() = runBlocking {
        val results = searchWineSuggestions("Château Test", includeOnlineCatalog = false)
        assertEquals(1, results.size)
        assertEquals("Château Test Local", results.single().domain)
        assertTrue(results.single().bottle != null)
        assertTrue(results.none { it.externalId != null || it.externalSource != null })
    }

    @Test
    fun shortQueryReturnsEmpty() = runBlocking {
        assertTrue(searchWineSuggestions("C", includeOnlineCatalog = false).isEmpty())
    }
}
