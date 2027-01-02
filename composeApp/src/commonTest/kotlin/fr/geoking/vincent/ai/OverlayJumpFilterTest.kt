package fr.geoking.vincent.ai

import kotlin.math.abs
import kotlin.math.hypot
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * GK-63 part 1: resampled outline compare, jump candidate confirmation,
 * slide bypass, and miss hold / fade.
 */
class OverlayJumpFilterTest {

    private val previewW = 1080f
    private val previewH = 1920f
    private val diagonal = hypot(previewW, previewH)
    private val jumpPx = diagonal * OverlaySmoother.JUMP_THRESHOLD_FRACTION

    private fun square(cx: Float, cy: Float, half: Float = 40f) = listOf(
        OcrPoint(cx - half, cy - half),
        OcrPoint(cx + half, cy - half),
        OcrPoint(cx + half, cy + half),
        OcrPoint(cx - half, cy + half),
    )

    private fun pentagon(cx: Float, cy: Float, r: Float = 40f): List<OcrPoint> {
        // Irregular 5-gon around (cx, cy) — different vertex count than [square].
        return listOf(
            OcrPoint(cx - r, cy - r * 0.6f),
            OcrPoint(cx + r * 0.2f, cy - r),
            OcrPoint(cx + r, cy - r * 0.1f),
            OcrPoint(cx + r * 0.4f, cy + r),
            OcrPoint(cx - r * 0.7f, cy + r * 0.8f),
        )
    }

    private fun smoother(
        minGraceMs: Long = 900L,
        fadeMs: Long = 280L,
        candidateTtlMs: Long = OverlaySmoother.CANDIDATE_TTL_MS,
    ) = OverlaySmoother(
        fadeMs = fadeMs,
        minGraceMs = minGraceMs,
        candidateTtlMs = candidateTtlMs,
        defaultPreviewWidth = previewW,
        defaultPreviewHeight = previewH,
        clock = { 0L },
    )

    private fun centroid(points: List<OcrPoint>): Pair<Double, Double> {
        val cx = points.map { it.x }.average()
        val cy = points.map { it.y }.average()
        return cx to cy
    }

    @Test
    fun resample_vertexCountInvariant_andConsistentWinding() {
        val a = OverlayGeometry.alignRing(square(200f, 300f, 50f), count = 32)
        val b = OverlayGeometry.alignRing(pentagon(200f, 300f, 50f), count = 32)
        assertEquals(32, a.size)
        assertEquals(32, b.size)
        assertTrue(OverlayGeometry.signedArea(a) > 0f, "expected CCW winding for square ring")
        assertTrue(OverlayGeometry.signedArea(b) > 0f, "expected CCW winding for pentagon ring")

        // Clockwise input must flip to CCW before sampling.
        val cw = square(200f, 300f, 50f).asReversed()
        val alignedCw = OverlayGeometry.alignRing(cw, count = 32)
        assertTrue(OverlayGeometry.signedArea(alignedCw) > 0f)

        // Canonical start is the leftmost (then topmost) sample.
        val start = alignedCw.first()
        for (p in alignedCw) {
            assertTrue(
                start.x < p.x + 0.05f || (abs(start.x - p.x) <= 0.05f && start.y <= p.y + 0.05f),
                "canonical start should be top-leftish, start=$start vs $p",
            )
        }

        // Same shape, different vertex count → comparable after resample.
        val dist = OverlayGeometry.meanPointDistance(
            OverlayGeometry.alignRing(square(200f, 300f, 50f), count = 32),
            OverlayGeometry.alignRing(
                // denser sampling of the same square perimeter
                listOf(
                    OcrPoint(150f, 250f), OcrPoint(175f, 250f), OcrPoint(200f, 250f),
                    OcrPoint(225f, 250f), OcrPoint(250f, 250f), OcrPoint(250f, 275f),
                    OcrPoint(250f, 300f), OcrPoint(250f, 325f), OcrPoint(250f, 350f),
                    OcrPoint(225f, 350f), OcrPoint(200f, 350f), OcrPoint(175f, 350f),
                    OcrPoint(150f, 350f), OcrPoint(150f, 325f), OcrPoint(150f, 300f),
                    OcrPoint(150f, 275f),
                ),
                count = 32,
            ),
        )
        assertTrue(dist < 3f, "same square at different vertex counts should match, dist=$dist")
    }

    @Test
    fun jump_rejectedThenConfirmed_onNextDetection() {
        val s = smoother()
        val base = square(200f, 400f)
        // ~150 px translation ≈ 6.8% of diagonal → above 4% jump threshold.
        val jumped = square(200f + jumpPx * 1.7f, 400f)
        assertTrue(jumpPx * 1.7f > jumpPx)

        s.submit(LabelOutline(base, OutlineSource.TEXT_HULL), emptyList(), nowMs = 0L)
        val afterJump = s.submit(LabelOutline(jumped, OutlineSource.TEXT_HULL), emptyList(), nowMs = 350L)
        val (cx1, _) = centroid(afterJump.outline.points)
        assertTrue(
            abs(cx1 - 200.0) < 25.0,
            "isolated jump must not move the displayed outline yet, cx=$cx1",
        )

        // Confirming frame near the candidate.
        val confirm = square(200f + jumpPx * 1.75f, 402f)
        val afterConfirm = s.submit(LabelOutline(confirm, OutlineSource.TEXT_HULL), emptyList(), nowMs = 700L)
        // Target accepted: easing may not have finished, but centroid must leave the base.
        val mid = s.animate(780L)
        val (cx2, _) = centroid(mid.outline.points)
        assertTrue(cx2 > 200.0 + jumpPx, "confirmed jump should become the target, cx=$cx2")
        assertEquals(1f, afterConfirm.outline.alpha)
    }

    @Test
    fun singleFrameOutlier_isIgnored() {
        val s = smoother()
        val base = square(300f, 500f)
        val outlier = square(300f + jumpPx * 2.2f, 500f + jumpPx * 1.5f)
        s.submit(LabelOutline(base, OutlineSource.TEXT_HULL), emptyList(), nowMs = 0L)
        s.submit(LabelOutline(outlier, OutlineSource.TEXT_HULL), emptyList(), nowMs = 350L)
        // Next detection is back near the original — small move, clears the candidate.
        val back = square(305f, 502f)
        s.submit(LabelOutline(back, OutlineSource.TEXT_HULL), emptyList(), nowMs = 700L)
        val mid = s.animate(780L)
        val (cx, cy) = centroid(mid.outline.points)
        assertTrue(abs(cx - 300.0) < 40.0, "outlier must not stick, cx=$cx")
        assertTrue(abs(cy - 500.0) < 40.0, "outlier must not stick, cy=$cy")
        assertTrue(
            OverlayGeometry.meanPointDistance(
                OverlayGeometry.alignRing(mid.outline.points),
                OverlayGeometry.alignRing(outlier),
            ) > jumpPx,
            "displayed outline must stay far from the rejected outlier",
        )
    }

    @Test
    fun consistentSlide_acceptedWithoutConfirmationDelay() {
        val s = smoother()
        val step = jumpPx * 1.3f
        s.submit(LabelOutline(square(200f, 400f), OutlineSource.TEXT_HULL), emptyList(), nowMs = 0L)
        // First large step → candidate only.
        s.submit(LabelOutline(square(200f + step, 400f), OutlineSource.TEXT_HULL), emptyList(), nowMs = 350L)
        val held = s.snapshot()
        assertTrue(abs(centroid(held.outline.points).first - 200.0) < 30.0)

        // Second step continues in +x → slide bypass, accept immediately.
        val sliding = s.submit(
            LabelOutline(square(200f + step * 2f, 400f), OutlineSource.TEXT_HULL),
            emptyList(),
            nowMs = 700L,
        )
        val mid = s.animate(780L)
        val cx = centroid(mid.outline.points).first
        assertTrue(cx > 200.0 + step, "slide must update without waiting for a third confirm, cx=$cx")
        assertEquals(1f, sliding.outline.alpha)
    }

    @Test
    fun missedDetections_holdThenFade() {
        // ~2 OCR ticks of hold, then fade on the 3rd — matches today's grace/fade.
        val grace = 700L
        val fade = 200L
        val s = smoother(minGraceMs = grace, fadeMs = fade)
        s.submit(LabelOutline(square(180f, 220f), OutlineSource.EDGE_REFINED), emptyList(), nowMs = 0L)

        // Two missing ticks (~350 ms each): still full alpha.
        val hold1 = s.animate(350L)
        assertEquals(1f, hold1.outline.alpha)
        assertTrue(hold1.outline.visible)
        val hold2 = s.animate(700L)
        assertEquals(1f, hold2.outline.alpha)
        assertTrue(hold2.outline.visible)

        // Into the fade window (3rd miss).
        val fading = s.animate(grace + fade / 2)
        assertTrue(fading.outline.visible)
        assertTrue(fading.outline.alpha in 0.15f..0.9f, "alpha=${fading.outline.alpha}")

        val gone = s.animate(grace + fade + 20L)
        assertFalse(gone.outline.visible)
        assertTrue(gone.outline.points.isEmpty())
    }

    @Test
    fun unconfirmedCandidate_expiresByTtl() {
        val s = smoother(candidateTtlMs = 750L)
        s.submit(LabelOutline(square(200f, 400f), OutlineSource.TEXT_HULL), emptyList(), nowMs = 0L)
        s.submit(
            LabelOutline(square(200f + jumpPx * 2f, 400f), OutlineSource.TEXT_HULL),
            emptyList(),
            nowMs = 350L,
        )
        // Past TTL with no confirming outline: still showing the original.
        s.animate(1200L)
        val late = s.submit(
            LabelOutline(square(210f, 405f), OutlineSource.TEXT_HULL),
            emptyList(),
            nowMs = 1200L,
        )
        val cx = centroid(late.outline.points).first
        assertTrue(abs(cx - 200.0) < 40.0, "expired candidate must not apply, cx=$cx")
    }

    @Test
    fun motionInvalidation_stillClearsImmediately() {
        val s = smoother()
        s.submit(LabelOutline(square(200f, 400f), OutlineSource.TEXT_HULL), emptyList(), nowMs = 0L)
        assertTrue(s.snapshot().outline.visible)
        val cleared = s.invalidateForMotion(400L)
        assertFalse(cleared.outline.visible)
        assertTrue(cleared.outline.points.isEmpty())
    }
}
