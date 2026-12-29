package fr.geoking.vincent.screens

import fr.geoking.vincent.FeatureFlags
import fr.geoking.vincent.model.BottlePhotoKind
import fr.geoking.vincent.model.WineColor
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AddManualFormLogicTest {

    @Test
    fun offlineLabelScanAvailableWhenAiOff() {
        assertFalse(FeatureFlags.AI_ENABLED, "V1 default: AI off")
        assertTrue(isOfflineLabelScanAvailable())
        assertFalse(isAiAddModesAvailable(aiEnabled = false))
        assertTrue(isAiAddModesAvailable(aiEnabled = true))
    }

    @Test
    fun preservePlacementKeepsRackCellFromPrevious() {
        val previous = ManualPlacementSeed(spot = "B3", placeRack = 1, placeCell = 7)
        val merged = preservePlacementAfterScan(
            previous = previous,
            scan = ManualPlacementSeed(spot = "", placeRack = null, placeCell = null),
        )
        assertEquals("B3", merged.spot)
        assertEquals(1, merged.placeRack)
        assertEquals(7, merged.placeCell)
    }

    @Test
    fun preservePlacementIgnoresEmptyScanOverExisting() {
        val previous = ManualPlacementSeed(spot = "A1", placeRack = 0, placeCell = 2)
        // A scan seed must never clear an existing placement.
        val merged = preservePlacementAfterScan(previous)
        assertEquals(previous, merged)
    }

    @Test
    fun preservePlacementAllowsScanOnlyWhenPreviousEmpty() {
        val merged = preservePlacementAfterScan(
            previous = ManualPlacementSeed(),
            scan = ManualPlacementSeed(spot = "C4", placeRack = 2, placeCell = 9),
        )
        assertEquals("C4", merged.spot)
        assertEquals(2, merged.placeRack)
        assertEquals(9, merged.placeCell)
    }

    @Test
    fun mergeScanDoesNotOverwriteTouchedFields() {
        val previous = mapOf(
            "domain" to "Domaine User",
            "appellation" to "",
            "vintage" to "2018",
        )
        val scan = mapOf(
            "domain" to "Ch\u00E2teau OCR",
            "appellation" to "Margaux",
            "vintage" to "2019",
            "cuvee" to "R\u00E9serve",
        )
        val merged = mergeScanFieldsIntoForm(
            previous = previous,
            scan = scan,
            userTouched = setOf("domain", "vintage"),
        )
        assertEquals("Domaine User", merged["domain"])
        assertEquals("2018", merged["vintage"])
        assertEquals("Margaux", merged["appellation"])
        assertEquals("R\u00E9serve", merged["cuvee"])
    }

    @Test
    fun typedPriceAndVintageSurviveBlankScan() {
        val previous = mapOf(
            "price" to "24",
            "vintage" to "2015",
            "domain" to "",
            "alcohol" to "13,5",
        )
        val scan = mapOf(
            "price" to "",
            "vintage" to "NM",
            "domain" to "Latour",
            "alcohol" to "",
        )
        val merged = mergeScanFieldsIntoForm(
            previous = previous,
            scan = scan,
            userTouched = setOf("price", "vintage", "alcohol"),
        )
        assertEquals("24", merged["price"])
        assertEquals("2015", merged["vintage"])
        assertEquals("13,5", merged["alcohol"])
        assertEquals("Latour", merged["domain"])
    }

    @Test
    fun blankScanDoesNotClearBarcodeOrCatalogueFill() {
        // Values filled by barcode / catalogue without userTouched must survive a blank scan.
        val previous = mapOf(
            "price" to "18",
            "vintage" to "2012",
            "domain" to "From Barcode",
        )
        val scan = mapOf(
            "price" to "",
            "vintage" to "NM",
            "domain" to "",
        )
        val merged = mergeScanFieldsIntoForm(
            previous = previous,
            scan = scan,
            userTouched = emptySet(),
        )
        assertEquals("18", merged["price"])
        assertEquals("2012", merged["vintage"])
        assertEquals("From Barcode", merged["domain"])
    }

    @Test
    fun mergeScanFillsEmptyUntouchedFields() {
        val previous = mapOf("domain" to "", "appellation" to "Pauillac")
        val scan = mapOf("domain" to "Latour", "appellation" to "Wrong")
        val merged = mergeScanFieldsIntoForm(
            previous = previous,
            scan = scan,
            userTouched = emptySet(),
        )
        assertEquals("Latour", merged["domain"])
        // Untouched non-blank fields still take the latest non-blank scan value.
        assertEquals("Wrong", merged["appellation"])
    }

    @Test
    fun mergeScanBlankDoesNotWipePrevious() {
        val previous = mapOf("domain" to "Kept", "cuvee" to "Vieilles Vignes")
        val scan = mapOf("domain" to "", "cuvee" to "")
        val merged = mergeScanFieldsIntoForm(previous, scan, userTouched = emptySet())
        assertEquals("Kept", merged["domain"])
        assertEquals("Vieilles Vignes", merged["cuvee"])
        assertNull(merged["appellation"])
    }

    @Test
    fun mergePhotosNullSeedDoesNotRemoveExisting() {
        val previous = mapOf(
            BottlePhotoKind.LABEL to "file:///label.jpg",
            BottlePhotoKind.BOTTLE to "file:///bottle.jpg",
        )
        val seed = mapOf(
            BottlePhotoKind.LABEL to null as String?,
            BottlePhotoKind.BOTTLE to null,
            BottlePhotoKind.BACK to null,
        )
        val merged = mergeManualPhotos(previous, seed, seedImageUrl = null)
        assertEquals("file:///label.jpg", merged[BottlePhotoKind.LABEL])
        assertEquals("file:///bottle.jpg", merged[BottlePhotoKind.BOTTLE])
        assertNull(merged[BottlePhotoKind.BACK])
    }

    @Test
    fun mergePhotosKeepsPreviousWhenImageUrlBlank() {
        val previous = mapOf(BottlePhotoKind.LABEL to "file:///kept.jpg")
        val merged = mergeManualPhotos(previous, emptyMap(), seedImageUrl = "")
        assertEquals("file:///kept.jpg", merged[BottlePhotoKind.LABEL])
    }

    @Test
    fun mergeGrapesEmptyScanKeepsPrevious() {
        val previous = listOf("Merlot", "Cabernet")
        assertEquals(previous, mergeScanGrapes(previous, emptyList(), touched = false))
        assertEquals(previous, mergeScanGrapes(previous, listOf("Syrah"), touched = true))
        assertEquals(listOf("Syrah"), mergeScanGrapes(previous, listOf("Syrah"), touched = false))
    }

    @Test
    fun mergeOptionalEnumNullKeepsPrevious() {
        assertEquals(WineColor.WHITE, mergeScanOptional(WineColor.WHITE, null, touched = false))
        assertEquals(WineColor.WHITE, mergeScanOptional(WineColor.WHITE, WineColor.RED, touched = true))
        assertEquals(WineColor.RED, mergeScanOptional(WineColor.WHITE, WineColor.RED, touched = false))
    }

    @Test
    fun overlayShieldsFormWhileLiveScanOrGroupOpen() {
        assertFalse(addOverlayShieldsForm(liveScanOpen = false, groupOpen = false))
        assertTrue(addOverlayShieldsForm(liveScanOpen = true, groupOpen = false))
        assertTrue(addOverlayShieldsForm(liveScanOpen = false, groupOpen = true))
        assertTrue(addOverlayShieldsForm(liveScanOpen = true, groupOpen = true))
    }

    @Test
    fun systemBackDismissesGroupOnlyWhenGroupOpen() {
        assertFalse(addOverlayBackDismissesGroupOnly(groupOpen = false))
        assertTrue(addOverlayBackDismissesGroupOnly(groupOpen = true))
    }
}
