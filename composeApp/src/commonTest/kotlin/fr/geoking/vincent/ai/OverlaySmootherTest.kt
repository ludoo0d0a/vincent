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

    @Test
    fun interpolatesTowardNewDetection() {
        val s = OverlaySmoother(lerpFactor = 0.5f, fadeMs = 400L, clock = { 0L })
        s.update(
            outline = LabelOutline(square(100f, 100f), OutlineSource.TEXT_HULL),
            lineCornersIn = emptyList(),
            lineStyles = emptyList(),
            nowMs = 0L,
        )
        val mid = s.update(
            outline = LabelOutline(square(200f, 100f), OutlineSource.TEXT_HULL),
            lineCornersIn = emptyList(),
            lineStyles = emptyList(),
            nowMs = 50L,
        )
        val cx = mid.outline.points.map { it.x }.average()
        assertTrue(cx in 120.0..180.0, "should lerp toward 200, got cx=$cx")
        assertEquals(1f, mid.outline.alpha)
    }

    @Test
    fun fadesThenDisappearsWhenLost() {
        var now = 0L
        val s = OverlaySmoother(fadeMs = 300L, clock = { now })
        s.update(
            outline = LabelOutline(square(50f, 50f), OutlineSource.TEXT_HULL),
            lineCornersIn = listOf(square(50f, 50f, 10f)),
            lineStyles = listOf(OverlayLineStyle(OverlayLineKind.VALIDATED, StableField.DOMAIN)),
            nowMs = now,
        )
        now = 150L
        val fading = s.tick(now)
        assertTrue(fading.outline.visible)
        assertTrue(fading.outline.alpha in 0.3f..0.7f, "alpha=${fading.outline.alpha}")
        now = 400L
        val gone = s.tick(now)
        assertFalse(gone.outline.visible)
        assertTrue(gone.lines.isEmpty() || gone.lines.none { it.visible })
        assertEquals(0f, gone.outline.alpha)
    }

    @Test
    fun noStaleOutlineAfterFade() {
        var now = 0L
        val s = OverlaySmoother(fadeMs = 200L, clock = { now })
        s.update(
            outline = LabelOutline(square(10f, 10f), OutlineSource.EDGE_REFINED, cutOff = true),
            lineCornersIn = emptyList(),
            lineStyles = emptyList(),
            nowMs = now,
        )
        now = 250L
        val snap = s.tick(now)
        assertTrue(snap.outline.points.isEmpty())
        assertEquals(OutlineSource.NONE, snap.outline.source)
        assertFalse(snap.outline.cutOff)
    }
}
