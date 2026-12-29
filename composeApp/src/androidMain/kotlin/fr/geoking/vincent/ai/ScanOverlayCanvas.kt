package fr.geoking.vincent.ai

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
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
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import fr.geoking.vincent.theme.VincentColors
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import android.graphics.Paint as AndroidPaint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface

private val AmberConfirm = Color(0xFFFFC857)
private val NeutralLine = Color.White.copy(alpha = 0.28f)
private val OutlineStroke = Color.White.copy(alpha = 0.92f)
private val OutlineFill = Color.White.copy(alpha = 0.08f)
private val CaptureArc = Color(0xFFFFE0A0)

/**
 * Draws smoothed label outline + text-line highlights over the camera preview.
 * Ignored by TalkBack ([clearAndSetSemantics]) — guidance text carries meaning.
 *
 * [overlayState] is read in the draw phase so parent recomposition is not required
 * for every animation tick when the camera tree is isolated.
 */
@Composable
fun ScanOverlayCanvas(
    overlayState: State<SmoothedOverlay>,
    flashAlpha: Float,
    modifier: Modifier = Modifier,
) {
    val outlinePath = remember { Path() }
    val linePath = remember { Path() }

    Canvas(
        modifier
            .fillMaxSize()
            .clearAndSetSemantics { },
    ) {
        val overlay = overlayState.value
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
            if (outline.captureProgress > 0.01f) {
                drawOutlineProgress(
                    points = pts,
                    progress = outline.captureProgress,
                    alpha = outline.alpha,
                    strokeWidth = 4.dp.toPx(),
                )
            }
        }

        val minTextPx = 11.dp.toPx()
        val maxTextPx = 22.dp.toPx()
        val labelPlacements = ArrayList<LabelPlacement>()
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
            val label = line.displayText.ifBlank { line.text }.trim()
            if (label.isNotEmpty()) {
                labelPlacements += LabelPlacement(
                    text = label,
                    kind = line.kind,
                    alpha = line.alpha,
                    cx = (minX + maxX) / 2f,
                    cy = (minY + maxY) / 2f,
                    boxW = (maxX - minX).coerceAtLeast(8f),
                    boxH = (maxY - minY).coerceAtLeast(8f),
                    angleRad = lineAngleRad(corners),
                )
            }
        }
        drawZoneLabels(labelPlacements, minTextPx, maxTextPx)

        if (flashAlpha > 0.01f) {
            drawRect(Color.White.copy(alpha = flashAlpha.coerceIn(0f, 1f)))
        }
    }
}

/** Convenience for tests / call sites that hold a plain overlay value. */
@Composable
fun ScanOverlayCanvas(
    overlay: SmoothedOverlay,
    flashAlpha: Float,
    modifier: Modifier = Modifier,
) {
    val state = remember(overlay) { mutableStateOf(overlay) }
    state.value = overlay
    ScanOverlayCanvas(overlayState = state, flashAlpha = flashAlpha, modifier = modifier)
}

private data class LabelPlacement(
    val text: String,
    val kind: OverlayLineKind,
    val alpha: Float,
    val cx: Float,
    val cy: Float,
    val boxW: Float,
    val boxH: Float,
    val angleRad: Float,
)

private data class PlacedLabel(
    val placement: LabelPlacement,
    val textSizePx: Float,
    val widthPx: Float,
    val heightPx: Float,
    var cx: Float,
    var cy: Float,
)

private fun lineAngleRad(corners: List<OcrPoint>): Float {
    if (corners.size < 2) return 0f
    var bestLen = -1f
    var ang = 0f
    for (i in corners.indices) {
        val a = corners[i]
        val b = corners[(i + 1) % corners.size]
        val dx = b.x - a.x
        val dy = b.y - a.y
        val len = hypot(dx, dy)
        if (len > bestLen) {
            bestLen = len
            ang = atan2(dy, dx)
        }
    }
    var a = ang
    if (a > Math.PI.toFloat() / 2f) a -= Math.PI.toFloat()
    if (a < -Math.PI.toFloat() / 2f) a += Math.PI.toFloat()
    return a
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawZoneLabels(
    placements: List<LabelPlacement>,
    minTextPx: Float,
    maxTextPx: Float,
) {
    if (placements.isEmpty()) return
    val measurePaint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        textAlign = AndroidPaint.Align.CENTER
    }
    val bounds = Rect()
    val placed = placements.map { p ->
        // Fit text to zone width in dp-derived px; never below a readable minimum.
        var sizePx = (p.boxH * 0.55f).coerceIn(minTextPx, maxTextPx)
        measurePaint.textSize = sizePx
        measurePaint.getTextBounds(p.text, 0, p.text.length, bounds)
        var tw = bounds.width().toFloat() + 12f
        if (tw > p.boxW * 1.15f && p.boxW > 8f) {
            sizePx = (sizePx * (p.boxW * 1.15f / tw)).coerceIn(minTextPx, maxTextPx)
            measurePaint.textSize = sizePx
            measurePaint.getTextBounds(p.text, 0, p.text.length, bounds)
            tw = bounds.width().toFloat() + 12f
        }
        val th = bounds.height().toFloat() + 8f
        PlacedLabel(p, sizePx, tw, th, p.cx, p.cy)
    }.sortedBy { it.cy }

    // Resolve overlaps using measured text widths (not box heights alone).
    for (i in 1 until placed.size) {
        for (j in 0 until i) {
            val a = placed[j]
            val b = placed[i]
            if (rectsOverlap(a, b)) {
                b.cy = a.cy + (a.heightPx + b.heightPx) * 0.55f + 4f
            }
        }
    }

    val textPaint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        textAlign = AndroidPaint.Align.CENTER
    }
    val bgPaint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG)
    drawIntoCanvas { canvas ->
        val native = canvas.nativeCanvas
        for (item in placed) {
            val p = item.placement
            val color = when (p.kind) {
                OverlayLineKind.VALIDATED -> VincentColors.Green
                OverlayLineKind.TO_CONFIRM -> AmberConfirm
                OverlayLineKind.NEUTRAL -> Color.White
            }
            textPaint.textSize = item.textSizePx
            textPaint.color = color.copy(alpha = 0.98f * p.alpha).toArgb()
            textPaint.getTextBounds(p.text, 0, p.text.length, bounds)
            val padX = 6f
            val padY = 3f
            val tw = bounds.width().toFloat()
            val th = bounds.height().toFloat()
            native.save()
            native.translate(item.cx, item.cy)
            native.rotate(Math.toDegrees(p.angleRad.toDouble()).toFloat())
            bgPaint.color = Color.Black.copy(alpha = 0.55f * p.alpha).toArgb()
            native.drawRoundRect(
                RectF(
                    -tw / 2f - padX,
                    -th / 2f - padY,
                    tw / 2f + padX,
                    th / 2f + padY,
                ),
                6f,
                6f,
                bgPaint,
            )
            native.drawText(p.text, 0f, th / 2f - bounds.bottom, textPaint)
            native.restore()
        }
    }
}

private fun rectsOverlap(a: PlacedLabel, b: PlacedLabel): Boolean {
    val ax0 = a.cx - a.widthPx / 2f
    val ax1 = a.cx + a.widthPx / 2f
    val ay0 = a.cy - a.heightPx / 2f
    val ay1 = a.cy + a.heightPx / 2f
    val bx0 = b.cx - b.widthPx / 2f
    val bx1 = b.cx + b.widthPx / 2f
    val by0 = b.cy - b.heightPx / 2f
    val by1 = b.cy + b.heightPx / 2f
    return ax0 < bx1 && ax1 > bx0 && ay0 < by1 && ay1 > by0
}

/** Walk the polygon perimeter and stroke a fraction of it (hold-still progress). */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawOutlineProgress(
    points: List<OcrPoint>,
    progress: Float,
    alpha: Float,
    strokeWidth: Float,
) {
    val walked = OverlayGeometry.outlineProgressPoints(points, progress)
    if (walked.size < 2) return
    val path = Path()
    path.moveTo(walked[0].x, walked[0].y)
    for (i in 1 until walked.size) {
        path.lineTo(walked[i].x, walked[i].y)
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
