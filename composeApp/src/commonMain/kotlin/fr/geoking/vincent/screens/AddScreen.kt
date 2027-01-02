package fr.geoking.vincent.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import fr.geoking.vincent.getCurrentYear
import fr.geoking.vincent.FeatureFlags
import fr.geoking.vincent.ai.AiUsage
import fr.geoking.vincent.ai.BottleGrouper
import fr.geoking.vincent.ai.GroupPhotoFlowScreen
import fr.geoking.vincent.ai.GroupPhotoSession
import fr.geoking.vincent.ai.GroupingDecision
import fr.geoking.vincent.ai.LabelLiveScanScreen
import fr.geoking.vincent.ai.PriceEstimate
import fr.geoking.vincent.ai.WineLabelFields
import fr.geoking.vincent.ai.WineLabelParser
import fr.geoking.vincent.ai.priceEstimator
import fr.geoking.vincent.ai.rememberBarcodeScanner
import fr.geoking.vincent.ai.rememberDictation
import fr.geoking.vincent.ai.rememberPhotoCapture
import fr.geoking.vincent.ai.wineRecognizer
import fr.geoking.vincent.ui.hasProAccess
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Warning
import fr.geoking.vincent.model.BottlePhotoKind
import fr.geoking.vincent.model.photo
import fr.geoking.vincent.model.thumbnailUri
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import org.jetbrains.compose.resources.stringResource
import vincent.composeapp.generated.resources.*
import fr.geoking.vincent.data.Cellar
import fr.geoking.vincent.data.Racks
import fr.geoking.vincent.data.WineDataSource
import fr.geoking.vincent.data.WineEnrichment
import fr.geoking.vincent.data.maturityText
import fr.geoking.vincent.data.provenanceText
import fr.geoking.vincent.data.sugarLevel
import fr.geoking.vincent.data.rememberLabelImageSaver
import fr.geoking.vincent.model.AddSource
import fr.geoking.vincent.model.Bottle
import fr.geoking.vincent.model.Rack
import fr.geoking.vincent.model.RackCell
import fr.geoking.vincent.model.RackPlacement
import fr.geoking.vincent.model.WineCategory
import fr.geoking.vincent.model.WineColor
import fr.geoking.vincent.model.cellIndexFromSpot
import fr.geoking.vincent.model.cellSpotLabel
import fr.geoking.vincent.model.rowLabel
import fr.geoking.vincent.model.wineCategoryFromText
import fr.geoking.vincent.theme.MonoNumber
import fr.geoking.vincent.theme.VincentColors
import fr.geoking.vincent.ui.BottlePhotosRow
import fr.geoking.vincent.ui.BottleThumb
import fr.geoking.vincent.ui.ColorTag
import fr.geoking.vincent.ui.PlacementCellHighlight
import fr.geoking.vincent.ui.PlacementRackGrid
import fr.geoking.vincent.ui.SpeechTextInput
import fr.geoking.vincent.ui.VCard
import fr.geoking.vincent.ui.rememberBottleCapGate
import fr.geoking.vincent.ui.AlcoholQuickPicker
import fr.geoking.vincent.ui.QuickChipPicker
import fr.geoking.vincent.ui.QuickRegionPicker
import fr.geoking.vincent.ui.VintageQuickPicker
import fr.geoking.vincent.ui.WineBottle

// Identify (barcode or label) + voice + manual.
private enum class AddMode(val label: org.jetbrains.compose.resources.StringResource) {
    IDENTIFY(Res.string.add_mode_identify),
    VOICE(Res.string.add_mode_voice),
    MANUAL(Res.string.add_mode_manual)
}

private enum class IdentifyMethod(val label: org.jetbrains.compose.resources.StringResource) {
    LABEL(Res.string.add_method_label),
    BARCODE(Res.string.add_method_barcode),
}

private sealed interface ScanMessage {
    data object OffSuccessPhoto : ScanMessage
    data object OffSuccess : ScanMessage
    data class NotFound(val code: String) : ScanMessage
}

@Composable
fun AddScreen(onClose: () -> Unit, initialPlacement: RackPlacement? = null, editingBottle: Bottle? = null) {
    val aiEnabled = FeatureFlags.AI_ENABLED
    val allowAdding = rememberBottleCapGate()
    // V1 (AI off): open on the manual form. With AI: identify unless opened from a rack cell / edit.
    var mode by remember {
        mutableStateOf(
            when {
                !aiEnabled || initialPlacement != null || editingBottle != null -> AddMode.MANUAL
                else -> AddMode.IDENTIFY
            },
        )
    }
    var identifyMethod by remember { mutableStateOf(IdentifyMethod.LABEL) }
    val recognizer = wineRecognizer()
    val estimator = priceEstimator()
    val scope = rememberCoroutineScope()
    var aiBottle by remember { mutableStateOf<Bottle?>(null) }
    var aiPrice by remember { mutableStateOf<PriceEstimate?>(null) }
    var priceEstimating by remember { mutableStateOf(false) }
    var catalogueSuggestions by remember { mutableStateOf<List<WineSuggestion>>(emptyList()) }
    var cellarPick by remember { mutableStateOf<WineSuggestion?>(null) }
    var busy by remember { mutableStateOf(false) }
    var manualBottle by remember { mutableStateOf<Bottle?>(null) }
    // Optional placement chosen in the manual wizard: (rackIndex, cellIndex).
    var manualPlacement by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var manualSeed by remember {
        mutableStateOf(
            editingBottle?.let { b ->
                var foundRack: Int? = null
                var foundCell: Int? = null
                if (b.cellarSpot.isNotBlank()) {
                    for ((ri, rack) in Racks.all.withIndex()) {
                        val ci = cellIndexFromSpot(b.cellarSpot, rack.cols)
                        if (ci != null && ci in rack.cells.indices && rack.cells[ci].occupied) {
                            foundRack = ri
                            foundCell = ci
                            break
                        }
                    }
                }
                ManualSeed(
                    domain = b.domain,
                    appellation = b.appellation,
                    cuvee = b.cuvee,
                    color = b.color,
                    category = b.category,
                    vintage = if (b.vintage == "NM") "" else b.vintage,
                    price = if (b.price > 0) b.price.toString() else "",
                    agingPotential = if (b.agingPotential > 0) b.agingPotential.toString() else "",
                    alcohol = if (b.alcoholLevel > 0.0) b.alcoholLevel.toString() else "",
                    sugar = b.sugarLevel,
                    grapes = b.grapes,
                    spot = b.cellarSpot,
                    placeRack = foundRack,
                    placeCell = foundCell,
                    photos = BottlePhotoKind.entries.associateWith { b.photo(it) }
                )
            } ?: initialPlacement?.let { p ->
                val rack = Racks.all.getOrNull(p.rackIndex)
                ManualSeed(
                    spot = rack?.let { p.spotLabel(it.cols) }.orEmpty(),
                    placeRack = p.rackIndex,
                    placeCell = p.cellIndex,
                )
            }
        )
    }
    var scanMsg by remember { mutableStateOf<ScanMessage?>(null) }
    var aiError by remember { mutableStateOf<String?>(null) }
    // Barcode → wine data providers (Open Food Facts…) → prefill the manual
    // form (vintage/price stay for the user to complete, since EANs rarely encode them).
    val labelSaver = rememberLabelImageSaver()
    var capturedLabelUri by remember { mutableStateOf<String?>(null) }
    fun currentPlacementSeed(): ManualPlacementSeed {
        val prev = manualSeed
        val live = manualPlacement
        val spotFromLive = live?.let { (ri, ci) ->
            Racks.all.getOrNull(ri)?.let { cellSpotLabel(ci, it.cols) }.orEmpty()
        }.orEmpty()
        return ManualPlacementSeed(
            spot = spotFromLive.ifBlank { prev?.spot.orEmpty() },
            placeRack = live?.first ?: prev?.placeRack,
            placeCell = live?.second ?: prev?.placeCell,
        )
    }
    val scanBarcode = rememberBarcodeScanner { code ->
        if (code != null) {
            busy = true
            scope.launch {
                val info = WineDataSource.byBarcode(code)
                busy = false
                val placement = preservePlacementAfterScan(previous = currentPlacementSeed())
                val normalizedEan = fr.geoking.vincent.ai.EanCodes.normalize(code).orEmpty()
                // Prefer an existing cellar bottle with this EAN for instant re-scan.
                val cellarHit = normalizedEan.takeIf { it.isNotBlank() }?.let { ean ->
                    Cellar.bottles.firstOrNull { fr.geoking.vincent.ai.EanCodes.normalize(it.ean) == ean }
                }
                manualSeed = when {
                    cellarHit != null -> {
                        scanMsg = ScanMessage.OffSuccess
                        ManualSeed(
                            domain = cellarHit.domain,
                            appellation = cellarHit.appellation,
                            cuvee = cellarHit.cuvee,
                            color = cellarHit.color,
                            category = cellarHit.category,
                            vintage = cellarHit.vintage.takeUnless { it == "NM" }.orEmpty(),
                            grapes = cellarHit.grapes,
                            spot = placement.spot,
                            placeRack = placement.placeRack,
                            placeCell = placement.placeCell,
                            photos = BottlePhotoKind.entries.associateWith { cellarHit.photo(it) },
                            ean = cellarHit.ean.ifBlank { normalizedEan },
                        )
                    }
                    info != null -> {
                        scanMsg = if (info.imageUrl != null) ScanMessage.OffSuccessPhoto else ScanMessage.OffSuccess
                        ManualSeed(
                            domain = info.brand.ifBlank { info.name },
                            appellation = if (info.brand.isNotBlank()) info.name else "",
                            spot = placement.spot,
                            placeRack = placement.placeRack,
                            placeCell = placement.placeCell,
                            imageUrl = info.imageUrl,
                            ean = normalizedEan,
                        )
                    }
                    else -> {
                        scanMsg = ScanMessage.NotFound(code)
                        ManualSeed(
                            spot = placement.spot,
                            placeRack = placement.placeRack,
                            placeCell = placement.placeCell,
                            ean = normalizedEan,
                        )
                    }
                }
                mode = AddMode.MANUAL
            }
        }
    }
    var captureKind by remember { mutableStateOf(BottlePhotoKind.LABEL) }
    var pendingFrontOcr by remember { mutableStateOf<String?>(null) }
    var pendingFrontFields by remember { mutableStateOf<WineLabelFields?>(null) }
    var labelFields by remember { mutableStateOf<WineLabelFields?>(null) }
    var showLiveScan by remember { mutableStateOf(false) }
    var groupSession by remember { mutableStateOf<GroupPhotoSession?>(null) }
    var pendingGroupPrompt by remember { mutableStateOf<GroupPhotoSession?>(null) }
    val isProUser = hasProAccess()
    fun productSuggestions(outcome: fr.geoking.vincent.ai.RecognizeOutcome): List<WineSuggestion> =
        outcome.suggestions.map { p ->
            WineSuggestion(
                domain = p.brand.ifBlank { p.name },
                appellation = (if (p.brand.isNotBlank()) p.name else p.region.orEmpty()).ifBlank { p.name },
                vintage = p.vintage.orEmpty(),
                source = p.source,
                externalId = p.externalId,
                externalSource = p.externalSource,
                grape = p.grape,
                region = p.region,
            )
        }

    fun seedFromBottle(
        b: Bottle,
        fields: WineLabelFields?,
        emptyOcr: Boolean,
        reviewFieldsOverride: Set<String>? = null,
    ) {
        val eff = aiPrice?.amountEur ?: b.price
        val placement = preservePlacementAfterScan(previous = currentPlacementSeed())
        val colorSignal = fields == null ||
            fields.colorHint.value.isNotBlank() ||
            fields.colorHint.deduced
        val categorySignal = fields == null ||
            fields.categoryHint.isNotBlank() ||
            fields.appellation.value.isNotBlank() ||
            fields.region.value.isNotBlank()
        val sugarSignal = fields == null || fields.sugarHint.isNotBlank()
        // Only pass non-null photo paths so ManualPane merge never clears existing shots.
        val seedPhotos = buildMap {
            BottlePhotoKind.entries.forEach { kind ->
                b.photo(kind)?.takeIf { it.isNotBlank() }?.let { put(kind, it) }
            }
            capturedLabelUri?.takeIf { it.isNotBlank() }?.let { put(BottlePhotoKind.LABEL, it) }
        }
        manualSeed = ManualSeed(
            domain = b.domain,
            appellation = b.appellation,
            cuvee = b.cuvee,
            color = b.color.takeIf { colorSignal },
            category = b.category.takeIf { categorySignal },
            vintage = if (b.vintage == "NM") "" else b.vintage,
            price = eff.takeIf { it > 0 }?.toString() ?: "",
            agingPotential = b.agingPotential.takeIf { it > 0 }?.toString() ?: "",
            alcohol = b.alcoholLevel.takeIf { it > 0.0 }?.toString() ?: "",
            sugar = b.sugarLevel.takeIf { sugarSignal },
            grapes = b.grapes,
            spot = placement.spot,
            placeRack = placement.placeRack,
            placeCell = placement.placeCell,
            imageUrl = capturedLabelUri,
            photos = seedPhotos,
            reviewFields = reviewFieldsOverride ?: fields?.fieldsNeedingReview().orEmpty(),
            domainAlternatives = fields?.domain?.alternatives.orEmpty(),
            cuveeAlternatives = fields?.cuvee?.alternatives.orEmpty(),
            colorDeduced = fields?.colorHint?.deduced == true,
            ocrEmptyMessage = emptyOcr,
            ean = b.ean,
        )
        mode = AddMode.MANUAL
    }

    fun matchCandidatesToSuggestions(
        candidates: List<fr.geoking.vincent.ai.CatalogMatchCandidate>,
    ): List<WineSuggestion> = candidates.map { c ->
        val e = c.entry
        WineSuggestion(
            domain = e.domain,
            appellation = e.appellation,
            vintage = e.vintage.takeUnless { it.equals("NM", true) }.orEmpty(),
            bottle = Cellar.bottles.firstOrNull { it.id == e.id },
            source = when (e.source) {
                "cellar" -> "Cave"
                else -> "Catalogue"
            },
            grape = e.grapes.firstOrNull(),
        )
    }
    // Label / back capture: OCR + local parse first; no automatic price estimate.
    val startCapture = rememberPhotoCapture { bytes ->
        busy = true
        aiError = null
        scope.launch {
            val bottleId = aiBottle?.id ?: fr.geoking.vincent.ai.AddBottleIds.next()
            val kind = captureKind
            val imagePath = labelSaver.save(bytes, bottleId, kind)
            if (kind == BottlePhotoKind.LABEL) capturedLabelUri = imagePath
            val outcome = if (kind == BottlePhotoKind.BACK) {
                val back = recognizer.fromImage(bytes)
                val frontFields = pendingFrontFields
                val frontText = pendingFrontOcr
                pendingFrontOcr = null
                pendingFrontFields = null
                when {
                    frontFields != null && back.labelFields != null -> {
                        val backFields = back.labelFields
                        val merged = WineLabelParser.mergeBackLabel(frontFields, backFields)
                        // Re-recognize from merged raw text for catalogue suggestions, but
                        // prefer merged local fields for the form (never overwrite front).
                        val fromMerged = recognizer.fromText(merged.rawText)
                        val mergedBottle = fromMerged.bottle
                        fromMerged.copy(
                            bottle = mergedBottle?.copy(
                                domain = merged.domain.value.ifBlank { mergedBottle.domain },
                                cuvee = merged.cuvee.value.ifBlank { mergedBottle.cuvee },
                                appellation = merged.appellation.value.ifBlank { mergedBottle.appellation },
                                vintage = merged.vintage.value.takeUnless { it == "NM" }
                                    ?: mergedBottle.vintage,
                                grapes = merged.grapes.ifEmpty { mergedBottle.grapes },
                                alcoholLevel = if (merged.alcohol > 0) merged.alcohol else mergedBottle.alcoholLevel,
                            ) ?: back.bottle,
                            labelFields = merged,
                            rawText = merged.rawText,
                        )
                    }
                    !frontText.isNullOrBlank() && !back.rawText.isNullOrBlank() ->
                        recognizer.fromText("$frontText\n${back.rawText}")
                    !frontText.isNullOrBlank() && back.bottle == null ->
                        recognizer.fromText(frontText)
                    else -> back
                }
            } else {
                recognizer.fromImage(bytes)
            }
            if (kind == BottlePhotoKind.LABEL) {
                pendingFrontOcr = outcome.rawText
                pendingFrontFields = outcome.labelFields
            }
            catalogueSuggestions = productSuggestions(outcome)
            labelFields = outcome.labelFields
            val emptyOcr = outcome.bottle == null && outcome.rawText.isNullOrBlank()
            aiBottle = outcome.bottle?.copy(
                id = bottleId,
                photoLabel = capturedLabelUri ?: outcome.bottle?.photoLabel,
                photoBack = if (kind == BottlePhotoKind.BACK) imagePath else (aiBottle?.photoBack ?: outcome.bottle?.photoBack),
                source = AddSource.SCAN,
            ) ?: if (emptyOcr || outcome.error != null) {
                // Open the form even when nothing was read (clear FR message + retry).
                Bottle(
                    id = bottleId,
                    domain = "",
                    appellation = "",
                    color = WineColor.RED,
                    category = WineCategory.OTHER,
                    vintage = "NM",
                    price = 0,
                    quantity = 1,
                    rating = 0.0,
                    cellarSpot = "—",
                    provenance = "",
                    merchant = "—",
                    purchaseDate = "",
                    occasion = "",
                    source = AddSource.SCAN,
                    photoLabel = capturedLabelUri,
                    photoBack = if (kind == BottlePhotoKind.BACK) imagePath else null,
                )
            } else null
            aiPrice = null
            aiError = outcome.error
            busy = false
            aiBottle?.let { b ->
                seedFromBottle(
                    b,
                    outcome.labelFields,
                    emptyOcr = emptyOcr || (outcome.error != null && outcome.labelFields?.hasAnySignal != true),
                )
            }
        }
    }
    val identify: () -> Unit = {
        captureKind = BottlePhotoKind.LABEL
        // Guided multi-frame live scan (PR 2); still photo / gallery remain as in-scan fallbacks.
        showLiveScan = true
    }

    fun applySingleLiveScanResult(result: fr.geoking.vincent.ai.LabelLiveScanResult) {
        busy = true
        aiError = null
        scope.launch {
            val bottleId = aiBottle?.id ?: fr.geoking.vincent.ai.AddBottleIds.next()
            val jpeg = result.bestJpeg
            if (jpeg != null) {
                capturedLabelUri = labelSaver.save(jpeg, bottleId, BottlePhotoKind.LABEL)
            }
            val fields = result.fields
            // V1 / AI off: stay on the offline parse already done in the live scan —
            // no WineRecognizer, LLM, proxy, or online catalogue.
            if (!aiEnabled) {
                pendingFrontOcr = result.ocr.fullText
                pendingFrontFields = fields
                catalogueSuggestions = matchCandidatesToSuggestions(result.matchCandidates)
                labelFields = fields
                val emptyOcr = !fields.hasAnySignal && result.ocr.fullText.isBlank() &&
                    result.matchCandidates.isEmpty()
                val ean = result.ean.orEmpty()
                aiBottle = Bottle(
                    id = bottleId,
                    domain = fields.domain.value,
                    appellation = fields.appellation.value,
                    cuvee = fields.cuvee.value,
                    color = fr.geoking.vincent.ai.colorOf(fields.colorText()),
                    category = fr.geoking.vincent.ai.categoryOf(
                        "${fields.regionText()} ${fields.appellationText()} ${fields.categoryHint}",
                    ),
                    vintage = fields.vintage.value.ifBlank { "NM" },
                    price = 0,
                    quantity = 1,
                    rating = 0.0,
                    cellarSpot = "—",
                    provenance = fields.region.value,
                    merchant = "—",
                    purchaseDate = "",
                    occasion = "",
                    grapes = fields.grapes,
                    alcoholLevel = fields.alcohol,
                    source = AddSource.SCAN,
                    photoLabel = capturedLabelUri,
                    ean = ean,
                )
                aiPrice = null
                aiError = null
                busy = false
                seedFromBottle(
                    aiBottle!!,
                    fields,
                    emptyOcr = emptyOcr,
                    reviewFieldsOverride = result.reviewFields.ifEmpty { null },
                )
                // Optional Open Food Facts by EAN — never blocks the form.
                if (ean.isNotBlank() &&
                    !result.matchedFromCatalog &&
                    FeatureFlags.LIVE_SCAN_OFF_LOOKUP
                ) {
                    scope.launch {
                        val info = runCatching { WineDataSource.byBarcode(ean) }.getOrNull() ?: return@launch
                        val extra = WineSuggestion(
                            domain = info.brand.ifBlank { info.name },
                            appellation = if (info.brand.isNotBlank()) info.name else info.region.orEmpty(),
                            vintage = info.vintage.orEmpty(),
                            source = info.source ?: "Open Food Facts",
                            grape = info.grape,
                            region = info.region,
                        )
                        catalogueSuggestions =
                            (listOf(extra) + catalogueSuggestions).distinctBy { it.domain to it.appellation to it.vintage }
                    }
                }
                return@launch
            }
            // Prefer offline merge+parse already computed; fromText only for catalogue suggestions.
            val fromText = if (result.ocr.fullText.isNotBlank()) {
                recognizer.fromText(result.ocr.fullText)
            } else {
                fr.geoking.vincent.ai.RecognizeOutcome(labelFields = fields, ocr = result.ocr, rawText = result.ocr.fullText)
            }
            val ean = result.ean.orEmpty()
            val outcome = fromText.copy(
                labelFields = fields,
                ocr = result.ocr,
                rawText = result.ocr.fullText,
                bottle = fromText.bottle?.copy(
                    domain = fields.domain.value.ifBlank { fromText.bottle?.domain.orEmpty() },
                    cuvee = fields.cuvee.value.ifBlank { fromText.bottle?.cuvee.orEmpty() },
                    appellation = fields.appellation.value.ifBlank { fromText.bottle?.appellation.orEmpty() },
                    vintage = fields.vintage.value.takeUnless { it == "NM" || it.isBlank() }
                        ?: fromText.bottle?.vintage
                        ?: "NM",
                    grapes = fields.grapes.ifEmpty { fromText.bottle?.grapes.orEmpty() },
                    alcoholLevel = if (fields.alcohol > 0) fields.alcohol else (fromText.bottle?.alcoholLevel ?: 0.0),
                    source = AddSource.SCAN,
                    photoLabel = capturedLabelUri,
                    ean = ean,
                ),
            )
            pendingFrontOcr = outcome.rawText
            pendingFrontFields = outcome.labelFields
            catalogueSuggestions = matchCandidatesToSuggestions(result.matchCandidates)
                .ifEmpty { productSuggestions(outcome) }
            labelFields = outcome.labelFields
            val emptyOcr = outcome.bottle == null && outcome.rawText.isNullOrBlank() && !fields.hasAnySignal
            aiBottle = outcome.bottle?.copy(
                id = bottleId,
                photoLabel = capturedLabelUri ?: outcome.bottle?.photoLabel,
                source = AddSource.SCAN,
                ean = ean.ifBlank { outcome.bottle?.ean.orEmpty() },
            ) ?: if (emptyOcr || fields.hasAnySignal || outcome.error != null) {
                Bottle(
                    id = bottleId,
                    domain = fields.domain.value,
                    appellation = fields.appellation.value,
                    cuvee = fields.cuvee.value,
                    color = WineColor.RED,
                    category = WineCategory.OTHER,
                    vintage = fields.vintage.value.ifBlank { "NM" },
                    price = 0,
                    quantity = 1,
                    rating = 0.0,
                    cellarSpot = "—",
                    provenance = fields.region.value,
                    merchant = "—",
                    purchaseDate = "",
                    occasion = "",
                    grapes = fields.grapes,
                    alcoholLevel = fields.alcohol,
                    source = AddSource.SCAN,
                    photoLabel = capturedLabelUri,
                    ean = ean,
                )
            } else null
            aiPrice = null
            aiError = outcome.error
            busy = false
            aiBottle?.let { b ->
                seedFromBottle(
                    b,
                    outcome.labelFields,
                    emptyOcr = emptyOcr || (outcome.error != null && outcome.labelFields?.hasAnySignal != true),
                    reviewFieldsOverride = result.reviewFields.ifEmpty { null },
                )
            }
        }
    }

    fun applyLiveScanResult(result: fr.geoking.vincent.ai.LabelLiveScanResult) {
        showLiveScan = false
        // Still photo / gallery may contain several bottles; live multi-frame stays single-bottle.
        val jpeg = result.bestJpeg
        if (result.usedFallback && jpeg != null && jpeg.isNotEmpty()) {
            val grouping = BottleGrouper.group(result.ocr)
            if (GroupPhotoSession.shouldEnterMultiFlow(grouping)) {
                val session = GroupPhotoSession(
                    sourceJpeg = jpeg,
                    initialOcr = result.ocr,
                    initialGrouping = grouping,
                )
                if (grouping.decision == GroupingDecision.SUGGEST_MULTI) {
                    pendingGroupPrompt = session
                } else {
                    groupSession = session
                }
                return
            }
        }
        applySingleLiveScanResult(result)
    }
    val captureBack: () -> Unit = {
        captureKind = BottlePhotoKind.BACK
        startCapture()
    }
    val estimatePrice: () -> Unit = {
        val b = aiBottle
        if (b != null) {
            priceEstimating = true
            scope.launch {
                aiPrice = estimator.estimate(b)
                aiPrice?.amountEur?.takeIf { it > 0 }?.let { aiBottle = aiBottle?.copy(price = it) }
                priceEstimating = false
            }
        }
    }
    var transcript by remember { mutableStateOf("") }
    // Conversation used to complete the parsed bottle by discussing with the assistant.
    var voiceChat by remember { mutableStateOf<List<VoiceChatMsg>>(emptyList()) }
    var chatBusy by remember { mutableStateOf(false) }
    val assistantDone = stringResource(Res.string.add_voice_assistant_done)

    // Pre-fill the manual form from the current (possibly edited) voice or scan result.
    fun seedManualFromCurrent() {
        aiBottle?.let { b -> seedFromBottle(b, labelFields, emptyOcr = false) }
    }

    val onVoiceDictationEnd: (String) -> Unit = { text ->
        busy = true
        aiError = null
        voiceChat = emptyList()
        scope.launch {
            val outcome = recognizer.fromText(text)
            val b = outcome.bottle
            aiBottle = b
            catalogueSuggestions = productSuggestions(outcome)
            aiError = outcome.error
            aiPrice = null
            busy = false
            if (b != null) seedManualFromCurrent()
        }
    }
    // Inline edits on the summary update the parsed bottle directly.
    val onVoiceBottleChange: (Bottle) -> Unit = { b -> aiBottle = b }
    // Editing the price by hand overrides the estimate.
    val onVoicePriceChange: (Int) -> Unit = { p ->
        aiBottle = aiBottle?.copy(price = p)
        aiPrice = null
    }
    val onSwitchToManual: () -> Unit = {
        seedManualFromCurrent()
        mode = AddMode.MANUAL
    }
    val onSendChat: (String) -> Unit = { msg ->
        val current = aiBottle
        if (current != null && msg.isNotBlank()) {
            voiceChat = voiceChat + VoiceChatMsg(fromUser = true, text = msg)
            chatBusy = true
            scope.launch {
                val outcome = recognizer.refine(current, msg)
                outcome.bottle?.let { b ->
                    aiBottle = b
                    // Keep an explicit price; do not auto-estimate.
                    if (b.price > 0) aiPrice = null
                }
                val reply = outcome.reply ?: outcome.error ?: assistantDone
                voiceChat = voiceChat + VoiceChatMsg(fromUser = false, text = reply)
                chatBusy = false
            }
        }
    }
    val onPickCatalogue: (WineSuggestion) -> Unit = { s ->
        if (s.bottle != null) {
            cellarPick = s
            // Preserve / adopt the cellar bottle's EAN when confirming a match.
            s.bottle.ean.takeIf { it.isNotBlank() }?.let { code ->
                aiBottle = (aiBottle ?: s.bottle).copy(ean = code)
                manualSeed = manualSeed?.copy(ean = code) ?: ManualSeed(ean = code)
            }
        } else {
            scope.launch {
                val base = aiBottle
                val merged = if (base != null) {
                    base.copy(
                        domain = s.domain.ifBlank { base.domain },
                        appellation = s.appellation.ifBlank { base.appellation },
                        vintage = s.vintage.ifBlank { base.vintage },
                        grapes = s.grape?.let { listOf(it) }?.takeIf { base.grapes.isEmpty() } ?: base.grapes,
                        provenance = s.region?.takeIf { base.provenance.isBlank() || base.provenance == "—" } ?: base.provenance,
                        ean = s.bottle?.ean?.takeIf { it.isNotBlank() } ?: base.ean,
                    )
                } else {
                    null
                }
                var enriched = merged
                val extId = s.externalId
                if (extId != null && merged != null) {
                    val enr = WineDataSource.enrich(s.externalSource, extId)
                    if (enr != null) {
                        val vintageYear = merged.vintage.toIntOrNull()
                        enriched = merged.copy(
                            description = enr.description.ifBlank { merged.description },
                            pairingNotes = enr.pairingText.ifBlank { merged.pairingNotes },
                            grapes = enr.grapes.ifEmpty { merged.grapes },
                            flavorProfile = enr.flavorProfile ?: merged.flavorProfile,
                            maturity = enr.maturityText().ifBlank { merged.maturity },
                            tastingNotes = enr.tastingNotes.ifBlank { merged.tastingNotes },
                            drinkFrom = enr.drinkFromYears?.let { resolveGrapemindsDrinkYear(it, vintageYear) } ?: merged.drinkFrom,
                            drinkTo = enr.drinkToYears?.let { resolveGrapemindsDrinkYear(it, vintageYear) } ?: merged.drinkTo,
                            provenance = enr.provenanceText().ifBlank { merged.provenance },
                            sugarLevel = enr.sugarLevel() ?: merged.sugarLevel,
                        )
                    }
                }
                if (enriched != null) {
                    aiBottle = enriched
                    seedManualFromCurrent()
                }
                catalogueSuggestions = emptyList()
            }
        }
    }
    pendingGroupPrompt?.let { session ->
        AlertDialog(
            onDismissRequest = {
                // Treat as single bottle when dismissed.
                val jpeg = session.sourceJpeg
                pendingGroupPrompt = null
                applySingleLiveScanResult(
                    fr.geoking.vincent.ai.LabelLiveScanResult(
                        ocr = session.ocr,
                        fields = session.drafts().firstOrNull()?.fields
                            ?: WineLabelParser.parseLines(session.ocr.lines),
                        bestJpeg = jpeg,
                        usedFallback = true,
                    ),
                )
            },
            title = { Text(stringResource(Res.string.add_group_multi_prompt_title)) },
            text = {
                Text(stringResource(Res.string.add_group_multi_prompt_message, session.drafts().size))
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        groupSession = session
                        pendingGroupPrompt = null
                    },
                ) { Text(stringResource(Res.string.add_group_multi_prompt_yes)) }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        val jpeg = session.sourceJpeg
                        pendingGroupPrompt = null
                        applySingleLiveScanResult(
                            fr.geoking.vincent.ai.LabelLiveScanResult(
                                ocr = session.ocr,
                                fields = session.drafts().firstOrNull()?.fields
                                    ?: WineLabelParser.parseLines(session.ocr.lines),
                                bestJpeg = jpeg,
                                usedFallback = true,
                            ),
                        )
                    },
                ) { Text(stringResource(Res.string.add_group_multi_prompt_no)) }
            },
        )
    }

    // Overlay the live scan so ManualPane stays composed: cancel / rescan keep
    // typed fields, placement, and userTouched (no remount wipe).
    val overlayOpen = addOverlayShieldsForm(
        liveScanOpen = showLiveScan,
        groupOpen = groupSession != null,
    )
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    LaunchedEffect(overlayOpen) {
        if (overlayOpen) {
            focusManager.clearFocus(force = true)
            keyboardController?.hide()
        }
    }

    Box(Modifier.fillMaxSize()) {
    Column(
        Modifier
            .fillMaxSize()
            .background(VincentColors.Bg)
            .imePadding()
            .then(if (overlayOpen) Modifier.clearAndSetSemantics {} else Modifier),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, top = 10.dp, bottom = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier.size(38.dp).clip(RoundedCornerShape(12.dp)).background(VincentColors.Surface2)
                    .border(1.dp, VincentColors.Border, RoundedCornerShape(12.dp)).clickable(onClick = onClose),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Filled.Close, contentDescription = stringResource(Res.string.back), modifier = Modifier.size(18.dp), tint = VincentColors.Fg) }
            Text(stringResource(Res.string.add_bottle), fontSize = 15.sp, fontWeight = FontWeight.W700, color = VincentColors.Fg)
            Spacer(Modifier.width(38.dp))
        }

        // Mode selector (Identify / Voice / Manual) only when AI features are enabled.
        // Offline label scan lives on the manual form and is not gated by AI.
        if (isAiAddModesAvailable(aiEnabled)) {
            Row(
                Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(RoundedCornerShape(11.dp))
                    .background(VincentColors.Surface2).border(1.dp, VincentColors.Border, RoundedCornerShape(11.dp)).padding(3.dp),
                horizontalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                AddMode.entries.forEach { m ->
                    val on = m == mode
                    Box(
                        Modifier.weight(1f).clip(RoundedCornerShape(8.dp)).background(if (on) VincentColors.Surface else Color.Transparent)
                            .clickable {
                                mode = m
                                if (m != AddMode.IDENTIFY && m != AddMode.VOICE) aiError = null
                            }.padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center,
                    ) { Text(stringResource(m.label), fontSize = 12.sp, fontWeight = FontWeight.W700, color = if (on) VincentColors.Accent else VincentColors.Muted) }
                }
            }
        }

        scanMsg?.let { msg ->
            Text(
                when (msg) {
                    ScanMessage.OffSuccessPhoto -> stringResource(Res.string.add_scan_off_success_photo)
                    ScanMessage.OffSuccess -> stringResource(Res.string.add_scan_off_success)
                    is ScanMessage.NotFound -> stringResource(Res.string.add_scan_barcode_not_found, msg.code)
                },
                fontSize = 11.5.sp, color = VincentColors.Muted, lineHeight = 15.sp,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
        }

        // Remaining daily AI allowance, reported by the proxy after each call.
        if (aiEnabled) {
            AiUsage.quota?.let { q ->
                Text(
                    stringResource(Res.string.ai_quota_remaining, q.remaining, q.limit),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.W600,
                    color = if (q.remaining == 0) VincentColors.Red else VincentColors.Muted,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                )
            }
        }

        Spacer(Modifier.height(12.dp))
        Box(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 16.dp)) {
            when {
                aiEnabled && mode == AddMode.IDENTIFY -> Column(Modifier.fillMaxSize()) {
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(VincentColors.Surface2)
                            .border(1.dp, VincentColors.Border, RoundedCornerShape(10.dp)).padding(3.dp),
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        IdentifyMethod.entries.forEach { m ->
                            val on = m == identifyMethod
                            Box(
                                Modifier.weight(1f).clip(RoundedCornerShape(8.dp))
                                    .background(if (on) VincentColors.Surface else Color.Transparent)
                                    .clickable { identifyMethod = m }
                                    .padding(vertical = 7.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    stringResource(m.label),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.W700,
                                    color = if (on) VincentColors.Accent else VincentColors.Muted,
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    ScanPane(
                        isLabel = identifyMethod == IdentifyMethod.LABEL,
                        color = aiBottle?.color ?: WineColor.RED,
                        bottle = aiBottle,
                        title = aiBottle?.let { "${it.domain} ${it.vintage}" }.orEmpty(),
                        subtitle = aiBottle?.let { "${it.appellation} · ${stringResource(it.color.label)}" }.orEmpty(),
                        priceLabel = aiPrice?.let { "≈ ${it.amountEur} € · ${it.source}" },
                        busy = busy,
                        hasResult = aiBottle != null,
                        errorMsg = aiError,
                        suggestions = catalogueSuggestions,
                        priceEstimating = priceEstimating,
                        showBackPhoto = aiBottle == null && (aiError != null || pendingFrontOcr != null),
                        onIdentify = identify,
                        onScanBarcode = scanBarcode,
                        onCaptureBack = captureBack,
                        onEstimatePrice = estimatePrice,
                        onPickSuggestion = onPickCatalogue,
                        onSwitchToManual = onSwitchToManual,
                    )
                }
                aiEnabled && mode == AddMode.VOICE -> VoicePane(
                    transcript = transcript,
                    onTranscriptChange = { transcript = it },
                    onDictationEnd = onVoiceDictationEnd,
                    parsed = aiBottle,
                    effectivePrice = aiPrice?.amountEur ?: aiBottle?.price ?: 0,
                    priceSource = aiPrice?.source,
                    errorMsg = aiError,
                    busy = busy,
                    chat = voiceChat,
                    chatBusy = chatBusy,
                    suggestions = catalogueSuggestions,
                    priceEstimating = priceEstimating,
                    onBottleChange = onVoiceBottleChange,
                    onPriceChange = onVoicePriceChange,
                    onEstimatePrice = estimatePrice,
                    onPickSuggestion = onPickCatalogue,
                    onSendChat = onSendChat,
                    onSwitchToManual = onSwitchToManual,
                )
                else -> ManualPane(
                    seed = manualSeed,
                    onBottle = { b, place -> manualBottle = b; manualPlacement = place },
                    onDescribe = if (aiEnabled) { text ->
                        busy = true
                        aiError = null
                        scope.launch {
                            val outcome = recognizer.fromText(text)
                            catalogueSuggestions = productSuggestions(outcome)
                            outcome.bottle?.let { b ->
                                aiBottle = b
                                seedManualFromCurrent()
                                mode = AddMode.MANUAL
                            }
                            aiError = outcome.error
                            busy = false
                        }
                    } else null,
                    onScanLabel = identify,
                    onScanBarcode = scanBarcode,
                    onCellarPick = { cellarPick = it },
                    describeBusy = busy,
                    scanBusy = busy,
                )
            }
        }

        // Only enabled once we have a real bottle: AI-recognised (scan/photo/voice)
        // or a manually filled form. No more hardcoded fallback.
        val ready: Bottle? = if (mode == AddMode.MANUAL) manualBottle?.let { if (editingBottle != null) it.copy(id = editingBottle.id) else it }
            else aiBottle?.let { it.copy(price = aiPrice?.amountEur ?: it.price, photoLabel = capturedLabelUri ?: it.photoLabel) }
        val buttonLabel = when {
            ready != null -> when {
                editingBottle != null -> stringResource(Res.string.save)
                mode == AddMode.MANUAL -> stringResource(Res.string.add_to_cellar)
                else -> stringResource(Res.string.add_confirm)
            }
            busy -> stringResource(Res.string.add_analyzing)
            mode == AddMode.IDENTIFY -> stringResource(Res.string.add_barcode_required)
            mode == AddMode.VOICE -> stringResource(Res.string.add_dictate_required)
            else -> stringResource(Res.string.add_confirm)
        }
        Button(
            onClick = {
                ready?.let { b ->
                    val previous = editingBottle?.let { Cellar.bottle(it.id) ?: it }
                    if (previous != null) {
                        if (!allowAdding(b.quantity - previous.quantity)) return@let
                        Cellar.updateBottle(b)
                    } else {
                        if (!allowAdding(b.quantity)) return@let
                        Cellar.addBottle(b)
                    }
                    // Place into the chosen empty rack cell, if any. The new cell is
                    // marked selected (and any prior selection cleared) so the cellar
                    // grid reopens on this freshly-added bottle.
                    if (mode == AddMode.MANUAL) manualPlacement?.let { (ri, ci) ->
                        Racks.all.getOrNull(ri)?.let { r ->
                            val placed = r.copy(
                                cells = r.cells.mapIndexed { idx, c ->
                                    when {
                                        idx == ci -> RackCell(rowLabel(ci / r.cols), true, b.color, b.category, b.vintage, b.price, selected = true, bottleId = b.id)
                                        c.selected -> c.copy(selected = false)
                                        else -> c
                                    }
                                },
                            )
                            Racks.update(ri, placed)
                        }
                    }
                    onClose()
                }
            },
            enabled = ready != null && !busy,
            modifier = Modifier.fillMaxWidth().padding(16.dp).height(48.dp),
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = VincentColors.Accent,
                contentColor = Color.White,
                disabledContainerColor = VincentColors.Surface2,
                disabledContentColor = VincentColors.Faint,
            ),
        ) {
            Text(buttonLabel, fontWeight = FontWeight.W700)
        }
    }

    if (showLiveScan) {
        // Opaque + pointerInput: consume taps/scrolls that miss overlay controls
        // so they never hit chips / fields on the still-composed form underneath.
        Box(
            Modifier
                .fillMaxSize()
                .zIndex(1f)
                .background(Color(0xFF1A1A20))
                .pointerInput(Unit) {},
        ) {
            LabelLiveScanScreen(
                onResult = { applyLiveScanResult(it) },
                onDismiss = { showLiveScan = false },
            )
        }
    }

    // Group correction overlays the form too: dismissing the multi-bottle splitter
    // must keep typed fields and placement (no ManualPane remount).
    groupSession?.let { session ->
        Box(
            Modifier
                .fillMaxSize()
                .zIndex(2f)
                .background(VincentColors.Bg)
                .pointerInput(Unit) {},
        ) {
            GroupPhotoFlowScreen(
                session = session,
                currentBottleTotal = Cellar.totalBottles(),
                isPro = isProUser,
                onSaved = { flowResult ->
                    val units = flowResult.bottles.sumOf { it.quantity }
                    if (!allowAdding(units)) {
                        fr.geoking.vincent.ai.GroupPhotoSaveStatus.KEPT_OPEN
                    } else {
                        val outcome = fr.geoking.vincent.ai.GroupPhotoCommit.commit(
                            bottles = flowResult.bottles,
                            cropJpegs = flowResult.cropJpegs,
                            sourceJpeg = session.sourceJpeg,
                            saver = labelSaver,
                        )
                        if (outcome.ok) {
                            groupSession = null
                            onClose()
                            fr.geoking.vincent.ai.GroupPhotoSaveStatus.SAVED
                        } else {
                            fr.geoking.vincent.ai.GroupPhotoSaveStatus.FAILED
                        }
                    }
                },
                onDismiss = { groupSession = null },
            )
        }
    }

    cellarPick?.let { pick ->
        val b = pick.bottle ?: return@let
        AlertDialog(
            onDismissRequest = { cellarPick = null },
            title = { Text(stringResource(Res.string.add_cellar_pick_title)) },
            text = {
                Text(
                    stringResource(Res.string.add_cellar_pick_message, "${b.domain} ${b.vintage}"),
                    fontSize = 13.sp,
                    color = VincentColors.Fg,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        cellarPick = null
                        if (allowAdding(1)) {
                            Cellar.adjustQuantity(b.id, 1)
                            onClose()
                        }
                    },
                ) { Text(stringResource(Res.string.add_cellar_add_one)) }
            },
            dismissButton = {
                Row {
                    TextButton(
                        onClick = {
                            manualSeed = ManualSeed(
                                domain = b.domain,
                                appellation = b.appellation,
                                color = b.color,
                                category = b.category,
                                vintage = "",
                                alcohol = b.alcoholLevel.takeIf { it > 0.0 }?.toString() ?: "",
                                sugar = b.sugarLevel,
                                grapes = b.grapes,
                                photos = BottlePhotoKind.entries.associateWith { b.photo(it) },
                            )
                            mode = AddMode.MANUAL
                            cellarPick = null
                        },
                    ) { Text(stringResource(Res.string.add_cellar_new_vintage)) }
                    TextButton(onClick = { cellarPick = null }) {
                        Text(stringResource(Res.string.cellar_action_cancel))
                    }
                }
            },
        )
    }
    } // Box: form + optional live-scan overlay
}

/** Values pushed into the manual form, e.g. from a barcode lookup or cellar suggestion. */
private data class ManualSeed(
    val domain: String = "",
    val appellation: String = "",
    val cuvee: String = "",
    /** Null = no colour signal from this seed (do not wipe the form). */
    val color: WineColor? = null,
    /** Null = no category signal from this seed. */
    val category: WineCategory? = null,
    val vintage: String = "",
    val price: String = "",
    val agingPotential: String = "",
    val alcohol: String = "",
    /** Null = no sugar signal from this seed. */
    val sugar: fr.geoking.vincent.model.SugarLevel? = null,
    val grapes: List<String> = emptyList(),
    val spot: String = "",
    val placeRack: Int? = null,
    val placeCell: Int? = null,
    val imageUrl: String? = null,
    val photos: Map<BottlePhotoKind, String?> = emptyMap(),
    val reviewFields: Set<String> = emptySet(),
    val domainAlternatives: List<String> = emptyList(),
    val cuveeAlternatives: List<String> = emptyList(),
    val colorDeduced: Boolean = false,
    val ocrEmptyMessage: Boolean = false,
    /** Retail barcode frozen during scan / barcode lookup — saved on the bottle. */
    val ean: String = "",
)

/** Manual entry — search cellar + form; emits a Bottle (or null while the name is empty). */
@Composable
private fun ManualPane(
    seed: ManualSeed?,
    onBottle: (Bottle?, Pair<Int, Int>?) -> Unit,
    onDescribe: ((String) -> Unit)? = {},
    onScanLabel: (() -> Unit)? = null,
    onScanBarcode: (() -> Unit)? = null,
    onCellarPick: (WineSuggestion) -> Unit = {},
    describeBusy: Boolean = false,
    scanBusy: Boolean = false,
) {
    var describeText by remember { mutableStateOf("") }
    var domain by remember { mutableStateOf("") }
    var appellation by remember { mutableStateOf("") }
    var cuvee by remember { mutableStateOf("") }
    var color by remember { mutableStateOf(WineColor.RED) }
    var category by remember { mutableStateOf(WineCategory.OTHER) }
    var vintage by remember { mutableStateOf("") }
    var price by remember { mutableStateOf("") }
    var agingPotential by remember { mutableStateOf("") }
    var alcohol by remember { mutableStateOf("") }
    var sugar by remember { mutableStateOf(fr.geoking.vincent.model.SugarLevel.SEC) }
    var grapes by remember { mutableStateOf<List<String>>(emptyList()) }
    var qty by remember { mutableStateOf("1") }
    // Placement is not keyed on [seed]: a new scan/barcode seed must not remount-wipe
    // the rack cell chosen from an empty slot (LaunchedEffect merges when present).
    var spot by remember { mutableStateOf(seed?.spot.orEmpty()) }
    var placeRack by remember { mutableStateOf(seed?.placeRack) }
    var placeCell by remember { mutableStateOf(seed?.placeCell) }
    var photos by remember { mutableStateOf<Map<BottlePhotoKind, String?>>(emptyMap()) }
    var reviewFields by remember { mutableStateOf<Set<String>>(emptySet()) }
    var domainAlts by remember { mutableStateOf<List<String>>(emptyList()) }
    var cuveeAlts by remember { mutableStateOf<List<String>>(emptyList()) }
    var colorDeduced by remember { mutableStateOf(false) }
    var ocrEmpty by remember { mutableStateOf(false) }
    var ean by remember { mutableStateOf("") }
    // Track which fields the user already edited so back-label merges don't fight them.
    var userTouched by remember { mutableStateOf<Set<String>>(emptySet()) }
    // Rich detail (drink window, tasting notes, pairings) fetched when a catalogue suggestion is picked.
    var enrichment by remember { mutableStateOf<WineEnrichment?>(null) }
    val draftId = remember { fr.geoking.vincent.ai.AddBottleIds.next() }
    val labelSaver = rememberLabelImageSaver()
    val scope = rememberCoroutineScope()
    var pendingKind by remember { mutableStateOf<BottlePhotoKind?>(null) }
    val capture = rememberPhotoCapture { bytes ->
        val kind = pendingKind ?: return@rememberPhotoCapture
        scope.launch {
            val path = labelSaver.save(bytes, draftId, kind)
            photos = photos + (kind to path)
            pendingKind = null
        }
    }

    fun applySuggestion(s: WineSuggestion) {
        if (s.bottle != null) {
            onCellarPick(s)
            return
        }
        if (s.domain.isNotBlank()) domain = s.domain
        if (s.appellation.isNotBlank()) appellation = s.appellation
        s.color?.let { color = it }
        s.category?.let { category = it }
        if (s.vintage.isNotBlank()) vintage = s.vintage
        s.price?.let { price = it.toString() }
        s.grape?.takeIf { grapes.isEmpty() }?.let { grapes = listOf(it) }
        s.bottle?.let { b ->
            photos = BottlePhotoKind.entries.associateWith { b.photo(it) }
            agingPotential = if (b.agingPotential > 0) b.agingPotential.toString() else ""
            alcohol = if (b.alcoholLevel > 0.0) b.alcoholLevel.toString() else ""
            sugar = b.sugarLevel
            if (b.ean.isNotBlank()) ean = b.ean
        }
        // Catalogue pick: pull drink window + tasting notes in the background (best-effort).
        val extId = s.externalId
        if (extId != null) scope.launch { enrichment = WineDataSource.enrich(s.externalSource, extId) }
        else enrichment = null
    }

    LaunchedEffect(seed) {
        seed?.let {
            // Shared merge helpers: touched fields win; blank/unknown never clear fills
            // (including barcode / catalogue values and existing photos).
            val merged = mergeScanFieldsIntoForm(
                previous = mapOf(
                    "domain" to domain,
                    "appellation" to appellation,
                    "cuvee" to cuvee,
                    "vintage" to vintage,
                    "price" to price,
                    "aging" to agingPotential,
                    "alcohol" to alcohol,
                ),
                scan = mapOf(
                    "domain" to it.domain,
                    "appellation" to it.appellation,
                    "cuvee" to it.cuvee,
                    "vintage" to it.vintage,
                    "price" to it.price,
                    "aging" to it.agingPotential,
                    "alcohol" to it.alcohol,
                ),
                userTouched = userTouched,
            )
            domain = merged.getValue("domain")
            appellation = merged.getValue("appellation")
            cuvee = merged.getValue("cuvee")
            vintage = merged.getValue("vintage")
            price = merged.getValue("price")
            agingPotential = merged.getValue("aging")
            alcohol = merged.getValue("alcohol")
            color = mergeScanOptional(color, it.color, "color" in userTouched)
            category = mergeScanOptional(category, it.category, "category" in userTouched)
            sugar = mergeScanOptional(sugar, it.sugar, "sugar" in userTouched)
            grapes = mergeScanGrapes(grapes, it.grapes, "grapes" in userTouched)
            reviewFields = it.reviewFields
            domainAlts = it.domainAlternatives
            cuveeAlts = it.cuveeAlternatives
            colorDeduced = it.colorDeduced
            ocrEmpty = it.ocrEmptyMessage
            if (it.ean.isNotBlank()) ean = it.ean
            photos = mergeManualPhotos(photos, it.photos, it.imageUrl)
            if (it.spot.isNotBlank()) spot = it.spot
            if (it.placeRack != null && it.placeCell != null) {
                placeRack = it.placeRack
                placeCell = it.placeCell
            }
        }
    }

    val defaultDomain = stringResource(Res.string.add_default_domain)
    val todayLabel = stringResource(Res.string.add_today)
    val justNowLabel = stringResource(Res.string.add_just_now)
    val categoryFallback = stringResource(category.label)

    // When the spot label matches an occupied cell, treat it as the bottle's current rack position.
    val currentPlacement = remember(spot, placeRack, placeCell) {
        val fromSelection = placeRack?.let { r -> placeCell?.let { c -> r to c } }
        if (fromSelection != null) {
            val rack = Racks.all.getOrNull(fromSelection.first)
            if (rack != null && rack.cells.getOrNull(fromSelection.second)?.occupied == true) fromSelection else null
        } else {
            val label = spot.trim()
            if (label.isBlank()) null
            else {
                var found: Pair<Int, Int>? = null
                for ((ri, rack) in Racks.all.withIndex()) {
                    val ci = cellIndexFromSpot(label, rack.cols) ?: continue
                    if (ci in rack.cells.indices && rack.cells[ci].occupied) {
                        found = ri to ci
                        break
                    }
                }
                found
            }
        }
    }

    LaunchedEffect(domain, appellation, cuvee, color, category, vintage, price, agingPotential, alcohol, sugar, grapes, qty, spot, placeRack, placeCell, photos, enrichment, ean, defaultDomain, todayLabel, justNowLabel, categoryFallback) {
        val placement = placeRack?.let { r -> placeCell?.let { c -> r to c } }
        // grapeminds enrichment: resolve drink window (API may return offsets or absolute years).
        val vintageYear = vintage.trim().toIntOrNull()
        val enr = enrichment
        val dFrom = enr?.drinkFromYears?.let { resolveGrapemindsDrinkYear(it, vintageYear) } ?: 0
        val dTo = enr?.drinkToYears?.let { resolveGrapemindsDrinkYear(it, vintageYear) } ?: 0
        val maturityText = enr?.maturityText().orEmpty()
        onBottle(
            Bottle(
                id = draftId,
                domain = domain.trim().ifBlank { defaultDomain },
                appellation = appellation.trim().ifBlank { categoryFallback },
                cuvee = cuvee.trim(),
                color = color,
                category = category,
                vintage = vintage.trim().ifBlank { "NM" },
                price = price.filter { it.isDigit() }.toIntOrNull() ?: 0,
                quantity = qty.filter { it.isDigit() }.toIntOrNull()?.coerceAtLeast(1) ?: 1,
                rating = 0.0,
                agingPotential = agingPotential.filter { it.isDigit() }.toIntOrNull() ?: 0,
                alcoholLevel = alcohol.replace(',', '.').toDoubleOrNull() ?: 0.0,
                sugarLevel = enr?.sugarLevel() ?: sugar,
                cellarSpot = spot.trim().uppercase().ifBlank { "—" },
                provenance = enr?.provenanceText().orEmpty(),
                merchant = "—",
                purchaseDate = todayLabel,
                occasion = "",
                drinkFrom = dFrom,
                drinkTo = dTo,
                tastingNotes = enr?.tastingNotes.orEmpty(),
                description = enr?.description.orEmpty(),
                pairingNotes = enr?.pairingText.orEmpty(),
                grapes = enr?.grapes ?: grapes,
                flavorProfile = enr?.flavorProfile,
                maturity = maturityText,
                source = AddSource.MANUAL,
                addedLabel = justNowLabel,
                photoBottle = photos[BottlePhotoKind.BOTTLE],
                photoLabel = photos[BottlePhotoKind.LABEL],
                photoBack = photos[BottlePhotoKind.BACK],
                ean = ean,
            ),
            placement,
        )
    }

    val labelScanCd = stringResource(Res.string.add_live_scan)
    val barcodeScanCd = stringResource(Res.string.add_barcode_scan)

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // Full-width stacked buttons so FR labels stay readable on phone / large text.
        if (onScanLabel != null) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (scanBusy) VincentColors.AccentSoft else VincentColors.Accent)
                    .semantics { contentDescription = labelScanCd }
                    .clickable(enabled = !scanBusy, onClick = onScanLabel),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                if (scanBusy) {
                    CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = VincentColors.Accent)
                    Spacer(Modifier.width(8.dp))
                } else {
                    Icon(
                        Icons.Filled.DocumentScanner,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                }
                Text(
                    labelScanCd,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.W700,
                    color = if (scanBusy) VincentColors.Accent else Color.White,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (onScanBarcode != null) {
            val barcodePrimary = onScanLabel == null
            Row(
                Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(
                        when {
                            scanBusy && barcodePrimary -> VincentColors.AccentSoft
                            barcodePrimary -> VincentColors.Accent
                            else -> VincentColors.Surface2
                        },
                    )
                    .border(1.dp, VincentColors.Border, RoundedCornerShape(12.dp))
                    .semantics { contentDescription = barcodeScanCd }
                    .clickable(enabled = !scanBusy, onClick = onScanBarcode),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                if (scanBusy) {
                    CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = VincentColors.Accent)
                    Spacer(Modifier.width(8.dp))
                } else {
                    Icon(
                        Icons.Filled.QrCodeScanner,
                        contentDescription = null,
                        tint = if (barcodePrimary) Color.White else VincentColors.Fg,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                }
                Text(
                    barcodeScanCd,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.W700,
                    color = when {
                        scanBusy -> VincentColors.Accent
                        barcodePrimary -> Color.White
                        else -> VincentColors.Fg
                    },
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (onDescribe != null) {
            Text(
                stringResource(Res.string.add_describe_title),
                fontSize = 11.sp, color = VincentColors.Muted, fontWeight = FontWeight.W600,
                modifier = Modifier.padding(start = 2.dp),
            )
            OutlinedTextField(
                value = describeText,
                onValueChange = { describeText = it },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                placeholder = { Text(stringResource(Res.string.add_describe_hint), fontSize = 12.sp) },
            )
            Row(
                Modifier.fillMaxWidth().height(44.dp).clip(RoundedCornerShape(12.dp))
                    .background(if (describeBusy || describeText.isBlank()) VincentColors.Surface2 else VincentColors.Accent)
                    .clickable(enabled = !describeBusy && describeText.isNotBlank()) {
                        onDescribe(describeText.trim())
                    },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                if (describeBusy) {
                    CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = VincentColors.Accent)
                    Spacer(Modifier.width(8.dp))
                }
                Text(
                    stringResource(Res.string.add_describe_action),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.W700,
                    color = if (describeBusy || describeText.isBlank()) VincentColors.Muted else Color.White,
                )
            }
        }
        Text(
            stringResource(Res.string.add_photos_optional),
            fontSize = 11.sp, color = VincentColors.Muted, fontWeight = FontWeight.W600,
            modifier = Modifier.padding(start = 2.dp),
        )
        BottlePhotosRow(
            photos = BottlePhotoKind.entries.associateWith { photos[it] },
            onCapture = { kind -> pendingKind = kind; capture() },
        )
        if (ocrEmpty) {
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                    .background(VincentColors.Surface2)
                    .border(1.dp, VincentColors.Border, RoundedCornerShape(10.dp))
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Filled.Info, contentDescription = null, tint = VincentColors.Accent, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    stringResource(Res.string.add_ocr_empty_form),
                    fontSize = 13.sp,
                    color = VincentColors.Fg,
                    modifier = Modifier.weight(1f),
                )
            }
        } else if (reviewFields.isNotEmpty()) {
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                    .background(VincentColors.Surface2)
                    .border(1.dp, VincentColors.Border, RoundedCornerShape(10.dp))
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Filled.Warning, contentDescription = null, tint = VincentColors.Accent, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    stringResource(Res.string.add_ocr_partial_banner),
                    fontSize = 13.sp,
                    color = VincentColors.Fg,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        ReviewableField(
            label = stringResource(Res.string.add_field_domain_name),
            value = domain,
            needsReview = "domain" in reviewFields,
            onChange = { domain = it; userTouched = userTouched + "domain"; reviewFields = reviewFields - "domain" },
            alternatives = domainAlts,
            onPickAlternative = { domain = it; userTouched = userTouched + "domain"; reviewFields = reviewFields - "domain" },
            content = {
                AutocompleteField(
                    label = stringResource(Res.string.add_field_domain_name),
                    value = domain,
                    onChange = { domain = it; userTouched = userTouched + "domain"; reviewFields = reviewFields - "domain" },
                    onPick = ::applySuggestion,
                )
            },
        )
        ReviewableField(
            label = stringResource(Res.string.add_field_cuvee),
            value = cuvee,
            needsReview = "cuvee" in reviewFields,
            onChange = { cuvee = it; userTouched = userTouched + "cuvee"; reviewFields = reviewFields - "cuvee" },
            alternatives = cuveeAlts,
            onPickAlternative = { cuvee = it; userTouched = userTouched + "cuvee"; reviewFields = reviewFields - "cuvee" },
            content = {
                Field(stringResource(Res.string.add_field_cuvee), cuvee) {
                    cuvee = it
                    userTouched = userTouched + "cuvee"
                    reviewFields = reviewFields - "cuvee"
                }
            },
        )
        if (domain.isNotBlank() && cuvee.isNotBlank()) {
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                    .background(VincentColors.AccentSoft)
                    .clickable {
                        val d = domain
                        domain = cuvee
                        cuvee = d
                        userTouched = userTouched + "domain" + "cuvee"
                        reviewFields = reviewFields - "domain" - "cuvee"
                    }
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Filled.SwapHoriz, contentDescription = null, tint = VincentColors.Accent, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    stringResource(Res.string.add_field_swap_domain_cuvee),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.W700,
                    color = VincentColors.Accent,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        ReviewableField(
            label = stringResource(Res.string.add_field_appellation_label),
            value = appellation,
            needsReview = "appellation" in reviewFields,
            onChange = { appellation = it; userTouched = userTouched + "appellation"; reviewFields = reviewFields - "appellation" },
            content = {
                AutocompleteField(
                    label = stringResource(Res.string.add_field_appellation_label),
                    value = appellation,
                    onChange = { appellation = it; userTouched = userTouched + "appellation"; reviewFields = reviewFields - "appellation" },
                    onPick = ::applySuggestion,
                )
            },
        )
        QuickChipPicker(
            label = buildString {
                append(stringResource(Res.string.add_field_color))
                if (colorDeduced || "color" in reviewFields) {
                    append(" · ")
                    append(
                        if (colorDeduced) stringResource(Res.string.add_field_deduced_hint)
                        else stringResource(Res.string.add_field_review_hint),
                    )
                }
            },
            quickOptions = listOf(WineColor.RED, WineColor.WHITE, WineColor.ROSE),
            allOptions = WineColor.entries,
            selected = color,
            labelOf = { stringResource(it.label) },
            onSelect = {
                color = it
                userTouched = userTouched + "color"
                reviewFields = reviewFields - "color"
                colorDeduced = false
            },
        )
        QuickRegionPicker(
            label = stringResource(Res.string.add_field_category),
            selectedCategory = category,
            selectedProvenance = "",
            categoryLabelOf = { stringResource(it.label) },
            onSelectCategory = {
                category = it
                userTouched = userTouched + "category"
            },
            onSelectRegion = { region ->
                category = categoryFromRegionName(region)
                userTouched = userTouched + "category"
            },
        )
        VintageQuickPicker(vintage) {
            vintage = it
            userTouched = userTouched + "vintage"
            reviewFields = reviewFields - "vintage"
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Field(stringResource(Res.string.add_field_price_label), price, Modifier.weight(1f), numeric = true) {
                price = it
                userTouched = userTouched + "price"
            }
            Field(stringResource(Res.string.add_field_quantity), qty, Modifier.weight(1f), numeric = true) {
                qty = it
                userTouched = userTouched + "qty"
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.weight(1f)) {
                AlcoholQuickPicker(
                    label = stringResource(Res.string.add_field_alcohol),
                    selected = alcohol.replace(',', '.').toDoubleOrNull() ?: 0.0,
                    onSelect = {
                        alcohol = it.toString().replace('.', ',')
                        userTouched = userTouched + "alcohol"
                    },
                )
            }
            Field(stringResource(Res.string.add_field_aging_potential), agingPotential, Modifier.weight(1f), numeric = true) {
                agingPotential = it
                userTouched = userTouched + "aging"
            }
        }
        ChipRow(
            stringResource(Res.string.add_field_sugar),
            fr.geoking.vincent.model.SugarLevel.entries,
            sugar,
            { stringResource(it.label) },
        ) {
            sugar = it
            userTouched = userTouched + "sugar"
        }
        PlacementSection(
            placeRack = placeRack,
            placeCell = placeCell,
            currentRack = currentPlacement?.first,
            currentCell = currentPlacement?.second,
            initialOpen = placeRack != null && placeCell != null,
            onClear = { placeRack = null; placeCell = null; spot = "" },
            onPick = { ri, ci, label -> placeRack = ri; placeCell = ci; spot = label },
        )
        Spacer(Modifier.height(4.dp))
    }
}

/** Optional placement wizard: pick a rack, then an empty spot (or leave unplaced). */
@Composable
private fun PlacementSection(
    placeRack: Int?,
    placeCell: Int?,
    currentRack: Int? = null,
    currentCell: Int? = null,
    initialOpen: Boolean = false,
    onClear: () -> Unit,
    onPick: (Int, Int, String) -> Unit,
) {
    var open by remember { mutableStateOf(initialOpen) }
    var browse by remember(placeRack) { mutableStateOf(placeRack ?: 0) }
    val placed = placeRack != null && placeCell != null
    val placedLabel = if (placeRack != null && placeCell != null) {
        val r = Racks.all.getOrNull(placeRack)
        if (r != null) "${r.name} · ${cellSpotLabel(placeCell, r.cols)}" else "—"
    } else null
    val placedSpot = if (placeRack != null && placeCell != null) {
        Racks.all.getOrNull(placeRack)?.let { cellSpotLabel(placeCell, it.cols) }
    } else null

    Column {
        Text(
            stringResource(Res.string.add_placement_optional), fontSize = 11.sp, color = VincentColors.Muted,
            fontWeight = FontWeight.W600, modifier = Modifier.padding(bottom = 6.dp, start = 2.dp),
        )
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(VincentColors.Surface)
                .border(1.dp, VincentColors.Border, RoundedCornerShape(12.dp))
                .clickable { open = !open }.padding(horizontal = 13.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                placedLabel ?: stringResource(Res.string.add_placement_placeholder),
                fontSize = 13.sp, fontWeight = FontWeight.W600,
                color = if (placed) VincentColors.Accent else VincentColors.Muted,
                modifier = Modifier.weight(1f),
            )
            if (placed) {
                Text(stringResource(Res.string.add_placement_remove), fontSize = 11.sp, fontWeight = FontWeight.W700, color = VincentColors.Accent,
                    modifier = Modifier.clickable { onClear() })
            }
        }
        if (open) {
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Racks.all.forEachIndexed { i, r ->
                    val on = i == browse
                    Box(
                        Modifier.clip(RoundedCornerShape(10.dp))
                            .background(if (on) VincentColors.Accent else VincentColors.Surface2)
                            .border(1.dp, if (on) VincentColors.Accent else VincentColors.Border, RoundedCornerShape(10.dp))
                            .clickable { browse = i }.padding(horizontal = 12.dp, vertical = 8.dp),
                    ) { Text(r.name, fontSize = 12.sp, fontWeight = FontWeight.W600, color = if (on) Color.White else VincentColors.Fg) }
                }
            }
            Spacer(Modifier.height(8.dp))
            val rack = Racks.all.getOrNull(browse)
            val freeCells = rack?.cells?.mapIndexed { i, c -> i to c }?.filter { !it.second.occupied }.orEmpty()
            val hasEmpty = freeCells.isNotEmpty()
            if (rack == null || !hasEmpty) {
                Text(stringResource(Res.string.add_placement_none_free), fontSize = 11.5.sp, color = VincentColors.Muted, modifier = Modifier.padding(start = 2.dp))
            } else {
                PlacementRackGrid(
                    rack = rack,
                    selectedCell = if (browse == placeRack) placeCell else null,
                    currentCell = if (browse == currentRack) currentCell else null,
                    onPick = { ci ->
                        val label = cellSpotLabel(ci, rack.cols)
                        onPick(browse, ci, label)
                    },
                )
                if (placed && placedSpot != null && placeRack != null) {
                    val rackName = Racks.all.getOrNull(placeRack)?.name.orEmpty()
                    Text(
                        stringResource(Res.string.add_placement_chosen_format, rackName, placedSpot),
                        fontSize = 10.5.sp,
                        color = VincentColors.Faint,
                        modifier = Modifier.padding(top = 4.dp, start = 2.dp),
                    )
                }
            }
        }
    }
}

/**
 * Wraps a form field with a text/icon “à vérifier” cue (not colour alone) and
 * optional one-tap alternatives from the OCR parser.
 */
@Composable
private fun ReviewableField(
    label: String,
    value: String,
    needsReview: Boolean,
    onChange: (String) -> Unit,
    alternatives: List<String> = emptyList(),
    onPickAlternative: (String) -> Unit = {},
    content: @Composable () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (needsReview) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Filled.Warning,
                    contentDescription = stringResource(Res.string.add_field_review_hint),
                    tint = VincentColors.Accent,
                    modifier = Modifier.size(14.dp),
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    stringResource(Res.string.add_field_review_hint),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.W700,
                    color = VincentColors.Accent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        content()
        if (alternatives.isNotEmpty()) {
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                alternatives.filter { it.isNotBlank() && !it.equals(value, ignoreCase = true) }.forEach { alt ->
                    Text(
                        stringResource(Res.string.add_field_use_alternative, alt),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.W600,
                        color = VincentColors.Accent,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(VincentColors.AccentSoft)
                            .clickable { onPickAlternative(alt) }
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun Field(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    numeric: Boolean = false,
    onChange: (String) -> Unit,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        singleLine = true,
        label = { Text(label, fontSize = 12.sp) },
        keyboardOptions = if (numeric) KeyboardOptions(keyboardType = KeyboardType.Number) else KeyboardOptions.Default,
        modifier = modifier.fillMaxWidth(),
    )
}

/** grapeminds `/drinking-periods` may return offsets from vintage (e.g. 5) or absolute years (e.g. 2028). */
private fun resolveGrapemindsDrinkYear(raw: Int, vintageYear: Int?): Int {
    if (raw <= 0) return 0
    if (raw >= 1900) return raw
    return vintageYear?.plus(raw) ?: 0
}

private fun productColor(category: String): WineColor? = when (category.lowercase()) {
    "white" -> WineColor.WHITE
    "rose", "rosé" -> WineColor.ROSE
    "sparkling" -> WineColor.SPARKLING
    "red" -> WineColor.RED
    else -> null
}

private fun categoryFromRegionName(region: String): WineCategory = wineCategoryFromText(region)

/** A wine candidate surfaced by [AutocompleteField], from the cellar or the wine catalogue. */
internal data class WineSuggestion(
    val domain: String,
    val appellation: String,
    val color: WineColor? = null,
    val category: WineCategory? = null,
    val vintage: String = "",
    val price: Int? = null,
    /** Set when the candidate is an existing cellar bottle (lets us reuse its photos). */
    val bottle: Bottle? = null,
    /** Provider/source label shown on the right of the row (null for cellar matches). */
    val source: String? = null,
    /** Catalogue id + provider, when the candidate can be enriched (drink window, notes…). */
    val externalId: String? = null,
    val externalSource: String? = null,
    val grape: String? = null,
    val region: String? = null,
    /** WineMag / static catalogue row — no enrich, show archive badge. */
    val archive2017: Boolean = false,
)

/**
 * Suggestions for the add/edit form: local cellar bottles first, then (when
 * [includeOnlineCatalog] is true) online wine catalogues. V1 defaults to local only.
 */
internal suspend fun searchWineSuggestions(
    query: String,
    includeOnlineCatalog: Boolean = FeatureFlags.AI_ENABLED,
): List<WineSuggestion> {
    val q = query.trim()
    if (q.length < 2) return emptyList()
    val local = Cellar.search(q).map { b ->
        WineSuggestion(
            domain = b.domain,
            appellation = b.appellation,
            color = b.color,
            category = b.category,
            vintage = if (b.vintage == "NM") "" else b.vintage,
            price = b.price.takeIf { it > 0 },
            bottle = b,
            grape = b.grapes.firstOrNull(),
            region = b.provenance.takeIf { it.isNotBlank() && it != "—" },
        )
    }
    val catalog = if (!includeOnlineCatalog) {
        emptyList()
    } else {
        runCatching { WineDataSource.search(q) }.getOrDefault(emptyList()).map { p ->
            val regionName = p.region.orEmpty()
            WineSuggestion(
                domain = p.brand.ifBlank { p.name },
                appellation = (if (p.brand.isNotBlank()) p.name else regionName).ifBlank { p.name },
                color = productColor(p.category),
                category = regionName.takeIf { it.isNotBlank() }?.let { categoryFromRegionName(it) },
                vintage = p.vintage.orEmpty(),
                source = p.source,
                externalId = p.externalId,
                externalSource = p.externalSource,
                grape = p.grape,
                region = p.region,
                archive2017 = p.source?.contains("WineMag", ignoreCase = true) == true,
            )
        }
    }
    return (local + catalog)
        .filter { it.domain.isNotBlank() || it.appellation.isNotBlank() }
        .distinctBy { it.domain.lowercase() to it.appellation.lowercase() to it.vintage }
        .take(8)
}

/**
 * A text field that proposes cellar + catalogue matches as the user types. Picking a
 * suggestion fills the whole form (domain, appellation, colour, vintage, price, photos).
 */
@Composable
internal fun AutocompleteField(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    onChange: (String) -> Unit,
    onPick: (WineSuggestion) -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    var debounced by remember { mutableStateOf(value) }
    var suggestions by remember { mutableStateOf<List<WineSuggestion>>(emptyList()) }
    val focusManager = LocalFocusManager.current

    LaunchedEffect(value) {
        delay(280)
        debounced = value
    }
    LaunchedEffect(debounced, focused) {
        suggestions = if (focused && debounced.trim().length >= 2) searchWineSuggestions(debounced) else emptyList()
    }

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        OutlinedTextField(
            value = value,
            onValueChange = onChange,
            singleLine = true,
            label = { Text(label, fontSize = 12.sp) },
            modifier = modifier.fillMaxWidth().onFocusChanged { focused = it.isFocused },
        )
        if (focused && suggestions.isNotEmpty()) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(VincentColors.Surface)
                    .border(1.dp, VincentColors.Border, RoundedCornerShape(12.dp)),
            ) {
                suggestions.forEach { s ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable {
                                onPick(s)
                                suggestions = emptyList()
                                focusManager.clearFocus()
                            }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        WineBottle(s.color ?: WineColor.RED, Modifier.size(width = 14.dp, height = 28.dp))
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                s.domain.ifBlank { s.appellation },
                                fontSize = 13.sp, fontWeight = FontWeight.W700, color = VincentColors.Fg,
                                maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                            val sub = listOfNotNull(
                                s.appellation.takeIf { it.isNotBlank() && it != s.domain },
                                s.vintage.takeIf { it.isNotBlank() },
                            ).joinToString(" · ")
                            if (sub.isNotBlank()) {
                                Text(sub, fontSize = 11.sp, color = VincentColors.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                        if (!s.source.isNullOrBlank()) {
                            Text(
                                if (s.archive2017) stringResource(Res.string.catalog_source_archive_2017) else s.source,
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.W700,
                                color = VincentColors.Accent,
                                maxLines = 1,
                                modifier = Modifier.padding(start = 6.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun <T> ChipRow(
    label: String,
    options: List<T>,
    selected: T,
    labelOf: @Composable (T) -> String,
    onSelect: (T) -> Unit,
) {
    Column {
        Text(
            label, fontSize = 11.sp, color = VincentColors.Muted, fontWeight = FontWeight.W600,
            modifier = Modifier.padding(bottom = 6.dp, start = 2.dp),
        )
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            options.forEach { opt ->
                val on = opt == selected
                Box(
                    Modifier.clip(RoundedCornerShape(10.dp))
                        .background(if (on) VincentColors.Accent else VincentColors.Surface2)
                        .border(1.dp, if (on) VincentColors.Accent else VincentColors.Border, RoundedCornerShape(10.dp))
                        .clickable { onSelect(opt) }
                        .padding(horizontal = 13.dp, vertical = 9.dp),
                ) {
                    Text(
                        labelOf(opt), fontSize = 12.sp, fontWeight = FontWeight.W600,
                        color = if (on) Color.White else VincentColors.Fg,
                    )
                }
            }
        }
    }
}


@Composable
private fun ScanPane(
    isLabel: Boolean,
    color: WineColor,
    bottle: Bottle?,
    title: String,
    subtitle: String,
    priceLabel: String?,
    busy: Boolean,
    hasResult: Boolean,
    errorMsg: String? = null,
    suggestions: List<WineSuggestion> = emptyList(),
    priceEstimating: Boolean = false,
    showBackPhoto: Boolean = false,
    onIdentify: () -> Unit,
    onScanBarcode: (() -> Unit)? = null,
    onCaptureBack: () -> Unit = {},
    onEstimatePrice: () -> Unit = {},
    onPickSuggestion: (WineSuggestion) -> Unit = {},
    onSwitchToManual: () -> Unit,
) {
    val label = isLabel
    Column(Modifier.fillMaxSize()) {
        // Viewfinder + loading animation overlay. Frame adapts to the chosen method.
        Box(
            Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(18.dp))
                .background(Brush.linearGradient(listOf(Color(0xFF26262E), Color(0xFF15151B)))),
            contentAlignment = Alignment.Center,
        ) {
            if (label) {
                Box(Modifier.size(width = 170.dp, height = 240.dp), contentAlignment = Alignment.Center) {
                    WineBottle(if (hasResult) color else WineColor.RED, Modifier.size(width = 72.dp, height = 165.dp))
                    listOf(Alignment.TopStart, Alignment.TopEnd, Alignment.BottomStart, Alignment.BottomEnd).forEach { a ->
                        Box(Modifier.align(a).size(28.dp).border(3.dp, Color.White, RoundedCornerShape(8.dp)))
                    }
                    Box(Modifier.align(Alignment.Center).fillMaxWidth().height(2.dp).background(Color(0xFF7BE6A8)))
                }
            } else {
                Box(Modifier.size(width = 232.dp, height = 132.dp), contentAlignment = Alignment.Center) {
                    Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        listOf(3, 2, 4, 2, 3, 2, 2, 4, 3, 2, 4, 2, 3, 2, 2, 3, 2, 4).forEach { w ->
                            Box(Modifier.width(w.dp).height(56.dp).background(Color.White.copy(alpha = 0.92f)))
                        }
                    }
                    listOf(Alignment.TopStart, Alignment.TopEnd, Alignment.BottomStart, Alignment.BottomEnd).forEach { a ->
                        Box(Modifier.align(a).size(28.dp).border(3.dp, Color.White, RoundedCornerShape(8.dp)))
                    }
                    Box(Modifier.align(Alignment.Center).fillMaxWidth().height(2.dp).background(Color(0xFF7BE6A8)))
                }
            }
            if (busy) {
                Box(
                    Modifier.matchParentSize().background(Color.Black.copy(alpha = 0.5f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator(color = Color.White, strokeWidth = 3.dp, modifier = Modifier.size(42.dp))
                        Spacer(Modifier.height(12.dp))
                        Text(
                            if (label) stringResource(Res.string.add_analyzing_label) else stringResource(Res.string.add_searching_off),
                            color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.W700,
                        )
                    }
                }
            } else {
                Text(
                    if (label) stringResource(Res.string.add_frame_label) else stringResource(Res.string.add_frame_barcode),
                    color = Color.White.copy(alpha = 0.85f), fontSize = 12.sp, fontWeight = FontWeight.W600,
                    modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 16.dp),
                )
            }
        }

        Spacer(Modifier.height(12.dp))
        if (hasResult && bottle != null) {
            IdentifySummaryCard(
                bottle = bottle,
                title = title,
                subtitle = subtitle,
                priceLabel = priceLabel,
                priceEstimating = priceEstimating,
                onEstimatePrice = onEstimatePrice,
                onSwitchToManual = onSwitchToManual,
            )
            CatalogueSuggestionRow(suggestions, onPickSuggestion)
        } else if (!busy && errorMsg != null) {
            Text(
                errorMsg,
                fontSize = 12.5.sp, color = VincentColors.Red, lineHeight = 17.sp,
                modifier = Modifier.padding(vertical = 8.dp),
            )
            if (showBackPhoto && label) {
                Spacer(Modifier.height(6.dp))
                Row(
                    Modifier.fillMaxWidth().height(44.dp).clip(RoundedCornerShape(12.dp))
                        .background(VincentColors.Surface2).border(1.dp, VincentColors.Border, RoundedCornerShape(12.dp))
                        .clickable(onClick = onCaptureBack),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    Text(stringResource(Res.string.add_photo_back), fontSize = 13.sp, fontWeight = FontWeight.W700, color = VincentColors.Accent)
                }
            }
        }

        Spacer(Modifier.height(10.dp))
        val onAction = if (label) onIdentify else (onScanBarcode ?: onIdentify)
        Row(
            Modifier.fillMaxWidth().height(50.dp).clip(RoundedCornerShape(14.dp))
                .background(if (busy) VincentColors.AccentSoft else VincentColors.Accent)
                .clickable(enabled = !busy, onClick = onAction),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
        ) {
            Icon(
                if (label) Icons.Filled.AutoAwesome else Icons.Filled.QrCodeScanner,
                contentDescription = null,
                tint = if (busy) VincentColors.Accent else Color.White, modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                if (label) stringResource(Res.string.add_live_scan) else stringResource(Res.string.add_barcode_scan),
                fontSize = 13.sp, fontWeight = FontWeight.W700, color = if (busy) VincentColors.Accent else Color.White,
            )
        }
    }
}

@Composable
private fun IdentifySummaryCard(
    bottle: Bottle,
    title: String,
    subtitle: String,
    priceLabel: String?,
    priceEstimating: Boolean,
    onEstimatePrice: () -> Unit,
    onSwitchToManual: () -> Unit,
) {
    val missingVintage = bottle.vintage.isBlank() || bottle.vintage == "NM"
    val missingPrice = (priceLabel == null) && bottle.price <= 0
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(VincentColors.Surface)
            .border(1.dp, VincentColors.Border, RoundedCornerShape(14.dp)).padding(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (bottle.thumbnailUri() != null) {
                BottleThumb(bottle, Modifier.size(width = 30.dp, height = 54.dp))
            } else {
                WineBottle(bottle.color, Modifier.size(width = 30.dp, height = 54.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = VincentColors.Accent, modifier = Modifier.size(12.dp))
                    Spacer(Modifier.width(5.dp))
                    Text(stringResource(Res.string.add_identified_ai), fontSize = 9.sp, fontWeight = FontWeight.W800, color = VincentColors.Accent)
                }
                Text(title, fontSize = 15.sp, fontWeight = FontWeight.W800, color = VincentColors.Fg, modifier = Modifier.padding(top = 3.dp))
                Text(subtitle, fontSize = 12.sp, color = VincentColors.Muted)
                if (priceLabel != null) {
                    Text(priceLabel, fontSize = 12.sp, fontWeight = FontWeight.W700, color = VincentColors.Green, modifier = Modifier.padding(top = 3.dp))
                }
                if (missingVintage || missingPrice) {
                    Text(
                        stringResource(Res.string.add_voice_missing),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.W700,
                        color = VincentColors.Red,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
            }
            Box(
                Modifier.size(36.dp).clip(RoundedCornerShape(10.dp)).background(VincentColors.Surface2)
                    .border(1.dp, VincentColors.Border, RoundedCornerShape(10.dp))
                    .clickable(onClick = onSwitchToManual),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Default.Edit, contentDescription = stringResource(Res.string.add_voice_switch_manual), tint = VincentColors.Accent, modifier = Modifier.size(16.dp))
            }
        }
        if (missingPrice) {
            Spacer(Modifier.height(8.dp))
            Row(
                Modifier.fillMaxWidth().height(40.dp).clip(RoundedCornerShape(10.dp))
                    .background(VincentColors.Surface2).border(1.dp, VincentColors.Border, RoundedCornerShape(10.dp))
                    .clickable(enabled = !priceEstimating, onClick = onEstimatePrice),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                if (priceEstimating) {
                    CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp, color = VincentColors.Accent)
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(Res.string.add_estimating_price), fontSize = 12.sp, color = VincentColors.Muted)
                } else {
                    Text(stringResource(Res.string.add_estimate_price), fontSize = 12.sp, fontWeight = FontWeight.W700, color = VincentColors.Accent)
                }
            }
        }
    }
}

@Composable
private fun CatalogueSuggestionRow(
    suggestions: List<WineSuggestion>,
    onPick: (WineSuggestion) -> Unit,
) {
    if (suggestions.isEmpty()) return
    Spacer(Modifier.height(8.dp))
    Text(
        stringResource(Res.string.add_catalogue_suggestions),
        fontSize = 11.sp,
        fontWeight = FontWeight.W600,
        color = VincentColors.Muted,
    )
    Spacer(Modifier.height(6.dp))
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        suggestions.forEach { s ->
            Column(
                Modifier.clip(RoundedCornerShape(10.dp)).background(VincentColors.Surface2)
                    .border(1.dp, VincentColors.Border, RoundedCornerShape(10.dp))
                    .clickable { onPick(s) }
                    .padding(horizontal = 10.dp, vertical = 8.dp),
            ) {
                Text(s.domain, fontSize = 12.sp, fontWeight = FontWeight.W700, color = VincentColors.Fg, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    listOf(s.appellation, s.vintage).filter { it.isNotBlank() }.joinToString(" · "),
                    fontSize = 10.sp,
                    color = VincentColors.Muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** A single message in the "complete by discussion" conversation. */
private data class VoiceChatMsg(val fromUser: Boolean, val text: String)

/** Editable fields surfaced on the voice summary. */
private enum class VoiceField { DOMAIN, APPELLATION, COLOR, VINTAGE, PRICE, AGING, ALCOHOL, SUGAR }

@Composable
private fun VoicePane(
    transcript: String,
    onTranscriptChange: (String) -> Unit,
    onDictationEnd: (String) -> Unit,
    parsed: Bottle?,
    effectivePrice: Int,
    priceSource: String?,
    errorMsg: String? = null,
    busy: Boolean = false,
    chat: List<VoiceChatMsg>,
    chatBusy: Boolean,
    suggestions: List<WineSuggestion> = emptyList(),
    priceEstimating: Boolean = false,
    onBottleChange: (Bottle) -> Unit,
    onPriceChange: (Int) -> Unit,
    onEstimatePrice: () -> Unit = {},
    onPickSuggestion: (WineSuggestion) -> Unit = {},
    onSendChat: (String) -> Unit,
    onSwitchToManual: () -> Unit,
) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (parsed == null) {
            SpeechTextInput(
                value = transcript,
                onValueChange = onTranscriptChange,
                onDictationEnd = onDictationEnd,
                placeholder = stringResource(Res.string.add_voice_placeholder),
                title = stringResource(Res.string.add_voice_title),
                subtitle = stringResource(Res.string.add_voice_subtitle),
            )
            Spacer(Modifier.height(14.dp))
            if (busy) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(color = VincentColors.Accent, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(10.dp))
                    Text(stringResource(Res.string.add_voice_analyzing), fontSize = 12.sp, color = VincentColors.Muted)
                }
            } else if (errorMsg != null) {
                Text(errorMsg, fontSize = 12.sp, color = VincentColors.Red, lineHeight = 17.sp, modifier = Modifier.fillMaxWidth())
            }
        } else {
            VoiceSummary(
                parsed = parsed,
                effectivePrice = effectivePrice,
                priceSource = priceSource,
                priceEstimating = priceEstimating,
                onBottleChange = onBottleChange,
                onPriceChange = onPriceChange,
                onEstimatePrice = onEstimatePrice,
                onSwitchToManual = onSwitchToManual,
            )
            CatalogueSuggestionRow(suggestions, onPickSuggestion)
            Spacer(Modifier.height(18.dp))
            VoiceDiscussion(messages = chat, busy = chatBusy, onSend = onSendChat)
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun VoiceSummary(
    parsed: Bottle,
    effectivePrice: Int,
    priceSource: String?,
    priceEstimating: Boolean = false,
    onBottleChange: (Bottle) -> Unit,
    onPriceChange: (Int) -> Unit,
    onEstimatePrice: () -> Unit = {},
    onSwitchToManual: () -> Unit,
) {
    var editing by remember { mutableStateOf<VoiceField?>(null) }

    fun missing(f: VoiceField): Boolean = when (f) {
        VoiceField.DOMAIN -> parsed.domain.isBlank()
        VoiceField.APPELLATION -> parsed.appellation.isBlank() || parsed.appellation == "—"
        VoiceField.COLOR -> false
        VoiceField.VINTAGE -> parsed.vintage.isBlank() || parsed.vintage == "NM"
        VoiceField.PRICE -> effectivePrice <= 0
        VoiceField.AGING -> parsed.agingPotential <= 0
        VoiceField.ALCOHOL -> parsed.alcoholLevel <= 0.0
        VoiceField.SUGAR -> false
    }
    val anyMissing = VoiceField.entries.any { missing(it) }

    fun toggle(f: VoiceField) { editing = if (editing == f) null else f }

    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = VincentColors.Accent, modifier = Modifier.size(13.dp))
                Spacer(Modifier.width(6.dp))
                Text(stringResource(Res.string.add_voice_summary_title), fontSize = 13.sp, fontWeight = FontWeight.W800, color = VincentColors.Fg)
            }
            // "Edit" → switch to the pre-filled manual entry.
            Row(
                Modifier.clip(RoundedCornerShape(10.dp)).background(VincentColors.Surface2)
                    .border(1.dp, VincentColors.Border, RoundedCornerShape(10.dp))
                    .clickable(onClick = onSwitchToManual).padding(horizontal = 11.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Filled.Edit, contentDescription = null, tint = VincentColors.Accent, modifier = Modifier.size(13.dp))
                Spacer(Modifier.width(6.dp))
                Text(stringResource(Res.string.add_voice_switch_manual), fontSize = 11.sp, fontWeight = FontWeight.W700, color = VincentColors.Accent)
            }
        }
        if (anyMissing) {
            Spacer(Modifier.height(6.dp))
            Text(
                stringResource(Res.string.add_voice_complete_hint),
                fontSize = 11.sp, color = VincentColors.Muted, lineHeight = 15.sp,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        SummaryRow(
            label = stringResource(Res.string.add_parsed_domain),
            value = parsed.domain,
            missing = missing(VoiceField.DOMAIN),
            editing = editing == VoiceField.DOMAIN,
            onToggle = { toggle(VoiceField.DOMAIN) },
        ) {
            InlineEditField(parsed.domain) { onBottleChange(parsed.copy(domain = it)) }
        }
        SummaryRow(
            label = stringResource(Res.string.add_parsed_appellation),
            value = parsed.appellation.takeIf { it.isNotBlank() && it != "—" }.orEmpty(),
            missing = missing(VoiceField.APPELLATION),
            editing = editing == VoiceField.APPELLATION,
            onToggle = { toggle(VoiceField.APPELLATION) },
        ) {
            InlineEditField(parsed.appellation.takeIf { it != "—" }.orEmpty()) { onBottleChange(parsed.copy(appellation = it)) }
        }
        SummaryRow(
            label = stringResource(Res.string.add_parsed_color),
            valueContent = { ColorTag(parsed.color) },
            missing = false,
            editing = editing == VoiceField.COLOR,
            onToggle = { toggle(VoiceField.COLOR) },
        ) {
            ChipRow("", WineColor.entries, parsed.color, { stringResource(it.label) }) {
                onBottleChange(parsed.copy(color = it)); editing = null
            }
        }
        SummaryRow(
            label = stringResource(Res.string.add_parsed_vintage),
            value = parsed.vintage.takeIf { it != "NM" && it.isNotBlank() }.orEmpty(),
            mono = true,
            missing = missing(VoiceField.VINTAGE),
            editing = editing == VoiceField.VINTAGE,
            onToggle = { toggle(VoiceField.VINTAGE) },
        ) {
            VintageQuickPicker(parsed.vintage, showLabel = false) {
                onBottleChange(parsed.copy(vintage = it.trim().ifBlank { "NM" }))
            }
        }
        SummaryRow(
            label = stringResource(Res.string.add_parsed_estimated_price),
            value = if (effectivePrice > 0) "≈ $effectivePrice €" + (priceSource?.let { " · $it" } ?: "") else "",
            missing = missing(VoiceField.PRICE),
            editing = editing == VoiceField.PRICE,
            onToggle = { toggle(VoiceField.PRICE) },
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                InlineEditField(effectivePrice.takeIf { it > 0 }?.toString().orEmpty(), numeric = true) {
                    onPriceChange(it.filter { c -> c.isDigit() }.toIntOrNull() ?: 0)
                }
                if (effectivePrice <= 0) {
                    Row(
                        Modifier.fillMaxWidth().height(40.dp).clip(RoundedCornerShape(10.dp))
                            .background(VincentColors.Surface2).border(1.dp, VincentColors.Border, RoundedCornerShape(10.dp))
                            .clickable(enabled = !priceEstimating, onClick = onEstimatePrice),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        if (priceEstimating) {
                            CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp, color = VincentColors.Accent)
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(Res.string.add_estimating_price), fontSize = 12.sp, color = VincentColors.Muted)
                        } else {
                            Text(stringResource(Res.string.add_estimate_price), fontSize = 12.sp, fontWeight = FontWeight.W700, color = VincentColors.Accent)
                        }
                    }
                }
            }
        }
        SummaryRow(
            label = stringResource(Res.string.add_parsed_aging_potential),
            value = if (parsed.agingPotential > 0) stringResource(Res.string.aging_potential_years, parsed.agingPotential) else "",
            missing = missing(VoiceField.AGING),
            editing = editing == VoiceField.AGING,
            onToggle = { toggle(VoiceField.AGING) },
        ) {
            InlineEditField(parsed.agingPotential.takeIf { it > 0 }?.toString().orEmpty(), numeric = true) {
                onBottleChange(parsed.copy(agingPotential = it.filter { c -> c.isDigit() }.toIntOrNull() ?: 0))
            }
        }
        SummaryRow(
            label = stringResource(Res.string.add_field_alcohol),
            value = if (parsed.alcoholLevel > 0.0) "${parsed.alcoholLevel} %" else "",
            missing = missing(VoiceField.ALCOHOL),
            editing = editing == VoiceField.ALCOHOL,
            onToggle = { toggle(VoiceField.ALCOHOL) },
        ) {
            InlineEditField(parsed.alcoholLevel.takeIf { it > 0.0 }?.toString().orEmpty(), numeric = true) {
                onBottleChange(parsed.copy(alcoholLevel = it.replace(',', '.').toDoubleOrNull() ?: 0.0))
            }
        }
        SummaryRow(
            label = stringResource(Res.string.add_field_sugar),
            valueContent = { Text(stringResource(parsed.sugarLevel.label), fontSize = 13.sp, fontWeight = FontWeight.W700, color = VincentColors.Fg) },
            missing = false,
            editing = editing == VoiceField.SUGAR,
            onToggle = { toggle(VoiceField.SUGAR) },
        ) {
            ChipRow("", fr.geoking.vincent.model.SugarLevel.entries, parsed.sugarLevel, { stringResource(it.label) }) {
                onBottleChange(parsed.copy(sugarLevel = it)); editing = null
            }
        }
        if (parsed.grapes.isNotEmpty()) {
            SummaryRow(
                label = stringResource(Res.string.detail_grapes),
                value = parsed.grapes.joinToString(", "),
                missing = false,
                editing = false,
                onToggle = {},
            ) {}
        }
    }
}

@Composable
private fun SummaryRow(
    label: String,
    missing: Boolean,
    editing: Boolean,
    onToggle: () -> Unit,
    value: String = "",
    mono: Boolean = false,
    valueContent: (@Composable () -> Unit)? = null,
    editor: @Composable () -> Unit,
) {
    Column(
        Modifier.fillMaxWidth().padding(top = 8.dp).clip(RoundedCornerShape(11.dp))
            .background(VincentColors.Surface)
            .border(1.dp, if (editing) VincentColors.Accent else VincentColors.Border, RoundedCornerShape(11.dp))
            .padding(horizontal = 13.dp, vertical = 11.dp),
    ) {
        Row(
            Modifier.fillMaxWidth().clickable(onClick = onToggle),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(label, fontSize = 11.sp, color = VincentColors.Muted, fontWeight = FontWeight.W600)
            when {
                editing -> Icon(Icons.Filled.Check, contentDescription = stringResource(Res.string.add_voice_field_done), tint = VincentColors.Accent, modifier = Modifier.size(16.dp))
                missing -> Text(stringResource(Res.string.add_voice_missing), fontSize = 12.sp, fontWeight = FontWeight.W700, color = VincentColors.Red)
                valueContent != null -> valueContent()
                mono -> Text(value, style = MonoNumber, color = VincentColors.Fg)
                else -> Text(value, fontSize = 13.sp, fontWeight = FontWeight.W700, color = VincentColors.Fg)
            }
        }
        if (editing) {
            Spacer(Modifier.height(8.dp))
            editor()
        }
    }
}

@Composable
private fun InlineEditField(initial: String, numeric: Boolean = false, onChange: (String) -> Unit) {
    var text by remember { mutableStateOf(initial) }
    OutlinedTextField(
        value = text,
        onValueChange = { text = it; onChange(it) },
        singleLine = true,
        keyboardOptions = if (numeric) KeyboardOptions(keyboardType = KeyboardType.Number) else KeyboardOptions.Default,
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun VoiceDiscussion(
    messages: List<VoiceChatMsg>,
    busy: Boolean,
    onSend: (String) -> Unit,
) {
    var draft by remember { mutableStateOf("") }
    var listening by remember { mutableStateOf(false) }
    val startDictation = rememberDictation(
        onText = { draft = it },
        onLevel = {},
        onListening = { listening = it },
    )

    Column(Modifier.fillMaxWidth()) {
        Text(
            stringResource(Res.string.add_voice_discuss_title),
            fontSize = 11.sp, color = VincentColors.Muted, fontWeight = FontWeight.W600,
            modifier = Modifier.padding(bottom = 2.dp).fillMaxWidth(),
        )
        messages.forEach { ChatBubble(it) }
        if (busy) {
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(color = VincentColors.Accent, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(Res.string.add_voice_analyzing), fontSize = 12.sp, color = VincentColors.Muted)
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedTextField(
                value = draft,
                onValueChange = { draft = it },
                singleLine = true,
                placeholder = { Text(stringResource(Res.string.add_voice_discuss_placeholder), fontSize = 12.sp) },
                modifier = Modifier.weight(1f),
            )
            Box(
                Modifier.size(48.dp).clip(RoundedCornerShape(12.dp))
                    .background(if (listening) VincentColors.Accent else VincentColors.AccentSoft)
                    .clickable(enabled = !busy, onClick = startDictation),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Filled.Mic,
                    contentDescription = stringResource(Res.string.ui_speech_speak),
                    tint = if (listening) Color.White else VincentColors.Accent,
                    modifier = Modifier.size(20.dp),
                )
            }
            val canSend = draft.isNotBlank() && !busy
            Box(
                Modifier.size(48.dp).clip(RoundedCornerShape(12.dp))
                    .background(if (canSend) VincentColors.Accent else VincentColors.Surface2)
                    .clickable(enabled = canSend) { onSend(draft.trim()); draft = "" },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.AutoMirrored.Filled.Send,
                    contentDescription = stringResource(Res.string.add_voice_send),
                    tint = if (canSend) Color.White else VincentColors.Faint,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

@Composable
private fun ChatBubble(msg: VoiceChatMsg) {
    Row(
        Modifier.fillMaxWidth().padding(top = 6.dp),
        horizontalArrangement = if (msg.fromUser) Arrangement.End else Arrangement.Start,
    ) {
        Text(
            msg.text,
            fontSize = 12.5.sp,
            lineHeight = 17.sp,
            color = if (msg.fromUser) Color.White else VincentColors.Fg,
            modifier = Modifier
                .clip(RoundedCornerShape(12.dp))
                .background(if (msg.fromUser) VincentColors.Accent else VincentColors.Surface)
                .then(if (msg.fromUser) Modifier else Modifier.border(1.dp, VincentColors.Border, RoundedCornerShape(12.dp)))
                .padding(horizontal = 12.dp, vertical = 8.dp),
        )
    }
}
