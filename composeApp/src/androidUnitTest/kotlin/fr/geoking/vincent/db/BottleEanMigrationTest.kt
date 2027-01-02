package fr.geoking.vincent.db

import fr.geoking.vincent.model.Bottle
import fr.geoking.vincent.model.WineCategory
import fr.geoking.vincent.model.WineColor
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Room v17 adds [BottleEntity.ean]. Contract tests for the migration object and
 * entity mapping (full DB MigrationTestHelper needs instrumented assets).
 */
class BottleEanMigrationTest {

    @Test
    fun migration16to17Versions() {
        assertEquals(16, VincentDatabase.MIGRATION_16_17.startVersion)
        assertEquals(17, VincentDatabase.MIGRATION_16_17.endVersion)
    }

    @Test
    fun entityRoundTripPreservesEan() {
        val bottle = Bottle(
            id = "x",
            domain = "Château Lestage",
            appellation = "Montagne-Saint-Émilion",
            color = WineColor.RED,
            category = WineCategory.BORDEAUX,
            vintage = "2020",
            price = 12,
            quantity = 1,
            rating = 0.0,
            cellarSpot = "A1",
            provenance = "Bordeaux",
            merchant = "—",
            purchaseDate = "—",
            occasion = "—",
            ean = "3192371136871",
        )
        val back = bottle.toEntity().toBottle()
        assertEquals("3192371136871", back.ean)
    }

    @Test
    fun entityDefaultsBlankEan() {
        val entity = BottleEntity(
            id = "1",
            domain = "D",
            appellation = "A",
            color = "RED",
            category = "OTHER",
            vintage = "2020",
            price = 0,
            quantity = 1,
            rating = 0.0,
            cellarSpot = "—",
            provenance = "",
            merchant = "—",
            purchaseDate = "—",
            occasion = "—",
            favorite = false,
            pairings = "",
            drinkFrom = 0,
            drinkTo = 0,
            drinkNow = 0.5f,
            tastingNotes = "",
            source = "MANUAL",
            addedLabel = "",
        )
        assertTrue(entity.ean.isEmpty())
        assertEquals("", entity.toBottle().ean)
    }
}
