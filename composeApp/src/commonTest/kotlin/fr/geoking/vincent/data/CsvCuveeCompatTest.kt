package fr.geoking.vincent.data

import fr.geoking.vincent.model.AddSource
import fr.geoking.vincent.model.Bottle
import fr.geoking.vincent.model.SugarLevel
import fr.geoking.vincent.model.WineCategory
import fr.geoking.vincent.model.WineColor
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class CsvCuveeCompatTest {

    private fun sample(cuvee: String = "Les Terrasses") = Bottle(
        id = "c1",
        domain = "Domaine Test",
        appellation = "Bandol",
        cuvee = cuvee,
        color = WineColor.RED,
        category = WineCategory.PROVENCE,
        vintage = "2018",
        price = 18,
        quantity = 2,
        rating = 0.0,
        cellarSpot = "A1",
        provenance = "Provence",
        merchant = "Cave",
        purchaseDate = "2024-01-01",
        occasion = "",
        sugarLevel = SugarLevel.SEC,
        source = AddSource.MANUAL,
    )

    @Test
    fun exportIncludesCuveeColumn() {
        val csv = CsvFormat.toCsv(listOf(sample()))
        val header = csv.lineSequence().first()
        assertTrue(header.split(",").any { it.trim('"') == "cuvee" })
        assertTrue(csv.contains("Les Terrasses"))
    }

    @Test
    fun importOldCsvWithoutCuveeColumn() {
        val dash = "\u2014"
        val csv = """
            id,domain,appellation,color,category,vintage,price,quantity,rating,cellarSpot,provenance,merchant,purchaseDate,occasion
            old1,Domaine Ancien,Margaux,RED,BORDEAUX,2015,40,1,0.0,B2,Bordeaux,Shop,2020-01-01,$dash
        """.trimIndent()
        val result = CsvFormat.parse(csv)
        assertEquals(1, result.bottles.size)
        assertEquals("Domaine Ancien", result.bottles[0].domain)
        assertEquals("", result.bottles[0].cuvee)
        assertEquals("Margaux", result.bottles[0].appellation)
    }

    @Test
    fun roundTripPreservesCuvee() {
        val csv = CsvFormat.toCsv(listOf(sample("EclaTant")))
        val again = CsvFormat.parse(csv)
        assertEquals("EclaTant", again.bottles.single().cuvee)
    }

    @Test
    fun backupDtoDefaultsCuveeForOldFiles() {
        val dash = "\u2014"
        val json = """
            {"format":"vincent-backup","exportedAt":0,"includesPhotos":false,
             "bottles":[{"id":"b1","domain":"D","appellation":"A","color":"RED","category":"OTHER",
             "vintage":"2020","price":0,"quantity":1,"rating":0.0,"cellarSpot":"$dash","provenance":"",
             "merchant":"$dash","purchaseDate":"$dash","occasion":""}],
             "racks":[],"tastings":[],"producers":[],"suppliers":[],"regions":[],"grapes":[],"appellations":[]}
        """.trimIndent()
        val manifest = decodeVincentManifest(json)
        assertEquals("", manifest.bottles.single().cuvee)
        assertEquals("D", manifest.toDomain().bottles.single().domain)
        assertEquals("", manifest.toDomain().bottles.single().cuvee)
    }
}
