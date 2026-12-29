package fr.geoking.vincent.data

import fr.geoking.vincent.model.AddSource
import fr.geoking.vincent.model.AgingStatus
import fr.geoking.vincent.model.Bottle
import fr.geoking.vincent.model.WineCategory
import fr.geoking.vincent.model.WineColor
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DrinkWindowTest {

    // --- Offline estimates for representative wines ---

    @Test
    fun estimate_pauillacRed_longWindow() {
        val b = bottle(
            appellation = "Pauillac",
            provenance = "Médoc, Bordeaux",
            color = WineColor.RED,
            category = WineCategory.BORDEAUX,
            vintage = "2010",
            grapes = listOf("Cabernet Sauvignon", "Merlot"),
        )
        val w = assertNotNull(b.drinkWindow())
        assertTrue(w.isEstimate)
        assertEquals(2010 + 8, w.from)
        assertEquals(2010 + 25, w.to)
        assertTrue(w.peakFrom >= w.from && w.peakTo <= w.to)
    }

    @Test
    fun estimate_beaujolais_shortWindow() {
        val b = bottle(
            appellation = "Beaujolais Villages",
            provenance = "Beaujolais",
            color = WineColor.RED,
            category = WineCategory.BOURGOGNE,
            vintage = "2022",
            grapes = listOf("Gamay"),
        )
        val w = assertNotNull(b.drinkWindow())
        assertTrue(w.isEstimate)
        assertEquals(2022 + 1, w.from)
        assertEquals(2022 + 4, w.to)
    }

    @Test
    fun estimate_sauternes_longSweetWindow() {
        val b = bottle(
            appellation = "Sauternes",
            provenance = "Bordeaux",
            color = WineColor.WHITE,
            category = WineCategory.BORDEAUX,
            vintage = "2005",
            grapes = listOf("Sémillon"),
        )
        val w = assertNotNull(b.drinkWindow())
        assertTrue(w.isEstimate)
        assertEquals(2005 + 10, w.from)
        assertEquals(2005 + 30, w.to)
    }

    @Test
    fun estimate_provenceRose_veryShort() {
        val b = bottle(
            appellation = "Côtes de Provence",
            provenance = "Provence",
            color = WineColor.ROSE,
            category = WineCategory.PROVENCE,
            vintage = "2024",
            grapes = listOf("Grenache", "Cinsault"),
        )
        val w = assertNotNull(b.drinkWindow())
        assertTrue(w.isEstimate)
        assertEquals(2024 + 1, w.from)
        assertEquals(2024 + 2, w.to)
    }

    @Test
    fun estimate_champagneVintage_hasWindow() {
        val b = bottle(
            appellation = "Champagne",
            provenance = "Reims",
            color = WineColor.SPARKLING,
            category = WineCategory.CHAMPAGNE,
            vintage = "2012",
        )
        val w = assertNotNull(b.drinkWindow())
        assertTrue(w.isEstimate)
        assertEquals(2012 + 5, w.from)
        assertEquals(2012 + 15, w.to)
    }

    @Test
    fun estimate_champagneNm_noInventedYears() {
        val b = bottle(
            appellation = "Champagne",
            provenance = "Épernay",
            color = WineColor.SPARKLING,
            category = WineCategory.CHAMPAGNE,
            vintage = "NM",
        )
        assertNull(b.drinkWindow())
        assertNull(b.agingStatus(2026))
        assertFalse(b.hasDrinkWindow())
    }

    @Test
    fun estimate_unknownVintage_noWindow() {
        val b = bottle(vintage = "", appellation = "Pauillac", color = WineColor.RED)
        assertNull(b.drinkWindow())
    }

    // --- User override precedence ---

    @Test
    fun userOverride_drinkFromTo_winsOverEstimate() {
        val b = bottle(
            appellation = "Pauillac",
            color = WineColor.RED,
            category = WineCategory.BORDEAUX,
            vintage = "2010",
            drinkFrom = 2018,
            drinkTo = 2035,
        )
        val w = assertNotNull(b.drinkWindow())
        assertFalse(w.isEstimate)
        assertEquals(2018, w.from)
        assertEquals(2035, w.to)
    }

    @Test
    fun userOverride_agingPotential_winsOverEstimate() {
        val b = bottle(
            appellation = "Beaujolais",
            color = WineColor.RED,
            category = WineCategory.BOURGOGNE,
            vintage = "2020",
            agingPotential = 10,
        )
        val w = assertNotNull(b.drinkWindow())
        assertFalse(w.isEstimate)
        assertEquals(2020 + 5, w.from) // potential / 2
        assertEquals(2020 + 10, w.to)
    }

    @Test
    fun userOverride_partialFrom_notOverwrittenByCatalog() {
        val b = bottle(
            appellation = "Pauillac",
            color = WineColor.RED,
            category = WineCategory.BORDEAUX,
            vintage = "2010",
            drinkFrom = 2020,
        )
        val w = assertNotNull(b.drinkWindow())
        assertFalse(w.isEstimate)
        assertEquals(2020, w.from)
        // to derived from from + default span, not catalog 25y
        assertTrue(w.to >= w.from)
        assertTrue(w.to < 2010 + 25) // not the Pauillac catalog to
    }

    // --- Status boundaries ---

    @Test
    fun status_boundaries_allFive() {
        val window = DrinkWindow(
            from = 2020,
            peakFrom = 2024,
            peakTo = 2027,
            to = 2030,
            isEstimate = false,
        )
        assertEquals(AgingStatus.TOO_YOUNG, DrinkWindowResolver.status(window, 2019))
        assertEquals(AgingStatus.READY, DrinkWindowResolver.status(window, 2020))
        assertEquals(AgingStatus.READY, DrinkWindowResolver.status(window, 2023))
        assertEquals(AgingStatus.AT_PEAK, DrinkWindowResolver.status(window, 2024))
        assertEquals(AgingStatus.AT_PEAK, DrinkWindowResolver.status(window, 2027))
        assertEquals(AgingStatus.DRINK_SOON, DrinkWindowResolver.status(window, 2028))
        assertEquals(AgingStatus.DRINK_SOON, DrinkWindowResolver.status(window, 2030))
        assertEquals(AgingStatus.PAST, DrinkWindowResolver.status(window, 2031))
    }

    @Test
    fun status_collapsedPeak_atFromIsPeak() {
        // Short window: peak may equal from
        val (pf, pt) = AgingEstimate.peakRange(2024, 2025)
        val window = DrinkWindow(2024, pf, pt, 2025, isEstimate = true)
        val atFrom = DrinkWindowResolver.status(window, 2024)
        assertTrue(atFrom == AgingStatus.READY || atFrom == AgingStatus.AT_PEAK)
        assertEquals(AgingStatus.PAST, DrinkWindowResolver.status(window, 2026))
    }

    // --- Open-soon sorting & stock exclusion ---

    @Test
    fun openSoon_sortsMostUrgentFirst() {
        val drinkSoonLastYear = bottle(
            id = "soon-1",
            vintage = "2010",
            drinkFrom = 2015,
            drinkTo = 2026, // last year of window in 2026 ? DRINK_SOON urgency 0
            quantity = 1,
        )
        val atPeak = bottle(
            id = "peak",
            vintage = "2012",
            drinkFrom = 2018,
            drinkTo = 2034,
            quantity = 1,
        )
        // Force peak around 2026 via explicit window mid
        val drinkSoonLater = bottle(
            id = "soon-2",
            vintage = "2011",
            drinkFrom = 2016,
            drinkTo = 2028, // 2 years left
            quantity = 1,
        )
        val list = bottlesToOpenSoon(
            listOf(atPeak, drinkSoonLater, drinkSoonLastYear),
            currentYear = 2026,
        )
        assertTrue(list.isNotEmpty())
        // Last year of window should be first among DRINK_SOON
        val soonIds = list.filter {
            it.agingStatus(2026) == AgingStatus.DRINK_SOON
        }.map { it.id }
        if (soonIds.size >= 2) {
            assertEquals("soon-1", soonIds.first())
        }
        assertTrue(list.none { it.agingStatus(2026) == AgingStatus.TOO_YOUNG })
        assertTrue(list.none { it.agingStatus(2026) == AgingStatus.PAST })
    }

    @Test
    fun openSoon_excludesZeroStock() {
        val inStock = bottle(
            id = "stock",
            vintage = "2015",
            drinkFrom = 2020,
            drinkTo = 2027,
            quantity = 2,
        )
        val empty = bottle(
            id = "empty",
            vintage = "2015",
            drinkFrom = 2020,
            drinkTo = 2026,
            quantity = 0,
        )
        val list = bottlesToOpenSoon(listOf(inStock, empty), 2026)
        assertEquals(listOf("stock"), list.map { it.id })
    }

    @Test
    fun pastWindow_excludesZeroStockAndSortsMostOverdueFirst() {
        val recentPast = bottle(
            id = "recent",
            vintage = "2010",
            drinkFrom = 2015,
            drinkTo = 2024,
            quantity = 1,
        )
        val oldPast = bottle(
            id = "old",
            vintage = "2005",
            drinkFrom = 2010,
            drinkTo = 2018,
            quantity = 1,
        )
        val empty = bottle(
            id = "empty",
            vintage = "2008",
            drinkFrom = 2012,
            drinkTo = 2020,
            quantity = 0,
        )
        val list = bottlesPastWindow(listOf(recentPast, oldPast, empty), 2026)
        assertEquals(listOf("old", "recent"), list.map { it.id })
    }

    @Test
    fun agingStatusCounts_sumsQuantityInStockOnly() {
        val bottles = listOf(
            bottle(id = "a", vintage = "2010", drinkFrom = 2030, drinkTo = 2040, quantity = 2), // too young
            bottle(id = "b", vintage = "2010", drinkFrom = 2015, drinkTo = 2020, quantity = 3), // past
            bottle(id = "c", vintage = "2010", drinkFrom = 2015, drinkTo = 2020, quantity = 0), // past but empty
        )
        val counts = agingStatusCounts(bottles, 2026)
        assertEquals(2, counts[AgingStatus.TOO_YOUNG])
        assertEquals(3, counts[AgingStatus.PAST])
        assertEquals(0, counts[AgingStatus.READY])
    }

    @Test
    fun parseVintageYear_rejectsNmAndJunk() {
        assertNull(DrinkWindowResolver.parseVintageYear("NM"))
        assertNull(DrinkWindowResolver.parseVintageYear("N.M."))
        assertNull(DrinkWindowResolver.parseVintageYear("NV"))
        assertNull(DrinkWindowResolver.parseVintageYear(""))
        assertNull(DrinkWindowResolver.parseVintageYear("abc"))
        assertEquals(2016, DrinkWindowResolver.parseVintageYear("2016"))
    }

    private fun bottle(
        id: String = "t",
        domain: String = id,
        appellation: String = "Test",
        color: WineColor = WineColor.RED,
        category: WineCategory = WineCategory.OTHER,
        vintage: String = "2020",
        quantity: Int = 1,
        drinkFrom: Int = 0,
        drinkTo: Int = 0,
        agingPotential: Int = 0,
        grapes: List<String> = emptyList(),
        provenance: String = "—",
    ) = Bottle(
        id = id,
        domain = domain,
        appellation = appellation,
        color = color,
        category = category,
        vintage = vintage,
        price = 10,
        quantity = quantity,
        rating = 0.0,
        cellarSpot = "—",
        provenance = provenance,
        merchant = "—",
        purchaseDate = "—",
        occasion = "—",
        drinkFrom = drinkFrom,
        drinkTo = drinkTo,
        agingPotential = agingPotential,
        grapes = grapes,
        source = AddSource.MANUAL,
    )
}
