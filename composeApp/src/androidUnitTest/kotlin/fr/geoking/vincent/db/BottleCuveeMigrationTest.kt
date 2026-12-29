package fr.geoking.vincent.db

import fr.geoking.vincent.model.Bottle
import fr.geoking.vincent.model.WineCategory
import fr.geoking.vincent.model.WineColor
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Room v16 adds [BottleEntity.cuvee]. Contract tests for the migration object and
 * entity mapping (full DB MigrationTestHelper needs instrumented assets).
 */
class BottleCuveeMigrationTest {

    @Test
    fun migration15to16Versions() {
        assertEquals(15, VincentDatabase.MIGRATION_15_16.startVersion)
        assertEquals(16, VincentDatabase.MIGRATION_15_16.endVersion)
    }

    @Test
    fun entityRoundTripPreservesCuvee() {
        val bottle = Bottle(
            id = "x",
            domain = "D",
            appellation = "A",
            cuvee = "Cuv\u00E9e X",
            color = WineColor.WHITE,
            category = WineCategory.LOIRE,
            vintage = "2019",
            price = 12,
            quantity = 1,
            rating = 0.0,
            cellarSpot = "A1",
            provenance = "Loire",
            merchant = "\u2014",
            purchaseDate = "\u2014",
            occasion = "\u2014",
        )
        val back = bottle.toEntity().toBottle()
        assertEquals("Cuv\u00E9e X", back.cuvee)
    }

    @Test
    fun entityDefaultsBlankCuvee() {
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
            cellarSpot = "\u2014",
            provenance = "",
            merchant = "\u2014",
            purchaseDate = "\u2014",
            occasion = "\u2014",
            favorite = false,
            pairings = "",
            drinkFrom = 0,
            drinkTo = 0,
            drinkNow = 0.5f,
            tastingNotes = "",
            source = "MANUAL",
            addedLabel = "",
        )
        assertTrue(entity.cuvee.isEmpty())
        assertEquals("", entity.toBottle().cuvee)
    }
}
