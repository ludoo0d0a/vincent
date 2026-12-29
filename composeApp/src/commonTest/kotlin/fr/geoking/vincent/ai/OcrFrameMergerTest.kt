package fr.geoking.vincent.ai

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class OcrFrameMergerTest {

 private fun line(
 text: String,
 left: Float = 10f,
 top: Float = 40f,
 right: Float = 200f,
 bottom: Float = 70f,
 relativeHeight: Float = 0.8f,
 confidence: Float = 0.9f,
 ) = OcrLine(
 text = text,
 box = OcrBox(left, top, right, bottom),
 relativeHeight = relativeHeight,
 confidence = confidence,
 )

 private fun frame(vararg lines: OcrLine, w: Int = 400, h: Int = 600) = OcrResult(
 fullText = lines.joinToString("\n") { it.text },
 lines = lines.toList(),
 imageWidth = w,
 imageHeight = h,
 )

 @Test
 fun glareHidesWordInSomeFrames_prefersCompleteLine() {
 // Old expectation preferred the single longer reading over two short votes —
 // that was the bug (garbled long lines could win). Vote wins unless the
 // completion has comparable support. Give the complete line a majority.
 val short = frame(
 line("Domaine", top = 40f, bottom = 70f, confidence = 0.7f),
 line("Bandol", top = 100f, bottom = 130f),
 line("2018", top = 160f, bottom = 190f),
 )
 val full = frame(
 line("Domaine Tempier", top = 42f, bottom = 72f, confidence = 0.95f),
 line("Bandol", top = 102f, bottom = 132f),
 line("2018", top = 162f, bottom = 192f),
 )
 val merged = OcrFrameMerger.merge(listOf(short, full, full, full))
 assertTrue(
 merged.lines.any {
 WineLabelNormalizer.fold(it.text).contains("tempier")
 },
 "expected Domaine Tempier in ${merged.fullText}",
 )
 assertTrue(merged.fullText.contains("Bandol", ignoreCase = true))
 assertTrue(merged.fullText.contains("2018"))
 }

 @Test
 fun longerRareReading_losesToVotedShorter() {
 val frames = listOf(
 frame(line("Clos de la Roche", top = 40f, confidence = 0.9f)),
 frame(line("Clos de la Roche", top = 41f, confidence = 0.9f)),
 frame(line("Clos de la Roche Extra Long Garbled Tail XX", top = 42f, confidence = 0.95f)),
 frame(line("Clos de la Roche", top = 43f, confidence = 0.9f)),
 )
 val merged = OcrFrameMerger.merge(frames)
 assertTrue(
 WineLabelNormalizer.fold(merged.fullText).contains("roche"),
 merged.fullText,
 )
 assertFalse(
 WineLabelNormalizer.fold(merged.fullText).contains("garbled"),
 "rare longer reading must not beat the vote: ${merged.fullText}",
 )
 }

 @Test
 fun shortOverlap_doesNotJoinFragments() {
 // Stricter join: 3-char overlap used to glue garbage; require clearer overlap.
 assertEquals(null, OcrFrameMerger.tryJoin("LA LO", "O VI"))
 assertEquals(null, OcrFrameMerger.tryJoin("abcde", "cdefg")) // 3-char overlap only
 }

 @Test
 fun cutEdge_prefersMoreCompleteVersion() {
 val leftCut = frame(line("maine Tempier", left = 0f, top = 40f, right = 180f, bottom = 70f))
 val full = frame(line("Domaine Tempier", left = 10f, top = 42f, right = 220f, bottom = 72f, confidence = 0.95f))
 val merged = OcrFrameMerger.merge(listOf(leftCut, full))
 assertTrue(
 WineLabelNormalizer.fold(merged.lines.first().text).contains("domaine"),
 merged.fullText,
 )
 assertTrue(merged.lines.first().text.contains("Tempier", ignoreCase = true))
 }

 @Test
 fun leftRightFragments_joinWhenOverlapClear() {
 val left = frame(
 line("Chateau Marg", left = 10f, top = 50f, right = 160f, bottom = 80f, confidence = 0.8f),
 )
 val right = frame(
 line("teau Margaux", left = 80f, top = 52f, right = 260f, bottom = 82f, confidence = 0.85f),
 )
 val joined = OcrFrameMerger.tryJoin("Chateau Marg", "teau Margaux")
 assertEquals("Chateau Margaux", joined)

 val merged = OcrFrameMerger.merge(listOf(left, right))
 assertTrue(
 WineLabelNormalizer.fold(merged.fullText).contains("margaux"),
 merged.fullText,
 )
 }

 @Test
 fun neverInventsText_noJoinWithoutOverlap() {
 assertEquals(null, OcrFrameMerger.tryJoin("Domaine X", "Bandol 2018"))
 assertEquals(null, OcrFrameMerger.tryJoin("abc", "xyz"))
 }

 @Test
 fun noisyVintageDigits_voteForFrequentReading() {
 val frames = listOf(
 frame(line("Domaine Z", top = 40f), line("2018", top = 160f, confidence = 0.6f)),
 frame(line("Domaine Z", top = 41f), line("2018", top = 161f, confidence = 0.9f)),
 frame(line("Domaine Z", top = 42f), line("2013", top = 162f, confidence = 0.4f)), // glare digit noise once
 frame(line("Domaine Z", top = 43f), line("2018", top = 163f, confidence = 0.85f)),
 )
 val merged = OcrFrameMerger.merge(frames)
 val vintages = merged.lines.filter {
 WineLabelNormalizer.fold(it.text).contains("201")
 }
 assertTrue(vintages.any { it.text.contains("2018") }, merged.fullText)
 // Conflicting 2013 seen once should not replace the voted 2018 as the only vintage line
 // (both may coexist as separate clusters if positions differ slightly - ensure 2018 present).
 assertTrue(merged.fullText.contains("2018"))
 }

 @Test
 fun conflictingLineSeenOnce_doesNotDominate() {
 val frames = listOf(
 frame(line("Clos de la Roche", top = 40f, confidence = 0.9f)),
 frame(line("Clos de la Roche", top = 41f, confidence = 0.9f)),
 frame(line("Clos Saint Denis", top = 42f, confidence = 0.5f)), // single conflict
 frame(line("Clos de la Roche", top = 43f, confidence = 0.95f)),
 )
 val merged = OcrFrameMerger.merge(frames)
 assertTrue(
 WineLabelNormalizer.fold(merged.fullText).contains("roche"),
 merged.fullText,
 )
 }

 @Test
 fun emptyAndSingleFrame() {
 assertTrue(OcrFrameMerger.merge(emptyList()).isBlank)
 val one = frame(line("Hello"))
 assertEquals("Hello", OcrFrameMerger.merge(listOf(one)).fullText)
 }

 @Test
 fun mergeFramesDelegates() {
 val a = frame(line("A", relativeHeight = 0.4f))
 val b = frame(line("A", relativeHeight = 0.9f), line("B", relativeHeight = 0.3f))
 val merged = OcrResult.mergeFrames(listOf(a, b))
 assertTrue(merged.lines.any { it.text == "A" })
 assertTrue(merged.lines.any { it.text == "B" })
 }
}
