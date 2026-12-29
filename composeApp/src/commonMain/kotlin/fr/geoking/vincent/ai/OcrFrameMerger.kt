package fr.geoking.vincent.ai

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Multi-frame OCR merge for live label scan (PR 2).
 *
 * Pure, testable logic: match similar lines by normalised text and position,
 * vote by frequency and confidence, prefer the more complete version of a line
 * cut at an edge, and join partial left/right fragments only when overlap is clear.
 * Never invents characters that were not observed in some frame.
 */
object OcrFrameMerger {

 private const val Y_BAND_FRAC = 0.045f
 /** Stricter than early builds (3): short overlaps glued garbled fragments. */
 private const val MIN_JOIN_OVERLAP_CHARS = 5
 private const val MIN_JOIN_OVERLAP_RATIO = 0.45f

 /**
 * Merge OCR results from successive camera frames into one [OcrResult].
 * Empty input yields an empty result. A single frame is returned sorted by Y when boxes exist.
 */
 fun merge(frames: List<OcrResult>): OcrResult {
 if (frames.isEmpty()) return OcrResult("")
 if (frames.size == 1) return sortLines(frames.first())

 val imgW = frames.maxOf { it.imageWidth }
 val imgH = frames.maxOf { it.imageHeight }.coerceAtLeast(1)

 val clusters = mutableListOf<LineCluster>()
 for (frame in frames) {
 for (line in frame.lines) {
 val text = line.text.trim().replace(Regex("""\s+"""), " ")
 if (text.isEmpty()) continue
 val obs = LineObservation(text, line.box, line.relativeHeight, line.confidence)
 val match = clusters.firstOrNull { it.matches(obs, imgH) }
 if (match != null) {
 match.add(obs)
 } else {
 clusters += LineCluster(obs)
 }
 }
 }

 joinPartialFragments(clusters, imgW, imgH)

 val mergedLines = clusters
 .mapNotNull { it.bestLine() }
 .sortedWith(compareBy({ it.box?.centerY ?: Float.MAX_VALUE }, { it.box?.left ?: 0f }))

 val result = OcrResult(
 fullText = mergedLines.joinToString("\n") { it.text },
 lines = mergedLines,
 imageWidth = imgW,
 imageHeight = if (imgH == 1 && frames.all { it.imageHeight == 0 }) 0 else imgH,
 )
 // Final pass: same-band fragments with a small gap (curved bottle) join
 // left→right even without character overlap.
 return OcrUprightNormalizer.assembleVisualLines(result)
 }

 private fun sortLines(result: OcrResult): OcrResult {
 if (result.lines.none { it.box != null }) return result
 val sorted = result.lines.sortedWith(
 compareBy({ it.box?.centerY ?: Float.MAX_VALUE }, { it.box?.left ?: 0f }),
 )
 return result.copy(
 fullText = sorted.joinToString("\n") { it.text },
 lines = sorted,
 )
 }

 /**
 * Join left/right cut fragments when they share a clear overlapping token sequence
 * and sit on the same horizontal band. Only concatenates observed text - never
 * invents characters between fragments.
 */
 private fun joinPartialFragments(clusters: MutableList<LineCluster>, imgW: Int, imgH: Int) {
 if (clusters.size < 2) return
 var changed = true
 while (changed) {
 changed = false
 outer@ for (i in clusters.indices) {
 for (j in clusters.indices) {
 if (i == j) continue
 val a = clusters[i]
 val b = clusters[j]
 if (!sameBand(a, b, imgH)) continue
 val leftFirst = when {
 a.avgCenterX() != null && b.avgCenterX() != null ->
 a.avgCenterX()!! <= b.avgCenterX()!!
 else -> true
 }
 val (left, right) = if (leftFirst) a to b else b to a
 val joined = tryJoin(left.bestText(), right.bestText())
 val gapJoin = if (joined == null) {
 tryGapJoin(left, right, imgW)
 } else {
 null
 }
 val ordered = joined ?: gapJoin ?: continue
 val keep = left
 val drop = right
 keep.mergeFrom(drop, ordered)
 clusters.remove(drop)
 changed = true
 break@outer
 }
 }
 }
 }

 /** Join neighbouring same-band short fragments with a small horizontal gap. */
 private fun tryGapJoin(left: LineCluster, right: LineCluster, imgW: Int): String? {
 // Gap join needs geometry: without boxes we must not invent adjacency
 // (e.g. "DOMAINE X" + "2019" sharing a null-Y band).
 val a = left.avgBox() ?: return null
 val b = right.avgBox() ?: return null
 val iou = OverlayGeometry.iou(a, b)
 if (iou >= 0.35f) return null // stacked different lines, not a side-by-side split
 val gap = b.left - a.right
 val charW = max(a.height, b.height) * 0.55f
 val maxGap = max(charW * 2.2f, imgW * 0.04f)
 if (gap > maxGap || gap < -charW * 0.5f) return null
 val la = left.bestText().trim()
 val lb = right.bestText().trim()
 if (la.isEmpty() || lb.isEmpty()) return null
 if (WineLabelNormalizer.fold(la) == WineLabelNormalizer.fold(lb)) {
 return if (la.length >= lb.length) la else lb
 }
 // Only glue short fragments (curved-label splits), never two full words
 // that merely share a band because boxes defaulted to the same Y.
 if (min(la.length, lb.length) > 12) return null
 return "$la $lb".replace(Regex("""\s+"""), " ").trim()
 }

 /**
 * Join [left] + [right] when one ends with a prefix of the other (or vice versa)
 * with enough overlapping characters. Returns the longer composed string, or null.
 */
 internal fun tryJoin(left: String, right: String): String? {
 val a = left.trim()
 val b = right.trim()
 if (a.isEmpty() || b.isEmpty()) return null
 if (a == b) return a
 val fa = WineLabelNormalizer.fold(a)
 val fb = WineLabelNormalizer.fold(b)
 if (fa == fb) return if (a.length >= b.length) a else b

 // One fully contains the other (cut edge: more complete wins).
 if (fa.contains(fb) && fb.length >= MIN_JOIN_OVERLAP_CHARS) {
 return if (a.length >= b.length) a else b
 }
 if (fb.contains(fa) && fa.length >= MIN_JOIN_OVERLAP_CHARS) {
 return if (b.length >= a.length) b else a
 }

 // Suffix of a == prefix of b
 val maxOverlap = min(fa.length, fb.length)
 var best = 0
 for (n in maxOverlap downTo MIN_JOIN_OVERLAP_CHARS) {
 if (fa.takeLast(n) == fb.take(n)) {
 best = n
 break
 }
 }
 if (best > 0) {
 val ratio = best.toFloat() / max(fa.length, fb.length).toFloat()
 if (best >= MIN_JOIN_OVERLAP_CHARS || ratio >= MIN_JOIN_OVERLAP_RATIO) {
 // Drop the overlapping prefix of [b]; append only its novel tail.
 val dropChars = charsCoveringFoldedPrefix(b, best)
 return (a + b.drop(dropChars)).replace(Regex("""\s+"""), " ").trim()
 }
 }

 // Prefix of a == suffix of b: emit b then a
 best = 0
 for (n in maxOverlap downTo MIN_JOIN_OVERLAP_CHARS) {
 if (fb.takeLast(n) == fa.take(n)) {
 best = n
 break
 }
 }
 if (best > 0) {
 val ratio = best.toFloat() / max(fa.length, fb.length).toFloat()
 if (best >= MIN_JOIN_OVERLAP_CHARS || ratio >= MIN_JOIN_OVERLAP_RATIO) {
 val dropChars = charsCoveringFoldedPrefix(a, best)
 return (b + a.drop(dropChars)).replace(Regex("""\s+"""), " ").trim()
 }
 }
 return null
 }

 /**
 * How many original characters cover the first [foldedLen] characters of fold(original).
 * Must not call [WineLabelNormalizer.fold] on a single space (it trims to empty);
 * whitespace counts as one folded character, matching fold()'s normalised spaces.
 */
 private fun charsCoveringFoldedPrefix(original: String, foldedLen: Int): Int {
 var folded = 0
 var i = 0
 while (i < original.length && folded < foldedLen) {
 val ch = original[i]
 folded += when {
 ch.isWhitespace() -> 1
 else -> {
 val piece = WineLabelNormalizer.fold(ch.toString())
 if (piece.isEmpty()) 1 else piece.length
 }
 }
 i++
 }
 return i.coerceIn(0, original.length)
 }

 private fun sameBand(a: LineCluster, b: LineCluster, imgH: Int): Boolean {
 val ya = a.avgCenterY() ?: return a.bestText().isNotBlank()
 val yb = b.avgCenterY() ?: return false
 val band = max(imgH * Y_BAND_FRAC, 12f)
 return abs(ya - yb) <= band
 }

 private data class LineObservation(
 val text: String,
 val box: OcrBox?,
 val relativeHeight: Float,
 val confidence: Float,
 ) {
 val folded: String = WineLabelNormalizer.fold(text).replace(Regex("""[^a-z0-9 ]+"""), " ")
 .replace(Regex("""\s+"""), " ").trim()
 val score: Float
 get() = confidence.coerceIn(0f, 1f) * 0.55f +
 relativeHeight.coerceIn(0f, 1f) * 0.35f +
 (text.length.coerceAtMost(40) / 40f) * 0.10f
 }

 private class LineCluster(first: LineObservation) {
 private val observations = mutableListOf(first)

 fun add(obs: LineObservation) {
 observations += obs
 }

 fun mergeFrom(other: LineCluster, joinedText: String) {
 observations += other.observations
 // Synthetic observation carrying the joined text (all chars came from observations).
 val conf = max(bestConfidence(), other.bestConfidence())
 val h = max(bestHeight(), other.bestHeight())
 val box = mergeBoxes(avgBox(), other.avgBox())
 observations += LineObservation(joinedText, box, h, conf)
 }

 fun matches(obs: LineObservation, imgH: Int): Boolean {
 val best = observations.maxBy { it.score }
 if (textsCompatible(best.folded, obs.folded)) {
 val ya = avgCenterY()
 val yb = obs.box?.centerY
 if (ya == null || yb == null) return true
 val band = max(imgH * Y_BAND_FRAC, 14f)
 return abs(ya - yb) <= band * 1.6f
 }
 return false
 }

 fun bestText(): String = observations.maxBy { it.score }.text

 fun bestLine(): OcrLine? {
 if (observations.isEmpty()) return null
 // Vote first: the most frequent reading beats a longer but rarely seen one.
 val byVote = observations
 .groupBy { WineLabelNormalizer.fold(it.text) }
 .entries
 .maxBy { (_, group) ->
 group.size * 10f + group.maxOf { it.score }
 }
 val winner = byVote.value.maxBy { it.score }
 // Genuine cut-edge completion: a longer observation that clearly extends the
 // voted winner (prefix / contains) may win only when it is not rare relative
 // to the vote (at least half the votes, or tied when the winner looks truncated).
 val winnerFold = winner.folded
 val extensions = observations
 .filter {
 val f = WineLabelNormalizer.fold(it.text)
 f != winnerFold && textsCompatible(f, winnerFold) &&
 (f.replace(" ", "").startsWith(winnerFold.replace(" ", "")) ||
 f.replace(" ", "").contains(winnerFold.replace(" ", ""))) &&
 it.text.length > winner.text.length + 1
 }
 val moreComplete = extensions.maxByOrNull { it.text.length }
 val extensionVotes = moreComplete?.let { ext ->
 observations.count {
 WineLabelNormalizer.fold(it.text) == WineLabelNormalizer.fold(ext.text)
 }
 } ?: 0
 val chosen = when {
 moreComplete != null && extensionVotes * 2 >= byVote.value.size -> moreComplete
 else -> winner
 }
 // Confidence of the chosen reading's own votes — do not inflate to cluster max.
 val chosenFold = WineLabelNormalizer.fold(chosen.text)
 val chosenGroup = observations.filter {
 WineLabelNormalizer.fold(it.text) == chosenFold
 }
 val conf = if (chosenGroup.isEmpty()) {
 chosen.confidence
 } else {
 chosenGroup.map { it.confidence }.average().toFloat()
 }
 return OcrLine(
 text = chosen.text,
 box = avgBox() ?: chosen.box,
 relativeHeight = chosenGroup.maxOfOrNull { it.relativeHeight } ?: chosen.relativeHeight,
 confidence = conf.coerceIn(0f, 1f),
 )
 }

 fun avgCenterY(): Float? {
 val ys = observations.mapNotNull { it.box?.centerY }
 return if (ys.isEmpty()) null else ys.average().toFloat()
 }

 fun avgCenterX(): Float? {
 val xs = observations.mapNotNull { it.box?.centerX }
 return if (xs.isEmpty()) null else xs.average().toFloat()
 }

 fun avgBox(): OcrBox? {
 val boxes = observations.mapNotNull { it.box }
 if (boxes.isEmpty()) return null
 return OcrBox(
 left = boxes.map { it.left }.average().toFloat(),
 top = boxes.map { it.top }.average().toFloat(),
 right = boxes.map { it.right }.average().toFloat(),
 bottom = boxes.map { it.bottom }.average().toFloat(),
 )
 }

 private fun bestConfidence(): Float = observations.maxOf { it.confidence }
 private fun bestHeight(): Float = observations.maxOf { it.relativeHeight }
 }

 /** Same-line OCR variants (folded). Used by merge and live bottle-change checks. */
 internal fun linesCompatible(aFolded: String, bFolded: String): Boolean =
     textsCompatible(aFolded, bFolded)

 private fun textsCompatible(a: String, b: String): Boolean {
 if (a.isEmpty() || b.isEmpty()) return false
 if (a == b) return true
 if (WineLabelNormalizer.fuzzyMatch(a, b)) return true
 val ca = a.replace(" ", "")
 val cb = b.replace(" ", "")
 if (ca == cb) return true
 // Prefix / suffix cuts (glare hiding a word, edge crop).
 val minLen = min(ca.length, cb.length)
 if (minLen >= 4) {
 if (ca.startsWith(cb) || cb.startsWith(ca) || ca.endsWith(cb) || cb.endsWith(ca)) {
 return abs(ca.length - cb.length) <= max(3, minLen / 2)
 }
 // Shared long substring (contains) for cut edges.
 if (ca.contains(cb) || cb.contains(ca)) return true
 }
 // Token overlap for multi-word lines.
 val ta = a.split(" ").filter { it.length >= 2 }.toSet()
 val tb = b.split(" ").filter { it.length >= 2 }.toSet()
 if (ta.isNotEmpty() && tb.isNotEmpty()) {
 val inter = ta.intersect(tb).size
 val union = ta.union(tb).size
 if (union > 0 && inter.toFloat() / union >= 0.5f && inter >= 1) return true
 }
 return false
 }

 private fun mergeBoxes(a: OcrBox?, b: OcrBox?): OcrBox? {
 if (a == null) return b
 if (b == null) return a
 return OcrBox(
 left = min(a.left, b.left),
 top = min(a.top, b.top),
 right = max(a.right, b.right),
 bottom = max(a.bottom, b.bottom),
 )
 }
}
