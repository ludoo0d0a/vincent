package fr.geoking.vincent.ai

import fr.geoking.vincent.data.FreeTier
import fr.geoking.vincent.model.AddSource
import fr.geoking.vincent.model.Bottle
import kotlin.math.min

/**
 * Mutable session for group-photo correction + batch review.
 * Pure logic (no Android) -- OCR refresh is injected via [GroupPhotoOcr].
 */
class GroupPhotoSession(
    val sourceJpeg: ByteArray,
    initialOcr: OcrResult,
    initialGrouping: GroupingResult = BottleGrouper.group(initialOcr),
    private val dictionary: WineLabelDictionary? = WineLabelDictionary.peek(),
) {
    var ocr: OcrResult = initialOcr
        private set

    var decision: GroupingDecision = initialGrouping.decision
        private set

    var overallConfidence: Float = initialGrouping.overallConfidence
        private set

    var capped: Boolean = initialGrouping.capped
        private set

    private val drafts = mutableListOf<GroupBottleDraft>()
    private var nextId = 0

    init {
        replaceFromGrouping(initialGrouping)
    }

    fun drafts(): List<GroupBottleDraft> = drafts.toList()

    fun includedDrafts(): List<GroupBottleDraft> = drafts.filter { it.included }

    fun draft(id: String): GroupBottleDraft? = drafts.firstOrNull { it.id == id }

    fun updateDraft(id: String, transform: (GroupBottleDraft) -> GroupBottleDraft) {
        val i = drafts.indexOfFirst { it.id == id }
        if (i >= 0) drafts[i] = transform(drafts[i])
    }

    fun setQuantity(id: String, quantity: Int) {
        updateDraft(id) { it.copy(quantity = quantity.coerceAtLeast(1)) }
    }

    fun setIncluded(id: String, included: Boolean) {
        updateDraft(id) { it.copy(included = included) }
    }

    fun removeDraft(id: String) {
        drafts.removeAll { it.id == id }
        // Clear duplicate links pointing at removed id.
        for (i in drafts.indices) {
            if (drafts[i].duplicateOfId == id) {
                drafts[i] = drafts[i].copy(duplicateOfId = null)
            }
        }
    }

    /** Merge two groups into one frame (union bounds + combined lines). */
    fun merge(idA: String, idB: String): GroupBottleDraft? {
        val a = draft(idA) ?: return null
        val b = draft(idB) ?: return null
        if (idA == idB) return a
        val bounds = BottleGrouper.unionBounds(listOf(a.frame, b.frame)) ?: return null
        val indices = (a.lineIndices + b.lineIndices).distinct().sorted()
        val conf = min(a.groupConfidence, b.groupConfidence) * 0.95f
        removeDraft(idB)
        val merged = a.copy(
            frame = bounds,
            lineIndices = indices,
            ocr = subsetOcr(indices),
            fields = WineLabelParser.parseLines(ocr.lines, indices.toIntArray(), dictionary),
            cropJpeg = null,
            groupConfidence = conf,
            duplicateOfId = null,
        )
        updateDraft(idA) { merged }
        return draft(idA)
    }

    /**
     * Split a group at a vertical cut [cutX] (image coordinates).
     * Left lines stay; right lines become a new group. Returns the new draft id.
     */
    fun split(id: String, cutX: Float): String? {
        val d = draft(id) ?: return null
        val left = mutableListOf<Int>()
        val right = mutableListOf<Int>()
        for (i in d.lineIndices) {
            val box = ocr.lines.getOrNull(i)?.box ?: continue
            if (box.centerX < cutX) left += i else right += i
        }
        if (left.isEmpty() || right.isEmpty()) {
            // Geometric split of the frame when lines are missing.
            val mid = cutX.coerceIn(d.frame.left + 1f, d.frame.right - 1f)
            val leftBox = OcrBox(d.frame.left, d.frame.top, mid, d.frame.bottom)
            val rightBox = OcrBox(mid, d.frame.top, d.frame.right, d.frame.bottom)
            updateDraft(id) {
                it.copy(
                    frame = leftBox,
                    lineIndices = BottleGrouper.linesInside(ocr.lines, leftBox),
                    cropJpeg = null,
                    ocr = OcrResult(""),
                    fields = WineLabelFields(),
                )
            }
            return addFrame(rightBox)?.id
        }
        val leftBounds = BottleGrouper.unionBounds(
            left.mapNotNull { ocr.lines[it].box },
        ) ?: d.frame
        val rightBounds = BottleGrouper.unionBounds(
            right.mapNotNull { ocr.lines[it].box },
        ) ?: d.frame
        updateDraft(id) {
            it.copy(
                frame = leftBounds,
                lineIndices = left,
                ocr = subsetOcr(left),
                fields = WineLabelParser.parseLines(ocr.lines, left.toIntArray(), dictionary),
                cropJpeg = null,
                groupConfidence = it.groupConfidence * 0.9f,
            )
        }
        val newId = nextDraftId()
        drafts += GroupBottleDraft(
            id = newId,
            frame = rightBounds,
            lineIndices = right,
            ocr = subsetOcr(right),
            fields = WineLabelParser.parseLines(ocr.lines, right.toIntArray(), dictionary),
            groupConfidence = d.groupConfidence * 0.9f,
        )
        return newId
    }

    fun addFrame(frame: OcrBox): GroupBottleDraft? {
        if (frame.width < 8f || frame.height < 8f) return null
        if (drafts.size >= BottleGrouper.MAX_GROUPS) {
            capped = true
            return null
        }
        val indices = BottleGrouper.linesInside(ocr.lines, frame)
        val id = nextDraftId()
        val draft = GroupBottleDraft(
            id = id,
            frame = frame,
            lineIndices = indices,
            ocr = subsetOcr(indices),
            fields = WineLabelParser.parseLines(ocr.lines, indices.toIntArray(), dictionary),
            groupConfidence = 0.5f,
        )
        drafts += draft
        return draft
    }

    fun resizeFrame(id: String, newFrame: OcrBox): GroupBottleDraft? {
        if (newFrame.width < 8f || newFrame.height < 8f) return null
        val indices = BottleGrouper.linesInside(ocr.lines, newFrame)
        updateDraft(id) {
            it.copy(
                frame = newFrame,
                lineIndices = indices,
                ocr = subsetOcr(indices),
                fields = WineLabelParser.parseLines(ocr.lines, indices.toIntArray(), dictionary),
                cropJpeg = null,
            )
        }
        return draft(id)
    }

    /**
     * Apply a refreshed OCR for one draft (after crop second pass).
     * Keeps the better of previous vs new via [OcrResultChooser].
     */
    fun applyCropOcr(id: String, cropOcr: OcrResult, cropJpeg: ByteArray?) {
        val d = draft(id) ?: return
        val chosen = OcrResultChooser.preferBetter(d.ocr, cropOcr, dictionary)
        val fields = WineLabelParser.parseLines(chosen.lines, dictionary = dictionary)
        updateDraft(id) {
            it.copy(
                ocr = chosen,
                fields = fields,
                cropJpeg = cropJpeg ?: it.cropJpeg,
            )
        }
    }

    fun setPhotoUri(id: String, uri: String?) {
        updateDraft(id) { it.copy(photoUri = uri) }
    }

    /** Detect likely identical bottles; never merges automatically. */
    fun duplicateSuggestions(): List<DuplicateSuggestion> {
        val byKey = linkedMapOf<String, MutableList<GroupBottleDraft>>()
        for (d in drafts) {
            if (!d.included) continue
            val key = duplicateKey(d.fields) ?: continue
            byKey.getOrPut(key) { mutableListOf() }.add(d)
        }
        return byKey.values.mapNotNull { list ->
            if (list.size < 2) return@mapNotNull null
            val primary = list.first()
            DuplicateSuggestion(
                primaryId = primary.id,
                duplicateIds = list.drop(1).map { it.id },
                suggestedQuantity = list.sumOf { it.quantity },
                label = primary.displayTitle(),
            )
        }
    }

    /**
     * Accept a duplicate suggestion: keep primary with summed quantity, exclude others.
     */
    fun acceptDuplicateSuggestion(suggestion: DuplicateSuggestion) {
        val primary = draft(suggestion.primaryId) ?: return
        updateDraft(primary.id) {
            it.copy(quantity = suggestion.suggestedQuantity, duplicateOfId = null)
        }
        for (dupId in suggestion.duplicateIds) {
            updateDraft(dupId) {
                it.copy(included = false, duplicateOfId = primary.id)
            }
        }
    }

    fun planSave(
        currentTotal: Int,
        isPro: Boolean,
    ): BatchSavePlan {
        val units = includedDrafts().sumOf { it.quantity }
        val exceeds = FreeTier.wouldExceedCap(currentTotal, units, isPro)
        val fitting = when {
            isPro -> units
            else -> (FreeTier.BOTTLE_LIMIT - currentTotal).coerceAtLeast(0).coerceAtMost(units)
        }
        return BatchSavePlan(
            totalUnits = units,
            fittingUnits = fitting,
            exceedsCap = exceeds,
            isPro = isPro,
        )
    }

    /**
     * Build bottles for the included drafts the user confirmed.
     * Caller must have already constrained selection to fit the free-tier plan.
     * Does not persist -- [Cellar] write happens outside.
     */
    fun buildBottlesToSave(
        currentTotal: Int,
        isPro: Boolean,
        selectedIds: Set<String>? = null,
    ): BatchSaveResult {
        val candidates = includedDrafts()
            .filter { selectedIds == null || it.id in selectedIds }
            .sortedBy { it.frame.centerX }
        val plan = run {
            val units = candidates.sumOf { it.quantity }
            FreeTier.wouldExceedCap(currentTotal, units, isPro)
        }
        // All-or-nothing: refuse a partial silent save.
        if (plan) {
            return BatchSaveResult(savedCount = 0, bottles = emptyList(), draftIds = emptyList())
        }
        val bottles = candidates.map { d ->
            d.toBottle(id = AddBottleIds.next(), source = AddSource.PHOTO)
        }
        return BatchSaveResult(
            savedCount = bottles.size,
            bottles = bottles,
            draftIds = candidates.map { it.id },
        )
    }

    /** Crop JPEG for each draft id, in the same order -- null when that bottle has no crop. */
    fun cropJpegsFor(draftIds: List<String>): List<ByteArray?> =
        draftIds.map { id -> draft(id)?.cropJpeg }

    /**
     * Choose a prefix of drafts (by display order) that fits under the free-tier remaining slots.
     */
    fun selectFittingIds(currentTotal: Int, isPro: Boolean): Set<String> {
        if (isPro) return includedDrafts().map { it.id }.toSet()
        var remaining = (FreeTier.BOTTLE_LIMIT - currentTotal).coerceAtLeast(0)
        val ids = linkedSetOf<String>()
        for (d in includedDrafts().sortedBy { it.frame.centerX }) {
            if (d.quantity <= remaining) {
                ids += d.id
                remaining -= d.quantity
            }
        }
        return ids
    }

    private fun replaceFromGrouping(grouping: GroupingResult) {
        drafts.clear()
        decision = grouping.decision
        overallConfidence = grouping.overallConfidence
        capped = grouping.capped
        for (g in grouping.groups) {
            val id = nextDraftId()
            drafts += GroupBottleDraft(
                id = id,
                frame = g.bounds,
                lineIndices = g.lineIndices,
                ocr = subsetOcr(g.lineIndices),
                fields = WineLabelParser.parseLines(
                    ocr.lines,
                    g.lineIndices.toIntArray(),
                    dictionary,
                ),
                groupConfidence = g.confidence,
            )
        }
    }

    private fun subsetOcr(indices: List<Int>): OcrResult {
        val lines = indices.mapNotNull { ocr.lines.getOrNull(it) }
        return OcrResult(
            fullText = lines.joinToString("\n") { it.text },
            lines = lines,
            imageWidth = ocr.imageWidth,
            imageHeight = ocr.imageHeight,
        )
    }

    private fun nextDraftId(): String {
        val id = "d${nextId++}"
        return id
    }

    companion object {
        fun duplicateKey(fields: WineLabelFields): String? {
            val domain = WineLabelNormalizer.fold(fields.domain.value)
            val app = WineLabelNormalizer.fold(fields.appellation.value)
            val vintage = fields.vintage.value.trim()
            if (domain.isBlank() && app.isBlank()) return null
            if (vintage.isBlank() || vintage == "NM") {
                // Still suggest when domain+appellation match strongly.
                if (domain.isBlank() || app.isBlank()) return null
            }
            return listOf(domain, app, vintage.ifBlank { "nm" }).joinToString("|")
        }

        /**
         * Whether the initial grouping should enter the multi-bottle UX.
         * [SUGGEST_MULTI] and [MULTI] both qualify; [SINGLE] does not.
         */
        fun shouldEnterMultiFlow(result: GroupingResult): Boolean =
            result.groupCount >= 2 &&
                (result.decision == GroupingDecision.MULTI ||
                    result.decision == GroupingDecision.SUGGEST_MULTI)
    }
}

/**
 * Platform crop + optional enhanced OCR for one bottle frame.
 * Implementations must apply EXIF once, decode regions where possible, and recycle bitmaps.
 */
interface GroupPhotoOcr {
    /**
     * Crop [frame] from [jpeg] with a safe margin, OCR the crop, and if weak run a
     * contrast second pass. Returns the better [OcrResult] and the crop JPEG bytes.
     */
    suspend fun recognizeCrop(
        jpeg: ByteArray,
        frame: OcrBox,
        imageWidth: Int,
        imageHeight: Int,
        marginFraction: Float = 0.1f,
    ): Pair<OcrResult, ByteArray?>
}

expect fun groupPhotoOcr(): GroupPhotoOcr
