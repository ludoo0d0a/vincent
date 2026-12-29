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
    fun debugSnapshot(ocrMs: Long = -1L): ScanDebugSnapshot {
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
        reviewFields = reviewFields(),
        activity = lastActivity,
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

        val fingerprint = fingerprint(ocr)
        var skipEvidenceThisFrame = false
        if (baselineFingerprint.isNotEmpty() && fingerprint.isNotEmpty() && acceptedCount >= 2) {
            val delta = setDelta(baselineFingerprint, fingerprint)
            if (delta >= bottleChangeDelta) {
                bottleChangeStreak++
                if (bottleChangeStreak >= bottleChangeConfirmFrames) {
                    reset(
                        keepGuidance = true,
                        reason = "sustained_bottle_change delta=$delta streak=$bottleChangeStreak",
                    )
                    baselineFingerprint = fingerprint
                    bottleChangeStreak = 0
                } else {
                    // Pending change — do not poison evidence / baseline with the other bottle.
                    skipEvidenceThisFrame = true
                }
            } else {
                bottleChangeStreak = 0
                // Refresh baseline gently with agreeing frames.
                baselineFingerprint = fingerprint
            }
        } else if (fingerprint.isNotEmpty()) {
            baselineFingerprint = fingerprint
        }

        if (skipEvidenceThisFrame) {
            guidance.update(metrics.copy(lineCount = ocr.lines.size), nowMs)
            lastActivity = ScanActivity.READING
            return progress()
        }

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

        // Independent evidence from this frame alone (not the merge).
        val frameParsed = WineLabelParser.parseLines(ocr.lines, dictionary = dict)
        recordFrameEvidence(frameIndex, frameParsed)
        recomputeValidation()

        // Activity: empty OCR with usable light → NO_TEXT; otherwise READING.
        lastActivity = when {
            frameParsed.hasAnySignal || ocr.lines.isNotEmpty() -> ScanActivity.READING
            metrics.sharpness < FrameMetrics.BLUR_THRESHOLD -> ScanActivity.SKIPPED_BLURRY
            else -> ScanActivity.NO_TEXT
        }

        val score = frameScore(ocr, metrics, frameParsed)
        if (score >= bestFrameScore) {
            if (jpegProvider != null) {
                val jpeg = jpegProvider.invoke()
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
        guidance.update(metrics.copy(textDelta = textDelta, lineCount = ocr.lines.size), nowMs)

        if (shouldAutoFinish()) {
            finished = true
            fields = fieldsForForm()
        }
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
        if (frames.isNotEmpty()) {
            merged = OcrFrameMerger.merge(frames.toList())
            fields = WineLabelParser.parseLines(merged.lines, dictionary = resolveDictionary())
                .let { if (it.rawText.isBlank()) it.copy(rawText = merged.fullText) else it }
                .withOcrDigitAlternatives()
        }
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
        lastResetReason = reason
        acceptedCount = 0
        bestFrameScore = -1f
        bestFrameJpeg = null
        bestFrameIndex = -1
        finished = false
        stillShot = false
        lastActivity = ScanActivity.IDLE
        lastOcrLines = emptyList()
        merged = OcrResult("")
        fields = WineLabelFields()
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
            byValue.getOrPut(key) { mutableSetOf() }.add(frameIndex)
            val raws = rawByFold.getOrPut(field) { mutableMapOf() }
            val prevRaw = raws[key]
            if (prevRaw == null || v.length > prevRaw.length) raws[key] = v
            // Display is sticky: only seed when empty, or refresh same folded value's raw form.
            val current = displayRaw[field]
            if (current == null) {
                displayRaw[field] = v
            } else if (WineLabelNormalizer.fold(current) == key) {
                // Same reading — keep a nicer / longer raw spelling if seen.
                if (v.length > current.length) displayRaw[field] = v
            }
            // Different fold: do not swap yet — recomputeValidation replaces only on clear win.
        }

        add(StableField.DOMAIN, parsed.domain.value, FieldConfidence.MEDIUM, parsed.domain.confidence)
        add(StableField.APPELLATION, parsed.appellation.value, FieldConfidence.MEDIUM, parsed.appellation.confidence)
        add(StableField.VINTAGE, parsed.vintage.value, FieldConfidence.MEDIUM, parsed.vintage.confidence)
        add(StableField.CUVEE, parsed.cuvee.value, FieldConfidence.LOW, parsed.cuvee.confidence)
        if (parsed.grapes.isNotEmpty()) {
            add(StableField.GRAPE, parsed.grapes.first(), FieldConfidence.MEDIUM, parsed.grapesConfidence)
        }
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
            val incumbentHits = if (incumbentFold.isNotEmpty()) byValue[incumbentFold]?.size ?: 0 else 0
            val rival = ranked.firstOrNull { it.key != incumbentFold }

            // Sustained contradiction: rival has enough distinct frames and at least ties incumbent.
            // A single differing frame never qualifies.
            val sustainedRival = rival != null &&
                rival.value.size >= minContradictionHits &&
                rival.value.size >= maxOf(incumbentHits, 1)

            if (sustainedRival) {
                contradicted += field
                if (field in validated) {
                    validated -= field
                }
            }

            // Replace displayed value only when another reading clearly wins.
            val canReplaceDisplay = incumbentFold.isEmpty() ||
                (best.key != incumbentFold &&
                    best.value.size >= minContradictionHits &&
                    best.value.size >= incumbentHits + displayReplaceMargin)

            if (canReplaceDisplay && best.key != incumbentFold) {
                val fromFields = fieldValue(fields, field)
                val fromEvidence = rawByFold[field]?.get(best.key).orEmpty()
                displayRaw[field] = when {
                    WineLabelNormalizer.fold(fromFields) == best.key && fromFields.isNotBlank() -> fromFields
                    fromEvidence.isNotBlank() -> fromEvidence
                    else -> best.key
                }
            } else if (incumbentFold.isEmpty()) {
                val fromEvidence = rawByFold[field]?.get(best.key).orEmpty()
                val fromFields = fieldValue(fields, field)
                displayRaw[field] = when {
                    fromEvidence.isNotBlank() -> fromEvidence
                    WineLabelNormalizer.fold(fromFields) == best.key && fromFields.isNotBlank() -> fromFields
                    else -> displayRaw[field]
                }?.takeIf { it.isNotBlank() } ?: fromEvidence
            }

            val displayFold = WineLabelNormalizer.fold(displayRaw[field].orEmpty())
            val hits = byValue[displayFold]?.size ?: best.value.size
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
                    // Implausible display must not stay VALIDATED.
                    validated -= field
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
        if (v.isNotBlank() && v != "NM") displayRaw[field] = v
    }

    /**
     * Auto-finish when estate + (appellation or grape) are validated, plus vintage
     * when a vintage reading is visible; never while a key field is contradicted.
     */
    private fun shouldAutoFinish(): Boolean {
        if (stillShot) return false
        if (acceptedCount < minFramesBeforeAutoFinish) return false
        val hasEstate = StableField.DOMAIN in validated
        val hasAppellation = StableField.APPELLATION in validated
        val hasVintage = StableField.VINTAGE in validated
        val hasGrape = StableField.GRAPE in validated
        val vintageVisible = readingOf(StableField.VINTAGE).value.isNotBlank()
        val keyFields = listOf(
            StableField.DOMAIN,
            StableField.APPELLATION,
            StableField.VINTAGE,
            StableField.GRAPE,
        )
        if (keyFields.any { it in contradicted && readingOf(it).value.isNotBlank() }) {
            return false
        }
        if (!hasEstate) return false
        if (!hasAppellation && !hasGrape) return false
        if (vintageVisible && !hasVintage) return false
        return hasEstate && (hasAppellation || hasGrape) && (!vintageVisible || hasVintage)
    }

    /** Promote validated fields to HIGH confidence; leave others reviewable. */
    private fun fieldsForForm(): WineLabelFields {
        fun adj(field: StableField, pf: ParsedField): ParsedField {
            if (pf.value.isBlank() || pf.value == "NM") return pf
            return if (field in validated) {
                pf.copy(confidence = FieldConfidence.HIGH)
            } else {
                // Unvalidated → needs review (confidence LOW so needsReview is true).
                pf.copy(confidence = minOf(pf.confidence, FieldConfidence.LOW).let {
                    if (it == FieldConfidence.NONE) FieldConfidence.LOW else FieldConfidence.LOW
                })
            }
        }
        val grapesConf = if (StableField.GRAPE in validated) {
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

    private fun fingerprint(ocr: OcrResult): Set<String> =
        ocr.lines
            .map { WineLabelNormalizer.fold(it.text) }
            .filter { it.length >= 3 }
            .toSet()

    private fun setDelta(a: Set<String>, b: Set<String>): Float {
        if (a.isEmpty() && b.isEmpty()) return 0f
        if (a.isEmpty() || b.isEmpty()) return 1f
        val inter = a.intersect(b).size
        val union = a.union(b).size
        return 1f - inter.toFloat() / union.toFloat()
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
    val reviewFields: Set<String> = emptySet(),
    val activity: ScanActivity = ScanActivity.IDLE,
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
