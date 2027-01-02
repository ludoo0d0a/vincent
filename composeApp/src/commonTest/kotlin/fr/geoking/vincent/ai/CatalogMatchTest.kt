package fr.geoking.vincent.ai

import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class CatalogMatchTest {

    private val dict = WineLabelDictionary(
        appellations = listOf(
            DictionaryAppellation("Montagne-Saint-Émilion", "Bordeaux"),
            DictionaryAppellation("Pessac-Léognan", "Bordeaux"),
            DictionaryAppellation("Saint-Émilion", "Bordeaux"),
            DictionaryAppellation("Pomerol", "Bordeaux"),
        ),
        grapes = listOf(DictionaryGrape("Merlot"), DictionaryGrape("Cabernet Franc")),
    )

    @BeforeTest
    fun installDict() {
        WineLabelDictionary.installForTests(dict)
    }

    @AfterTest
    fun clearDict() {
        WineLabelDictionary.clearForTests()
    }

    @Test
    fun normalizeBag_stripsLegalNoiseAndAccents() {
        val bag = CatalogText.normalizeBag(
            "Château Lestage\nAppellation Montagne-Saint-Émilion Contrôlée\n" +
                "Mis en bouteille au château\nContient des sulfites\nProduit de France\n" +
                "14,5 % vol. 750 ml\nArthur Yung Vigneron",
        )
        assertTrue("lestage" in bag, bag)
        assertTrue("montagne" in bag, bag)
        assertTrue("sulfites" !in bag, bag)
        assertTrue("yung" in bag, bag)
        assertTrue("ml" !in bag.split(" ") && "vol" !in bag.split(" "), bag)
    }

    @Test
    fun lestageFixtureBarcodeContract() {
        // GK-59/GK-60 fixtures: Lestage back label EAN (visible on close/far back views).
        // Image barcode decode e2e lands with PR #76 fixtures; checksum is asserted here.
        val ean = "3192371136871"
        assertTrue(EanCodes.isValidEan13(ean))
        val backViews = listOf(
            "lestage-v03-far-back-left.jpg",
            "lestage-v04-far-back.jpg",
            "lestage-v05-far-back-right60.jpg",
            "lestage-v09-close-back-left.jpg",
            "lestage-v10-close-back.jpg",
            "lestage-v11-close-back-right.jpg",
        )
        assertTrue(backViews.any { it.contains("close-back") })
        assertEquals(ean, EanCodes.normalize(ean))
    }

    @Test
    fun trigrams_tolerateLesageVsLestage() {
        val a = CatalogText.trigrams(CatalogText.normalizeBag("Chateau Lesage Montagne Saint Emilion 2020"))
        val b = CatalogText.trigrams(CatalogText.normalizeBag("Chateau Lestage Montagne Saint Emilion 2020"))
        val sim = CatalogText.trigramSimilarity(a, b)
        assertTrue(sim > 0.5f, "expected high trigram overlap, got $sim")
    }

    @Test
    fun rank_prefersCorrectWineAndVintage_amongDecoys() {
        val catalog = fixtureCatalog()
        val index = CatalogMatchIndex.build(catalog)
        // OCR with typical noise: Lesage for Lestage, producer name present.
        val ocr = """
            CHATEAU LESAGE
            MONTAGNE SAINT-EMILION
            2020
            Arthur Yung Vigneron
            Mis en bouteille au château
            Contient des sulfites
            14% vol 750 ml
        """.trimIndent()
        val ranked = index.rank(ocr, limit = 3, dictionary = dict)
        assertTrue(ranked.isNotEmpty(), "expected candidates")
        assertEquals("lestage-2020", ranked.first().entry.id, ranked.joinToString { "${it.entry.id}=${it.score}" })
        assertTrue(ranked.first().vintageBonus > 0f)
        assertTrue(ranked.first().appellationBonus > 0f)
    }

    @Test
    fun rank_fixtureSequences_top1IsCorrectWine() {
        val catalog = fixtureCatalog()
        val index = CatalogMatchIndex.build(catalog)
        val sequences = mapOf(
            "lestage-far" to """
                Château Lestage
                Montagne-Saint-Émilion
                2020
                Arthur Yung Vigneron
                Appellation Montagne-Saint-Émilion Contrôlée
                Contient des sulfites 14% vol 750 ml
            """.trimIndent(),
            "lestage-close" to """
                CHATEAU LESTAGE
                MONTAGNE-SAINT-EMILION
                2020
                SCEA LES TAGE
                Arthur Yung Vigneron
                Produit de France
            """.trimIndent(),
            "louviere" to """
                CHATEAU LA LOUVIERE
                PESSAC-LEOGNAN
                2024
                Mis en bouteille au château
                Contient des sulfites
            """.trimIndent(),
        )
        for ((name, ocr) in sequences) {
            val top = index.rank(ocr, limit = 3, dictionary = dict).firstOrNull()
            val expectedId = when (name) {
                "louviere" -> "louviere-2024"
                else -> "lestage-2020"
            }
            assertEquals(
                expectedId,
                top?.entry?.id,
                "sequence $name top=${top?.entry?.id} score=${top?.score} all=${index.rank(ocr, limit = 5, dictionary = dict)}",
            )
        }
    }

    @Test
    fun rank_e2eGarbledMergedOcr_top1AtZeroThreshold() {
        val catalog = fixtureCatalog()
        val index = CatalogMatchIndex.build(catalog)
        val cases = listOf(
            Triple(
                "louviere",
                """
                L4 LO
                PESSAC
                2024
                CHẬTEAU
                LA LOIIVIE
                PESSAC-LEEOGN NAN
                LA LOUVIÈRE
                Grand Vin de Bordeaux
                PESSAC LEOGNAN
                APPELLATION PESSAC-LÉOGNAN CONTROLÉE
                FAMILLE ANDRÉ LURTON
                """.trimIndent(),
                "louviere-2024",
            ),
            Triple(
                "lestage-close",
                """
                Gháteau
                LESTA
                MONTAGNNE-SAINTT-ÉMILION
                2020
                Arthur Yung Vigneron
                CHÂTEAU LES TAGE SCEA LES TA
                LESTAGI
                MONTAGNE-SAINT-ÉMILION
                CHATEAU LESTAGE SCEA LESTA AGE MON TAS
                LES AGE
                MONTAGNE-SAINTT-EMILION
                """.trimIndent(),
                "lestage-2020",
            ),
            Triple(
                "lestage-far",
                """
                Ghâteau
                ESTTAGE
                AGNE-SAIINT-ÉMILION
                2020
                Arthur Yung Vigneron
                CHÂTEAU LESTAGE
                LES!TAGE
                MONTAGNES ATNT-ÉMILION
                """.trimIndent(),
                "lestage-2020",
            ),
        )
        for ((name, ocr, expectedId) in cases) {
            val rankedDefault = index.rank(ocr, limit = 5, dictionary = dict)
            val rankedZero = index.rank(ocr, limit = 5, threshold = 0f, dictionary = dict)
            val top = rankedZero.firstOrNull()
            assertEquals(
                expectedId,
                top?.entry?.id,
                "sequence $name default=$rankedDefault zero=$rankedZero",
            )
        }
    }

    @Test
    fun barcodeMatch_beatsBagOfWords() {
        val catalog = fixtureCatalog()
        val index = CatalogMatchIndex.build(catalog)
        val hit = index.findByEan("3192371136871")
        assertEquals("lestage-2020", hit?.id)
        val identity = ScanIdentityMatcher.match(
            ocrText = "random unrelated text with no wine words",
            ean = "3192371136871",
            index = index,
            parserFallback = WineLabelFields(),
            dictionary = dict,
        )
        assertTrue(identity.matchedByBarcode)
        assertEquals("Château Lestage", identity.fields.domain.value)
        assertEquals("2020", identity.fields.vintage.value)
    }

    @Test
    fun belowThreshold_fallsBackToParser() {
        val catalog = fixtureCatalog()
        val index = CatalogMatchIndex.build(catalog)
        val parser = WineLabelFields(
            domain = ParsedField("Domaine Inconnu", FieldConfidence.LOW),
        )
        val identity = ScanIdentityMatcher.match(
            ocrText = "xyzzy plugh 1999",
            ean = null,
            index = index,
            parserFallback = parser,
            dictionary = dict,
            threshold = 0.9f,
        )
        assertTrue(identity.usedParserFallback)
        assertEquals("Domaine Inconnu", identity.fields.domain.value)
        assertTrue(identity.candidates.isEmpty())
    }

    @Test
    fun arthurYung_isNotPreferredAsDomainOverLestage() {
        val catalog = fixtureCatalog()
        val index = CatalogMatchIndex.build(catalog)
        val ocr = """
            Arthur Yung Vigneron
            CHATEAU LESTAGE
            Montagne Saint Emilion 2020
        """.trimIndent()
        val top = index.rank(ocr, limit = 3, dictionary = dict).first()
        assertEquals("lestage-2020", top.entry.id)
        assertTrue(top.entry.domain.contains("Lestage", ignoreCase = true))
    }

    private fun fixtureCatalog(): List<WineCatalogEntry> = listOf(
        WineCatalogEntry(
            id = "lestage-2020",
            domain = "Château Lestage",
            appellation = "Montagne-Saint-Émilion",
            vintage = "2020",
            ean = "3192371136871",
            source = "catalog",
        ),
        WineCatalogEntry(
            id = "lestage-2018",
            domain = "Château Lestage",
            appellation = "Montagne-Saint-Émilion",
            vintage = "2018",
            source = "catalog",
        ),
        WineCatalogEntry(
            id = "louviere-2024",
            domain = "Château La Louvière",
            appellation = "Pessac-Léognan",
            vintage = "2024",
            source = "catalog",
        ),
        WineCatalogEntry(
            id = "angelus-2019",
            domain = "Château Angélus",
            appellation = "Saint-Émilion",
            vintage = "2019",
            source = "catalog",
        ),
        WineCatalogEntry(
            id = "cheval-blanc-2016",
            domain = "Château Cheval Blanc",
            appellation = "Saint-Émilion",
            vintage = "2016",
            source = "catalog",
        ),
        WineCatalogEntry(
            id = "petrus-2015",
            domain = "Pétrus",
            appellation = "Pomerol",
            vintage = "2015",
            source = "catalog",
        ),
        WineCatalogEntry(
            id = "arthur-cuvee",
            domain = "Arthur Yung",
            cuvee = "Cuvée Vigneron",
            appellation = "Bordeaux",
            vintage = "2020",
            source = "catalog",
        ),
    )
}
