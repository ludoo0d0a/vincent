package fr.geoking.vincent.data

import fr.geoking.vincent.model.*
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PlocImportTest {

    @Test
    fun testPlocBottlesImport() {
        val csv = """
"Nom du vin";"Millésime";"Couleur";"Stock";"Stock (en cave)";"Producteur";"Pays";"Région";"Appellation";"Cépages";"Format de bouteille";"Classement";"Cuvée";"Degré d'alcool";"Référence";"Tags";"Apogée";"T° de service";"Estimation";"Note";"Commentaires";"IdVin";"IdContact";"IdDocument";"IdDocumentCouverture"
"Albert Besombes Bourgueil L'Attire-Bouchon";2023;"Rouge";0;0;"Albert Besombes ";"France";"Vallée de la Loire";"Bourgueil";"Cabernet Franc";"Bouteille";"";"";12,5;"";"";;16;4;;"";"559588af-510a-41b8-b432-cb034b5b45bd";"8801851d-acc5-4598-bfa8-980c7c4aee34";"5b64f573-aef8-4d0f-87b9-47a82db5c219";""
        """.trimIndent()

        val result = CsvFormat.parse(csv)
        assertEquals("PLOC", result.source)
        assertEquals(CsvFormat.ImportType.BOTTLES, result.type)
        assertEquals(1, result.bottles.size)
        val b = result.bottles[0]
        assertEquals("Albert Besombes Bourgueil L'Attire-Bouchon", b.domain)
        assertEquals("Bourgueil", b.appellation)
        assertEquals("Vallée de la Loire, France", b.provenance)
        assertEquals(WineCategory.LOIRE, b.category)
        assertEquals(2023, b.vintage.toInt())
        assertEquals(WineColor.RED, b.color)
        assertEquals(12.5, b.alcoholLevel)
        assertTrue("Cabernet Franc" in b.grapes)
        assertEquals("559588af-510a-41b8-b432-cb034b5b45bd", b.id)
        assertEquals(4, b.price) // Estimation
    }

    @Test
    fun testPlocTastingsImport() {
        val csv = """
"Date";"Nom du vin";"Millésime";"Lieu";"Note";"EmotiPLOC";"Couleur";"Personnes présentes";"Plats";"Commentaires";"IdVin"
"12/03/2016";"Mission St. Vincent Réserve Bordeaux";2014;"Paris";;"";"#C9193A";"";"";"Un commentaire";""
        """.trimIndent()

        val result = CsvFormat.parse(csv)
        assertEquals("PLOC", result.source)
        assertEquals(CsvFormat.ImportType.TASTINGS, result.type)
        assertEquals(1, result.tastings.size)
        val t = result.tastings[0]
        assertEquals("Mission St. Vincent Réserve Bordeaux", t.wineName)
        assertEquals("12/03/2016", t.date)
        assertEquals("Paris", t.place)
        assertEquals("Un commentaire", t.notes)
        assertEquals(WineColor.RED, t.color)
        assertEquals(1, result.referencedWines.size)
    }

    @Test
    fun testPlocRacksImport() {
        val csv = """
"Nom";"Ligne";"Colonne";"Nom du vin";"Millésime";"IdVin"
"Frigo ";1;1;"";;""
"Frigo ";1;4;"";;""
"La Sommelière";1;1;"Dopff & Irion Alsace Pinot Gris";2022;"7e758c9a"
"La Sommelière";2;1;"Château De Marsan";2021;"1e543a33"
        """.trimIndent()

        val result = CsvFormat.parse(csv)
        assertEquals("PLOC", result.source)
        assertEquals(CsvFormat.ImportType.RACKS, result.type)
        assertEquals(2, result.racks.size)

        val frigo = result.racks.find { it.name.trim() == "Frigo" }!!
        assertEquals(4, frigo.cols)
        assertEquals(1, frigo.rows)

        val sommeliere = result.racks.find { it.name == "La Sommelière" }!!
        assertEquals(1, sommeliere.cols)
        assertEquals(2, sommeliere.rows)
        assertTrue(sommeliere.cells[0].occupied)
        assertEquals("2022", sommeliere.cells[0].vintage)
        assertTrue(sommeliere.cells[1].occupied)
        assertEquals("2021", sommeliere.cells[1].vintage)
        assertEquals(2, result.referencedWines.size)
    }

    @Test
    fun testPlocRacksImportWithEmptyAlphabeticCells() {
        val csv = """
"Nom";"Ligne";"Colonne";"Nom du vin";"Millésime";"IdVin"
"Ma cave a vin";10;F;"Moscato Dezzani";;"db2d1ccd-826b-48df-9c11-d5dbcd30c215"
"Ma cave a vin";10;G;"";;""
"Ma cave a vin";10;H;"";;""
"Ma cave a vin";10;I;"";;""
"Ma cave a vin";10;J;"";;""
        """.trimIndent()

        val result = CsvFormat.parse(csv)
        assertEquals("PLOC", result.source)
        assertEquals(CsvFormat.ImportType.RACKS, result.type)
        assertEquals(1, result.racks.size)

        val rack = result.racks[0]
        assertEquals("Ma cave a vin", rack.name)
        assertTrue(rack.cols >= 10, "cols should be at least 10, was ${rack.cols}")
        assertTrue(rack.rows >= 10, "rows should be at least 10, was ${rack.rows}")

        // Row 10 is index 9, Col F is index 5 (0-indexed)
        val idxF = 9 * rack.cols + 5
        assertTrue(rack.cells[idxF].occupied)

        // Col G, H, I, J should be unoccupied but their coordinate indexes should exist
        val idxG = 9 * rack.cols + 6
        val idxH = 9 * rack.cols + 7
        val idxI = 9 * rack.cols + 8
        val idxJ = 9 * rack.cols + 9
        assertTrue(!rack.cells[idxG].occupied)
        assertTrue(!rack.cells[idxH].occupied)
        assertTrue(!rack.cells[idxI].occupied)
        assertTrue(!rack.cells[idxJ].occupied)
    }

    @Test
    fun testPlocProducersImport() {
        val csv = """
"Nom";"Contact principal";"Adresse";"Complément";"Code postal";"Ville";"Pays";"Email";"Site web";"Téléphone";"Portable";"Fax";"Commentaires"
"Albert Besombes ";"";"24, rue Jules-Amiot ";"";"49404";"Saumur";"France";"emilien.boulfray@uapl.fr";"";"02 41 50 23 23";"";"";""
        """.trimIndent()

        val result = CsvFormat.parse(csv)
        assertEquals("PLOC", result.source)
        assertEquals(CsvFormat.ImportType.PRODUCERS, result.type)
        assertEquals(1, result.producers.size)
        val p = result.producers[0]
        assertEquals("Albert Besombes", p.name)
        assertEquals("Saumur", p.region)
        assertEquals("France", p.country)
        assertEquals("emilien.boulfray@uapl.fr", p.email)
        assertEquals("02 41 50 23 23", p.phone)
    }

    @Test
    fun testPlocGridIndex() {
        assertEquals(0, plocGridIndex("1"))
        assertEquals(3, plocGridIndex("4"))
        assertEquals(0, plocGridIndex("A"))
        assertEquals(9, plocGridIndex("J"))
    }

    // --- fixtures from assets/import/ploc ---

    @Test
    fun testFixtureVinsCsv() {
        val result = CsvFormat.parse(readPlocFixture("Vins.csv"))
        assertEquals("PLOC", result.source)
        assertEquals(CsvFormat.ImportType.BOTTLES, result.type)
        assertTrue(result.bottles.size >= 300, "expected hundreds of wines, got ${result.bottles.size}")
        val albert = result.bottles.first { it.domain.contains("Albert Besombes") }
        assertEquals("559588af-510a-41b8-b432-cb034b5b45bd", albert.id)
    }

    @Test
    fun testFixtureCavesCsv() {
        val result = CsvFormat.parse(readPlocFixture("Caves.csv"))
        assertEquals(CsvFormat.ImportType.RACKS, result.type)
        assertTrue(result.racks.size >= 3, "expected multiple racks, got ${result.racks.size}")

        val sommeliere = result.racks.first { it.name == "La Sommelière" }
        assertEquals(3, sommeliere.cols)
        assertTrue(sommeliere.cells.count { it.occupied } >= 15)

        val maCave = result.racks.first { it.name == "Ma cave a vin" }
        assertEquals(10, maCave.cols, "letter columns A–J → 10 cols")
        assertTrue(maCave.cells.count { it.occupied } >= 25)

        assertTrue(result.referencedWines.size >= 40, "expected wine refs from occupied cells")
    }

    @Test
    fun testFixtureDegustationsCsv() {
        val result = CsvFormat.parse(readPlocFixture("Degustations.csv"))
        assertEquals(CsvFormat.ImportType.TASTINGS, result.type)
        assertTrue(result.tastings.size >= 70)
        assertTrue(result.tastings.any { it.color == WineColor.ROSE })
        assertTrue(result.tastings.any { it.color == WineColor.WHITE })
        assertEquals(result.tastings.size, result.referencedWines.size)
    }

    @Test
    fun testFixtureProducteursCsv() {
        val result = CsvFormat.parse(readPlocFixture("Producteurs.csv"))
        assertEquals(CsvFormat.ImportType.PRODUCERS, result.type)
        assertTrue(result.producers.size >= 140)
    }

    @Test
    fun testFixtureFournisseursCsv() {
        val result = CsvFormat.parse(readPlocFixture("Fournisseurs.csv"), CsvFormat.ImportType.SUPPLIERS)
        assertEquals(CsvFormat.ImportType.SUPPLIERS, result.type)
        assertTrue(result.suppliers.size >= 25)
    }

    @Test
    fun testRackImportCreatesMissingBottles() {
        val marker = "ploc-rack-auto-${System.nanoTime()}"
        val refs = listOf(
            PlocWineRef("Vin Test Auto $marker", "2020", plocId = "id-$marker"),
        )
        val before = Cellar.bottles.size
        val created = PlocImport.ensureBottlesFromRacks(refs)
        assertEquals(1, created)
        val bottle = Cellar.bottle("id-$marker")
        assertEquals("Vin Test Auto $marker", bottle?.domain)
        assertEquals(1, bottle?.quantity)
        assertEquals(before + 1, Cellar.bottles.size)
    }

    @Test
    fun testTastingImportCreatesMissingBottles() {
        val marker = "ploc-tasting-auto-${System.nanoTime()}"
        val tastings = listOf(
            Tasting(
                id = "t-$marker",
                wineName = "Dégustation Test $marker",
                date = "01/01/2024",
                rating = 4.0,
                notes = "",
                vintage = "2019",
                color = WineColor.RED,
            ),
        )
        val before = Cellar.bottles.size
        val created = PlocImport.ensureBottlesFromTastings(tastings)
        assertEquals(1, created)
        assertTrue(Cellar.bottles.any { it.domain == "Dégustation Test $marker" && it.quantity == 0 })
        assertEquals(before + 1, Cellar.bottles.size)
    }

    @Test
    fun testEnsureBottlesSkipsExisting() {
        val id = "ploc-dedupe-${System.nanoTime()}"
        val ref = PlocWineRef("Dedupe Wine", "2021", plocId = id)
        assertEquals(1, PlocImport.ensureBottles(listOf(ref)))
        assertEquals(0, PlocImport.ensureBottles(listOf(ref)))
        assertEquals(1, Cellar.bottles.count { it.id == id })
    }

    @Test
    fun testFixtureCavesAutoCreatesBottlesOnEmptyCellar() {
        val caves = CsvFormat.parse(readPlocFixture("Caves.csv"))
        PlocImport.ensureBottlesFromRacks(caves.referencedWines)
        assertTrue(caves.referencedWines.isNotEmpty())
        caves.referencedWines.forEach { ref ->
            val id = ref.resolvedId()
            assertTrue(Cellar.bottle(id) != null, "missing bottle for ref $id")
        }
    }

    @Test
    fun testClassifyCavesByContentWhenFilenameGeneric() {
        val text = readPlocFixture("Caves.csv")
        assertEquals(PlocKnownFile.CAVES, PlocImport.classifyPlocFile("export.csv", text))
        assertEquals(PlocKnownFile.VINS, PlocImport.classifyPlocFile("9923.csv", readPlocFixture("Vins.csv")))
    }

    @Test
    fun testPlocRacksParsedAsGridWithoutPlocSourceLabel() {
        // Header without accented millésime — still a Ligne/Colonne grid, not per-row toRack().
        val csv = readPlocFixture("Caves.csv").replace("Millésime", "Millesime")
        val result = CsvFormat.parse(csv)
        assertEquals(CsvFormat.ImportType.RACKS, result.type)
        val sommeliere = result.racks.first { it.name == "La Sommelière" }
        assertTrue(sommeliere.rows >= 6, "expected multi-row rack, got ${sommeliere.rows}")
        assertTrue(sommeliere.cells.count { it.occupied } >= 15)
    }

    @Test
    fun testPlocRacksEnrichedFromImportedVins() {
        val vins = CsvFormat.parse(readPlocFixture("Vins.csv"))
        Cellar.importBottles(vins.bottles)
        val caves = CsvFormat.parse(readPlocFixture("Caves.csv"), wineLookup = PlocImport.wineLookup())
        val sommeliere = caves.racks.first { it.name == "La Sommelière" }
        val roséCell = sommeliere.cells.first { it.vintage == "2011" && it.occupied }
        assertEquals(WineColor.ROSE, roséCell.color)
        assertEquals("058680d3-42b3-4dc6-8359-ecfd4d43b8c4", roséCell.bottleId)
        val match = roséCell.matchingBottle(Cellar.bottles)
        assertTrue(match != null, "rack cell should resolve to imported bottle via bottleId")
        assertEquals("058680d3-42b3-4dc6-8359-ecfd4d43b8c4", match!!.id)
        assertEquals("Le Rosé de Mouton Cadet", match.domain)
        assertEquals("Bordeaux", match.appellation)
    }

    @Test
    fun testPlocBottleMappingsFromFixture() {
        val result = CsvFormat.parse(readPlocFixture("Vins.csv"))
        assertEquals("PLOC", result.source)
        assertTrue(result.bottles.size >= 300)

        val loire = result.bottles.first { it.id == "559588af-510a-41b8-b432-cb034b5b45bd" }
        assertEquals("Albert Besombes Bourgueil L'Attire-Bouchon", loire.domain)
        assertEquals("Bourgueil", loire.appellation)
        assertEquals(WineCategory.LOIRE, loire.category)
        assertTrue(loire.provenance.contains("Loire"))

        val alsace = result.bottles.first {
            it.provenance.contains("Alsace", ignoreCase = true) && it.grapes.any { g -> "Pinot" in g }
        }
        assertTrue(alsace.domain.isNotBlank())
        assertTrue(alsace.provenance.contains("Alsace"))
    }

    @Test
    fun testApplyBundleClassifiesGenericFilenames() {
        val files = listOf(
            PlocCsvFile("export-vins.csv", readPlocFixture("Vins.csv")),
            PlocCsvFile("document.csv", readPlocFixture("Caves.csv")),
        )
        val result = PlocImport.applyBundle(files)
        assertEquals(2, result.filesImported)
        assertTrue(result.bottles >= 300)
        assertTrue(result.racks >= 3)
    }

    @Test
    fun testApplyBundleFromFixtures() {
        val files = listOf(
            "Vins.csv",
            "Caves.csv",
            "Degustations.csv",
            "Producteurs.csv",
            "Fournisseurs.csv",
        ).map { PlocCsvFile(it, readPlocFixture(it)) }

        val result = PlocImport.applyBundle(files)
        assertEquals(5, result.filesImported)
        assertTrue(result.bottles >= 300)
        assertTrue(result.racks >= 3)
        assertTrue(result.tastings >= 70)
        assertTrue(result.producers >= 140)
        assertTrue(result.suppliers >= 25)
    }

    @Test
    fun testMalformedEmptyCsv() {
        val result = CsvFormat.parse("")
        assertEquals(CsvFormat.ImportType.UNKNOWN, result.type)
        assertTrue(result.bottles.isEmpty())
    }

    @Test
    fun testMalformedHeaderOnlyCsv() {
        val result = CsvFormat.parse("\"Nom du vin\";\"Millésime\";\"Couleur\"\n")
        assertEquals(CsvFormat.ImportType.BOTTLES, result.type)
        assertTrue(result.bottles.isEmpty())
    }

    @Test
    fun testMalformedGarbageTextIsUnknownOrEmpty() {
        val result = CsvFormat.parse("this is not a csv;;;@@@\nstill garbage")
        assertTrue(result.bottles.isEmpty() || result.type == CsvFormat.ImportType.UNKNOWN || result.type == CsvFormat.ImportType.BOTTLES)
        assertTrue(result.bottles.isEmpty())
    }

    @Test
    fun testMalformedMissingWineNameSkipped() {
        val csv = """
"Nom du vin";"Millésime";"Couleur";"IdVin"
"";"2020";"Rouge";"id-empty-name"
"Vin OK";2021;"Blanc";"id-ok"
        """.trimIndent()
        val result = CsvFormat.parse(csv)
        assertEquals(CsvFormat.ImportType.BOTTLES, result.type)
        assertEquals(1, result.bottles.size)
        assertEquals("Vin OK", result.bottles[0].domain)
    }

    @Test
    fun testMalformedApogeeSingleYearAndBlank() {
        val csv = """
"Nom du vin";"Millésime";"Couleur";"Apogée";"IdVin"
"A";2020;"Rouge";"2019/2024";"a1"
"B";2018;"Blanc";"2022";"b1"
"C";2019;"Rouge";"";"c1"
        """.trimIndent()
        val result = CsvFormat.parse(csv)
        assertEquals(3, result.bottles.size)
        assertEquals(2019, result.bottles[0].drinkFrom)
        assertEquals(2024, result.bottles[0].drinkTo)
        assertEquals(2022, result.bottles[1].drinkFrom)
        assertEquals(2022, result.bottles[1].drinkTo)
        assertEquals(0, result.bottles[2].drinkFrom)
        assertEquals(0, result.bottles[2].drinkTo)
    }

    @Test
    fun testApplyBundleSkipsUnrecognizedFiles() {
        val result = PlocImport.applyBundle(
            listOf(
                PlocCsvFile("notes.txt", "hello world"),
                PlocCsvFile("random.csv", "a;b;c\n1;2;3"),
            ),
        )
        assertEquals(0, result.filesImported)
        assertTrue(result.isEmpty)
        assertTrue(result.filesSkipped >= 1)
    }

    @Test
    fun testClassifyReturnsNullForUnknownContent() {
        assertEquals(null, PlocImport.classifyPlocFile("export.csv", "foo;bar\n1;2"))
    }

    @Test
    fun testAlsaceMapsToOtherCategory() {
        val csv = """
"Nom du vin";"Millésime";"Couleur";"Stock";"Producteur";"Pays";"Région";"Appellation";"IdVin"
"Dopff Pinot Gris";2022;"Blanc";1;"Dopff";"France";"Alsace";"Alsace";"alsace-1"
        """.trimIndent()
        val result = CsvFormat.parse(csv)
        assertEquals(1, result.bottles.size)
        assertEquals(WineCategory.OTHER, result.bottles[0].category)
    }

    private fun readPlocFixture(name: String): String {
        val cwd = File(System.getProperty("user.dir") ?: ".")
        val candidates = listOf(
            File(cwd, "../../assets/import/ploc/$name"),
            File(cwd, "../assets/import/ploc/$name"),
            File(cwd, "assets/import/ploc/$name"),
        )
        val file = candidates.firstOrNull { it.isFile }
            ?: error("Missing PLOC fixture $name (tried ${candidates.joinToString { it.path }})")
        val bytes = file.readBytes()
        return bytes.toString(Charsets.UTF_8).takeIf { !it.contains('\uFFFD') }
            ?: bytes.toString(Charsets.ISO_8859_1)
    }
}
