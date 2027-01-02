package fr.geoking.vincent.ai

/**
 * Accumulates OCR frames for a guided live scan, tracks per-frame field evidence,
 * auto-finishes only when key fields are validated with coherent text, and resets
 * when the bottle changes.
 *
 * Pure common code — the Android camera layer feeds [acceptFrame] / [acceptStill].
 *
 * Validation requires enough *distinct frames* that each independently support the
 * same value (not repeats of the cumulative merge). Free text also needs
 * [LabelTextPlausibility]; appellation / grape need a dictionary hit; vintage a
 * plausible year. Conflicting or vanished evidence clears validation.
 *
 * Dictionary: when [dictionary] is null (the default), each parse calls
 * [WineLabelDictionary.peek] so a late [WineLabelDictionary.load] is picked up.
 * Do not capture peek() once at construction — the live-scan UI creates the
 * session in `remember` before `load()` finishes.
 */
class LabelScanSession(
    private val dictionary: WineLabelDictionary? = null,
    private val minStableHits: Int = 3,
    private val minFramesBeforeAutoFinish: Int = 4,
    private val bottleChangeDelta: Float = 0.72f,
    /** Consecutive high-delta frames required before treating a bottle change as real. */
    private val bottleChangeConfirmFrames: Int = 3,
    /** Distinct frames supporting a rival value before dropping VALIDATED → TO_CONFIRM. */
    private val minContradictionHits: Int = 3,
    /** Rival must lead the incumbent by this many frame hits before replacing the display. */
    private val displayReplaceMargin: Int = 2,
    private val maxKeptFrames: Int = 24,
) {
    /** Live peek when no fixed dictionary was injected (production + most tests). */
    private fun resolveDictionary(): WineLabelDictionary? =
        dictionary ?: WineLabelDictionary.peek()
    private val frames = ArrayDeque<OcrResult>()
    /** Folded value → frame indices that independently supported it. */
    private val evidence = mutableMapOf<StableField, MutableMap<String, MutableSet<Int>>>()
    /** Display string (raw) for the current leading candidate per field. */
    private val displayRaw = mutableMapOf<StableField, String>()
    /** Best raw spelling seen for each folded evidence key (for sticky display swaps). */
    private val rawByFold = mutableMapOf<StableField, MutableMap<String, String>>()
    private val validated = mutableSetOf<StableField>()
    /** Fields with sustained rival evidence (not a single blip). */
    private val contradicted = mutableSetOf<StableField>()
    /** Why a field is not validated (debug overlay). */
    private val notValidatedReason = mutableMapOf<StableField, String>()

    /** Fingerprint of the bottle we are currently scanning (not the previous frame alone). */
    private var baselineFingerprint: Set<String> = emptySet()
    private var bottleChangeStreak: Int = 0
    /** Frames that looked like a possible bottle change; replayed if the same bottle continues. */
    private val pendingChangeFrames = ArrayDeque<PendingScanFrame>()
    private var lastResetReason: String = ""
    private var acceptedCount: Int = 0
    private var bestFrameScore: Float = -1f
    private var finished: Boolean = false
    private var stillShot: Boolean = false
    private var lastActivity: ScanActivity = ScanActivity.IDLE
    private var lastOcrLines: List<Pair<String, Float>> = emptyList()
    private var lastSharpness: Float = 0f
    private var lastBrightness: Float = 0f
    private var lastGlare: Float = 0f
    private var framesAnalysed: Int = 0
    private var framesSkippedBlurry: Int = 0
    /** Fingerprint of evidence+display after last learning frame. */
    private var lastLearningSignature: String = ""
    /** Consecutive accepted frames that taught nothing new. */
    private var plateauStreak: Int = 0
    /** Frames with no new evidence before [validatedReady] may fire on a plateau. */
    private val plateauFramesNeeded: Int = 3
    private val barcodeStabilizer = BarcodeStabilizer(minStableHits = minStableHits)

    var merged: OcrResult = OcrResult("")
        private set
    var fields: WineLabelFields = WineLabelFields()
        private set
    var bestFrameJpeg: ByteArray? = null
        private set
    var bestFrameIndex: Int = -1
        private set
    var guidance: ScanGuidance = ScanGuidance()
        private set

    val stableFields: Set<StableField> get() = validated.toSet()
    val frameCount: Int get() = acceptedCount
    val isFinished: Boolean get() = finished
    val currentBestScore: Float get() = bestFrameScore
    val activity: ScanActivity get() = lastActivity
    /** Frozen EAN/UPC once the same valid code is seen on enough frames. */
    val stableEan: String? get() = barcodeStabilizer.stableEan

    /** Feed a raw barcode reading from the current camera frame (may be null). */
    fun acceptBarcode(raw: String?): String? {
        if (finished) return barcodeStabilizer.stableEan
        return barcodeStabilizer.accept(raw)
    }

    /** Platform reports a blurry frame that was skipped before OCR. */
    fun noteBlurrySkip(nowMs: Long = 0L): LabelScanProgress {
        if (finished) return progress()
        framesSkippedBlurry++
        lastActivity = ScanActivity.SKIPPED_BLURRY
        guidance.update(
            FrameMetrics(
                sharpness = FrameMetrics.BLUR_THRESHOLD * 0.5f,
                lineCount = merged.lines.size,
            ),
            nowMs,
        )
        // Blurry / missed frames must not erase display or validation.
        return progress()
    }

    /** Snapshot for the optional on-device debug overlay (built only when requested). */
    fun debugSnapshot(
        ocrMs: Long = -1L,
        outlineSource: OutlineSource = OutlineSource.NONE,
        mappingDebug: String = "",
        autoCaptureDecision: String = "",
    ): ScanDebugSnapshot {
        val fieldDebug = StableField.entries.associateWith { field ->
            val byValue = evidence[field].orEmpty()
            val candidates = byValue.entries
                .sortedByDescending { it.value.size }
                .take(4)
                .map { (fold, frames) ->
                    ScanDebugCandidate(
                        folded = fold,
                        votes = frames.size,
                        display = displayRaw[field]?.takeIf { WineLabelNormalizer.fold(it) == fold }.orEmpty(),
                    )
                }
            val reading = readingOf(field)
            ScanDebugField(
                status = reading.status,
                value = reading.value,
                candidates = candidates,
                notValidatedReason = notValidatedReason[field]
                    ?: when {
                        reading.status == FieldReadingStatus.VALIDATED -> ""
                        reading.value.isBlank() -> "no_reading"
                        !canValidate(field, reading.value, WineLabelNormalizer.fold(reading.value)) ->
                            validationBlockReason(field, reading.value)
                        (byValue[WineLabelNormalizer.fold(reading.value)]?.size ?: 0) < minStableHits ->
                            "need_${minStableHits}_frames"
                        else -> ""
                    },
            )
        }
        return ScanDebugSnapshot(
            framesAnalysed = framesAnalysed,
            framesSkippedBlurry = framesSkippedBlurry,
            ocrMs = ocrMs,
            sharpness = lastSharpness,
            brightness = lastBrightness,
            glare = lastGlare,
            lineCount = lastOcrLines.size,
            lastOcrLines = lastOcrLines,
            fields = fieldDebug,
            lastResetReason = lastResetReason,
            dictionaryLoaded = resolveDictionary() != null,
            bottleChangeStreak = bottleChangeStreak,
            outlineSource = outlineSource,
            mappingDebug = mappingDebug,
            autoCaptureDecision = autoCaptureDecision,
            validatedReady = validatedReady(),
        )
    }

    /** Platform reports analysis is in flight (OCR running). */
    fun noteAnalyzing(): LabelScanProgress {
        if (finished) return progress()
        if (lastActivity == ScanActivity.IDLE || lastActivity == ScanActivity.SKIPPED_BLURRY) {
            lastActivity = ScanActivity.ANALYZING
        }
        return progress()
    }

    /**
     * Merge outline / capture hints into [ScanGuidance] without consuming an OCR frame.
     * Called from the camera layer when the label hull is cut off or a hold-still capture runs.
     */
    fun noteOverlayHints(
        cutOff: Boolean = false,
        holdForCapture: Boolean = false,
        nowMs: Long = 0L,
    ): LabelScanProgress {
        if (finished) return progress()
        guidance.update(
            FrameMetrics(
                sharpness = lastSharpness,
                brightness = lastBrightness,
                glareRatio = lastGlare,
                lineCount = lastOcrLines.size,
            ),
            nowMs = nowMs,
            labelCutOff = cutOff,
            holdForCapture = holdForCapture,
        )
        return progress()
    }

    fun progress(): LabelScanProgress = LabelScanProgress(
        domain = readingOf(StableField.DOMAIN),
        appellation = readingOf(StableField.APPELLATION),
        vintage = readingOf(StableField.VINTAGE),
        cuvee = readingOf(StableField.CUVEE),
        grape = readingOf(StableField.GRAPE),
        frameCount = acceptedCount,
        hint = guidance.hint(),
        fields = fields,
        finished = finished,
        validatedReady = validatedReady(),
        reviewFields = reviewFields(),
        activity = lastActivity,
        ean = barcodeStabilizer.stableEan,
    )

    /**
     * Feed one analysed camera frame.
     *
     * [jpegProvider] is invoked only when this frame would become the new best
     * bottle photo, so callers can avoid encoding every analysed frame.
     */
    fun acceptFrame(
        ocr: OcrResult,
        metrics: FrameMetrics,
        jpegProvider: (() -> ByteArray?)? = null,
        nowMs: Long = 0L,
    ): LabelScanProgress {
        if (finished) return progress()
        lastSharpness = metrics.sharpness
        lastBrightness = metrics.brightness
        lastGlare = metrics.glareRatio
        if (ocr.isBlank && ocr.lines.isEmpty()) {
            guidance.update(metrics.copy(lineCount = 0), nowMs)
            lastActivity = when {
                metrics.sharpness < FrameMetrics.BLUR_THRESHOLD -> ScanActivity.SKIPPED_BLURRY
                else -> ScanActivity.NO_TEXT
            }
            // Absence alone never erases display or validation.
            return progress()
        }

        framesAnalysed++
        lastOcrLines = ocr.lines.take(12).map { it.text to it.confidence }

        val frameParsed = WineLabelParser.parseLines(ocr.lines, dictionary = resolveDictionary())
        val fingerprint = fingerprint(ocr)

        if (isBottleChangeCandidate(fingerprint, ocr, frameParsed)) {
            // Capture JPEG now: this frame may be replayed after the camera proxy is closed.
            pendingChangeFrames.addLast(
                PendingScanFrame(ocr, metrics, jpegProvider?.invoke(), nowMs),
            )
            bottleChangeStreak = pendingChangeFrames.size
            if (pendingChangeFrames.size >= bottleChangeConfirmFrames) {
                val pending = pendingChangeFrames.toList()
                pendingChangeFrames.clear()
                bottleChangeStreak = 0
                if (pendingAgreeOnOtherIdentity(pending)) {
                    reset(
                        keepGuidance = true,
                        reason = "sustained_bottle_change streak=${pending.size}",
                    )
                    for (frame in pending) {
                        ingestAcceptedFrame(frame)
                    }
                    val lastFp = fingerprint(pending.last().ocr)
                    if (lastFp.isNotEmpty()) baselineFingerprint = lastFp
                } else {
                    // Different-looking frames that do not agree on another identity:
                    // still the same bottle — keep their evidence.
                    for (frame in pending) {
                        ingestAcceptedFrame(frame)
                    }
                    if (fingerprint.isNotEmpty()) baselineFingerprint = fingerprint
                }
            } else {
                guidance.update(metrics.copy(lineCount = ocr.lines.size), nowMs)
                lastActivity = ScanActivity.READING
                return progress()
            }
        } else {
            if (pendingChangeFrames.isNotEmpty()) {
                val pending = pendingChangeFrames.toList()
                pendingChangeFrames.clear()
                bottleChangeStreak = 0
                for (frame in pending) {
                    ingestAcceptedFrame(frame)
                }
            }
            ingestAcceptedFrame(
                PendingScanFrame(ocr, metrics, jpeg = null, nowMs),
                jpegProvider = jpegProvider,
            )
            if (fingerprint.isNotEmpty()) {
                baselineFingerprint = fingerprint
            }
        }

        // GK-53: do not open the form on validation alone — Android waits for a
        // sharp/steady auto-capture (or the user taps "Use this" / still / gallery).
        return progress()
    }

    /**
     * Key fields validated under GK-52 rules. The camera layer may auto-capture
     * only when this is true **and** [AutoCaptureGate] reports READY.
     */
    fun isValidatedReady(): Boolean = validatedReady()

    /**
     * Called after a successful auto-capture (or when falling back to the best
     * analysed JPEG). Sets [finished], stores [jpeg] as the label photo when non-null,
     * and freezes form fields from the live validated readings.
     */
    fun markCaptureComplete(jpeg: ByteArray? = null): LabelScanProgress {
        if (jpeg != null) {
            bestFrameJpeg = jpeg
            bestFrameScore = Float.MAX_VALUE
            bestFrameIndex = acceptedCount
        }
        finished = true
        fields = fields.withDisplayOverrides(displayRaw, validated)
        fields = fieldsForForm()
        lastActivity = ScanActivity.READING
        return progress()
    }

    /** Convenience for tests that already have JPEG bytes. */
    fun acceptFrame(
        ocr: OcrResult,
        metrics: FrameMetrics,
        jpeg: ByteArray?,
        nowMs: Long = 0L,
    ): LabelScanProgress = acceptFrame(
        ocr = ocr,
        metrics = metrics,
        jpegProvider = jpeg?.let { bytes -> { bytes } },
        nowMs = nowMs,
    )

    /** Still-photo / gallery path: one-shot into the same session APIs. */
    fun acceptStill(ocr: OcrResult, jpeg: ByteArray? = null): LabelScanProgress {
        stillShot = true
        val metrics = FrameMetrics(
            brightness = 0.5f,
            glareRatio = 0f,
            sharpness = 1f,
            meanRelativeHeight = ocr.lines.map { it.relativeHeight }.averageOrZero(),
            lineCount = ocr.lines.size,
            textCoverage = 0.2f,
        )
        return acceptFrame(ocr, metrics, jpeg)
    }

    /** User tapped "Use this" — freeze current merge even if not fully stable. */
    fun forceFinish(): LabelScanProgress {
        finished = true
        if (pendingChangeFrames.isNotEmpty()) {
            val pending = pendingChangeFrames.toList()
            pendingChangeFrames.clear()
            bottleChangeStreak = 0
            for (frame in pending) {
                ingestAcceptedFrame(frame)
            }
        }
        if (frames.isNotEmpty()) {
            merged = OcrFrameMerger.merge(frames.toList())
            fields = WineLabelParser.parseLines(merged.lines, dictionary = resolveDictionary())
                .let { if (it.rawText.isBlank()) it.copy(rawText = merged.fullText) else it }
                .withOcrDigitAlternatives()
        }
        // Live display is the source of truth for the form.
        fields = fields.withDisplayOverrides(displayRaw, validated)
        fields = fieldsForForm()
        return progress()
    }

    fun reset(keepGuidance: Boolean = false, reason: String = "manual") {
        frames.clear()
        evidence.clear()
        displayRaw.clear()
        rawByFold.clear()
        validated.clear()
        contradicted.clear()
        notValidatedReason.clear()
        baselineFingerprint = emptySet()
        bottleChangeStreak = 0
        pendingChangeFrames.clear()
        lastResetReason = reason
        acceptedCount = 0
        bestFrameScore = -1f
        bestFrameJpeg = null
        bestFrameIndex = -1
        finished = false
        stillShot = false
        lastActivity = ScanActivity.IDLE
        lastOcrLines = emptyList()
        lastLearningSignature = ""
        plateauStreak = 0
        framesAnalysed = 0
        framesSkippedBlurry = 0
        merged = OcrResult("")
        fields = WineLabelFields()
        barcodeStabilizer.reset()
        if (!keepGuidance) guidance = ScanGuidance()
    }

    /** Preview whether [ocr]/[metrics] would beat the current best photo score. */
    fun wouldImproveBestPhoto(ocr: OcrResult, metrics: FrameMetrics): Boolean {
        val parsed = WineLabelParser.parseLines(ocr.lines, dictionary = resolveDictionary())
        return frameScore(ocr, metrics, parsed) >= bestFrameScore
    }

    fun reviewFields(): Set<String> = buildSet {
        fun maybe(field: StableField, key: String, value: String) {
            if (value.isBlank() || value == "NM") return
            if (field !in validated) add(key)
        }
        maybe(StableField.DOMAIN, "domain", fields.domain.value)
        maybe(StableField.CUVEE, "cuvee", fields.cuvee.value)
        maybe(StableField.APPELLATION, "appellation", fields.appellation.value)
        maybe(StableField.VINTAGE, "vintage", fields.vintage.value)
        if (fields.grapes.isNotEmpty() && StableField.GRAPE !in validated) add("grapes")
        if (fields.region.value.isNotBlank() && fields.region.confidence <= FieldConfidence.MEDIUM) {
            // Region is dictionary-deduced from appellation; flag when appellation unvalidated.
            if (StableField.APPELLATION !in validated) add("region")
        }
        if (fields.colorHint.value.isNotBlank() && fields.colorHint.needsReview) add("color")
    }

    private fun readingOf(field: StableField): FieldReading {
        val value = displayRaw[field].orEmpty().ifBlank {
            when (field) {
                StableField.DOMAIN -> fields.domain.value
                StableField.APPELLATION -> fields.appellation.value
                StableField.VINTAGE -> fields.vintage.value.takeIf { it != "NM" }.orEmpty()
                StableField.CUVEE -> fields.cuvee.value
                StableField.GRAPE -> fields.grapes.firstOrNull().orEmpty()
            }
        }
        val status = when {
            field in validated -> FieldReadingStatus.VALIDATED
            value.isNotBlank() && value != "NM" -> FieldReadingStatus.TO_CONFIRM
            else -> FieldReadingStatus.SEARCHING
        }
        return FieldReading(
            status = status,
            value = if (value == "NM") "" else value,
            contradicted = field in contradicted,
        )
    }

    private fun recordFrameEvidence(frameIndex: Int, parsed: WineLabelFields) {
        fun add(field: StableField, raw: String, minConf: FieldConfidence, conf: FieldConfidence) {
            val v = raw.trim()
            if (v.isEmpty() || v == "NM") return
            if (conf < minConf) return
            val key = WineLabelNormalizer.fold(v)
            if (key.isEmpty()) return
            val byValue = evidence.getOrPut(field) { mutableMapOf() }
            // Merge near-identical OCR keys (LA LOUI / LA LOUVIERE / CHATEAV) into one
            // bucket. Refuse to merge digit-garbage into a clean key. Domaine Alpha vs
            // Domaine Beta must stay distinct rivals.
            val mergeInto = byValue.keys.firstOrNull { existing ->
                existing != key &&
                    sameReading(existing, key) &&
                    !LabelTextPlausibility.hasDigitInsideWord(v) &&
                    !LabelTextPlausibility.hasDigitInsideWord(existing)
            }
            val storeKey = when {
                mergeInto == null -> key
                // Prefer the longer coherent fold as the canonical evidence key.
                key.replace(" ", "").length > mergeInto.replace(" ", "").length -> {
                    val hits = byValue.remove(mergeInto) ?: mutableSetOf()
                    byValue.getOrPut(key) { mutableSetOf() }.addAll(hits)
                    val raws = rawByFold.getOrPut(field) { mutableMapOf() }
                    raws[mergeInto]?.let { old ->
                        if (raws[key] == null || old.length > raws[key]!!.length) {
                            // keep longer raw under the new key below
                        }
                        raws.remove(mergeInto)
                    }
                    key
                }
                else -> mergeInto
            }
            byValue.getOrPut(storeKey) { mutableSetOf() }.add(frameIndex)
            val raws = rawByFold.getOrPut(field) { mutableMapOf() }
            val prevRaw = raws[storeKey]
            val plausible = LabelTextPlausibility.isPlausibleFreeText(v) ||
                field == StableField.VINTAGE ||
                field == StableField.APPELLATION ||
                field == StableField.GRAPE
            if (plausible && (prevRaw == null || v.length > prevRaw.length)) {
                raws[storeKey] = v
            } else if (prevRaw == null) {
                raws[storeKey] = v
            }
            // Display is sticky but upgrades to a longer *plausible* compatible reading.
            // Never let digit-garbage OCR (…VIÈRE0U) replace a clean estate name.
            // Once validated, freeze the folded identity (same-fold raw polish only).
            val current = displayRaw[field]
            if (current == null) {
                displayRaw[field] = v
            } else if (WineLabelNormalizer.fold(current) == storeKey || sameReading(current, v)) {
                val currentOk = LabelTextPlausibility.isPlausibleFreeText(current) ||
                    field == StableField.VINTAGE ||
                    field == StableField.APPELLATION
                val nextOk = LabelTextPlausibility.isPlausibleFreeText(v) ||
                    field == StableField.VINTAGE ||
                    field == StableField.APPELLATION
                val sameFold = WineLabelNormalizer.fold(current) == WineLabelNormalizer.fold(v)
                when {
                    field in validated && sameFold && nextOk && v.length > current.length ->
                        displayRaw[field] = v
                    field in validated -> Unit
                    nextOk && !currentOk -> displayRaw[field] = v
                    nextOk && v.length > current.length -> displayRaw[field] = v
                    nextOk && WineLabelNormalizer.isMoreCompleteReading(current, v) ->
                        displayRaw[field] = v
                }
            }
        }

        add(StableField.DOMAIN, parsed.domain.value, FieldConfidence.MEDIUM, parsed.domain.confidence)
        add(StableField.APPELLATION, parsed.appellation.value, FieldConfidence.MEDIUM, parsed.appellation.confidence)
        add(StableField.VINTAGE, parsed.vintage.value, FieldConfidence.MEDIUM, parsed.vintage.confidence)
        add(StableField.CUVEE, parsed.cuvee.value, FieldConfidence.LOW, parsed.cuvee.confidence)
        if (parsed.grapes.isNotEmpty()) {
            add(StableField.GRAPE, parsed.grapes.first(), FieldConfidence.MEDIUM, parsed.grapesConfidence)
        }
        reconcileDomainAndCuvee()
    }

    /**
     * The same estate name must never be both domaine and cuvée. Prefer domaine;
     * keep the longer coherent spelling. Truncated fragments ("LA LOUI") yield to
     * the full name when both sides are compatible.
     */
    private fun reconcileDomainAndCuvee() {
        val domain = displayRaw[StableField.DOMAIN].orEmpty().ifBlank { fields.domain.value }
        val cuvee = displayRaw[StableField.CUVEE].orEmpty().ifBlank { fields.cuvee.value }
        if (cuvee.isBlank() || cuvee == "NM") return
        // Clear cuvee when it duplicates the domaine, or when the merged parse still
        // carries the estate name as cuvée after display was upgraded.
        val same = domain.isNotBlank() && domain != "NM" && sameReading(domain, cuvee)
        val cuveeIsDomainFragment = domain.isNotBlank() &&
            WineLabelNormalizer.foldWords(domain).any { dw ->
                dw.length >= 4 && (
                    WineLabelNormalizer.fuzzyMatch(dw, cuvee) ||
                        WineLabelNormalizer.foldWords(cuvee).any { cw ->
                            cw.length >= 4 && (
                                WineLabelNormalizer.fuzzyMatch(dw, cw) ||
                                    WineLabelNormalizer.foldOcr(dw) == WineLabelNormalizer.foldOcr(cw) ||
                                    (dw.length >= 5 && cw.length >= 5 && levenshteinAtMost(
                                        WineLabelNormalizer.foldOcr(dw),
                                        WineLabelNormalizer.foldOcr(cw),
                                        2,
                                    ))
                            )
                        }
                    )
            }
        if (!same && !cuveeIsDomainFragment) return
        // Prefer the more complete estate spelling — never shrink "CHÂTEAU LA LOUVIÈRE"
        // down to the cuvée fragment "LA LOUVIÈRE" just because reconcile fired.
        // Once domaine is validated, keep its folded identity stable (no flicker).
        val best = when {
            StableField.DOMAIN in validated && domain.isNotBlank() -> domain
            domain.isBlank() -> cuvee
            !LabelTextPlausibility.isPlausibleFreeText(domain) &&
                LabelTextPlausibility.isPlausibleFreeText(cuvee) -> cuvee
            WineLabelNormalizer.isMoreCompleteReading(domain, cuvee) &&
                LabelTextPlausibility.isPlausibleFreeText(cuvee) -> cuvee
            WineLabelNormalizer.isMoreCompleteReading(cuvee, domain) &&
                LabelTextPlausibility.isPlausibleFreeText(domain) -> domain
            cuvee.length > domain.length &&
                LabelTextPlausibility.isPlausibleFreeText(cuvee) &&
                WineLabelNormalizer.foldWords(cuvee).size >= WineLabelNormalizer.foldWords(domain).size -> cuvee
            else -> domain
        }
        if (StableField.DOMAIN !in validated || displayRaw[StableField.DOMAIN].isNullOrBlank()) {
            displayRaw[StableField.DOMAIN] = best
        }
        displayRaw.remove(StableField.CUVEE)
        validated.remove(StableField.CUVEE)
        contradicted.remove(StableField.CUVEE)
        notValidatedReason.remove(StableField.CUVEE)
        val cuveeEv = evidence.remove(StableField.CUVEE)
        if (cuveeEv != null) {
            val domainEv = evidence.getOrPut(StableField.DOMAIN) { mutableMapOf() }
            for ((fold, frames) in cuveeEv) {
                val target = domainEv.keys.firstOrNull { sameReading(it, fold) } ?: fold
                domainEv.getOrPut(target) { mutableSetOf() }.addAll(frames)
            }
        }
        rawByFold.remove(StableField.CUVEE)
        fields = fields.copy(cuvee = ParsedField(), domain = fields.domain.copy(value = best))
    }

    private fun recomputeValidation() {
        contradicted.clear()
        notValidatedReason.clear()
        for (field in StableField.entries) {
            val byValue = evidence[field].orEmpty()
            if (byValue.isEmpty()) {
                // Absence never clears display or validation.
                if (displayRaw[field].isNullOrBlank()) syncDisplayFromFields(field)
                if (field !in validated) {
                    notValidatedReason[field] = "no_evidence"
                }
                continue
            }
            val ranked = byValue.entries.sortedByDescending { it.value.size }
            val best = ranked.first()
            val incumbentFold = displayRaw[field]?.let { WineLabelNormalizer.fold(it) }.orEmpty()
            fun evidenceRaw(fold: String): String =
                rawByFold[field]?.get(fold).orEmpty().ifBlank { fold }
            fun compatible(fold: String): Boolean =
                fold == incumbentFold ||
                    (incumbentFold.isNotBlank() && sameReading(incumbentFold, fold)) ||
                    isSameBottleMisjoin(field, fold)

            // Hits for the sticky display include sameReading-compatible buckets
            // (LA LOUVIÈRE ↔ CHÂTEAU LA LOUVIÈRE) so a fragment never rivals the estate.
            val incumbentHits = if (incumbentFold.isEmpty()) {
                0
            } else {
                byValue.entries.filter { compatible(it.key) }.sumOf { it.value.size }
                    .coerceAtLeast(byValue[incumbentFold]?.size ?: 0)
            }
            val rival = ranked.firstOrNull { (fold, _) ->
                !compatible(fold) && canValidate(field, evidenceRaw(fold), fold)
            }
            val rivalRaw = rival?.let { evidenceRaw(it.key) }.orEmpty()

            // Sustained contradiction: rival has enough distinct frames and at least ties incumbent.
            // Implausible OCR (digits in words, unknown appellation, …) never un-validates a good reading.
            val sustainedRival = rival != null &&
                rival.value.size >= minContradictionHits &&
                rival.value.size >= maxOf(incumbentHits, 1)

            if (sustainedRival) {
                contradicted += field
                if (field in validated) {
                    validated -= field
                }
            }

            val bestValidatable = ranked.firstOrNull { (fold, _) ->
                canValidate(field, evidenceRaw(fold), fold)
            }

            // Replace displayed value only when another reading clearly wins.
            // Never install digit-garbage as the live identity.
            val canReplaceDisplay = field !in validated && (
                incumbentFold.isEmpty() ||
                    (bestValidatable != null &&
                        !compatible(bestValidatable.key) &&
                        bestValidatable.value.size >= minContradictionHits &&
                        bestValidatable.value.size >= incumbentHits + displayReplaceMargin)
                )

            if (canReplaceDisplay && bestValidatable != null && !compatible(bestValidatable.key)) {
                val fromFields = fieldValue(fields, field)
                val fromEvidence = evidenceRaw(bestValidatable.key)
                displayRaw[field] = when {
                    WineLabelNormalizer.fold(fromFields) == bestValidatable.key &&
                        fromFields.isNotBlank() -> fromFields
                    fromEvidence.isNotBlank() -> fromEvidence
                    else -> bestValidatable.key
                }
            } else if (incumbentFold.isEmpty() && bestValidatable != null) {
                val fromEvidence = evidenceRaw(bestValidatable.key)
                val fromFields = fieldValue(fields, field)
                displayRaw[field] = when {
                    fromEvidence.isNotBlank() -> fromEvidence
                    WineLabelNormalizer.fold(fromFields) == bestValidatable.key &&
                        fromFields.isNotBlank() -> fromFields
                    else -> displayRaw[field]
                }?.takeIf { it.isNotBlank() } ?: fromEvidence
            } else if (
                field !in validated &&
                incumbentFold.isNotBlank() &&
                bestValidatable != null &&
                compatible(bestValidatable.key)
            ) {
                // Before validation only: upgrade sticky display to a longer coherent spelling.
                val upgraded = evidenceRaw(bestValidatable.key)
                val current = displayRaw[field].orEmpty()
                if (upgraded.isNotBlank() &&
                    (WineLabelNormalizer.isMoreCompleteReading(current, upgraded) ||
                        (LabelTextPlausibility.isPlausibleFreeText(upgraded) &&
                            !LabelTextPlausibility.isPlausibleFreeText(current) &&
                            sameReading(current, upgraded)))
                ) {
                    displayRaw[field] = upgraded
                }
            }

            val displayFold = WineLabelNormalizer.fold(displayRaw[field].orEmpty())
            val hits = if (displayFold.isEmpty()) {
                best.value.size
            } else {
                byValue.entries.filter { compatible(it.key) || it.key == displayFold || sameReading(it.key, displayFold) }
                    .sumOf { it.value.size }
                    .coerceAtLeast(byValue[displayFold]?.size ?: 0)
                    .let { if (it > 0) it else best.value.size }
            }
            val candidate = displayRaw[field].orEmpty()

            when {
                stillShot -> {
                    notValidatedReason[field] = "still_photo"
                }
                candidate.isBlank() || candidate == "NM" -> {
                    notValidatedReason[field] = "no_reading"
                }
                field in contradicted -> {
                    notValidatedReason[field] = "sustained_contradiction"
                }
                hits < minStableHits -> {
                    notValidatedReason[field] = "need_${minStableHits}_frames_have_$hits"
                    // Keep validation if already validated (absence / weak frame must not drop it).
                }
                !canValidate(field, candidate, displayFold) -> {
                    notValidatedReason[field] = validationBlockReason(field, candidate)
                    // Implausible display must not stay VALIDATED — but do not flicker
                    // a locked field off when a compatible plausible reading remains.
                    if (field in validated && bestValidatable != null && compatible(bestValidatable.key)) {
                        // Keep the locked raw (same fold family); do not swap spelling.
                        notValidatedReason.remove(field)
                    } else {
                        validated -= field
                    }
                }
                else -> {
                    validated += field
                    notValidatedReason.remove(field)
                }
            }
        }
        fields = fields.withDisplayOverrides(displayRaw, validated)
    }

    private fun validationBlockReason(field: StableField, raw: String): String {
        if (raw.isBlank()) return "no_reading"
        return when (field) {
            StableField.DOMAIN, StableField.CUVEE -> when {
                LabelTextPlausibility.hasDigitInsideWord(raw) -> "digit_inside_word"
                !LabelTextPlausibility.isPlausibleFreeText(raw) -> "implausible_text"
                else -> "not_plausible"
            }
            StableField.APPELLATION -> "not_in_dictionary"
            StableField.GRAPE -> "not_in_dictionary"
            StableField.VINTAGE -> "implausible_year"
        }
    }

    private fun canValidate(field: StableField, raw: String, folded: String): Boolean {
        if (raw.isBlank() || raw == "NM") return false
        val dict = resolveDictionary()
        return when (field) {
            StableField.DOMAIN, StableField.CUVEE ->
                // Raw garbage (digits in words, …) never validates. Digit→letter alts
                // only validate when they are the majority primary reading themselves.
                LabelTextPlausibility.isPlausibleFreeText(raw)
            StableField.APPELLATION -> when {
                dict != null -> dict.findAppellation(raw) != null
                // Parser fallback dict may have matched during parse (unit tests / cold start).
                else -> fields.appellation.confidence >= FieldConfidence.HIGH &&
                    WineLabelNormalizer.fold(fields.appellation.value) == folded
            }
            StableField.GRAPE -> when {
                dict != null -> dict.findGrapes(raw).isNotEmpty()
                else -> fields.grapesConfidence >= FieldConfidence.HIGH &&
                    fields.grapes.any { WineLabelNormalizer.fold(it) == folded }
            }
            StableField.VINTAGE -> LabelTextPlausibility.isPlausibleVintage(raw)
        } && folded.isNotEmpty()
    }

    private fun syncDisplayFromFields(field: StableField) {
        val v = fieldValue(fields, field)
        if (v.isBlank() || v == "NM") return
        // Geometry-only / low-confidence guesses (noise lines) must not become the live identity.
        val conf = when (field) {
            StableField.DOMAIN -> fields.domain.confidence
            StableField.APPELLATION -> fields.appellation.confidence
            StableField.VINTAGE -> fields.vintage.confidence
            StableField.CUVEE -> fields.cuvee.confidence
            StableField.GRAPE -> fields.grapesConfidence
        }
        if (conf < FieldConfidence.MEDIUM) return
        displayRaw[field] = v
    }

    /**
     * Ready for auto-capture when the session has something useful and is no longer
     * learning — **no field is mandatory**. A never-seen field is simply absent
     * (not a blocker). Still / gallery paths skip this (they finish via [acceptStill]).
     *
     * Useful = at least one of: validated domaine, validated appellation, or
     * validated vintage together with any other reading. Plateau = [plateauFramesNeeded]
     * consecutive frames that did not change evidence / display.
     */
    private fun validatedReady(): Boolean {
        if (stillShot || finished) return false
        if (acceptedCount < minFramesBeforeAutoFinish) return false
        val hasEstate = StableField.DOMAIN in validated
        val hasAppellation = StableField.APPELLATION in validated
        val hasVintage = StableField.VINTAGE in validated
        val hasGrape = StableField.GRAPE in validated
        val hasCuvee = StableField.CUVEE in validated
        val keyFields = listOf(
            StableField.DOMAIN,
            StableField.APPELLATION,
            StableField.VINTAGE,
            StableField.GRAPE,
        )
        if (keyFields.any { it in contradicted && readingOf(it).value.isNotBlank() }) {
            return false
        }
        val useful = hasEstate || hasAppellation || hasGrape ||
            (hasVintage && (readingOf(StableField.DOMAIN).hasValue ||
                readingOf(StableField.APPELLATION).hasValue || hasCuvee))
        if (!useful) return false
        // Prefer waiting for a short plateau so one more frame can complete a name,
        // but allow immediate ready when the classic GK-52 set is already validated.
        val classicComplete = hasEstate && (hasAppellation || hasGrape) &&
            (readingOf(StableField.VINTAGE).value.isBlank() || hasVintage)
        return classicComplete || plateauStreak >= plateauFramesNeeded
    }

    private fun learningSignature(): String {
        val parts = ArrayList<String>(16)
        for (field in StableField.entries) {
            val byValue = evidence[field].orEmpty()
            for ((fold, frames) in byValue) {
                parts += "${field.name}:$fold:${frames.size}"
            }
            displayRaw[field]?.let { parts += "d:${field.name}:${WineLabelNormalizer.fold(it)}" }
            if (field in validated) parts += "v:${field.name}"
        }
        return parts.sorted().joinToString("|")
    }

    private fun noteLearningProgress() {
        val sig = learningSignature()
        if (sig != lastLearningSignature) {
            lastLearningSignature = sig
            plateauStreak = 0
        } else {
            plateauStreak++
        }
    }

    /** Promote validated fields to HIGH only when the form value is the validated reading. */
    private fun fieldsForForm(): WineLabelFields {
        fun matchesValidated(field: StableField, value: String): Boolean {
            if (field !in validated) return false
            val displayed = displayRaw[field].orEmpty()
            if (displayed.isBlank() || value.isBlank() || value == "NM") return false
            return valuesCompatible(displayed, value)
        }
        fun adj(field: StableField, pf: ParsedField): ParsedField {
            if (pf.value.isBlank() || pf.value == "NM") return pf
            return if (matchesValidated(field, pf.value)) {
                pf.copy(confidence = FieldConfidence.HIGH)
            } else {
                pf.copy(confidence = FieldConfidence.LOW)
            }
        }
        val grapeValue = fields.grapes.firstOrNull().orEmpty()
        val grapesConf = if (matchesValidated(StableField.GRAPE, grapeValue)) {
            FieldConfidence.HIGH
        } else if (fields.grapes.isNotEmpty()) {
            FieldConfidence.LOW
        } else {
            fields.grapesConfidence
        }
        return fields.copy(
            domain = adj(StableField.DOMAIN, fields.domain),
            cuvee = adj(StableField.CUVEE, fields.cuvee),
            appellation = adj(StableField.APPELLATION, fields.appellation),
            vintage = adj(StableField.VINTAGE, fields.vintage),
            grapesConfidence = grapesConf,
        )
    }

    private fun ingestAcceptedFrame(
        frame: PendingScanFrame,
        jpegProvider: (() -> ByteArray?)? = null,
    ) {
        val ocr = frame.ocr
        val metrics = frame.metrics
        frames.addLast(ocr)
        while (frames.size > maxKeptFrames) {
            frames.removeFirst()
        }
        val frameIndex = acceptedCount
        acceptedCount++

        val dict = resolveDictionary()
        merged = OcrFrameMerger.merge(frames.toList())
        fields = WineLabelParser.parseLines(merged.lines, dictionary = dict)
            .let { if (it.rawText.isBlank()) it.copy(rawText = merged.fullText) else it }
            .withOcrDigitAlternatives()

        val frameParsed = WineLabelParser.parseLines(ocr.lines, dictionary = dict)
        recordFrameEvidence(frameIndex, frameParsed)
        recomputeValidation()
        reconcileDomainAndCuvee()
        noteLearningProgress()

        lastActivity = when {
            frameParsed.hasAnySignal || ocr.lines.isNotEmpty() -> ScanActivity.READING
            metrics.sharpness < FrameMetrics.BLUR_THRESHOLD -> ScanActivity.SKIPPED_BLURRY
            else -> ScanActivity.NO_TEXT
        }

        val score = frameScore(ocr, metrics, frameParsed)
        if (score >= bestFrameScore) {
            val provider = jpegProvider ?: frame.jpeg?.let { bytes -> { bytes } }
            if (provider != null) {
                val jpeg = provider.invoke()
                if (jpeg != null) {
                    bestFrameScore = score
                    bestFrameJpeg = jpeg
                    bestFrameIndex = acceptedCount - 1
                }
            } else {
                bestFrameScore = score
                bestFrameIndex = acceptedCount - 1
            }
        }

        val textDelta = if (frames.size >= 2) {
            ocrTextDelta(frames[frames.size - 2].fullText, ocr.fullText)
        } else {
            0f
        }
        guidance.update(metrics.copy(textDelta = textDelta, lineCount = ocr.lines.size), frame.nowMs)
    }

    private fun isBottleChangeCandidate(
        fingerprint: Set<String>,
        ocr: OcrResult,
        parsed: WineLabelFields,
    ): Boolean {
        if (baselineFingerprint.isEmpty() || fingerprint.isEmpty() || acceptedCount < 2) return false
        // Same bottle if this frame still supports a displayed identity, even fuzzily.
        if (frameSupportsDisplayedIdentity(ocr, parsed)) return false
        return fuzzySetDelta(baselineFingerprint, fingerprint) >= bottleChangeDelta
    }

    private fun frameSupportsDisplayedIdentity(ocr: OcrResult, parsed: WineLabelFields): Boolean {
        fun supports(displayed: String, parsedValue: String): Boolean {
            if (displayed.isBlank() || displayed == "NM") return false
            if (parsedValue.isNotBlank() && parsedValue != "NM" && valuesCompatible(displayed, parsedValue)) {
                return true
            }
            val dFold = WineLabelNormalizer.fold(displayed)
            val dCompact = dFold.replace(" ", "")
            for (line in ocr.lines) {
                val lf = WineLabelNormalizer.fold(line.text)
                if (lf.isEmpty()) continue
                if (OcrFrameMerger.linesCompatible(dFold, lf)) return true
                val lCompact = lf.replace(" ", "")
                if (lCompact.length >= 4 && dCompact.contains(lCompact)) return true
                if (dCompact.length >= 4 && lCompact.contains(dCompact)) return true
            }
            return displayed.all { it.isDigit() } && ocr.fullText.contains(displayed)
        }
        val domainDisplayed = displayRaw[StableField.DOMAIN].orEmpty().ifBlank { fields.domain.value }
        val appellationDisplayed = displayRaw[StableField.APPELLATION].orEmpty().ifBlank { fields.appellation.value }
        val vintageDisplayed = displayRaw[StableField.VINTAGE].orEmpty()
            .ifBlank { fields.vintage.value }
            .let { if (it == "NM") "" else it }
        return supports(domainDisplayed, parsed.domain.value) ||
            supports(appellationDisplayed, parsed.appellation.value) ||
            supports(vintageDisplayed, parsed.vintage.value)
    }

    private fun pendingAgreeOnOtherIdentity(pending: List<PendingScanFrame>): Boolean {
        if (pending.size < bottleChangeConfirmFrames) return false
        val currentDomain = displayRaw[StableField.DOMAIN].orEmpty()
        val currentAppellation = displayRaw[StableField.APPELLATION].orEmpty()
        // "Another" identity only makes sense once we already know the current bottle.
        if (currentDomain.isBlank() && currentAppellation.isBlank()) return false
        val dict = resolveDictionary()
        val parses = pending.map { WineLabelParser.parseLines(it.ocr.lines, dictionary = dict) }
        fun sharedOther(field: StableField, values: List<String>, current: String): Boolean {
            if (current.isBlank()) return false
            if (values.any { it.isBlank() || it == "NM" }) return false
            val first = values.first()
            if (!values.all { valuesCompatible(it, first) }) return false
            if (valuesCompatible(current, first)) return false
            // Garbage joins (prefix + noise) are not a new bottle identity.
            if (!canValidate(field, first, WineLabelNormalizer.fold(first))) return false
            if (field == StableField.DOMAIN && parses.all { p ->
                    isPrefixAppellationJoin(first, p.appellation.value)
                }
            ) {
                return false
            }
            return true
        }
        // Domain-only agreement is not enough while the current appellation is still visible
        // on later frames; require a conflicting domain or appellation against a known identity.
        val otherDomain = sharedOther(StableField.DOMAIN, parses.map { it.domain.value }, currentDomain)
        val otherAppellation = sharedOther(
            StableField.APPELLATION,
            parses.map { it.appellation.value },
            currentAppellation,
        )
        return otherDomain || otherAppellation
    }

    /**
     * Prefix + appellation (or other displayed field) is a parser join of the same bottle,
     * not a rival estate. Example: "CHÂTEAU PESSAC-LÉOGNAN" while "LA LOUVIÈRE" is missing.
     */
    private fun isSameBottleMisjoin(field: StableField, rivalFold: String): Boolean {
        if (field != StableField.DOMAIN || rivalFold.isBlank()) return false
        val appellation = displayRaw[StableField.APPELLATION].orEmpty()
            .ifBlank { fields.appellation.value }
        val appTokens = WineLabelNormalizer.foldWords(appellation)
        if (appTokens.isEmpty()) return false
        val rivalTokens = WineLabelNormalizer.foldWords(rivalFold)
        if (rivalTokens.isEmpty()) return false
        val prefixes = setOf(
            "chateau", "domaine", "clos", "maison", "cave", "mas", "winery", "estate",
            "weingut", "bodega", "tenuta", "castello", "fattoria", "podere", "herdade", "quinta",
        )
        val particles = setOf("la", "le", "les", "du", "de", "des", "d", "l")
        val remainder = rivalTokens.filter { tok ->
            tok !in prefixes && tok !in particles && tok !in appTokens
        }
        // "CHÂTEAU PESSAC-LÉOGNAN": prefix + appellation, no estate name left.
        return remainder.isEmpty() && rivalTokens.any { it in appTokens }
    }

    private fun isPrefixAppellationJoin(domain: String, appellation: String): Boolean {
        if (domain.isBlank() || appellation.isBlank()) return false
        val appTokens = WineLabelNormalizer.foldWords(appellation)
        val domainTokens = WineLabelNormalizer.foldWords(domain)
        if (appTokens.isEmpty() || domainTokens.isEmpty()) return false
        val prefixes = setOf(
            "chateau", "domaine", "clos", "maison", "cave", "mas", "winery", "estate",
            "weingut", "bodega", "tenuta", "castello", "fattoria", "podere", "herdade", "quinta",
        )
        val particles = setOf("la", "le", "les", "du", "de", "des", "d", "l")
        val remainder = domainTokens.filter { tok ->
            tok !in prefixes && tok !in particles && tok !in appTokens
        }
        return remainder.isEmpty() && domainTokens.any { it in appTokens }
    }

    private fun valuesCompatible(a: String, b: String): Boolean {
        if (a.isBlank() || b.isBlank()) return false
        val fa = WineLabelNormalizer.fold(a)
        val fb = WineLabelNormalizer.fold(b)
        if (fa == fb) return true
        if (WineLabelNormalizer.fuzzyMatch(a, b)) return true
        return OcrFrameMerger.linesCompatible(fa, fb)
    }

    /**
     * Same bottle reading under OCR noise / truncation. Stricter than token-overlap
     * [valuesCompatible]: requires equality, fuzzyMatch, or a truncated/confused
     * compact form (LA LOUI ≈ LA LOUVIERE via one substitution at the cut), not
     * merely a shared "domaine" token (Alpha vs Beta stay distinct).
     */
    private fun sameReading(a: String, b: String): Boolean {
        if (a.isBlank() || b.isBlank()) return false
        val fa = WineLabelNormalizer.fold(a)
        val fb = WineLabelNormalizer.fold(b)
        if (fa == fb) return true
        if (WineLabelNormalizer.fuzzyMatch(a, b)) return true
        val ca = fa.replace(" ", "")
        val cb = fb.replace(" ", "")
        if (ca.length < 4 || cb.length < 4) return false
        if (ca == cb) return true
        val prefixes = setOf(
            "chateau", "domaine", "clos", "maison", "cave", "mas", "winery", "estate",
        )
        val (shorter, longer) = if (ca.length <= cb.length) ca to cb else cb to ca
        if (shorter in prefixes) return false
        // Compact containment with a tiny gap (OCR dropped 1–2 letters). Larger gaps
        // must NOT reject here — "lalouviere" ⊂ "chateaulalouviere" falls through to
        // word matching so the estate fragment is not treated as a rival reading.
        if ((longer.startsWith(shorter) || longer.endsWith(shorter)) &&
            longer.length - shorter.length <= 2
        ) {
            return true
        }
        // Truncation + 1 OCR substitution at the cut: "laloui" vs "lalouviere"
        // (i read for v, rest missing). Exact prefixes with gap>2 (Chardo/Chardonnay)
        // stay distinct via the fuzzy/word checks below.
        if (longer.length - shorter.length in 1..4) {
            val head = longer.take(shorter.length)
            if (WineLabelNormalizer.fuzzyMatch(shorter, head) ||
                WineLabelNormalizer.foldOcr(shorter) == WineLabelNormalizer.foldOcr(head)
            ) {
                return true
            }
            // Single-char substitution relative to the longer head.
            if (editDistanceOne(shorter, head)) return true
        }
        // Match on distinctive estate-name tokens, never on a shared producer
        // prefix alone ("CHÂTEAU" ⊂ "CHÂTEAU LA LOUVIÈRE" must NOT merge — that
        // would let every château frame inflate Louvière evidence).
        val wordsA = WineLabelNormalizer.foldWords(a).filter { it.length >= 4 }
        val wordsB = WineLabelNormalizer.foldWords(b).filter { it.length >= 4 }
        if (wordsA.size <= 2 || wordsB.size <= 2) {
            for (wa in wordsA) {
                if (wa in prefixes) continue
                for (wb in wordsB) {
                    if (wb in prefixes) continue
                    if (WineLabelNormalizer.fuzzyMatch(wa, wb)) return true
                    val oa = WineLabelNormalizer.foldOcr(wa)
                    val ob = WineLabelNormalizer.foldOcr(wb)
                    if (oa == ob) return true
                    if (oa.length >= 5 && ob.length >= 5 &&
                        kotlin.math.abs(oa.length - ob.length) <= 2 &&
                        levenshteinAtMost(oa, ob, 2)
                    ) {
                        return true
                    }
                    if (wa.length >= 4 && wb.length >= 4 &&
                        (wb.startsWith(wa) || wa.startsWith(wb)) &&
                        kotlin.math.abs(wa.length - wb.length) <= 2
                    ) {
                        return true
                    }
                }
            }
        }
        return false
    }

    private fun editDistanceOne(a: String, b: String): Boolean {
        if (a.length != b.length) return false
        var diffs = 0
        for (i in a.indices) {
            if (a[i] != b[i]) {
                diffs++
                if (diffs > 1) return false
            }
        }
        return diffs == 1
    }

    private fun levenshteinAtMost(a: String, b: String, max: Int): Boolean {
        if (kotlin.math.abs(a.length - b.length) > max) return false
        if (a == b) return true
        val prev = IntArray(b.length + 1) { it }
        val cur = IntArray(b.length + 1)
        for (i in 1..a.length) {
            cur[0] = i
            var rowMin = cur[0]
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                cur[j] = minOf(cur[j - 1] + 1, prev[j] + 1, prev[j - 1] + cost)
                if (cur[j] < rowMin) rowMin = cur[j]
            }
            if (rowMin > max) return false
            for (j in prev.indices) prev[j] = cur[j]
        }
        return prev[b.length] <= max
    }

    private fun fingerprint(ocr: OcrResult): Set<String> =
        ocr.lines
            .map { WineLabelNormalizer.fold(it.text) }
            .filter { it.length >= 3 }
            .toSet()

    private fun fuzzySetDelta(a: Set<String>, b: Set<String>): Float {
        if (a.isEmpty() && b.isEmpty()) return 0f
        if (a.isEmpty() || b.isEmpty()) return 1f
        val bList = b.toList()
        val used = BooleanArray(bList.size)
        var matched = 0
        for (left in a) {
            val idx = bList.indices.firstOrNull { i ->
                !used[i] && OcrFrameMerger.linesCompatible(left, bList[i])
            }
            if (idx != null) {
                used[idx] = true
                matched++
            }
        }
        val union = a.size + b.size - matched
        return if (union <= 0) 0f else 1f - matched.toFloat() / union.toFloat()
    }

    private fun frameScore(ocr: OcrResult, metrics: FrameMetrics, parsed: WineLabelFields): Float {
        val textScore = ocr.lines.sumOf { (it.confidence * (0.5f + it.relativeHeight)).toDouble() }.toFloat()
        val parseScore = listOf(parsed.domain, parsed.appellation, parsed.vintage, parsed.cuvee)
            .count { it.confidence >= FieldConfidence.MEDIUM && it.value.isNotBlank() }
        return textScore + parseScore * 2f + metrics.sharpness * 3f - metrics.glareRatio * 2f
    }

    private fun List<Float>.averageOrZero(): Float =
        if (isEmpty()) 0f else (sum() / size)
}

enum class StableField {
    DOMAIN,
    APPELLATION,
    VINTAGE,
    CUVEE,
    GRAPE,
}

enum class FieldReadingStatus {
    SEARCHING,
    TO_CONFIRM,
    VALIDATED,
}

/** What the live panel should show when guidance is NONE and fields are still empty. */
enum class ScanActivity {
    IDLE,
    ANALYZING,
    SKIPPED_BLURRY,
    NO_TEXT,
    READING,
}

data class FieldReading(
    val status: FieldReadingStatus = FieldReadingStatus.SEARCHING,
    val value: String = "",
    val contradicted: Boolean = false,
) {
    val isValidated: Boolean get() = status == FieldReadingStatus.VALIDATED
    val hasValue: Boolean get() = value.isNotBlank()
}

data class LabelScanProgress(
    val domain: FieldReading = FieldReading(),
    val appellation: FieldReading = FieldReading(),
    val vintage: FieldReading = FieldReading(),
    val cuvee: FieldReading = FieldReading(),
    val grape: FieldReading = FieldReading(),
    val frameCount: Int = 0,
    val hint: ScanHint = ScanHint.NONE,
    val fields: WineLabelFields = WineLabelFields(),
    val finished: Boolean = false,
    /** Key fields validated — camera may auto-capture when quality is also good. */
    val validatedReady: Boolean = false,
    val reviewFields: Set<String> = emptySet(),
    val activity: ScanActivity = ScanActivity.IDLE,
    /** Stable EAN/UPC when the live barcode path has frozen one. */
    val ean: String? = null,
) {
    val stableCount: Int
        get() = listOf(domain, appellation, vintage, cuvee, grape).count { it.isValidated }

    fun reading(field: StableField): FieldReading = when (field) {
        StableField.DOMAIN -> domain
        StableField.APPELLATION -> appellation
        StableField.VINTAGE -> vintage
        StableField.CUVEE -> cuvee
        StableField.GRAPE -> grape
    }

    fun isDomainStable(): Boolean = domain.isValidated
    fun isAppellationStable(): Boolean = appellation.isValidated
    fun isVintageStable(): Boolean = vintage.isValidated
    fun isCuveeStable(): Boolean = cuvee.isValidated
    fun isGrapeStable(): Boolean = grape.isValidated
}

data class ScanDebugCandidate(
    val folded: String,
    val votes: Int,
    val display: String = "",
)

data class ScanDebugField(
    val status: FieldReadingStatus,
    val value: String,
    val candidates: List<ScanDebugCandidate>,
    val notValidatedReason: String,
)

data class ScanDebugSnapshot(
    val framesAnalysed: Int = 0,
    val framesSkippedBlurry: Int = 0,
    val ocrMs: Long = -1L,
    val sharpness: Float = 0f,
    val brightness: Float = 0f,
    val glare: Float = 0f,
    val lineCount: Int = 0,
    val lastOcrLines: List<Pair<String, Float>> = emptyList(),
    val fields: Map<StableField, ScanDebugField> = emptyMap(),
    val lastResetReason: String = "",
    val dictionaryLoaded: Boolean = false,
    val bottleChangeStreak: Int = 0,
    val outlineSource: OutlineSource = OutlineSource.NONE,
    val mappingDebug: String = "",
    val autoCaptureDecision: String = "",
    val validatedReady: Boolean = false,
    /** Raw ImageProxy.imageInfo.rotationDegrees. */
    val sensorRotation: Int = -1,
    val bufferWidth: Int = 0,
    val bufferHeight: Int = 0,
    val cropLeft: Int = 0,
    val cropTop: Int = 0,
    val cropRight: Int = 0,
    val cropBottom: Int = 0,
    /** Display.getRotation() ordinal (0/90/180/270 surface), or -1. */
    val displayRotation: Int = -1,
    val ocrInputWidth: Int = 0,
    val ocrInputHeight: Int = 0,
    val medianLineAngleDeg: Float = 0f,
    /** True raw ML Kit first box before scale / reading-order assembly. */
    val firstBoxRaw: String = "",
    /** Whether reading-order assembly or buffer remap changed line geometry/text. */
    val geometryCorrected: Boolean = false,
    val appVersion: String = "",
    /** PreviewView pixel size used for the overlay mapping. */
    val previewWidth: Int = 0,
    val previewHeight: Int = 0,
    /** Mapping scale type (EXACT_CROP / FILL_CENTER). */
    val scaleType: String = "",
    /** Time from analysis start to overlay delivery (ms). */
    val frameAgeMs: Long = -1L,
    /** Upright ViewPort crop size (OCR coordinate space). */
    val uprightCropWidth: Int = 0,
    val uprightCropHeight: Int = 0,
)

/**
 * Pure helper for the Settings "7 taps on version" developer-mode unlock.
 * Threshold is fixed at 7; [confirm] is invoked exactly when the mode turns on.
 */
class DeveloperModeTapGate(
    private val isEnabled: () -> Boolean,
    private val setEnabled: (Boolean) -> Unit,
    private val onUnlocked: () -> Unit = {},
    private val tapsRequired: Int = 7,
) {
    private var taps: Int = 0

    fun onVersionTap(): Boolean {
        if (isEnabled()) {
            taps = 0
            return false
        }
        taps++
        if (taps >= tapsRequired) {
            taps = 0
            setEnabled(true)
            onUnlocked()
            return true
        }
        return false
    }

    fun resetTaps() {
        taps = 0
    }

    fun currentTaps(): Int = taps
}

/**
 * Pick the better of two OCR results (plain vs contrast-enhanced second pass).
 * Prefers more parseable signal; never invents text — only chooses an existing result.
 */
object OcrResultChooser {
    fun preferBetter(a: OcrResult, b: OcrResult, dictionary: WineLabelDictionary? = WineLabelDictionary.peek()): OcrResult {
        if (a.isBlank) return b
        if (b.isBlank) return a
        val scoreA = score(a, dictionary)
        val scoreB = score(b, dictionary)
        return if (scoreB > scoreA) b else a
    }

    fun score(ocr: OcrResult, dictionary: WineLabelDictionary? = WineLabelDictionary.peek()): Float {
        val parsed = WineLabelParser.parseLines(ocr.lines, dictionary = dictionary)
        var s = ocr.lines.size * 0.5f + ocr.fullText.length * 0.02f
        s += ocr.lines.sumOf { it.confidence.toDouble() }.toFloat()
        if (parsed.domain.confidence >= FieldConfidence.MEDIUM) s += 3f
        if (parsed.appellation.confidence >= FieldConfidence.MEDIUM) s += 3f
        if (parsed.vintage.confidence >= FieldConfidence.MEDIUM && parsed.vintage.value != "NM") s += 2f
        if (parsed.cuvee.confidence >= FieldConfidence.MEDIUM) s += 1.5f
        if (parsed.grapes.isNotEmpty()) s += 1.5f
        if (parsed.isConfident) s += 2f
        return s
    }

    /** True when a still-photo OCR is weak enough to warrant a contrast second pass. */
    fun needsEnhancedPass(ocr: OcrResult, dictionary: WineLabelDictionary? = WineLabelDictionary.peek()): Boolean {
        if (ocr.isBlank) return true
        val parsed = WineLabelParser.parseLines(ocr.lines, dictionary = dictionary)
        if (!parsed.hasAnySignal) return true
        if (parsed.isConfident) return false
        val strong = listOf(parsed.domain, parsed.appellation, parsed.vintage)
            .count { it.confidence >= FieldConfidence.MEDIUM && it.value.isNotBlank() && it.value != "NM" }
        return strong < 2 || ocr.lines.size <= 2
    }
}

private data class PendingScanFrame(
    val ocr: OcrResult,
    val metrics: FrameMetrics,
    val jpeg: ByteArray?,
    val nowMs: Long,
)

private fun fieldValue(fields: WineLabelFields, field: StableField): String = when (field) {
    StableField.DOMAIN -> fields.domain.value
    StableField.APPELLATION -> fields.appellation.value
    StableField.VINTAGE -> fields.vintage.value
    StableField.CUVEE -> fields.cuvee.value
    StableField.GRAPE -> fields.grapes.firstOrNull().orEmpty()
}

private fun WineLabelFields.withOcrDigitAlternatives(): WineLabelFields {
    fun alts(pf: ParsedField): ParsedField {
        if (pf.value.isBlank()) return pf
        val extra = LabelTextPlausibility.ocrDigitLetterAlternatives(pf.value)
        if (extra.isEmpty()) return pf
        return pf.copy(alternatives = (pf.alternatives + extra).distinct())
    }
    return copy(domain = alts(domain), cuvee = alts(cuvee))
}

private fun WineLabelFields.withDisplayOverrides(
    display: Map<StableField, String>,
    validated: Set<StableField>,
): WineLabelFields {
    fun override(field: StableField, pf: ParsedField): ParsedField {
        val d = display[field] ?: return pf
        if (d.isBlank()) return pf
        if (WineLabelNormalizer.fold(d) == WineLabelNormalizer.fold(pf.value)) return pf
        // Show live reading without inventing confidence.
        val conf = if (field in validated) FieldConfidence.HIGH else minOf(pf.confidence, FieldConfidence.MEDIUM).let {
            if (it == FieldConfidence.NONE) FieldConfidence.LOW else it
        }
        return pf.copy(value = d, confidence = conf)
    }
    val grapeDisplay = display[StableField.GRAPE]
    val grapes = when {
        grapeDisplay.isNullOrBlank() -> this.grapes
        this.grapes.any { WineLabelNormalizer.fold(it) == WineLabelNormalizer.fold(grapeDisplay) } -> this.grapes
        else -> listOf(grapeDisplay) + this.grapes
    }
    return copy(
        domain = override(StableField.DOMAIN, domain),
        cuvee = override(StableField.CUVEE, cuvee),
        appellation = override(StableField.APPELLATION, appellation),
        vintage = override(StableField.VINTAGE, vintage).let { v ->
            if (v.value.isBlank()) v.copy(value = "NM", confidence = FieldConfidence.NONE) else v
        },
        grapes = grapes,
    )
}
