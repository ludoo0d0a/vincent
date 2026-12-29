package fr.geoking.vincent.ai

import fr.geoking.vincent.model.AddSource
import fr.geoking.vincent.model.Bottle
import fr.geoking.vincent.model.SugarLevel
import fr.geoking.vincent.model.WineCategory
import fr.geoking.vincent.model.WineColor

/**
 * One editable bottle frame on a group photo (correction screen).
 * [cropJpeg] is the per-bottle crop (set after OCR); [fields] from [WineLabelParser].
 */
data class GroupBottleDraft(
    val id: String,
    val frame: OcrBox,
    val lineIndices: List<Int> = emptyList(),
    val ocr: OcrResult = OcrResult(""),
    val fields: WineLabelFields = WineLabelFields(),
    val cropJpeg: ByteArray? = null,
    val photoUri: String? = null,
    val quantity: Int = 1,
    val included: Boolean = true,
    val groupConfidence: Float = 0.5f,
    /** Soft-duplicate of another draft id -- user may accept a single entry with qty. */
    val duplicateOfId: String? = null,
) {
    val reviewFields: Set<String> get() = fields.fieldsNeedingReview()
    val needsCheck: Boolean get() = reviewFields.isNotEmpty() || !fields.hasAnySignal

    fun displayTitle(): String {
        val d = fields.domain.value.ifBlank { fields.appellation.value }
        val v = fields.vintage.value.takeIf { it.isNotBlank() && it != "NM" }.orEmpty()
        return listOf(d, v).filter { it.isNotBlank() }.joinToString(" ").ifBlank { "--" }
    }

    fun toBottle(id: String = this.id, source: AddSource = AddSource.PHOTO): Bottle {
        val region = fields.regionText()
        val appellation = fields.appellationText().ifBlank { region }
        return Bottle(
            id = id,
            domain = fields.domainText(),
            appellation = appellation,
            cuvee = fields.cuvee.value,
            color = colorOf(fields.colorText()),
            category = categoryOf("$region $appellation ${fields.categoryHint}"),
            vintage = fields.vintageText(),
            price = 0,
            quantity = quantity.coerceAtLeast(1),
            rating = 0.0,
            cellarSpot = "--",
            provenance = region.ifBlank { appellation },
            merchant = "--",
            purchaseDate = "",
            occasion = "--",
            alcoholLevel = fields.alcohol,
            sugarLevel = sugarOf(fields.sugarHint),
            grapes = fields.grapes,
            source = source,
            photoLabel = photoUri,
        )
    }
}

internal fun colorOf(raw: String): WineColor {
    val t = WineLabelNormalizer.fold(raw)
    return when {
        t.contains("petillant") || t.contains("sparkling") || t.contains("mousseux") ||
            t.contains("champagne") || t.contains("cremant") || t.contains("cava") -> WineColor.SPARKLING
        t.contains("ros") || t.contains("blush") -> WineColor.ROSE
        t.contains("blanc") || t.contains("white") || t.contains("bianco") -> WineColor.WHITE
        else -> WineColor.RED
    }
}

internal fun categoryOf(blob: String): WineCategory {
    val t = WineLabelNormalizer.fold(blob)
    return when {
        t.contains("bordeaux") || t.contains("medoc") || t.contains("pauillac") ||
            t.contains("saint emilion") || t.contains("pomerol") || t.contains("margaux") -> WineCategory.BORDEAUX
        t.contains("bourgogne") || t.contains("burgundy") || t.contains("chablis") ||
            t.contains("gevrey") || t.contains("beaune") || t.contains("meursault") -> WineCategory.BOURGOGNE
        t.contains("rhone") || t.contains("cote rotie") || t.contains("hermitage") ||
            t.contains("chateauneuf") || t.contains("gigondas") -> WineCategory.RHONE
        t.contains("provence") || t.contains("bandol") || t.contains("cotes de provence") -> WineCategory.PROVENCE
        t.contains("loire") || t.contains("sancerre") || t.contains("vouvray") ||
            t.contains("muscadet") -> WineCategory.LOIRE
        t.contains("champagne") -> WineCategory.CHAMPAGNE
        else -> WineCategory.OTHER
    }
}

internal fun sugarOf(hint: String): SugarLevel {
    val t = WineLabelNormalizer.fold(hint)
    return when {
        t.contains("moelleux") || t.contains("sweet") -> SugarLevel.MOELLEUX
        t.contains("demi") || t.contains("off dry") -> SugarLevel.DEMI_SEC
        else -> SugarLevel.SEC
    }
}

/**
 * Suggested merge of likely-identical bottles in the same photo.
 * Never applied automatically -- the user must accept.
 */
data class DuplicateSuggestion(
    val primaryId: String,
    val duplicateIds: List<String>,
    val suggestedQuantity: Int,
    val label: String,
)

/**
 * Free-tier planning before a batch save.
 * [maxFitting] is how many bottle units still fit under the cap (0 when Pro / unrestricted).
 */
data class BatchSavePlan(
    val totalUnits: Int,
    val fittingUnits: Int,
    val exceedsCap: Boolean,
    val isPro: Boolean,
) {
    val slotsRemaining: Int get() = fittingUnits.coerceAtLeast(0)
}

/**
 * Outcome of confirming a batch -- all-or-nothing from the caller's perspective
 * once the user has chosen which drafts to include.
 * [draftIds] aligns 1:1 with [bottles] for attaching crop JPEGs before persist.
 */
data class BatchSaveResult(
    val savedCount: Int,
    val bottles: List<Bottle>,
    val draftIds: List<String> = emptyList(),
)
