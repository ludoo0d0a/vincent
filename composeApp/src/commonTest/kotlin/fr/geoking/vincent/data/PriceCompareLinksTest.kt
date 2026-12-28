package fr.geoking.vincent.data

import fr.geoking.vincent.model.SampleData
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PriceCompareLinksTest {

    private val bottle = SampleData.bottles.first().copy(
        domain = "Chateau Margaux",
        vintage = "2015",
        appellation = "Margaux",
    )

    private val accented = SampleData.bottles.first().copy(
        domain = "Moët & Chandon",
        vintage = "2012",
        appellation = "Champagne",
    )

    @Test
    fun defaultLinksAreCleanNonAffiliateUrls() {
        val urls = PriceCompareUrlBuilder().links(bottle).associate { it.label to it.url }
        assertEquals(
            mapOf(
                "Nicolas" to "https://www.nicolas.com/fr/search/?text=Chateau+Margaux+2015+Margaux",
                "Vinatis" to "https://www.vinatis.com/?s=Chateau+Margaux+2015+Margaux",
                "Lavinia" to "https://www.lavinia.com/fr-fr/catalogsearch/result/?q=Chateau+Margaux+2015+Margaux",
                "Millésima" to "https://www.millesima.fr/search?searchTerm=Chateau+Margaux+2015+Margaux",
                "iDealwine" to "https://www.idealwine.com/fr/acheter-du-vin/recherche-Chateau_Margaux_2015_Margaux",
                "Vivino" to "https://www.vivino.com/search/wines?q=Chateau%20Margaux%202015%20Margaux",
                "Wine-Searcher" to "https://www.wine-searcher.com/find/Chateau+Margaux+2015+Margaux",
                "Amazon" to "https://www.amazon.fr/s?k=Chateau+Margaux+2015+Margaux+vin",
                "Google" to "https://www.google.com/search?q=Chateau%20Margaux%202015%20Margaux+prix+vin",
            ),
            urls,
        )
    }

    @Test
    fun quickBuyPartnersIncludeFrenchRetailersAndComparators() {
        val labels = PriceCompareUrlBuilder().quickBuyLinks(bottle).map { it.label }
        assertEquals(
            listOf("Nicolas", "Vinatis", "Lavinia", "Millésima", "iDealwine", "Vivino", "Wine-Searcher"),
            labels,
        )
        assertFalse(labels.contains("Amazon"))
        assertFalse(labels.contains("Google"))
        assertEquals(PriceRetailer.quickBuyPartners.map { it.label }, labels)
    }

    @Test
    fun blankConfigMatchesCleanUrls() {
        val blank = AffiliateConfig.parse(
            amazonTag = " ",
            spec = "vinatis:ref=;millesima:utm=;idealwine:x=;unknown:x=1;garbage",
        )
        assertEquals(PriceCompareUrlBuilder().links(bottle), bottlePriceCompareLinks(bottle, blank))
        assertEquals(PriceCompareUrlBuilder().quickBuyLinks(bottle), bottleQuickBuyLinks(bottle, blank))
    }

    @Test
    fun configuredAffiliateParamsAreAppended() {
        val config = AffiliateConfig.parse(
            amazonTag = "test-21",
            spec = "wine-searcher:ref=abc;vinatis:utm_source=vincent;nicolas:aff=nico1;millesima:utm_campaign=vincent;idealwine:ref=idw",
        )
        val builder = PriceCompareUrlBuilder(config)
        assertEquals("https://www.amazon.fr/s?k=Margaux+vin&tag=test-21", builder.url(PriceRetailer.AMAZON, "Margaux"))
        assertEquals("https://www.wine-searcher.com/find/Margaux?ref=abc", builder.url(PriceRetailer.WINE_SEARCHER, "Margaux"))
        assertEquals("https://www.vinatis.com/?s=Margaux&utm_source=vincent", builder.url(PriceRetailer.VINATIS, "Margaux"))
        assertEquals("https://www.nicolas.com/fr/search/?text=Margaux&aff=nico1", builder.url(PriceRetailer.NICOLAS, "Margaux"))
        assertEquals(
            "https://www.millesima.fr/search?searchTerm=Margaux&utm_campaign=vincent",
            builder.url(PriceRetailer.MILLESIMA, "Margaux"),
        )
        assertEquals(
            "https://www.idealwine.com/fr/acheter-du-vin/recherche-Margaux?ref=idw",
            builder.url(PriceRetailer.IDEALWINE, "Margaux"),
        )
        // Unconfigured partner stays clean
        assertEquals("https://www.lavinia.com/fr-fr/catalogsearch/result/?q=Margaux", builder.url(PriceRetailer.LAVINIA, "Margaux"))
    }

    @Test
    fun accentsAndSpacesAreEncoded() {
        val builder = PriceCompareUrlBuilder()
        val query = PriceCompareUrlBuilder.searchQuery(accented)!!
        assertEquals("Moët & Chandon 2012 Champagne", query)

        assertEquals(
            "https://www.amazon.fr/s?k=Mo%C3%ABt+%26+Chandon+vin",
            builder.url(PriceRetailer.AMAZON, "Moët & Chandon"),
        )
        assertEquals(
            "https://www.nicolas.com/fr/search/?text=Mo%C3%ABt+%26+Chandon+2012+Champagne",
            builder.url(PriceRetailer.NICOLAS, query),
        )
        assertEquals(
            "https://www.millesima.fr/search?searchTerm=Mo%C3%ABt+%26+Chandon+2012+Champagne",
            builder.url(PriceRetailer.MILLESIMA, query),
        )
        assertEquals(
            "https://www.idealwine.com/fr/acheter-du-vin/recherche-Mo%C3%ABt_%26_Chandon_2012_Champagne",
            builder.url(PriceRetailer.IDEALWINE, query),
        )
        assertEquals(
            "https://www.vivino.com/search/wines?q=Mo%C3%ABt%20%26%20Chandon%202012%20Champagne",
            builder.url(PriceRetailer.VIVINO, query),
        )
        assertTrue(builder.links(accented).all { it.url.contains("Mo%C3%ABt") })
    }

    @Test
    fun blankBottleReturnsNoLinks() {
        val empty = bottle.copy(domain = " ", vintage = "NM", appellation = "")
        assertTrue(PriceCompareUrlBuilder().links(empty).isEmpty())
        assertTrue(PriceCompareUrlBuilder().quickBuyLinks(empty).isEmpty())
    }

    @Test
    fun affiliateKeysCoverAllRetailers() {
        assertEquals(
            setOf(
                "nicolas", "vinatis", "lavinia", "millesima", "idealwine",
                "vivino", "wine-searcher", "amazon", "google",
            ),
            PriceRetailer.entries.map { it.key }.toSet(),
        )
    }
}
