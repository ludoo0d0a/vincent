package fr.geoking.vincent.data

import fr.geoking.vincent.model.SampleData
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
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
                "V and B" to "https://www.vandb.fr/recherche?q=Chateau+Margaux+2015+Margaux",
                "1jour1vin" to "https://www.1jour1vin.com/fr?sf-term=Chateau+Margaux+2015+Margaux",
                "Nicolas" to "https://www.nicolas.com/fr/search/?text=Chateau+Margaux+2015+Margaux",
                "Vinatis" to "https://www.vinatis.com/?s=Chateau+Margaux+2015+Margaux",
                "Lavinia" to "https://www.lavinia.com/fr-fr/catalogsearch/result/?q=Chateau+Margaux+2015+Margaux",
                "Millésima" to "https://www.millesima.fr/search?searchTerm=Chateau+Margaux+2015+Margaux",
                "iDealwine" to "https://www.idealwine.com/fr/acheter-du-vin/recherche-Chateau_Margaux_2015_Margaux",
                "Avenue des Vins" to "https://www.avenuedesvins.fr/fr/recherche?s=Chateau+Margaux+2015+Margaux",
                "Twil" to "https://www.twil.fr/twilsearch/preview/?q=Chateau+Margaux+2015+Margaux",
                "Vente à la Propriété" to
                    "https://www.ventealapropriete.com/fr/resultats-de-recherche?query=Chateau+Margaux+2015+Margaux",
                "Chateaunet" to "https://www.chateaunet.com/catalogsearch/result/?q=Chateau+Margaux+2015+Margaux",
                "Le Petit Ballon" to "https://www.lepetitballon.com/search?q=Chateau+Margaux+2015+Margaux",
                "Chais d'Œuvre" to "https://www.chaisdoeuvre.fr/search?q=Chateau+Margaux+2015+Margaux",
                "Vivino" to "https://www.vivino.com/search/wines?q=Chateau%20Margaux%202015%20Margaux",
                "Wine-Searcher" to "https://www.wine-searcher.com/find/Chateau+Margaux+2015+Margaux",
                "Amazon" to "https://www.amazon.fr/s?k=Chateau+Margaux+2015+Margaux+vin",
                "Google" to "https://www.google.com/search?q=Chateau%20Margaux%202015%20Margaux+prix+vin",
            ),
            urls,
        )
        assertTrue(PriceCompareUrlBuilder().links(bottle).none { it.affiliated })
    }

    @Test
    fun quickBuyPartnersArePrioritizedAndExcludeAmazonGoogle() {
        val labels = PriceCompareUrlBuilder().quickBuyLinks(bottle).map { it.label }
        assertEquals("V and B", labels.first())
        assertEquals("1jour1vin", labels[1])
        assertTrue(labels.contains("Nicolas"))
        assertTrue(labels.contains("Vivino"))
        assertTrue(labels.contains("Wine-Searcher"))
        assertFalse(labels.contains("Amazon"))
        assertFalse(labels.contains("Google"))
        assertEquals(PriceRetailer.quickBuyPartners.map { it.label }, labels)
    }

    @Test
    fun blankConfigMatchesCleanUrls() {
        val blank = AffiliateConfig.parse(
            amazonTag = " ",
            spec = "vinatis:ref=;millesima:utm=;idealwine:x=;vandb:redirect=;unknown:x=1;garbage",
        )
        assertEquals(PriceCompareUrlBuilder().links(bottle), bottlePriceCompareLinks(bottle, blank))
        assertEquals(PriceCompareUrlBuilder().quickBuyLinks(bottle), bottleQuickBuyLinks(bottle, blank))
        assertNull(blank.redirectTemplate(PriceRetailer.VANDB))
        assertFalse(blank.isAffiliated(PriceRetailer.VINATIS))
    }

    @Test
    fun configuredAffiliateParamsAreAppended() {
        val config = AffiliateConfig.parse(
            amazonTag = "test-21",
            spec = "wine-searcher:ref=abc;vinatis:utm_source=vincent;nicolas:aff=nico1;millesima:utm_campaign=vincent;idealwine:ref=idw;vandb:utm_source=vincent",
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
        assertEquals(
            "https://www.vandb.fr/recherche?q=Margaux&utm_source=vincent",
            builder.url(PriceRetailer.VANDB, "Margaux"),
        )
        // Unconfigured partner stays clean
        assertEquals("https://www.lavinia.com/fr-fr/catalogsearch/result/?q=Margaux", builder.url(PriceRetailer.LAVINIA, "Margaux"))
        assertTrue(config.isAffiliated(PriceRetailer.VANDB))
        assertFalse(config.isAffiliated(PriceRetailer.LAVINIA))
    }

    @Test
    fun redirectTemplateWrapsEncodedHttpsDestination() {
        val config = AffiliateConfig.parse(
            spec = "1jour1vin:redirect=https://track.example.com/click?url={url};vinatis:utm_source=vincent;vinatis:redirect=https://www.awin1.com/cread.php?ued={url}",
        )
        val builder = PriceCompareUrlBuilder(config)
        val jour = builder.url(PriceRetailer.JOUR1VIN, "Margaux")
        assertEquals(
            "https://track.example.com/click?url=${"https://www.1jour1vin.com/fr?sf-term=Margaux".urlEncode()}",
            jour,
        )
        // Params applied to destination before wrapping
        val vinatis = builder.url(PriceRetailer.VINATIS, "Margaux")
        assertEquals(
            "https://www.awin1.com/cread.php?ued=${"https://www.vinatis.com/?s=Margaux&utm_source=vincent".urlEncode()}",
            vinatis,
        )
        assertTrue(builder.links(bottle).first { it.retailer == PriceRetailer.JOUR1VIN }.affiliated)
    }

    @Test
    fun redirectTemplateRejectsNonHttpsAndMissingPlaceholder() {
        val config = AffiliateConfig.parse(
            spec = "twil:redirect=http://insecure.example/{url};chateaunet:redirect=https://track.example.com/no-placeholder;le-petit-ballon:redirect=https://ok.example/?u={url}",
        )
        assertNull(config.redirectTemplate(PriceRetailer.TWIL))
        assertNull(config.redirectTemplate(PriceRetailer.CHATEAUNET))
        assertEquals("https://ok.example/?u={url}", config.redirectTemplate(PriceRetailer.LE_PETIT_BALLON))
        assertEquals(
            "https://www.twil.fr/twilsearch/preview/?q=Margaux",
            PriceCompareUrlBuilder(config).url(PriceRetailer.TWIL, "Margaux"),
        )
    }

    @Test
    fun accentsAndSpacesAreEncodedForEveryRetailer() {
        val builder = PriceCompareUrlBuilder()
        val query = PriceCompareUrlBuilder.searchQuery(accented)!!
        assertEquals("Moët & Chandon 2012 Champagne", query)

        val expectedPlus = "Mo%C3%ABt+%26+Chandon+2012+Champagne"
        val expectedEncoded = "Mo%C3%ABt%20%26%20Chandon%202012%20Champagne"
        val expectedSlug = "Mo%C3%ABt_%26_Chandon_2012_Champagne"

        assertEquals("https://www.vandb.fr/recherche?q=$expectedPlus", builder.url(PriceRetailer.VANDB, query))
        assertEquals("https://www.1jour1vin.com/fr?sf-term=$expectedPlus", builder.url(PriceRetailer.JOUR1VIN, query))
        assertEquals("https://www.nicolas.com/fr/search/?text=$expectedPlus", builder.url(PriceRetailer.NICOLAS, query))
        assertEquals("https://www.vinatis.com/?s=$expectedPlus", builder.url(PriceRetailer.VINATIS, query))
        assertEquals(
            "https://www.lavinia.com/fr-fr/catalogsearch/result/?q=$expectedPlus",
            builder.url(PriceRetailer.LAVINIA, query),
        )
        assertEquals(
            "https://www.millesima.fr/search?searchTerm=$expectedPlus",
            builder.url(PriceRetailer.MILLESIMA, query),
        )
        assertEquals(
            "https://www.idealwine.com/fr/acheter-du-vin/recherche-$expectedSlug",
            builder.url(PriceRetailer.IDEALWINE, query),
        )
        assertEquals(
            "https://www.avenuedesvins.fr/fr/recherche?s=$expectedPlus",
            builder.url(PriceRetailer.AVENUE_DES_VINS, query),
        )
        assertEquals("https://www.twil.fr/twilsearch/preview/?q=$expectedPlus", builder.url(PriceRetailer.TWIL, query))
        assertEquals(
            "https://www.ventealapropriete.com/fr/resultats-de-recherche?query=$expectedPlus",
            builder.url(PriceRetailer.VENTE_A_LA_PROPRIETE, query),
        )
        assertEquals(
            "https://www.chateaunet.com/catalogsearch/result/?q=$expectedPlus",
            builder.url(PriceRetailer.CHATEAUNET, query),
        )
        assertEquals(
            "https://www.lepetitballon.com/search?q=$expectedPlus",
            builder.url(PriceRetailer.LE_PETIT_BALLON, query),
        )
        assertEquals(
            "https://www.chaisdoeuvre.fr/search?q=$expectedPlus",
            builder.url(PriceRetailer.CHAIS_DOEUVRE, query),
        )
        assertEquals(
            "https://www.vivino.com/search/wines?q=$expectedEncoded",
            builder.url(PriceRetailer.VIVINO, query),
        )
        assertEquals(
            "https://www.wine-searcher.com/find/$expectedPlus",
            builder.url(PriceRetailer.WINE_SEARCHER, query),
        )
        assertEquals(
            "https://www.amazon.fr/s?k=Mo%C3%ABt+%26+Chandon+vin",
            builder.url(PriceRetailer.AMAZON, "Moët & Chandon"),
        )
        assertEquals(
            "https://www.google.com/search?q=$expectedEncoded+prix+vin",
            builder.url(PriceRetailer.GOOGLE, query),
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
                "vandb", "1jour1vin", "nicolas", "vinatis", "lavinia", "millesima", "idealwine",
                "avenue-des-vins", "twil", "vente-a-la-propriete", "chateaunet",
                "le-petit-ballon", "chais-doeuvre",
                "vivino", "wine-searcher", "amazon", "google",
            ),
            PriceRetailer.entries.map { it.key }.toSet(),
        )
    }
}
