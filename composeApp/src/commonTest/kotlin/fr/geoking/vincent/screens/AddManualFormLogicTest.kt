package fr.geoking.vincent.screens

import fr.geoking.vincent.FeatureFlags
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
            "domain" to "Château OCR",
            "appellation" to "Margaux",
            "vintage" to "2019",
            "cuvee" to "Réserve",
        )
        val merged = mergeScanFieldsIntoForm(
            previous = previous,
            scan = scan,
            userTouched = setOf("domain", "vintage"),
        )
        assertEquals("Domaine User", merged["domain"])
        assertEquals("2018", merged["vintage"])
        assertEquals("Margaux", merged["appellation"])
        assertEquals("Réserve", merged["cuvee"])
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
        // Untouched non-blank fields still take the latest scan value (OCR refresh).
        // Typed protection is [userTouched], not "first non-blank wins".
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
}
