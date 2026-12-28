package fr.geoking.vincent.data

import fr.geoking.vincent.model.WineColor
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class WineGuideCatalogTest {

    private fun ids(query: String, kind: WineGuideKind? = null, color: WineColor? = null) =
        WineGuideCatalog.search(query, kind, color).map { it.id }

    @Test
    fun catalogHasExpectedCoverage() {
        val grapes = WineGuideCatalog.grapes()
        val regions = WineGuideCatalog.regions()
        assertTrue(grapes.size >= 20, "expected at least 20 grapes, got ${grapes.size}")
        assertTrue(regions.size in 16..20, "expected 16–20 regions, got ${regions.size}")
        assertEquals(grapes.size + regions.size, WineGuideCatalog.entries.size)
        assertTrue(grapes.all { it.kind == WineGuideKind.GRAPE })
        assertTrue(regions.all { it.kind == WineGuideKind.REGION })
        assertEquals("Cépage", WineGuideKind.GRAPE.labelFr)
        assertEquals("Région & appellation", WineGuideKind.REGION.labelFr)
    }

    @Test
    fun entriesAreCompleteAndUnique() {
        val ids = WineGuideCatalog.entries.map { it.id }
        assertEquals(ids.size, ids.toSet().size, "duplicate ids")
        WineGuideCatalog.entries.forEach { e ->
            assertTrue(e.id.matches(Regex("[a-z0-9-]+")), "${e.id}: bad id")
            assertTrue(e.name.isNotBlank(), "${e.id}: blank name")
            assertTrue(e.origin.isNotBlank(), "${e.id}: blank origin")
            assertTrue(e.summary.length >= 40, "${e.id}: summary too short")
            assertTrue(e.colors.isNotEmpty(), "${e.id}: no colors")
            assertTrue(e.aromas.isNotEmpty() && e.aromas.all { it.isNotBlank() }, "${e.id}: no aromas")
            assertTrue(e.pairings.isNotEmpty() && e.pairings.all { it.isNotBlank() }, "${e.id}: no pairings")
            assertTrue(e.styles.isNotEmpty(), "${e.id}: no styles")
            assertTrue(e.aging.isNotBlank(), "${e.id}: blank aging")
            assertTrue(e.servingTempC.first in 5..20 && e.servingTempC.last in e.servingTempC.first..20, "${e.id}: bad temperature")
            with(e.profile) {
                listOf(sweetness, body, acidity, tannins).forEach { assertTrue(it in 0..5, "${e.id}: gauge $it") }
            }
        }
    }

    @Test
    fun requiredGrapesAndRegionsPresent() {
        val grapes = WineGuideCatalog.grapes().map { it.name }.toSet()
        listOf(
            "Chardonnay", "Sauvignon Blanc", "Riesling", "Gewurztraminer", "Chenin Blanc",
            "Viognier", "Pinot Gris", "Pinot Noir", "Cabernet Sauvignon", "Merlot",
            "Syrah", "Grenache", "Gamay", "Malbec", "Cabernet Franc", "Mourvèdre",
            "Sangiovese", "Nebbiolo", "Tempranillo", "Pinot Meunier",
        ).forEach { assertTrue(it in grapes, "missing grape: $it") }

        val regions = WineGuideCatalog.regions().map { it.name }.toSet()
        listOf(
            "Bordeaux", "Bourgogne", "Vallée du Rhône", "Vallée de la Loire", "Alsace",
            "Champagne", "Provence", "Beaujolais", "Languedoc-Roussillon", "Sud-Ouest",
            "Jura", "Savoie", "Corse", "Chablis", "Sauternes", "Toscane", "Piémont", "Rioja",
        ).forEach { assertTrue(it in regions, "missing region: $it") }
    }

    @Test
    fun nameMatchesRankFirst() {
        assertEquals("chardonnay", ids("chardonnay").first())
        assertEquals("bordeaux", ids("Bordeaux").first())
        assertEquals("pinot-noir", ids("pinot noir").first())
        assertEquals("corse", ids("corse").first())
    }

    @Test
    fun searchMatchesRegionsAndAromas() {
        assertTrue("pinot-noir" in ids("bourgogne", kind = WineGuideKind.GRAPE))
        assertTrue("merlot" in ids("pomerol"))
        assertTrue("gewurztraminer" in ids("litchi"))
        assertTrue("syrah" in ids("poivre"))
        assertTrue("malbec" in ids("boeuf"))
    }

    @Test
    fun searchIsAccentInsensitive() {
        assertEquals("mourvedre", ids("mourvedre").first())
        assertEquals(ids("mourvedre"), ids("Mourvèdre"))
        assertEquals("piemont", ids("piemont").first())
        assertEquals(ids("piemont"), ids("PIÉMONT"))
        assertEquals("vallee-du-rhone", ids("vallee du rhone").first())
        assertTrue("chardonnay" in ids("minéral"))
        assertEquals(ids("minéral"), ids("mineral"))
    }

    @Test
    fun searchMatchesStyleKeywords() {
        val sec = ids("sec")
        assertTrue("chardonnay" in sec && "sauvignon-blanc" in sec)
        assertFalse("sauternes" in sec)

        val fort = ids("fort")
        assertTrue("bordeaux" in fort && "cabernet-sauvignon" in fort)
        assertFalse("pinot-noir" in fort || "riesling" in fort || "gamay" in fort)
        assertEquals(fort, ids("corsé"))

        assertTrue("syrah" in ids("puissant"))
        assertTrue("sauternes" in ids("doux") && "gewurztraminer" in ids("doux"))
        assertFalse("chablis" in ids("doux") || "beaujolais" in ids("doux"))
        assertTrue("gamay" in ids("léger") && "pinot-noir" in ids("leger"))
        assertFalse("mourvedre" in ids("léger"))
        assertTrue("beaujolais" in ids("fruité"))
        assertTrue("nebbiolo" in ids("tannique"))
        assertFalse("sauternes" in ids("tannique") || "champagne" in ids("tannique"))
    }

    @Test
    fun searchHandlesEverydayQuestions() {
        assertEquals("chardonnay", ids("Chardonnay est-il sec ?").first())
        assertEquals("bordeaux", ids("Bordeaux est-ce fort ?").first())
        assertEquals("pinot-noir", ids("Quelle température pour un Pinot Noir ?").first())
        assertEquals(14..16, WineGuideCatalog.byId("pinot-noir")?.servingTempC)
    }

    @Test
    fun filtersByKindAndColor() {
        assertEquals(WineGuideCatalog.grapes(), WineGuideCatalog.search("", kind = WineGuideKind.GRAPE))
        assertEquals(WineGuideCatalog.regions(), WineGuideCatalog.search("", kind = WineGuideKind.REGION))

        WineColor.entries.forEach { c ->
            val results = WineGuideCatalog.search("", color = c)
            assertTrue(results.isNotEmpty())
            assertTrue(results.all { c in it.colors })
        }

        val sparklingGrapes = WineGuideCatalog.search("", kind = WineGuideKind.GRAPE, color = WineColor.SPARKLING)
        assertTrue(sparklingGrapes.any { it.id == "pinot-meunier" })
        assertTrue(sparklingGrapes.all { it.kind == WineGuideKind.GRAPE && WineColor.SPARKLING in it.colors })

        val fruityRegions = WineGuideCatalog.search("fruité", kind = WineGuideKind.REGION, color = WineColor.ROSE)
        assertTrue(fruityRegions.any { it.id == "provence" })
        assertTrue(fruityRegions.all { it.kind == WineGuideKind.REGION && WineColor.ROSE in it.colors })
    }

    @Test
    fun foldAccentsStripsDiacritics() {
        assertEquals("mourvedre", WineGuideCatalog.foldAccents("Mourvèdre").lowercase())
        assertEquals("cepages", WineGuideCatalog.foldAccents("cépages"))
        assertEquals("oeuf", WineGuideCatalog.foldAccents("œuf"))
    }

    @Test
    fun byIdLookup() {
        assertNotNull(WineGuideCatalog.byId("pinot-noir"))
        assertNull(WineGuideCatalog.byId("nope"))
    }

    @Test
    fun emptyAndUnknownQueries() {
        assertEquals(WineGuideCatalog.entries, WineGuideCatalog.search(""))
        assertEquals(WineGuideCatalog.entries, WineGuideCatalog.search("   "))
        assertTrue(WineGuideCatalog.search("zzzz-inexistant").isEmpty())
    }
}
