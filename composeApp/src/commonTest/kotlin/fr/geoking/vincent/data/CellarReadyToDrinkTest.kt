package fr.geoking.vincent.data

import fr.geoking.vincent.model.AddSource
import fr.geoking.vincent.model.AgingStatus
import fr.geoking.vincent.model.Bottle
import fr.geoking.vincent.model.WineCategory
import fr.geoking.vincent.model.WineColor
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

class CellarReadyToDrinkTest {

    @BeforeTest
    fun setUp() {
        Cellar.bottles.clear()
        Cellar.recent.clear()
        Cellar.addedThisMonth = 0
    }

    @AfterTest
    fun tearDown() {
        Cellar.bottles.clear()
        Cellar.recent.clear()
        Cellar.addedThisMonth = 0
    }

    @Test
    fun readyToDrink_usesLiveAgingStatusNotStaleDrinkNow() {
        // Stale drinkNow=0.9 would previously inflate the counter even when still too young.
        Cellar.bottles.add(
            bottle(
                id = "young",
                drinkFrom = 2030,
                drinkTo = 2040,
                drinkNow = 0.9f,
                quantity = 2,
            ),
        )
        assertEquals(AgingStatus.TOO_YOUNG, Cellar.bottles[0].agingStatus(2026))
        assertEquals(0, Cellar.readyToDrink(2026))
    }

    @Test
    fun readyToDrink_countsQuantityInDrinkWindow() {
        Cellar.bottles.add(
            bottle(
                id = "now-a",
                drinkFrom = 2024,
                drinkTo = 2028,
                drinkNow = 0.1f, // stale low value must not hide a ready bottle
                quantity = 3,
            ),
        )
        Cellar.bottles.add(
            bottle(
                id = "now-b",
                drinkFrom = 2025,
                drinkTo = 2027,
                drinkNow = 0.0f,
                quantity = 1,
            ),
        )
        Cellar.bottles.add(
            bottle(
                id = "keep",
                drinkFrom = 2032,
                drinkTo = 2040,
                drinkNow = 0.5f,
                quantity = 5,
            ),
        )
        assertEquals(4, Cellar.readyToDrink(2026))
    }

    @Test
    fun readyToDrink_excludesOverdueAndMissingWindow() {
        Cellar.bottles.add(
            bottle(id = "overdue", drinkFrom = 2018, drinkTo = 2022, quantity = 2),
        )
        // NM vintage + no user years → no invented window
        Cellar.bottles.add(
            bottle(id = "no-window", drinkFrom = 0, drinkTo = 0, quantity = 4, vintage = "NM"),
        )
        assertEquals(0, Cellar.readyToDrink(2026))
    }

    private fun bottle(
        id: String,
        drinkFrom: Int,
        drinkTo: Int,
        drinkNow: Float = 0.5f,
        quantity: Int = 1,
        vintage: String = "2020",
    ) = Bottle(
        id = id,
        domain = id,
        appellation = "Test",
        color = WineColor.RED,
        category = WineCategory.BORDEAUX,
        vintage = vintage,
        price = 10,
        quantity = quantity,
        rating = 0.0,
        cellarSpot = "—",
        provenance = "—",
        merchant = "—",
        purchaseDate = "—",
        occasion = "—",
        drinkFrom = drinkFrom,
        drinkTo = drinkTo,
        drinkNow = drinkNow,
        source = AddSource.MANUAL,
    )
}
