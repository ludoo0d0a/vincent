package fr.geoking.vincent.ai

/**
 * Accumulates OCR frames for a guided live scan, tracks field stability,
 * auto-finishes when key fields are stable, and resets when the bottle changes.
 *
 * Pure common code - the Android camera layer feeds [acceptFrame] / [acceptStill].
 */
class LabelScanSession(
    private val dictionary: WineLabelDictionary? = WineLabelDictionary.peek(),
    private val minStableHits: Int = 3,
    private val minFramesBeforeAutoFinish: Int = 4,
    private val bottleChangeDelta: Float = 0.72f,
    private val maxKeptFrames: Int = 24,
) {
    private val frames = ArrayDeque<OcrResult>()
    private val fieldHits = mutableMapOf<StableField, ArrayDeque<String>>()
    private val stable = mutableSetOf<StableField>()

    private var lastFingerprint: Set<String> = emptySet()
    private var acceptedCount: Int = 0
    private var bestFrameScore: Float = -1f
    private var finished: Boolean = false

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

    val stableFields: Set<StableField> get() = stable.toSet()
    val frameCount: Int get() = acceptedCount
    val isFinished: Boolean get() = finished
    val currentBestScore: Float get() = bestFrameScore

    fun progress(): LabelScanProgress = LabelScanProgress(
        domain = StableField.DOMAIN in stable,
        appellation = StableField.APPELLATION in stable,
        vintage = StableField.VINTAGE in stable,
        cuvee = StableField.CUVEE in stable,
        grape = StableField.GRAPE in stable,
        frameCount = acceptedCount,
        hint = guidance.hint(),
        fields = fields,
        finished = finished,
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
        if (ocr.isBlank && ocr.lines.isEmpty()) {
            guidance.update(metrics.copy(lineCount = 0), nowMs)
            return progress()
        }

        val fingerprint = fingerprint(ocr)
        if (lastFingerprint.isNotEmpty() && fingerprint.isNotEmpty()) {
            val delta = setDelta(lastFingerprint, fingerprint)
            if (delta >= bottleChangeDelta && acceptedCount >= 2) {
                reset(keepGuidance = true)
            }
        }
        lastFingerprint = if (fingerprint.isNotEmpty()) fingerprint else lastFingerprint

        frames.addLast(ocr)
        while (frames.size > maxKeptFrames) frames.removeFirst()
        acceptedCount++

        merged = OcrFrameMerger.merge(frames.toList())
        fields = WineLabelParser.parseLines(merged.lines, dictionary = dictionary)
            .let { if (it.rawText.isBlank()) it.copy(rawText = merged.fullText) else it }

        updateStability(fields)

        // Score this camera frame (not the merge) so the bottle photo tracks the sharpest read.
        val score = frameScore(ocr, metrics, WineLabelParser.parseLines(ocr.lines, dictionary = dictionary))
        if (score >= bestFrameScore) {
            if (jpegProvider != null) {
                val jpeg = jpegProvider.invoke()
                if (jpeg != null) {
                    bestFrameScore = score
                    bestFrameJpeg = jpeg
                    bestFrameIndex = acceptedCount - 1
                }
            } else {
                // No photo path (unit tests) - still track score so later frames compare fairly.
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

    /** User tapped "Use this" - freeze current merge even if not fully stable. */
    fun forceFinish(): LabelScanProgress {
        finished = true
        if (frames.isNotEmpty()) {
            merged = OcrFrameMerger.merge(frames.toList())
            fields = WineLabelParser.parseLines(merged.lines, dictionary = dictionary)
                .let { if (it.rawText.isBlank()) it.copy(rawText = merged.fullText) else it }
        }
        return progress()
    }

    fun reset(keepGuidance: Boolean = false) {
        frames.clear()
        fieldHits.clear()
        stable.clear()
        lastFingerprint = emptySet()
        acceptedCount = 0
        bestFrameScore = -1f
        bestFrameJpeg = null
        bestFrameIndex = -1
        finished = false
        merged = OcrResult("")
        fields = WineLabelFields()
        if (!keepGuidance) guidance = ScanGuidance()
    }

    /** Preview whether [ocr]/[metrics] would beat the current best photo score. */
    fun wouldImproveBestPhoto(ocr: OcrResult, metrics: FrameMetrics): Boolean {
        val parsed = WineLabelParser.parseLines(ocr.lines, dictionary = dictionary)
        return frameScore(ocr, metrics, parsed) >= bestFrameScore
    }

    private fun updateStability(parsed: WineLabelFields) {
        fun hit(field: StableField, raw: String, minConf: FieldConfidence) {
            val v = raw.trim()
            if (v.isEmpty() || v == "NM") return
            val conf = when (field) {
                StableField.DOMAIN -> parsed.domain.confidence
                StableField.APPELLATION -> parsed.appellation.confidence
                StableField.VINTAGE -> parsed.vintage.confidence
                StableField.CUVEE -> parsed.cuvee.confidence
                StableField.GRAPE -> parsed.grapesConfidence
            }
            if (conf < minConf) return
            val key = WineLabelNormalizer.fold(v)
            val q = fieldHits.getOrPut(field) { ArrayDeque() }
            q.addLast(key)
            while (q.size > minStableHits + 2) q.removeFirst()
            val recent = q.takeLast(minOf(q.size, minStableHits))
            if (recent.size >= minStableHits && recent.all { it == key }) {
                stable += field
            } else if (field in stable && recent.distinct().size > 1) {
                // Conflicting value after stability - drop until re-confirmed.
                stable -= field
            }
        }

        hit(StableField.DOMAIN, parsed.domain.value, FieldConfidence.MEDIUM)
        hit(StableField.APPELLATION, parsed.appellation.value, FieldConfidence.MEDIUM)
        hit(StableField.VINTAGE, parsed.vintage.value, FieldConfidence.MEDIUM)
        hit(StableField.CUVEE, parsed.cuvee.value, FieldConfidence.MEDIUM)
        if (parsed.grapes.isNotEmpty()) {
            hit(StableField.GRAPE, parsed.grapes.first(), FieldConfidence.MEDIUM)
        }
    }

    /**
     * Auto-finish when estate + (appellation or grape) + vintage are stable,
     * or estate + appellation with enough frames when vintage is NM / absent.
     */
    private fun shouldAutoFinish(): Boolean {
        if (acceptedCount < minFramesBeforeAutoFinish) return false
        val hasEstate = StableField.DOMAIN in stable
        val hasAppellation = StableField.APPELLATION in stable
        val hasVintage = StableField.VINTAGE in stable
        val hasGrape = StableField.GRAPE in stable
        if (hasEstate && hasAppellation && hasVintage) return true
        if (hasEstate && hasVintage && hasGrape) return true
        if (hasEstate && hasAppellation && acceptedCount >= minFramesBeforeAutoFinish + 3) return true
        return false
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

data class LabelScanProgress(
    val domain: Boolean = false,
    val appellation: Boolean = false,
    val vintage: Boolean = false,
    val cuvee: Boolean = false,
    val grape: Boolean = false,
    val frameCount: Int = 0,
    val hint: ScanHint = ScanHint.NONE,
    val fields: WineLabelFields = WineLabelFields(),
    val finished: Boolean = false,
) {
    val stableCount: Int
        get() = listOf(domain, appellation, vintage, cuvee, grape).count { it }
}

/**
 * Pick the better of two OCR results (plain vs contrast-enhanced second pass).
 * Prefers more parseable signal; never invents text - only chooses an existing result.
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
