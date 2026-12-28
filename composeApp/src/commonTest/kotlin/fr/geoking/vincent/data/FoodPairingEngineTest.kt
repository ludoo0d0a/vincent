package fr.geoking.vincent.data

import fr.geoking.vincent.model.AddSource
import fr.geoking.vincent.model.Bottle
import fr.geoking.vincent.model.SugarLevel
import fr.geoking.vincent.model.WineCategory
import fr.geoking.vincent.model.WineColor
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class FoodPairingEngineTest {

    @Test
    fun normalize_stripsAccentsAndLowercases() {
        assertEquals("boeuf", FoodPairingEngine.normalize("Bœuf"))
        assertEquals("chateau", FoodPairingEngine.normalize("Château"))
        assertEquals("coteaux du layon", FoodPairingEngine.normalize("Coteaux du Layon"))
        assertEquals("oeuf", FoodPairingEngine.normalize("œuf"))
    }

    @Test
    fun suggestPairings_redBordeaux_includesBeefAndLamb() {
        val bottle = bottle(
            color = WineColor.RED,
            category = WineCategory.BORDEAUX,
            appellation = "Saint-Julien",
            grapes = listOf("Cabernet Sauvignon", "Merlot"),
        )
        val pairings = FoodPairingEngine.suggestPairings(bottle)
        assertTrue(pairings.any { it.contains("bœuf", ignoreCase = true) || it.contains("boeuf", ignoreCase = true) || it.contains("Viande", ignoreCase = true) })
        assertTrue(pairings.any { it.contains("Agneau", ignoreCase = true) || it.contains("agneau", ignoreCase = true) })
        assertTrue(pairings.size <= 8)
    }

    @Test
    fun suggestPairings_whiteLoire_favoursOystersAndGoatCheese() {
        val bottle = bottle(
            color = WineColor.WHITE,
            category = WineCategory.LOIRE,
            appellation = "Sancerre",
            grapes = listOf("Sauvignon Blanc"),
        )
        val pairings = FoodPairingEngine.suggestPairings(bottle)
        assertTrue(pairings.any { it.contains("Huître", ignoreCase = true) || it.contains("huitre", ignoreCase = true) || it.contains("Huîtres", ignoreCase = true) })
        assertTrue(pairings.any { it.contains("Chèvre", ignoreCase = true) || it.contains("chevre", ignoreCase = true) })
    }

    @Test
    fun suggestPairings_chablis_boostsSeafood() {
        val bottle = bottle(
            color = WineColor.WHITE,
            category = WineCategory.BOURGOGNE,
            appellation = "Chablis",
            grapes = listOf("Chardonnay"),
        )
        val pairings = FoodPairingEngine.suggestPairings(bottle)
        assertTrue(pairings.any { FoodPairingEngine.normalize(it).contains("huitre") || FoodPairingEngine.normalize(it).contains("fruits de mer") })
    }

    @Test
    fun suggestPairings_sparkling_prefersAperitif() {
        val bottle = bottle(
            color = WineColor.SPARKLING,
            category = WineCategory.CHAMPAGNE,
            appellation = "Champagne",
        )
        val pairings = FoodPairingEngine.suggestPairings(bottle)
        assertEquals("Apéritif", pairings.first())
    }

    @Test
    fun suggestPairings_roseProvence_includesGrillades() {
        val bottle = bottle(
            color = WineColor.ROSE,
            category = WineCategory.PROVENCE,
            appellation = "Bandol",
        )
        val pairings = FoodPairingEngine.suggestPairings(bottle)
        assertTrue(pairings.any { it.contains("Grillades", ignoreCase = true) || it.contains("provençale", ignoreCase = true) })
    }

    @Test
    fun suggestPairings_moelleux_suggestsFoieGrasAndBlueCheese() {
        val bottle = bottle(
            color = WineColor.WHITE,
            category = WineCategory.BORDEAUX,
            appellation = "Sauternes",
            sugarLevel = SugarLevel.MOELLEUX,
            grapes = listOf("Sémillon"),
        )
        val pairings = FoodPairingEngine.suggestPairings(bottle)
        assertTrue(pairings.any { it.contains("Foie gras", ignoreCase = true) })
        assertTrue(pairings.any { it.contains("Roquefort", ignoreCase = true) })
    }

    @Test
    fun suggestPairings_gewurztraminer_suggestsAsianAndMunster() {
        val bottle = bottle(
            color = WineColor.WHITE,
            category = WineCategory.OTHER,
            appellation = "Alsace",
            grapes = listOf("Gewurztraminer"),
        )
        val pairings = FoodPairingEngine.suggestPairings(bottle)
        assertTrue(pairings.any { it.contains("asiatique", ignoreCase = true) })
        assertTrue(pairings.any { it.contains("Munster", ignoreCase = true) })
    }

    @Test
    fun suggestPairings_isDeterministicAndDeduped() {
        val bottle = bottle(
            color = WineColor.RED,
            category = WineCategory.RHONE,
            appellation = "Gigondas",
            grapes = listOf("Grenache", "Syrah"),
            pairings = listOf("Gigot d'agneau", "gigot d'agneau"),
        )
        val a = FoodPairingEngine.suggestPairings(bottle)
        val b = FoodPairingEngine.suggestPairings(bottle)
        assertEquals(a, b)
        val norms = a.map { FoodPairingEngine.normalize(it) }
        assertEquals(norms.size, norms.distinct().size)
    }

    @Test
    fun findCategory_resolvesAliasesAndAccents() {
        assertEquals("boeuf", FoodPairingEngine.findCategory("bœuf")?.id)
        assertEquals("boeuf", FoodPairingEngine.findCategory("steak")?.id)
        assertEquals("fruits_de_mer", FoodPairingEngine.findCategory("huîtres")?.id)
        assertEquals("raclette", FoodPairingEngine.findCategory("fondue")?.id)
        assertEquals("epice", FoodPairingEngine.findCategory("curry")?.id)
        assertEquals("chocolat", FoodPairingEngine.findCategory("mousse au chocolat")?.id)
        assertEquals("aperitif", FoodPairingEngine.findCategory("Apéritif")?.id)
    }

    @Test
    fun matchForDish_beef_ranksRedBordeauxAboveWhite() {
        val red = bottle(
            id = "red",
            color = WineColor.RED,
            category = WineCategory.BORDEAUX,
            grapes = listOf("Cabernet Sauvignon"),
            quantity = 2,
            drinkFrom = 2020,
            drinkTo = 2030,
        )
        val white = bottle(
            id = "white",
            color = WineColor.WHITE,
            category = WineCategory.LOIRE,
            grapes = listOf("Sauvignon Blanc"),
            quantity = 6,
            drinkFrom = 2020,
            drinkTo = 2030,
        )
        val result = FoodPairingEngine.matchForDish("bœuf", listOf(white, red), currentYear = 2026)
        assertTrue(result.cellarMatches.isNotEmpty())
        assertEquals("red", result.cellarMatches.first().bottle.id)
        assertTrue(result.recommendedStyles.any { it.label.contains("Bordeaux", ignoreCase = true) })
        assertNotNull(result.matchedCategory)
        assertEquals("boeuf", result.matchedCategory?.id)
    }

    @Test
    fun matchForDish_seafood_avoidsReds() {
        val red = bottle(
            id = "red",
            color = WineColor.RED,
            category = WineCategory.BORDEAUX,
            quantity = 3,
            drinkFrom = 2020,
            drinkTo = 2030,
        )
        val muscadet = bottle(
            id = "muscadet",
            color = WineColor.WHITE,
            category = WineCategory.LOIRE,
            appellation = "Muscadet",
            grapes = listOf("Melon de Bourgogne"),
            quantity = 1,
            drinkFrom = 2023,
            drinkTo = 2027,
        )
        val result = FoodPairingEngine.matchForDish("huîtres", listOf(red, muscadet), currentYear = 2026)
        assertEquals("muscadet", result.cellarMatches.first().bottle.id)
        assertTrue(result.cellarMatches.none { it.bottle.id == "red" && it.score > result.cellarMatches.first().score })
    }

    @Test
    fun matchForDish_prioritisesInStockAndDrinkNow() {
        val outOfStockReady = bottle(
            id = "oos",
            color = WineColor.RED,
            category = WineCategory.BORDEAUX,
            grapes = listOf("Cabernet Sauvignon"),
            quantity = 0,
            drinkFrom = 2020,
            drinkTo = 2030,
        )
        val inStockYoung = bottle(
            id = "young",
            color = WineColor.RED,
            category = WineCategory.BORDEAUX,
            grapes = listOf("Cabernet Sauvignon"),
            quantity = 4,
            drinkFrom = 2035,
            drinkTo = 2050,
        )
        val inStockReady = bottle(
            id = "ready",
            color = WineColor.RED,
            category = WineCategory.BORDEAUX,
            grapes = listOf("Cabernet Sauvignon"),
            quantity = 2,
            drinkFrom = 2020,
            drinkTo = 2030,
        )
        val result = FoodPairingEngine.matchForDish(
            "barbecue",
            listOf(outOfStockReady, inStockYoung, inStockReady),
            currentYear = 2026,
        )
        assertEquals("ready", result.cellarMatches.first().bottle.id)
        // In-stock bottles should appear before out-of-stock when scores are comparable
        val ids = result.cellarMatches.map { it.bottle.id }
        assertTrue(ids.indexOf("ready") < ids.indexOf("oos"))
        assertTrue(ids.indexOf("young") < ids.indexOf("oos"))
    }

    @Test
    fun matchForDish_raclette_returnsSavoieStyleAdvice() {
        val result = FoodPairingEngine.matchForDish("raclette", emptyList(), currentYear = 2026)
        assertTrue(result.cellarMatches.isEmpty())
        assertTrue(result.recommendedStyles.any { FoodPairingEngine.normalize(it.label).contains("savoie") })
    }

    @Test
    fun matchForDish_chocolate_suggestsFortifiedStyles() {
        val result = FoodPairingEngine.matchForDish("chocolat", emptyList(), currentYear = 2026)
        assertTrue(result.recommendedStyles.any {
            FoodPairingEngine.normalize(it.label).let { l -> "banyuls" in l || "maury" in l || "porto" in l }
        })
    }

    @Test
    fun matchForDish_spicy_favoursGewurz() {
        val gewurz = bottle(
            id = "gewurz",
            color = WineColor.WHITE,
            category = WineCategory.OTHER,
            appellation = "Alsace",
            grapes = listOf("Gewurztraminer"),
            sugarLevel = SugarLevel.DEMI_SEC,
            quantity = 2,
            drinkFrom = 2022,
            drinkTo = 2028,
        )
        val cabernet = bottle(
            id = "cab",
            color = WineColor.RED,
            category = WineCategory.BORDEAUX,
            grapes = listOf("Cabernet Sauvignon"),
            quantity = 2,
            drinkFrom = 2022,
            drinkTo = 2028,
        )
        val result = FoodPairingEngine.matchForDish("plats épicés", listOf(cabernet, gewurz), currentYear = 2026)
        assertEquals("gewurz", result.cellarMatches.first().bottle.id)
    }

    @Test
    fun matchForDish_emptyQuery_returnsNoCellarMatches() {
        val result = FoodPairingEngine.matchForDish("   ", listOf(bottle()), currentYear = 2026)
        assertTrue(result.cellarMatches.isEmpty())
        assertTrue(result.recommendedStyles.isNotEmpty())
    }

    @Test
    fun dishCategories_coverRequiredChips() {
        val ids = FoodPairingEngine.dishCategories.map { it.id }.toSet()
        listOf(
            "boeuf", "volaille", "aperitif", "fruits_de_mer", "barbecue",
            "epice", "desserts", "fromage", "raclette", "chocolat",
        ).forEach { assertTrue(it in ids, "missing category $it") }
    }

    @Test
    fun suggestPairings_doesNotDependOnNetworkOrAi() {
        // Smoke: engine is a pure object with no suspend / I/O surface.
        val pairings = FoodPairingEngine.suggestPairings(bottle())
        assertFalse(pairings.isEmpty())
    }

    private fun bottle(
        id: String = "b1",
        color: WineColor = WineColor.RED,
        category: WineCategory = WineCategory.BORDEAUX,
        appellation: String = "Test",
        grapes: List<String> = emptyList(),
        sugarLevel: SugarLevel = SugarLevel.SEC,
        pairings: List<String> = emptyList(),
        quantity: Int = 1,
        drinkFrom: Int = 0,
        drinkTo: Int = 0,
    ) = Bottle(
        id = id,
        domain = "Domaine $id",
        appellation = appellation,
        color = color,
        category = category,
        vintage = "2020",
        price = 20,
        quantity = quantity,
        rating = 4.0,
        cellarSpot = "A1",
        provenance = appellation,
        merchant = "Test",
        purchaseDate = "",
        occasion = "",
        sugarLevel = sugarLevel,
        pairings = pairings,
        grapes = grapes,
        drinkFrom = drinkFrom,
        drinkTo = drinkTo,
        source = AddSource.MANUAL,
    )
}
