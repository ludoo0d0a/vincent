package fr.geoking.vincent.ai

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import fr.geoking.vincent.theme.VincentColors
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

private val AmberConfirm = Color(0xFFFFC857)
private val NeutralLine = Color.White.copy(alpha = 0.28f)
private val OutlineStroke = Color.White.copy(alpha = 0.92f)
private val OutlineFill = Color.White.copy(alpha = 0.08f)
private val CaptureArc = Color(0xFFFFE0A0)

/**
 * Draws smoothed label outline + text-line highlights over the camera preview.
 * Ignored by TalkBack ([clearAndSetSemantics]) — guidance text carries meaning.
 */
@Composable
fun ScanOverlayCanvas(
    overlay: SmoothedOverlay,
    flashAlpha: Float,
    modifier: Modifier = Modifier,
) {
    // Reused paths avoid allocating on every draw when geometry is unchanged.
    val outlinePath = remember { Path() }
    val linePath = remember { Path() }

    Canvas(
        modifier
            .fillMaxSize()
            .clearAndSetSemantics { },
    ) {
        val outline = overlay.outline
        if (outline.visible) {
            outlinePath.reset()
            val pts = outline.points
            outlinePath.moveTo(pts[0].x, pts[0].y)
            for (i in 1 until pts.size) {
                outlinePath.lineTo(pts[i].x, pts[i].y)
            }
            outlinePath.close()
            drawPath(
                outlinePath,
                color = OutlineFill.copy(alpha = OutlineFill.alpha * outline.alpha),
                style = Fill,
            )
            drawPath(
                outlinePath,
                color = OutlineStroke.copy(alpha = OutlineStroke.alpha * outline.alpha),
                style = Stroke(
                    width = 2.5.dp.toPx(),
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round,
                ),
            )
            // Hold-still capture progress along the outline perimeter.
            if (outline.captureProgress > 0.01f) {
                drawOutlineProgress(
                    points = pts,
                    progress = outline.captureProgress,
                    alpha = outline.alpha,
                    strokeWidth = 4.dp.toPx(),
                )
            }
        }

        for (line in overlay.lines) {
            if (!line.visible) continue
            val fill = when (line.kind) {
                OverlayLineKind.VALIDATED -> VincentColors.Green.copy(alpha = 0.28f * line.alpha)
                OverlayLineKind.TO_CONFIRM -> AmberConfirm.copy(alpha = 0.32f * line.alpha)
                OverlayLineKind.NEUTRAL -> NeutralLine.copy(alpha = 0.14f * line.alpha)
            }
            val stroke = when (line.kind) {
                OverlayLineKind.VALIDATED -> VincentColors.Green.copy(alpha = 0.85f * line.alpha)
                OverlayLineKind.TO_CONFIRM -> AmberConfirm.copy(alpha = 0.9f * line.alpha)
                OverlayLineKind.NEUTRAL -> Color.White.copy(alpha = 0.35f * line.alpha)
            }
            val corners = line.corners
            if (corners.size >= 4) {
                linePath.reset()
                linePath.moveTo(corners[0].x, corners[0].y)
                for (i in 1 until corners.size) {
                    linePath.lineTo(corners[i].x, corners[i].y)
                }
                linePath.close()
                drawPath(linePath, color = fill, style = Fill)
                drawPath(
                    linePath,
                    color = stroke,
                    style = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                )
            } else if (corners.size >= 2) {
                // Degenerate: soft rounded AABB.
                var minX = corners[0].x
                var minY = corners[0].y
                var maxX = corners[0].x
                var maxY = corners[0].y
                for (p in corners) {
                    minX = min(minX, p.x)
                    minY = min(minY, p.y)
                    maxX = max(maxX, p.x)
                    maxY = max(maxY, p.y)
                }
                val pad = 4.dp.toPx()
                drawRoundRect(
                    color = fill,
                    topLeft = Offset(minX - pad, minY - pad),
                    size = Size((maxX - minX) + pad * 2, (maxY - minY) + pad * 2),
                    cornerRadius = CornerRadius(8.dp.toPx(), 8.dp.toPx()),
                )
                drawRoundRect(
                    color = stroke,
                    topLeft = Offset(minX - pad, minY - pad),
                    size = Size((maxX - minX) + pad * 2, (maxY - minY) + pad * 2),
                    cornerRadius = CornerRadius(8.dp.toPx(), 8.dp.toPx()),
                    style = Stroke(width = 1.6.dp.toPx()),
                )
            }
        }

        if (flashAlpha > 0.01f) {
            drawRect(Color.White.copy(alpha = flashAlpha.coerceIn(0f, 1f)))
        }
    }
}

/** Walk the polygon perimeter and stroke a fraction of it (hold-still progress). */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawOutlineProgress(
    points: List<OcrPoint>,
    progress: Float,
    alpha: Float,
    strokeWidth: Float,
) {
    if (points.size < 2) return
    val ring = points + points.first()
    val segLens = FloatArray(ring.size - 1)
    var total = 0f
    for (i in 0 until ring.size - 1) {
        val len = hypot(
            (ring[i + 1].x - ring[i].x).toDouble(),
            (ring[i + 1].y - ring[i].y).toDouble(),
        ).toFloat()
        segLens[i] = len
        total += len
    }
    if (total < 1f) return
    var remaining = total * progress.coerceIn(0f, 1f)
    val path = Path()
    var started = false
    for (i in 0 until ring.size - 1) {
        if (remaining <= 0f) break
        val len = segLens[i]
        val a = ring[i]
        val b = ring[i + 1]
        if (!started) {
            path.moveTo(a.x, a.y)
            started = true
        }
        if (remaining >= len) {
            path.lineTo(b.x, b.y)
            remaining -= len
        } else {
            val t = remaining / len.coerceAtLeast(1e-3f)
            path.lineTo(a.x + (b.x - a.x) * t, a.y + (b.y - a.y) * t)
            remaining = 0f
        }
    }
    drawPath(
        path,
        color = CaptureArc.copy(alpha = 0.95f * alpha),
        style = Stroke(width = strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round),
    )
}

/** Corner list for overlay: prefer ML Kit corners, else box corners. */
internal fun ocrLineCorners(line: OcrLine): List<OcrPoint> {
    val c = line.corners
    if (c != null && c.size >= 3) return c
    val box = line.box ?: return emptyList()
    return listOf(
        OcrPoint(box.left, box.top),
        OcrPoint(box.right, box.top),
        OcrPoint(box.right, box.bottom),
        OcrPoint(box.left, box.bottom),
    )
}
