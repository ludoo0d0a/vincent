package fr.geoking.vincent.ai

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class OverlaySmootherTest {

    private fun square(cx: Float, cy: Float, half: Float = 20f) = listOf(
        OcrPoint(cx - half, cy - half),
        OcrPoint(cx + half, cy - half),
        OcrPoint(cx + half, cy + half),
        OcrPoint(cx - half, cy + half),
    )

    private fun lineTarget(text: String, cx: Float, cy: Float) = OverlayLineTarget(
        corners = square(cx, cy, 8f),
        text = text,
        kind = OverlayLineKind.NEUTRAL,
        field = null,
    )

    @Test
    fun cadence_alphaNeverPulses_andShapeMovesBetweenDetections() {
        val s = OverlaySmoother(clock = { 0L })
        val cadence = 550L
        s.submit(LabelOutline(square(100f, 100f), OutlineSource.TEXT_HULL), emptyList(), nowMs = 0L)
        var t = 0L
        // Simulate 60 fps between detections ~550 ms apart.
        while (t < cadence) {
            t += 16L
            val snap = s.animate(t)
            assertEquals(1f, snap.outline.alpha, "alpha must stay full during grace, t=$t")
            assertTrue(snap.outline.visible)
        }
        s.submit(LabelOutline(square(180f, 100f), OutlineSource.TEXT_HULL), emptyList(), nowMs = cadence)
        val afterDetect = s.snapshot()
        assertEquals(1f, afterDetect.outline.alpha)
        // Mid-interval frames must move the shape toward the new target.
        val mid = s.animate(cadence + 80L)
        val cx = mid.outline.points.map { it.x }.average()
        assertTrue(cx > 105.0 && cx < 175.0, "shape should ease toward 180, got cx=$cx")
        assertEquals(1f, mid.outline.alpha)

        // Second realistic cadence 450–700 ms.
        var t2 = cadence
        while (t2 < cadence + 650L) {
            t2 += 16L
            val snap = s.animate(t2)
            assertTrue(snap.outline.alpha >= 0.99f, "no pulse at t=$t2 alpha=${snap.outline.alpha}")
        }
    }

    @Test
    fun fadesThenDisappearsWhenLost() {
        var now = 0L
        val s = OverlaySmoother(fadeMs = 200L, minGraceMs = 100L, clock = { now })
        s.submit(
            LabelOutline(square(50f, 50f), OutlineSource.TEXT_HULL),
            listOf(lineTarget("A", 50f, 50f).copy(kind = OverlayLineKind.VALIDATED, field = StableField.DOMAIN)),
            nowMs = now,
        )
        now = 80L
        val still = s.animate(now)
        assertEquals(1f, still.outline.alpha)
        now = 200L
        val fading = s.animate(now)
        assertTrue(fading.outline.visible)
        assertTrue(fading.outline.alpha in 0.2f..0.9f, "alpha=${fading.outline.alpha}")
        now = 400L
        val gone = s.animate(now)
        assertFalse(gone.outline.visible)
        assertTrue(gone.lines.isEmpty() || gone.lines.none { it.visible })
        assertEquals(0f, gone.outline.alpha)
    }

    @Test
    fun noStaleOutlineAfterFade() {
        var now = 0L
        val s = OverlaySmoother(fadeMs = 150L, minGraceMs = 80L, clock = { now })
        s.submit(
            LabelOutline(square(10f, 10f), OutlineSource.EDGE_REFINED, cutOff = true),
            emptyList(),
            nowMs = now,
        )
        now = 400L
        val snap = s.animate(now)
        assertTrue(snap.outline.points.isEmpty())
        assertEquals(OutlineSource.NONE, snap.outline.source)
        assertFalse(snap.outline.cutOff)
    }

    @Test
    fun hullStartVertexChange_doesNotTwist() {
        val s = OverlaySmoother(clock = { 0L })
        val a = square(100f, 100f, 30f)
        // Same square, start vertex rotated by 2 (would twist if paired by index).
        val b = listOf(a[2], a[3], a[0], a[1]).map { OcrPoint(it.x + 10f, it.y) }
        s.submit(LabelOutline(a, OutlineSource.TEXT_HULL), emptyList(), 0L)
        s.submit(LabelOutline(b, OutlineSource.TEXT_HULL), emptyList(), 500L)
        val mid = s.animate(580L)
        // All displayed vertices should stay near the original square shifted slightly,
        // not jump to opposite corners (twist).
        val cx = mid.outline.points.map { it.x }.average()
        val cy = mid.outline.points.map { it.y }.average()
        assertTrue(cx in 95.0..120.0, "cx=$cx")
        assertTrue(cy in 90.0..110.0, "cy=$cy")
        val spanX = mid.outline.points.maxOf { it.x } - mid.outline.points.minOf { it.x }
        assertTrue(spanX in 40f..80f, "spanX=$spanX — twist would collapse or explode")
    }

    @Test
    fun linesMatchByTextAndProximity_notListIndex() {
        val s = OverlaySmoother(clock = { 0L })
        val first = listOf(
            lineTarget("CHATEAU", 40f, 40f),
            lineTarget("BANDOL", 40f, 80f),
        )
        s.submit(null, first, 0L)
        // OCR returns lines in reverse order on the next frame.
        val second = listOf(
            lineTarget("BANDOL", 42f, 82f),
            lineTarget("CHATEAU", 41f, 41f),
        )
        s.submit(null, second, 500L)
        val snap = s.animate(520L)
        val chateau = snap.lines.first { it.text.contains("CHATEAU") }
        val bandol = snap.lines.first { it.text.contains("BANDOL") }
        val chateauY = chateau.corners.map { it.y }.average()
        val bandolY = bandol.corners.map { it.y }.average()
        assertTrue(chateauY < bandolY, "CHATEAU must stay above BANDOL, y=$chateauY vs $bandolY")
        assertTrue(chateauY < 55.0, "CHATEAU highlight must not slide to BANDOL, y=$chateauY")
    }

    @Test
    fun holdVisible_keepsFullAlpha() {
        val s = OverlaySmoother(fadeMs = 100L, minGraceMs = 50L, clock = { 0L })
        s.submit(LabelOutline(square(20f, 20f), OutlineSource.TEXT_HULL), emptyList(), 0L)
        s.setHoldVisible(true)
        val snap = s.animate(400L)
        assertEquals(1f, snap.outline.alpha)
        assertTrue(snap.outline.visible)
    }

    @Test
    fun outlineProgressFollowsPerimeter_notArc() {
        val rect = listOf(
            OcrPoint(0f, 0f),
            OcrPoint(100f, 0f),
            OcrPoint(100f, 40f),
            OcrPoint(0f, 40f),
        )
        val half = OverlayGeometry.outlineProgressPoints(rect, 0.5f)
        assertTrue(half.size >= 2)
        // Half of perimeter 280 is 140 → TL→TR (100) then 40 down the right edge → (100, 40).
        val end = half.last()
        assertTrue(end.x >= 99f, "progress should travel along the outline, end=$end")
        assertTrue(end.y in 35f..40.5f, "end=$end")
        // An arc across the label would leave the perimeter; every progress point stays on an edge.
        for (p in half) {
            val onEdge = p.y <= 0.5f || p.y >= 39.5f || p.x <= 0.5f || p.x >= 99.5f
            assertTrue(onEdge, "progress left the outline at $p")
        }
    }
}
