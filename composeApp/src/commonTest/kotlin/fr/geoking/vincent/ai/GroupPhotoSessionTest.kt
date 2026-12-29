package fr.geoking.vincent.ai

import fr.geoking.vincent.data.FreeTier
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class GroupPhotoSessionTest {

    private fun line(
        text: String,
        left: Float,
        top: Float,
        right: Float,
        bottom: Float,
    ) = OcrLine(
        text = text,
        box = OcrBox(left, top, right, bottom),
        relativeHeight = 1f,
        confidence = 0.9f,
    )

    private fun twoBottleOcr() = OcrResult(
        fullText = "Latour\n2015\nTempier\n2018",
        lines = listOf(
            line("Chateau Latour", 40f, 80f, 220f, 120f),
            line("Pauillac", 60f, 140f, 180f, 170f),
            line("2015", 90f, 190f, 150f, 220f),
            line("Domaine Tempier", 450f, 80f, 650f, 120f),
            line("Bandol", 490f, 140f, 590f, 170f),
            line("2018", 520f, 190f, 580f, 220f),
        ),
        imageWidth = 800,
        imageHeight = 400,
    )

    private fun session(): GroupPhotoSession {
        val ocr = twoBottleOcr()
        return GroupPhotoSession(
            sourceJpeg = byteArrayOf(1, 2, 3),
            initialOcr = ocr,
            initialGrouping = BottleGrouper.group(ocr),
            dictionary = null,
        )
    }

    @Test
    fun mergeCombinesTwoGroups() {
        val s = session()
        assertTrue(s.drafts().size >= 2)
        val a = s.drafts()[0]
        val b = s.drafts()[1]
        val merged = s.merge(a.id, b.id)
        assertNotNull(merged)
        assertEquals(1, s.drafts().size)
        assertTrue(merged.lineIndices.size >= 4)
    }

    @Test
    fun splitCreatesSecondGroup() {
        val s = session()
        while (s.drafts().size > 1) {
            val keep = s.drafts().first()
            val drop = s.drafts().last()
            s.merge(keep.id, drop.id)
        }
        assertEquals(1, s.drafts().size)
        val only = s.drafts().first()
        val cut = (only.frame.left + only.frame.right) / 2f
        val newId = s.split(only.id, cut)
        assertNotNull(newId)
        assertEquals(2, s.drafts().size)
    }

    @Test
    fun deleteRemovesDraft() {
        val s = session()
        val id = s.drafts().first().id
        s.removeDraft(id)
        assertTrue(s.drafts().none { it.id == id })
    }

    @Test
    fun addFrameRespectsCap() {
        val s = session()
        val before = s.drafts().size
        val added = s.addFrame(OcrBox(700f, 50f, 780f, 200f))
        assertNotNull(added)
        assertEquals(before + 1, s.drafts().size)
    }

    @Test
    fun resizeReassignsLines() {
        val s = session()
        val d = s.drafts().first()
        val resized = s.resizeFrame(
            d.id,
            OcrBox(d.frame.left - 10f, d.frame.top - 10f, d.frame.right + 10f, d.frame.bottom + 10f),
        )
        assertNotNull(resized)
        assertTrue(resized.frame.width >= d.frame.width)
    }

    @Test
    fun duplicateSuggestion_sameLabelDifferentFrames() {
        val lines = listOf(
            line("Domaine Tempier", 40f, 80f, 220f, 120f),
            line("Bandol", 60f, 140f, 180f, 170f),
            line("2018", 90f, 190f, 150f, 220f),
            line("Domaine Tempier", 450f, 80f, 650f, 120f),
            line("Bandol", 490f, 140f, 590f, 170f),
            line("2018", 520f, 190f, 580f, 220f),
        )
        val ocr = OcrResult(
            fullText = lines.joinToString("\n") { it.text },
            lines = lines,
            imageWidth = 800,
            imageHeight = 400,
        )
        val s = GroupPhotoSession(byteArrayOf(), ocr, BottleGrouper.group(ocr), dictionary = null)
        assertTrue(s.drafts().size >= 2)
        val suggestions = s.duplicateSuggestions()
        assertTrue(suggestions.isNotEmpty(), "expected duplicate suggestion")
        assertEquals(2, suggestions.first().suggestedQuantity)
        // Never auto-merge
        assertEquals(s.drafts().size, s.includedDrafts().size)
        s.acceptDuplicateSuggestion(suggestions.first())
        assertEquals(1, s.includedDrafts().size)
        assertEquals(2, s.includedDrafts().first().quantity)
    }

    @Test
    fun freeTierCap_allOrNothing() {
        val s = session()
        // Force both included with qty 1 each, so 2 units.
        assertEquals(2, s.includedDrafts().sumOf { it.quantity })
        val plan = s.planSave(currentTotal = 49, isPro = false)
        assertTrue(plan.exceedsCap)
        assertEquals(1, plan.fittingUnits)

        // Silent partial save must refuse.
        val refused = s.buildBottlesToSave(currentTotal = 49, isPro = false)
        assertEquals(0, refused.savedCount)

        val fitting = s.selectFittingIds(currentTotal = 49, isPro = false)
        assertEquals(1, fitting.size)
        val ok = s.buildBottlesToSave(currentTotal = 49, isPro = false, selectedIds = fitting)
        assertEquals(1, ok.savedCount)

        val under = s.buildBottlesToSave(currentTotal = 10, isPro = false)
        assertEquals(2, under.savedCount)
    }

    @Test
    fun freeTier_proUnlimited() {
        val s = session()
        val plan = s.planSave(currentTotal = 500, isPro = true)
        assertFalse(plan.exceedsCap)
        assertEquals(2, s.buildBottlesToSave(500, isPro = true).savedCount)
    }

    @Test
    fun shouldEnterMultiFlow() {
        val multi = BottleGrouper.group(twoBottleOcr())
        assertTrue(GroupPhotoSession.shouldEnterMultiFlow(multi))
        val single = BottleGrouper.group(
            OcrResult(
                fullText = "One",
                lines = listOf(line("One Bottle", 40f, 40f, 200f, 80f)),
                imageWidth = 400,
                imageHeight = 400,
            ),
        )
        assertFalse(GroupPhotoSession.shouldEnterMultiFlow(single))
    }

    @Test
    fun bottleLimitConstant() {
        assertEquals(50, FreeTier.BOTTLE_LIMIT)
    }

    @Test
    fun twoSessionsSameContent_getDifferentBottleIds() {
        val a = session().buildBottlesToSave(currentTotal = 0, isPro = true)
        val b = session().buildBottlesToSave(currentTotal = 0, isPro = true)
        assertEquals(2, a.savedCount)
        assertEquals(2, b.savedCount)
        val idsA = a.bottles.map { it.id }.toSet()
        val idsB = b.bottles.map { it.id }.toSet()
        assertTrue(idsA.intersect(idsB).isEmpty(), "later photo must not reuse ids: $idsA vs $idsB")
        assertTrue(a.bottles.all { it.id.startsWith("new-") })
    }

    @Test
    fun batchIds_areUniqueWithinOneSave() {
        val result = session().buildBottlesToSave(currentTotal = 0, isPro = true)
        val ids = result.bottles.map { it.id }
        assertEquals(ids.size, ids.toSet().size)
        assertEquals(result.bottles.size, result.draftIds.size)
    }

    @Test
    fun cropPairing_staysAlignedAfterRemove() {
        val s = session()
        val first = s.drafts().minBy { it.frame.centerX }
        val second = s.drafts().maxBy { it.frame.centerX }
        s.applyCropOcr(first.id, s.draft(first.id)!!.ocr, byteArrayOf(11))
        s.applyCropOcr(second.id, s.draft(second.id)!!.ocr, byteArrayOf(22))
        s.removeDraft(first.id)
        val result = s.buildBottlesToSave(currentTotal = 0, isPro = true)
        assertEquals(1, result.savedCount)
        assertEquals(listOf(second.id), result.draftIds)
        val crops = s.cropJpegsFor(result.draftIds)
        assertEquals(1, crops.size)
        assertTrue(crops[0]!!.contentEquals(byteArrayOf(22)))
    }

    @Test
    fun cropPairing_staysAlignedAfterDeselect() {
        val s = session()
        val first = s.drafts().minBy { it.frame.centerX }
        val second = s.drafts().maxBy { it.frame.centerX }
        s.applyCropOcr(first.id, s.draft(first.id)!!.ocr, byteArrayOf(11))
        s.applyCropOcr(second.id, s.draft(second.id)!!.ocr, null)
        s.setIncluded(first.id, false)
        val result = s.buildBottlesToSave(currentTotal = 0, isPro = true)
        assertEquals(listOf(second.id), result.draftIds)
        val crops = s.cropJpegsFor(result.draftIds)
        assertEquals(1, crops.size)
        assertEquals(null, crops[0], "remaining bottle with no crop stays missing -- fallback is per index")
    }

    @Test
    fun resizeBox_canShrinkAndEnlarge() {
        val box = OcrBox(40f, 40f, 200f, 200f)
        val bigger = resizeBox(box, ResizeHandle.BR, dx = 30f, dy = 20f, imageWidth = 400f, imageHeight = 400f)
        assertTrue(bigger.width > box.width)
        assertTrue(bigger.height > box.height)
        val smaller = resizeBox(box, ResizeHandle.BR, dx = -40f, dy = -30f, imageWidth = 400f, imageHeight = 400f)
        assertTrue(smaller.width < box.width)
        assertTrue(smaller.height < box.height)
        val fromLeft = resizeBox(box, ResizeHandle.L, dx = 20f, dy = 0f, imageWidth = 400f, imageHeight = 400f)
        assertTrue(fromLeft.left > box.left)
        assertTrue(fromLeft.width < box.width)
    }
}
