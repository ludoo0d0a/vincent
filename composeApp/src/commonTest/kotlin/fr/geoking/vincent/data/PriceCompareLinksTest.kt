package fr.geoking.vincent.data

import fr.geoking.vincent.model.AddSource
import fr.geoking.vincent.model.Bottle
import fr.geoking.vincent.model.SugarLevel
import fr.geoking.vincent.model.WineCategory
import fr.geoking.vincent.model.WineColor
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PriceCompareLinksTest {

    private fun sampleBottle(
        domain: String = "Chateau Margaux",
        vintage: String = "2015",
        appellation: String = "Margaux",
    ) = Bottle(
        id = "t1",
        domain = domain,
        appellation = appellation,
        color = WineColor.RED,
        category = WineCategory.OTHER,
        vintage = vintage,
        price = 100,
        quantity = 1,
        rating = 0.0,
        cellarSpot = "",
        provenance = "",
        merchant = "—",
        purchaseDate = "",
        occasion = "",
        alcoholLevel = 13.0,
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
    )

    @Test
    fun buildsCleanUrlsWithoutAffiliateIds() {
        val links = bottlePriceCompareLinks(sampleBottle(), AffiliateIds())
        assertEquals(7, links.size)
        val amazon = links.first { it.label == "Amazon" }.url
        val ws = links.first { it.label == "Wine-Searcher" }.url
        assertEquals(
            "https://www.amazon.fr/s?k=Chateau+Margaux+2015+Margaux+vin",
            amazon,
        )
        assertFalse(amazon.contains("tag="), "must not invent Amazon affiliate tags")
        assertEquals(
            "https://www.wine-searcher.com/find/Chateau+Margaux+2015+Margaux",
            ws,
        )
        assertFalse(ws.contains("referring_site="))
    }

    @Test
    fun appendsAffiliateParamsOnlyWhenConfigured() {
        val affiliates = AffiliateIds(amazonTag = "vincent-21", wineSearcherId = "partner42")
        val links = bottlePriceCompareLinks(sampleBottle(), affiliates)
        val amazon = links.first { it.label == "Amazon" }.url
        val ws = links.first { it.label == "Wine-Searcher" }.url
        assertTrue(amazon.endsWith("&tag=vincent-21"))
        assertTrue(ws.endsWith("?syn=1&referring_site=partner42"))
    }

    @Test
    fun blankBottleReturnsNoLinks() {
        val links = bottlePriceCompareLinks(
            sampleBottle(domain = "  ", vintage = "NM", appellation = ""),
            AffiliateIds(),
        )
        assertTrue(links.isEmpty())
    }

    @Test
    fun amazonAndWineSearcherHelpers() {
        assertEquals("https://www.amazon.fr/s?k=Margaux+vin", amazonSearchUrl("Margaux"))
        assertEquals(
            "https://www.amazon.fr/s?k=Margaux+vin&tag=my-tag",
            amazonSearchUrl("Margaux", "my-tag"),
        )
        assertEquals("https://www.wine-searcher.com/find/Margaux", wineSearcherUrl("Margaux"))
        assertEquals(
            "https://www.wine-searcher.com/find/Margaux?syn=1&referring_site=abc",
            wineSearcherUrl("Margaux", "abc"),
        )
    }
}
