package fr.geoking.vincent.ai

import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class WineLabelParserTest {

    @BeforeTest
    fun installFallbackDict() {
        // Ensure deterministic dictionary for tests without compose resources I/O.
        WineLabelDictionary.clearForTests()
        WineLabelDictionary.installForTests(
            WineLabelDictionary(
                appellations = listOf(
                    DictionaryAppellation("Margaux", "Bordeaux"),
                    DictionaryAppellation("Bandol", "Provence"),
                    DictionaryAppellation("Meursault", "Bourgogne"),
                    DictionaryAppellation("Sancerre", "Loire"),
                    // Accented names as Unicode escapes so this fixture cannot be Latin-1 corrupted.
                    DictionaryAppellation(
                        "Coteaux de l'Ard\u00E8che",
                        "Rh\u00F4ne",
                        listOf("Coteaux de l'Ardeche"),
                    ),
                    DictionaryAppellation(
                        "C\u00F4tes du Rh\u00F4ne",
                        "Rh\u00F4ne",
                        listOf("Cotes du Rhone"),
                    ),
                    DictionaryAppellation(
                        "C\u00F4te-R\u00F4tie",
                        "Rh\u00F4ne",
                        listOf("Cote-Rotie", "Cote Rotie", "COTE ROTIE"),
                    ),
                    DictionaryAppellation("Champagne", "Champagne"),
                    DictionaryAppellation("Rioja", "Rioja"),
                    DictionaryAppellation("Chianti", "Toscana"),
                    DictionaryAppellation("Barolo", "Piemonte"),
                    DictionaryAppellation("Chablis", "Bourgogne"),
                ),
                grapes = listOf(
                    DictionaryGrape("Chardonnay"),
                    DictionaryGrape("Sauvignon Blanc", listOf("Sauvignon")),
                    DictionaryGrape("Viognier"),
                    DictionaryGrape("Alicante", listOf("Alicante Bouschet")),
                    DictionaryGrape("Merlot"),
                    DictionaryGrape("Syrah", listOf("Shiraz")),
                    DictionaryGrape("Pinot Noir"),
                    DictionaryGrape("Grenache"),
                    DictionaryGrape("Cabernet Sauvignon"),
                    DictionaryGrape("Gew\u00FCrztraminer", listOf("Gewurztraminer")),
                    DictionaryGrape("Mourv\u00E8dre", listOf("Mourvedre", "Monastrell")),
                ),
            ),
        )
    }

    @Test
    fun parsesClassicFrenchLabel() {
        val text = """
            Chateau Margaux
            Grand Cru Classe
            Margaux
            2015
            13,5% vol.
        """.trimIndent()
        val p = WineLabelParser.parse(text)
        assertTrue(p.domain.value.contains("Margaux", ignoreCase = true) || p.domain.value.contains("Chateau", ignoreCase = true))
        assertEquals("2015", p.vintage.value)
        assertEquals(13.5, p.alcohol)
        assertTrue(p.appellation.value.contains("Margaux", ignoreCase = true) || p.region.value.contains("Bordeaux"))
        assertTrue(p.isConfident)
    }

    @Test
    fun parsesSpokenTitle() {
        val p = WineLabelParser.parse("Domaine Tempier Bandol rouge 2018")
        assertTrue(p.domain.value.contains("Tempier", ignoreCase = true) || p.domain.value.startsWith("Domaine"))
        assertEquals("2018", p.vintage.value)
        assertEquals("rouge", p.colorHint.value)
        assertTrue(p.isConfident)
    }

    @Test
    fun weakWithoutDomainSignals() {
        val p = WineLabelParser.parse("hello world")
        assertFalse(p.isConfident)
        assertFalse(p.hasAnySignal)
    }

    @Test
    fun emptyIsNotConfident() {
        assertFalse(WineLabelParser.parse("").isConfident)
        assertFalse(WineLabelParser.parse("   ").isConfident)
        assertFalse(WineLabelParser.parse("").hasAnySignal)
    }

    @Test
    fun detectsColorAndGrapes() {
        val p = WineLabelParser.parse(
            """
            Maison Louis Latour
            Meursault
            Chardonnay
            blanc
            2020
            """.trimIndent(),
        )
        assertEquals("blanc", p.colorHint.value)
        assertTrue(p.grapes.any { it.contains("Chardonnay", ignoreCase = true) })
        assertEquals("2020", p.vintage.value)
        assertTrue(p.isConfident)
    }

    @Test
    fun searchQueryJoinsFields() {
        val p = WineLabelParser.parse("Chateau Palmer Margaux 2016")
        assertTrue(p.searchQuery.contains("Palmer") || p.searchQuery.contains("Chateau"))
        assertTrue(p.searchQuery.contains("2016"))
    }

    // --- Defects from the local benchmark ---

    @Test
    fun doesNotUseGrapeAsAppellationWhenNoKnownRegion() {
        val p = WineLabelParser.parse(
            """
            Domaine Test
            VIOGNIER
            2019
            """.trimIndent(),
        )
        assertFalse(p.appellation.value.equals("VIOGNIER", ignoreCase = true))
        assertTrue(p.grapes.any { it.contains("Viognier", ignoreCase = true) })
    }

    @Test
    fun doesNotUseUnknownLineAsAppellation() {
        val p = WineLabelParser.parse(
            """
            Domaine de Pecoulas
            PECOULAS
            2018
            """.trimIndent(),
        )
        assertFalse(p.appellation.value.equals("PECOULAS", ignoreCase = true))
        assertFalse(p.appellation.value.equals("VIOGNIER", ignoreCase = true))
    }

    @Test
    fun joinsMultiLineProducer() {
        val lines = listOf(
            OcrLine("DOMAINE DE", relativeHeight = 0.6f),
            OcrLine("PECOULAS", relativeHeight = 0.55f),
            OcrLine("2017", relativeHeight = 0.3f),
        )
        val p = WineLabelParser.parseLines(lines)
        assertTrue(
            p.domain.value.contains("PECOULAS", ignoreCase = true),
            "expected joined producer, got '${p.domain.value}'",
        )
        assertTrue(p.domain.value.contains("DOMAINE", ignoreCase = true))
    }

    @Test
    fun ignoresEstateBottledAsDomain() {
        val p = WineLabelParser.parse(
            """
            ESTATE BOTTLED
            Alma Cersius
            2020
            """.trimIndent(),
        )
        assertFalse(p.domain.value.contains("ESTATE", ignoreCase = true))
        assertFalse(WineLabelNormalizer.fold(p.domain.value).contains("estate bottled"))
    }

    @Test
    fun recognisesPlainSauvignonAndAlicante() {
        val p = WineLabelParser.parse(
            """
            Domaine Test
            Sauvignon
            Alicante
            2021
            """.trimIndent(),
        )
        assertTrue(p.grapes.any { it.contains("Sauvignon", ignoreCase = true) })
        assertTrue(p.grapes.any { it.contains("Alicante", ignoreCase = true) })
    }

    @Test
    fun substringRedDoesNotForceColour() {
        val p = WineLabelParser.parse(
            """
            Domaine Alfred
            Alfred
            2019
            """.trimIndent(),
        )
        assertTrue(p.colorHint.isBlank || p.colorHint.value != "rouge" || p.colorHint.deduced)
        // "red" inside Alfred must not match — colour should stay empty when no cue.
        assertTrue(p.colorHint.isBlank)
    }

    @Test
    fun rejectsFoundingYearDepuis() {
        val p = WineLabelParser.parse(
            """
            Domaine Dupont
            Depuis 1965
            Bandol
            2018
            """.trimIndent(),
        )
        assertEquals("2018", p.vintage.value)
    }

    @Test
    fun rejectsFoundingYearDesde() {
        val p = WineLabelParser.parse(
            """
            Bodega Lopez
            Desde 1943
            Rioja
            2016
            """.trimIndent(),
        )
        assertEquals("2016", p.vintage.value)
    }

    @Test
    fun rejectsFoundingYearSinceAndFonde() {
        val p = WineLabelParser.parse(
            """
            Domaine Martin
            Fondé en 1972
            Since 1972
            Sancerre
            2019
            """.trimIndent(),
        )
        assertEquals("2019", p.vintage.value)
    }

    @Test
    fun largestTextPreferredAsCuveeNotDomainWithoutPrefix() {
        val lines = listOf(
            OcrLine("EclaTant", relativeHeight = 1.0f, box = OcrBox(10f, 10f, 200f, 60f)),
            OcrLine("Alma Cersius", relativeHeight = 0.45f, box = OcrBox(10f, 80f, 180f, 110f)),
            OcrLine("2020", relativeHeight = 0.25f),
        )
        val p = WineLabelParser.parseLines(lines)
        // Tallest → cuvée; second → low-confidence domain; swap offered.
        assertTrue(
            p.cuvee.value.contains("EclaTant", ignoreCase = true) ||
                p.domain.alternatives.any { it.contains("EclaTant", ignoreCase = true) },
            "cuvee/alts should mention EclaTant, got cuvee='${p.cuvee.value}' domain='${p.domain.value}'",
        )
        assertTrue(
            p.domain.value.contains("Alma", ignoreCase = true) ||
                p.cuvee.value.contains("Alma", ignoreCase = true),
        )
    }

    @Test
    fun chardoIsCuveeNotFuzzyChardonnay() {
        val lines = listOf(
            OcrLine("Chardo", relativeHeight = 1.0f),
            OcrLine("Sieur d'Arques", relativeHeight = 0.5f),
            OcrLine("2021", relativeHeight = 0.3f),
        )
        val p = WineLabelParser.parseLines(lines)
        assertFalse(p.grapes.any { it.equals("Chardonnay", ignoreCase = true) })
        assertTrue(
            p.cuvee.value.contains("Chardo", ignoreCase = true) ||
                p.domain.value.contains("Chardo", ignoreCase = true),
        )
    }

    @Test
    fun perFieldConfidenceNotGlobalOnly() {
        val p = WineLabelParser.parse(
            """
            Domaine Test
            Bandol
            2018
            """.trimIndent(),
        )
        assertTrue(p.vintage.confidence == FieldConfidence.HIGH)
        assertTrue(p.appellation.confidence >= FieldConfidence.MEDIUM)
        assertTrue(p.fieldsNeedingReview().isNotEmpty() || p.domain.confidence >= FieldConfidence.MEDIUM)
    }

    @Test
    fun bottlingLineHintsProducer() {
        val p = WineLabelParser.parse(
            """
            Grande Cuvée
            2019
            Mis en bouteille au domaine par Domaine des Collines
            """.trimIndent(),
        )
        assertTrue(
            p.domain.value.contains("Collines", ignoreCase = true) ||
                p.domain.alternatives.any { it.contains("Collines", ignoreCase = true) },
            "got domain='${p.domain.value}' alts=${p.domain.alternatives}",
        )
    }

    @Test
    fun coteauxArdecheFromDictionary() {
        val p = WineLabelParser.parse(
            """
            Domaine de la Source
            Coteaux de l'Ardèche
            2020
            """.trimIndent(),
        )
        assertTrue(
            p.appellation.value.contains("Ard", ignoreCase = true),
            "appellation='${p.appellation.value}' region='${p.region.value}'",
        )
        assertTrue(
            p.region.value.contains("Rh", ignoreCase = true),
            "region='${p.region.value}'",
        )
    }

    @Test
    fun foreignChiantiAndBarolo() {
        val chianti = WineLabelParser.parse("Castello di Ama\nChianti\n2017")
        assertTrue(chianti.appellation.value.contains("Chianti", ignoreCase = true))
        val barolo = WineLabelParser.parse("Tenuta Test\nBarolo\n2015")
        assertTrue(barolo.appellation.value.contains("Barolo", ignoreCase = true))
    }

    @Test
    fun ocrNoiseToleratedOnLongAppellation() {
        val p = WineLabelParser.parse(
            """
            Domaine X
            Cotes du Rhone
            2018
            """.trimIndent(),
        )
        assertTrue(p.appellation.value.isNotBlank())
        assertTrue(p.region.value.isNotBlank())
    }

    @Test
    fun cutEdgeProducerPrefixStillJoins() {
        val lines = listOf(
            OcrLine("DOMAINE DE", relativeHeight = 0.7f),
            OcrLine("LA ROCHE", relativeHeight = 0.65f),
            OcrLine("Sancerre", relativeHeight = 0.4f),
            OcrLine("2019", relativeHeight = 0.3f),
        )
        val p = WineLabelParser.parseLines(lines)
        assertTrue(p.domain.value.contains("ROCHE", ignoreCase = true))
    }

    @Test
    fun negativeEmptyWhenUnsureNoInvention() {
        val p = WineLabelParser.parse("13% vol.\n750 ml")
        assertTrue(p.domain.isBlank)
        assertTrue(p.appellation.isBlank)
        assertTrue(p.cuvee.isBlank)
        assertEquals("NM", p.vintage.value)
    }

    @Test
    fun negativeRandomWordsStayEmpty() {
        val p = WineLabelParser.parse("lorem ipsum dolor sit amet")
        assertTrue(p.appellation.isBlank)
        assertTrue(p.grapes.isEmpty())
        assertTrue(p.colorHint.isBlank)
        assertFalse(p.hasAnySignal)
    }

    @Test
    fun mergeBackLabelFillsOnlyEmpty() {
        val front = WineLabelFields(
            domain = ParsedField("Domaine Front", FieldConfidence.HIGH),
            vintage = ParsedField("2018", FieldConfidence.HIGH),
            rawText = "Domaine Front\n2018",
        )
        val back = WineLabelFields(
            domain = ParsedField("ShouldNotOverwrite", FieldConfidence.HIGH),
            appellation = ParsedField("Bandol", FieldConfidence.HIGH),
            alcohol = 13.5,
            grapes = listOf("Mourvèdre"),
            rawText = "Bandol\n13.5% vol",
        )
        val m = WineLabelParser.mergeBackLabel(front, back)
        assertEquals("Domaine Front", m.domain.value)
        assertEquals("2018", m.vintage.value)
        assertEquals("Bandol", m.appellation.value)
        assertEquals(13.5, m.alcohol)
        assertTrue(m.grapes.isNotEmpty())
    }

    @Test
    fun parseSubsetOfLinesForGroupPhoto() {
        val lines = listOf(
            OcrLine("Noise left bottle"),
            OcrLine("Domaine Subset"),
            OcrLine("Bandol"),
            OcrLine("2017"),
            OcrLine("Noise right"),
        )
        val p = WineLabelParser.parseLines(lines, lineIndices = intArrayOf(1, 2, 3))
        assertTrue(p.domain.value.contains("Subset", ignoreCase = true))
        assertTrue(p.appellation.value.contains("Bandol", ignoreCase = true))
        assertEquals("2017", p.vintage.value)
    }

    @Test
    fun mergeFramesKeepsTallestDuplicate() {
        val a = OcrResult(
            "DOMAINE X",
            listOf(OcrLine("DOMAINE X", relativeHeight = 0.4f)),
        )
        val b = OcrResult(
            "DOMAINE X\n2019",
            listOf(
                OcrLine("DOMAINE X", relativeHeight = 0.9f),
                OcrLine("2019", relativeHeight = 0.3f),
            ),
        )
        val merged = OcrResult.mergeFrames(listOf(a, b))
        assertEquals(1, merged.lines.count { WineLabelNormalizer.fold(it.text) == WineLabelNormalizer.fold("DOMAINE X") })
        assertEquals(0.9f, merged.lines.first { WineLabelNormalizer.fold(it.text).contains("domaine") }.relativeHeight)
    }

    @Test
    fun wordBoundaryMatchingRejectsSubstring() {
        assertFalse(WineLabelNormalizer.containsWords("Alfred", "red"))
        assertTrue(WineLabelNormalizer.containsWords("vin rouge 2018", "rouge"))
    }

    @Test
    fun shortFuzzyMustBeExact() {
        assertFalse(WineLabelNormalizer.fuzzyMatch("Chardo", "Chardonnay"))
        assertTrue(WineLabelNormalizer.fuzzyMatch("Chardonnay", "Chardonnay"))
        assertTrue(WineLabelNormalizer.fuzzyMatch("Meursaut", "Meursault")) // 1 edit, long enough
    }

    @Test
    fun accentInsensitiveAppellation() {
        val p = WineLabelParser.parse("Domaine Y\nCoteaux de l'Ardeche\n2020")
        assertTrue(p.appellation.value.isNotBlank())
    }

    @Test
    fun foldAccentedVowelsWithUnicodeEscapes() {
        // Would have failed when ACCENTS keys were U+FFFD from Latin-1 mis-decode.
        assertEquals("e", WineLabelNormalizer.fold("\u00E9")) // é
        assertEquals("e", WineLabelNormalizer.fold("\u00E8")) // è
        assertEquals("e", WineLabelNormalizer.fold("\u00EA")) // ê
        assertEquals("c", WineLabelNormalizer.fold("\u00E7")) // ç
        assertEquals("o", WineLabelNormalizer.fold("\u00F4")) // ô
        assertEquals("u", WineLabelNormalizer.fold("\u00FB")) // û
        assertEquals("i", WineLabelNormalizer.fold("\u00EF")) // ï
        assertEquals(
            "cote rotie",
            WineLabelNormalizer.fold("C\u00F4te-R\u00F4tie"),
        )
        assertEquals(
            "cotes du rhone",
            WineLabelNormalizer.fold("C\u00F4tes du Rh\u00F4ne"),
        )
    }

    @Test
    fun foldLigaturesOeAndAe() {
        assertEquals("oe", WineLabelNormalizer.fold("\u0153")) // œ
        assertEquals("oe", WineLabelNormalizer.fold("\u0152")) // Œ -> lowercase then ligature
        assertEquals("ae", WineLabelNormalizer.fold("\u00E6")) // æ
        assertEquals("ae", WineLabelNormalizer.fold("\u00C6")) // Æ
        assertEquals("boeuf", WineLabelNormalizer.fold("b\u0153uf"))
        assertEquals("encyclopaedia", WineLabelNormalizer.fold("encyclop\u00E6dia"))
    }

    @Test
    fun foldCurlyApostrophesToSpace() {
        // Straight and curly apostrophes become spaces (OCR / typesetting noise).
        assertEquals(
            "coteaux de l ardeche",
            WineLabelNormalizer.fold("Coteaux de l\u2019Ard\u00E8che"),
        )
        assertEquals(
            "coteaux de l ardeche",
            WineLabelNormalizer.fold("Coteaux de l\u2018Ard\u00E8che"),
        )
        assertEquals(
            "coteaux de l ardeche",
            WineLabelNormalizer.fold("Coteaux de l'Ardeche"),
        )
    }

    @Test
    fun matchesCoteRotieAccentedVersusUnaccented() {
        val accented = WineLabelParser.parse(
            "Domaine Jasmin\nC\u00F4te-R\u00F4tie\n2019",
        )
        assertTrue(
            accented.appellation.value.contains("R\u00F4tie") ||
                accented.appellation.value.contains("Rotie", ignoreCase = true),
            "accented label: ${accented.appellation.value}",
        )
        val plain = WineLabelParser.parse("Domaine Jasmin\nCOTE ROTIE\n2019")
        assertTrue(
            plain.appellation.value.contains("R\u00F4tie") ||
                plain.appellation.value.contains("Rotie", ignoreCase = true),
            "plain OCR: ${plain.appellation.value}",
        )
        assertEquals(
            WineLabelNormalizer.fold(accented.appellation.value),
            WineLabelNormalizer.fold(plain.appellation.value),
        )
    }

    @Test
    fun matchesGewurztraminerAndMourvedreAccentFolding() {
        val gewurz = WineLabelParser.parse(
            "Domaine Zind\nGew\u00FCrztraminer\nAlsace\n2021",
        )
        assertTrue(
            gewurz.grapes.any {
                WineLabelNormalizer.fold(it) == WineLabelNormalizer.fold("Gewurztraminer")
            },
            "grapes=${gewurz.grapes}",
        )
        val plainGewurz = WineLabelParser.parse("Domaine Zind\nGewurztraminer\n2021")
        assertTrue(
            plainGewurz.grapes.any {
                WineLabelNormalizer.fold(it) == WineLabelNormalizer.fold("Gew\u00FCrztraminer")
            },
            "grapes=${plainGewurz.grapes}",
        )
        val mourv = WineLabelParser.parse(
            "Domaine Tempier\nBandol\nMourv\u00E8dre\n2018",
        )
        assertTrue(
            mourv.grapes.any {
                WineLabelNormalizer.fold(it) == WineLabelNormalizer.fold("Mourvedre")
            },
            "grapes=${mourv.grapes}",
        )
        val plainMourv = WineLabelParser.parse("Domaine Tempier\nBandol\nMourvedre\n2018")
        assertTrue(
            plainMourv.grapes.any {
                WineLabelNormalizer.fold(it) == WineLabelNormalizer.fold("Mourv\u00E8dre")
            },
            "grapes=${plainMourv.grapes}",
        )
    }

    @Test
    fun dictionaryFindsAppellationAndGrapeViaFold() {
        val dict = WineLabelDictionary.peek()!!
        val app = dict.findAppellation("COTE ROTIE")
        assertTrue(app != null, "expected Cote-Rotie hit for COTE ROTIE")
        assertEquals("cote rotie", WineLabelNormalizer.fold(checkNotNull(app).name))
        val grapes = dict.findGrapes("vin gewurztraminer mourvedre")
        assertTrue(
            grapes.any { WineLabelNormalizer.fold(it) == "gewurztraminer" },
            "grapes=$grapes",
        )
        assertTrue(
            grapes.any { WineLabelNormalizer.fold(it) == "mourvedre" },
            "grapes=$grapes",
        )
    }

    @Test
    fun sparklingColourFromChampagneUnambiguous() {
        val p = WineLabelParser.parse("Maison Z\nChampagne\nNM")
        assertTrue(p.colorHint.value.contains("tillant") || p.colorHint.deduced)
    }

    @Test
    fun voicePathStillWorksViaParse() {
        val p = WineLabelParser.parse("un sancerre domaine vacheron 2019 blanc")
        assertEquals("2019", p.vintage.value)
        assertTrue(p.appellation.value.contains("Sancerre", ignoreCase = true) || p.searchQuery.contains("sancerre", ignoreCase = true))
    }
}
