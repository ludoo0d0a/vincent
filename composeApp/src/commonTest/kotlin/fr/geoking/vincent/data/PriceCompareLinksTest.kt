package fr.geoking.vincent.data

import fr.geoking.vincent.model.SampleData
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PriceCompareLinksTest {

    private val bottle = SampleData.bottles.first().copy(domain = "Chateau Margaux", vintage = "2015", appellation = "Margaux")

    @Test
    fun defaultLinksAreCleanNonAffiliateUrls() {
        val urls = PriceCompareUrlBuilder().links(bottle).associate { it.label to it.url }
        assertEquals(
            mapOf(
                "Nicolas" to "https://www.nicolas.com/fr/search?text=Chateau+Margaux+2015+Margaux",
                "Vinatis" to "https://www.vinatis.com/?s=Chateau+Margaux+2015+Margaux",
                "Amazon" to "https://www.amazon.fr/s?k=Chateau+Margaux+2015+Margaux+vin",
                "Lavinia" to "https://www.lavinia.com/fr-fr/catalogsearch/result/?q=Chateau+Margaux+2015+Margaux",
                "Vivino" to "https://www.vivino.com/search/wines?q=Chateau%20Margaux%202015%20Margaux",
                "Wine-Searcher" to "https://www.wine-searcher.com/find/Chateau+Margaux+2015+Margaux",
                "Google" to "https://www.google.com/search?q=Chateau%20Margaux%202015%20Margaux+prix+vin",
            ),
            urls,
        )
    }

    @Test
    fun blankConfigMatchesCleanUrls() {
        val blank = AffiliateConfig.parse(amazonTag = " ", spec = "vinatis:ref=;unknown:x=1;garbage")
        assertEquals(PriceCompareUrlBuilder().links(bottle), bottlePriceCompareLinks(bottle, blank))
    }

    @Test
    fun configuredAffiliateParamsAreAppended() {
        val config = AffiliateConfig.parse(amazonTag = "test-21", spec = "wine-searcher:ref=abc;vinatis:utm_source=vincent")
        val builder = PriceCompareUrlBuilder(config)
        assertEquals("https://www.amazon.fr/s?k=Margaux+vin&tag=test-21", builder.url(PriceRetailer.AMAZON, "Margaux"))
        assertEquals("https://www.wine-searcher.com/find/Margaux?ref=abc", builder.url(PriceRetailer.WINE_SEARCHER, "Margaux"))
        assertEquals("https://www.vinatis.com/?s=Margaux&utm_source=vincent", builder.url(PriceRetailer.VINATIS, "Margaux"))
        assertEquals("https://www.nicolas.com/fr/search?text=Margaux", builder.url(PriceRetailer.NICOLAS, "Margaux"))
    }

    @Test
    fun queryIsEncoded() {
        assertEquals(
            "https://www.amazon.fr/s?k=Mo%C3%ABt+%26+Chandon+vin",
            PriceCompareUrlBuilder().url(PriceRetailer.AMAZON, "Moët & Chandon"),
        )
    }

    @Test
    fun blankBottleReturnsNoLinks() {
        assertTrue(PriceCompareUrlBuilder().links(bottle.copy(domain = " ", vintage = "NM", appellation = "")).isEmpty())
    }
}
