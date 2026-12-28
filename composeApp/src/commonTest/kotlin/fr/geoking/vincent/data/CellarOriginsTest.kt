package fr.geoking.vincent.data

import fr.geoking.vincent.model.Appellation
import fr.geoking.vincent.model.Bottle
import fr.geoking.vincent.model.WineCategory
import fr.geoking.vincent.model.WineColor
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class CellarOriginsTest {

    @BeforeTest
    fun setup() {
        Cellar.bottles.clear()
        Appellations.all.clear()
        OriginGeocoder.loadCentroids(
            """
            {
              "macroRegions": {
                "bordeaux": {"lat": 44.84, "lon": -0.58, "label": "Bordeaux"},
                "bourgogne": {"lat": 47.0, "lon": 4.8, "label": "Bourgogne"},
                "rioja": {"lat": 42.5, "lon": -2.5, "label": "Rioja"}
              },
              "countries": {
                "ES": {"lat": 40.0, "lon": -3.7, "label": "Espagne"},
                "IT": {"lat": 42.5, "lon": 12.5, "label": "Italie"}
              },
              "aliases": {
                "rioja": "rioja",
                "espagne": "ES",
                "italie": "IT"
              }
            }
            """.trimIndent(),
        )
        Appellations.import(
            listOf(
                Appellation(id = "inao-42", name = "Margaux", sign = "AOC", department = "33", geoAsset = "42.geojson"),
                Appellation(id = "inao-21", name = "Gevrey-Chambertin", sign = "AOC", department = "21", geoAsset = "21.geojson"),
            ),
        )
    }

    @Test
    fun aggregatesAppellationsAndSumsQuantities() {
        Cellar.bottles.add(sample(id = "a1", appellation = "Margaux", provenance = "Margaux, FR", quantity = 1))
        Cellar.bottles.add(sample(id = "a2", appellation = "Margaux", provenance = "Margaux, FR", quantity = 3))
        Cellar.bottles.add(sample(id = "b1", appellation = "Gevrey-Chambertin", provenance = "Bourgogne", quantity = 2))

        val aggregates = CellarOrigins.aggregate()
        assertEquals(2, aggregates.size)
        assertEquals(2, CellarOrigins.distinctOriginCount())

        val margaux = aggregates.first { it.origin.key == "app:inao-42" }
        assertEquals(OriginKind.Appellation, margaux.origin.kind)
        assertEquals(4, margaux.bottleCount)
        assertEquals("bordeaux", margaux.origin.macroRegionKey)
    }

    @Test
    fun aggregatesMacroRegionsFromProvenance() {
        Cellar.bottles.add(
            sample(
                id = "r1",
                appellation = "",
                provenance = "Rioja",
                category = WineCategory.BORDEAUX,
                domain = "Bodega Test",
            ),
        )
        val aggregates = CellarOrigins.aggregate()
        assertEquals(1, aggregates.size)
        assertEquals(OriginKind.MacroRegion, aggregates.first().origin.kind)
        assertEquals("macro:rioja", aggregates.first().origin.key)
    }

    @Test
    fun aggregatesCountriesFromTrailingIso() {
        Cellar.bottles.add(
            sample(
                id = "c1",
                appellation = "",
                provenance = "Unknown winery, ES",
                category = WineCategory.BORDEAUX,
            ),
        )
        Cellar.bottles.add(
            sample(
                id = "c2",
                appellation = "",
                provenance = "Toscane, Italie",
                category = WineCategory.BORDEAUX,
            ),
        )
        val byKey = CellarOrigins.aggregate().associateBy { it.origin.key }
        assertTrue("country:ES" in byKey)
        assertTrue("country:IT" in byKey)
        assertEquals(OriginKind.Country, byKey.getValue("country:ES").origin.kind)
    }

    @Test
    fun aggregatesUnmappedDomainsAndProvenances() {
        Cellar.bottles.add(
            sample(
                id = "u1",
                appellation = "",
                provenance = "",
                domain = "Mystery Estate",
                category = WineCategory.OTHER,
            ),
        )
        Cellar.bottles.add(
            sample(
                id = "u2",
                appellation = "",
                provenance = "Somewhere obscure",
                domain = "Other Domain",
                category = WineCategory.OTHER,
            ),
        )
        val aggregates = CellarOrigins.aggregate()
        assertEquals(2, aggregates.size)
        assertTrue(aggregates.all { it.origin.kind == OriginKind.Unmapped })
        assertTrue(aggregates.any { it.origin.label.contains("Mystery") })
        assertTrue(aggregates.any { it.origin.label.contains("Somewhere") })
    }

    @Test
    fun colorFilterLimitsAggregationAndDistinctCount() {
        Cellar.bottles.add(
            sample(id = "red", appellation = "Margaux", provenance = "Margaux", color = WineColor.RED, quantity = 2),
        )
        Cellar.bottles.add(
            sample(
                id = "white",
                appellation = "Gevrey-Chambertin",
                provenance = "Bourgogne",
                color = WineColor.WHITE,
                quantity = 5,
            ),
        )

        val redOnly = CellarOrigins.aggregate(WineColor.RED)
        assertEquals(1, redOnly.size)
        assertEquals("app:inao-42", redOnly.first().origin.key)
        assertEquals(2, redOnly.first().bottleCount)
        assertEquals(1, CellarOrigins.distinctOriginCount(WineColor.RED))
        assertEquals(2, CellarOrigins.distinctOriginCount())
    }

    @Test
    fun domainAndProvenanceSummaryOnAggregate() {
        Cellar.bottles.add(
            sample(id = "d1", appellation = "Margaux", provenance = "Margaux, FR", domain = "Château A", quantity = 1),
        )
        Cellar.bottles.add(
            sample(id = "d2", appellation = "Margaux", provenance = "Haut-Médoc", domain = "Château B", quantity = 2),
        )
        Cellar.bottles.add(
            sample(id = "d3", appellation = "Margaux", provenance = "Margaux, FR", domain = "Château A", quantity = 1),
        )

        val agg = CellarOrigins.aggregate().single()
        assertEquals(4, agg.bottleCount)
        assertEquals(2, agg.domainCount)
        assertEquals(listOf("Château A", "Château B"), agg.domains)
        assertEquals(setOf("Haut-Médoc", "Margaux, FR"), agg.provenances.toSet())

        val byDomain = agg.bottlesByDomain()
        assertEquals(2, byDomain.size)
        assertEquals(2, byDomain.first { it.first == "Château A" }.second.size)
    }

    @Test
    fun macroKeyForDepartmentMapsFrenchWineRegions() {
        assertEquals("bordeaux", OriginGeocoder.macroKeyForDepartment("33"))
        assertEquals("bourgogne", OriginGeocoder.macroKeyForDepartment("21"))
        assertEquals(44.84 to -0.58, OriginGeocoder.centroidForMacro("bordeaux"))
        assertEquals("Bordeaux", OriginGeocoder.labelForMacro("bordeaux"))
    }

    private fun sample(
        id: String,
        appellation: String,
        provenance: String,
        domain: String = "Domain",
        category: WineCategory = WineCategory.BORDEAUX,
        color: WineColor = WineColor.RED,
        quantity: Int = 1,
    ) = Bottle(
        id = id,
        domain = domain,
        appellation = appellation,
        color = color,
        category = category,
        vintage = "2020",
        price = 20,
        quantity = quantity,
        rating = 4.0,
        cellarSpot = "A1",
        provenance = provenance,
        merchant = "Test",
        purchaseDate = "2024",
        occasion = "Test",
    )
}
