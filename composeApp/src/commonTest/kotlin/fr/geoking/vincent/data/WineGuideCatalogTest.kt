package fr.geoking.vincent.data

import fr.geoking.vincent.model.WineColor
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class WineGuideCatalogTest {

    @Test
    fun catalogHasExpectedCoverage() {
        val grapes = WineGuideCatalog.grapes()
        val regions = WineGuideCatalog.regions()
        assertTrue(grapes.size >= 20, "expected >=20 grapes, got ${grapes.size}")
        assertTrue(regions.size in 16..20, "expected 16-20 regions, got ${regions.size}")
        assertEquals(grapes.size + regions.size, WineGuideCatalog.entries.size)
        assertTrue(grapes.all { it.kind == WineGuideKind.GRAPE })
        assertTrue(regions.all { it.kind == WineGuideKind.REGION })
    }

    @Test
    fun entriesAreCompleteAndUnique() {
        val ids = WineGuideCatalog.entries.map { it.id }
        assertEquals(ids.size, ids.toSet().size, "duplicate ids")
        WineGuideCatalog.entries.forEach { e ->
            assertTrue(e.name.isNotBlank(), "${e.id}: blank name")
            assertTrue(e.summary.length >= 40, "${e.id}: summary too short")
            assertTrue(e.colors.isNotEmpty(), "${e.id}: no colors")
            assertTrue(e.aromas.isNotEmpty(), "${e.id}: no aromas")
            assertTrue(e.pairings.isNotEmpty(), "${e.id}: no pairings")
            assertTrue(e.aging.isNotBlank(), "${e.id}: blank aging")
            assertTrue(e.servingTempC.first <= e.servingTempC.last, "${e.id}: bad temp range")
            assertTrue(
                listOfNotNull(e.profile.sweetness, e.profile.body, e.profile.acidity, e.profile.tannins)
                    .isNotEmpty(),
                "${e.id}: no profile gauges",
            )
        }
    }

    @Test
    fun requiredGrapesAndRegionsPresent() {
        val names = WineGuideCatalog.entries.map { it.name.lowercase() }.toSet()
        listOf(
            "chardonnay", "sauvignon blanc", "riesling", "gewurztraminer", "chenin blanc",
            "viognier", "pinot gris", "pinot noir", "cabernet sauvignon", "merlot",
            "syrah", "grenache", "gamay", "malbec", "cabernet franc", "mourv\u00E8dre",
            "sangiovese", "nebbiolo", "tempranillo", "pinot meunier",
        ).forEach { assertTrue(names.contains(it), "missing grape: $it") }

        listOf(
            "bordeaux", "bourgogne", "vall\u00E9e du rh\u00F4ne", "vall\u00E9e de la loire", "alsace",
            "champagne", "provence", "beaujolais", "languedoc-roussillon", "sud-ouest",
            "jura", "savoie", "corse", "chablis", "sauternes", "toscane", "pi\u00E9mont", "rioja",
        ).forEach { assertTrue(names.contains(it), "missing region: $it") }
    }

    @Test
    fun searchFindsChardonnayAndBordeaux() {
        val chard = WineGuideCatalog.search("chardonnay")
        assertTrue(chard.any { it.id == "chardonnay" })
        // Related regions (e.g. Chablis / Bourgogne) may also match via keywords.
        assertTrue(chard.any { it.matchesLoose("chardonnay") })

        val bx = WineGuideCatalog.search("bordeaux")
        assertTrue(bx.any { it.id == "bordeaux" })
        assertTrue(bx.any { it.matchesLoose("bordeaux") })
    }

    @Test
    fun searchIsAccentInsensitive() {
        assertTrue(WineGuideCatalog.search("mourvedre").any { it.id == "mourvedre" })
        assertTrue(WineGuideCatalog.search("Mourv\u00E8dre").any { it.id == "mourvedre" })
        assertTrue(WineGuideCatalog.search("piemont").any { it.id == "piemont" })
        assertTrue(WineGuideCatalog.search("Pi\u00E9mont").any { it.id == "piemont" })
        assertTrue(WineGuideCatalog.search("vallee").any { it.id.contains("vallee") })
    }

    @Test
    fun searchMatchesStyleKeywords() {
        val sec = WineGuideCatalog.search("sec")
        assertTrue(sec.isNotEmpty())
        assertTrue(sec.any { it.id == "chardonnay" || it.id == "sauvignon-blanc" })

        val fort = WineGuideCatalog.search("fort")
        assertTrue(fort.isNotEmpty())
        assertTrue(fort.any { it.id in listOf("cabernet-sauvignon", "syrah", "bordeaux", "mourvedre") })

        val puissant = WineGuideCatalog.search("puissant")
        assertTrue(puissant.isNotEmpty())

        val doux = WineGuideCatalog.search("doux")
        assertTrue(doux.any { it.id == "sauternes" || it.id == "gewurztraminer" })

        val leger = WineGuideCatalog.search("l\u00E9ger")
        assertTrue(leger.any { it.id == "gamay" || it.id == "beaujolais" || it.id == "pinot-noir" })
    }

    @Test
    fun filtersByKindAndColor() {
        val grapes = WineGuideCatalog.search("", kind = WineGuideKind.GRAPE)
        assertEquals(WineGuideCatalog.grapes().size, grapes.size)

        val regions = WineGuideCatalog.search("", kind = WineGuideKind.REGION)
        assertEquals(WineGuideCatalog.regions().size, regions.size)

        val reds = WineGuideCatalog.search("", color = WineColor.RED)
        assertTrue(reds.isNotEmpty())
        assertTrue(reds.all { WineColor.RED in it.colors })

        val sparklingGrapes = WineGuideCatalog.search(
            query = "",
            kind = WineGuideKind.GRAPE,
            color = WineColor.SPARKLING,
        )
        assertTrue(sparklingGrapes.any { it.id == "chardonnay" || it.id == "pinot-meunier" })
        assertTrue(sparklingGrapes.all { it.kind == WineGuideKind.GRAPE && WineColor.SPARKLING in it.colors })
    }

    @Test
    fun foldAccentsStripsDiacritics() {
        assertEquals("mourvedre", WineGuideCatalog.foldAccents("Mourv\u00E8dre").lowercase())
        assertEquals("cepages", WineGuideCatalog.foldAccents("c\u00E9pages"))
        assertEquals("rose", WineGuideCatalog.foldAccents("ros\u00E9"))
    }

    @Test
    fun byIdLookup() {
        assertNotNull(WineGuideCatalog.byId("pinot-noir"))
        assertEquals(null, WineGuideCatalog.byId("nope"))
    }

    @Test
    fun emptyQueryReturnsAllWhenUnfiltered() {
        assertEquals(WineGuideCatalog.entries.size, WineGuideCatalog.search("").size)
        assertFalse(WineGuideCatalog.search("zzzz-inexistant").isNotEmpty())
    }

    private fun WineGuideEntry.matchesLoose(q: String): Boolean =
        WineGuideCatalog.foldAccents(name.lowercase())
            .contains(WineGuideCatalog.foldAccents(q.lowercase()))
}
