package fr.geoking.vincent.ai

import kotlin.math.abs
import kotlin.math.max

/**
 * Maps analysis-image coordinates onto a PreviewView that shares a CameraX
 * [ViewPort] with ImageAnalysis.
 *
 * **Contract (CameraX transform-output):** the analysis [cropRect] is exactly the
 * FOV shown in the preview. OCR must run on that crop (rotated upright). Overlay
 * points are then in **upright-crop** space and map to the view by an exact fit
 * (crop corners → view corners). This matches CameraX's documented poly-to-poly
 * from buffer cropRect → PreviewView with rotation, without a magic scale/offset.
 *
 * Do **not** OCR the full buffer and then FILL_CENTER the full frame: when the
 * ViewPort crop is narrower than the buffer, that double-counts the crop and
 * produces a regular ~full/crop scale error (seen ~1.2× on tall phones).
 *
 * Pure and allocation-light: call sites should reuse [ScanViewMapping] across draws.
 */
data class ScanMappingInput(
    /** Unrotated ImageAnalysis buffer width. */
    val bufferWidth: Int,
    /** Unrotated ImageAnalysis buffer height. */
    val bufferHeight: Int,
    /** Sensor rotation applied to obtain upright OCR coordinates (0 / 90 / 180 / 270). */
    val rotationDegrees: Int,
    /** Visible crop in buffer coordinates (from ImageProxy.cropRect when using ViewPort). */
    val cropLeft: Int,
    val cropTop: Int,
    val cropRight: Int,
    val cropBottom: Int,
    /** Preview view size in pixels. */
    val viewWidth: Float,
    val viewHeight: Float,
    /**
     * How OCR coordinates relate to the buffer:
     * - [OcrSpace.UPRIGHT_CROP] (default): coords in the cropped+rotated bitmap (0..crop).
     * - [OcrSpace.UPRIGHT_FULL]: coords in the full upright buffer (legacy / tests).
     * - [OcrSpace.BUFFER]: coords in the unrotated buffer (CameraX poly-to-poly source).
     */
    val ocrSpace: OcrSpace = OcrSpace.UPRIGHT_CROP,
) {
    val cropWidth: Int get() = (cropRight - cropLeft).coerceAtLeast(0)
    val cropHeight: Int get() = (cropBottom - cropTop).coerceAtLeast(0)
}

enum class OcrSpace {
    /** Cropped then rotated; origin at upright-crop top-left. */
    UPRIGHT_CROP,
    /** Full buffer rotated upright; crop applied by the mapper. */
    UPRIGHT_FULL,
    /** Unrotated buffer pixels (ImageProxy / ML Kit fromMediaImage). */
    BUFFER,
}

/**
 * Precomputed transform from OCR space → view pixels.
 */
data class ScanViewMapping(
    /** Scale X from upright-crop space → view (equals [scaleY] when aspects match). */
    val scaleX: Float,
    val scaleY: Float,
    val offsetX: Float,
    val offsetY: Float,
    /** Upright crop width (after rotation). */
    val uprightCropWidth: Float,
    /** Upright crop height (after rotation). */
    val uprightCropHeight: Float,
    /** Upright full-buffer size. */
    val uprightWidth: Float,
    val uprightHeight: Float,
    /** Crop origin in upright full-buffer space (0 when OCR is already crop-relative). */
    val uprightCropLeft: Float,
    val uprightCropTop: Float,
    val rotationDegrees: Int,
    val viewWidth: Float,
    val viewHeight: Float,
    val ocrSpace: OcrSpace,
    val scaleType: String = "EXACT_CROP",
) {
    /** Uniform scale when aspects match; otherwise geometric mean (debug). */
    val scale: Float get() = if (abs(scaleX - scaleY) < 1e-3f) scaleX else (scaleX + scaleY) / 2f

    fun mapX(ocrX: Float): Float = when (ocrSpace) {
        OcrSpace.UPRIGHT_CROP -> ocrX * scaleX + offsetX
        OcrSpace.UPRIGHT_FULL -> (ocrX - uprightCropLeft) * scaleX + offsetX
        OcrSpace.BUFFER -> error("Use mapBufferPoint for BUFFER space")
    }

    fun mapY(ocrY: Float): Float = when (ocrSpace) {
        OcrSpace.UPRIGHT_CROP -> ocrY * scaleY + offsetY
        OcrSpace.UPRIGHT_FULL -> (ocrY - uprightCropTop) * scaleY + offsetY
        OcrSpace.BUFFER -> error("Use mapBufferPoint for BUFFER space")
    }

    fun mapPoint(x: Float, y: Float): OcrPoint =
        OcrPoint(mapX(x), mapY(y))

    fun mapBox(box: OcrBox): OcrBox {
        val l = mapX(box.left)
        val t = mapY(box.top)
        val r = mapX(box.right)
        val b = mapY(box.bottom)
        return OcrBox(
            left = minOf(l, r),
            top = minOf(t, b),
            right = maxOf(l, r),
            bottom = maxOf(t, b),
        )
    }

    fun mapCorners(corners: List<OcrPoint>): List<OcrPoint> =
        corners.map { mapPoint(it.x, it.y) }

    /**
     * Map an unrotated buffer point through the CameraX poly-to-poly
     * (cropRect corners → view corners with rotation vertex shift).
     */
    fun mapBufferPoint(
        bufferX: Float,
        bufferY: Float,
        cropLeft: Float,
        cropTop: Float,
        cropRight: Float,
        cropBottom: Float,
    ): OcrPoint {
        val src = floatArrayOf(
            cropLeft, cropTop,
            cropRight, cropTop,
            cropRight, cropBottom,
            cropLeft, cropBottom,
        )
        val dst = destinationVertices(viewWidth, viewHeight, rotationDegrees)
        return bilinearMapInQuad(bufferX, bufferY, src, dst)
    }

    /** Debug one-liner for debug_scan_overlay. */
    fun debugLine(): String =
        "map rot=$rotationDegrees space=$ocrSpace scaleType=$scaleType " +
            "sx=${"%.3f".format(scaleX)} sy=${"%.3f".format(scaleY)} " +
            "off=${"%.1f".format(offsetX)},${"%.1f".format(offsetY)} " +
            "crop=${uprightCropWidth.toInt()}x${uprightCropHeight.toInt()} " +
            "full=${uprightWidth.toInt()}x${uprightHeight.toInt()} " +
            "view=${viewWidth.toInt()}x${viewHeight.toInt()}"
}

object ScanCoordinateMapper {

    fun compute(input: ScanMappingInput): ScanViewMapping {
        val rot = normalizeRotation(input.rotationDegrees)
        val (uprightW, uprightH) = uprightSize(input.bufferWidth, input.bufferHeight, rot)
        val uprightCrop = rotateCropToUpright(
            left = input.cropLeft,
            top = input.cropTop,
            right = input.cropRight,
            bottom = input.cropBottom,
            bufferWidth = input.bufferWidth,
            bufferHeight = input.bufferHeight,
            rotationDegrees = rot,
        )
        val cropW = (uprightCrop.right - uprightCrop.left).coerceAtLeast(1f)
        val cropH = (uprightCrop.bottom - uprightCrop.top).coerceAtLeast(1f)
        val viewW = input.viewWidth.coerceAtLeast(1f)
        val viewH = input.viewHeight.coerceAtLeast(1f)

        // CameraX ViewPort contract: crop FOV == preview FOV → exact fit, no
        // extra FILL_CENTER. Non-uniform scale only if the crop aspect drifted
        // (should be ~0 with a correct ViewPort).
        val scaleX = viewW / cropW
        val scaleY = viewH / cropH
        val offsetX = 0f
        val offsetY = 0f
        val cropOriginLeft = when (input.ocrSpace) {
            OcrSpace.UPRIGHT_FULL -> uprightCrop.left
            else -> 0f
        }
        val cropOriginTop = when (input.ocrSpace) {
            OcrSpace.UPRIGHT_FULL -> uprightCrop.top
            else -> 0f
        }
        return ScanViewMapping(
            scaleX = scaleX,
            scaleY = scaleY,
            offsetX = offsetX,
            offsetY = offsetY,
            uprightCropWidth = cropW,
            uprightCropHeight = cropH,
            uprightWidth = uprightW.toFloat(),
            uprightHeight = uprightH.toFloat(),
            uprightCropLeft = cropOriginLeft,
            uprightCropTop = cropOriginTop,
            rotationDegrees = rot,
            viewWidth = viewW,
            viewHeight = viewH,
            ocrSpace = input.ocrSpace,
            scaleType = "EXACT_CROP",
        )
    }

    /**
     * Legacy FILL_CENTER of the upright crop onto the view (may overflow).
     * Kept for tests that compare against PreviewView.ScaleType.FILL_CENTER when
     * OCR accidentally used the full buffer without a ViewPort crop.
     */
    fun computeFillCenter(input: ScanMappingInput): ScanViewMapping {
        val base = compute(input.copy(ocrSpace = OcrSpace.UPRIGHT_FULL))
        val cropW = base.uprightCropWidth
        val cropH = base.uprightCropHeight
        val viewW = base.viewWidth
        val viewH = base.viewHeight
        val scale = max(viewW / cropW, viewH / cropH)
        val scaledW = cropW * scale
        val scaledH = cropH * scale
        return base.copy(
            scaleX = scale,
            scaleY = scale,
            offsetX = (viewW - scaledW) / 2f,
            offsetY = (viewH - scaledH) / 2f,
            ocrSpace = OcrSpace.UPRIGHT_FULL,
            scaleType = "FILL_CENTER",
        )
    }

    /**
     * CameraX-documented poly-to-poly: buffer cropRect corners → view corners,
     * destination vertices shifted by [rotationDegrees] / 90.
     * Use with [OcrSpace.BUFFER] points (unrotated ImageProxy coordinates).
     */
    fun mapBufferCropToView(
        bufferX: Float,
        bufferY: Float,
        cropLeft: Int,
        cropTop: Int,
        cropRight: Int,
        cropBottom: Int,
        viewWidth: Float,
        viewHeight: Float,
        rotationDegrees: Int,
    ): OcrPoint {
        val src = floatArrayOf(
            cropLeft.toFloat(), cropTop.toFloat(),
            cropRight.toFloat(), cropTop.toFloat(),
            cropRight.toFloat(), cropBottom.toFloat(),
            cropLeft.toFloat(), cropBottom.toFloat(),
        )
        val dst = destinationVertices(viewWidth, viewHeight, normalizeRotation(rotationDegrees))
        return bilinearMapInQuad(bufferX, bufferY, src, dst)
    }

    /**
     * Equivalence helper: upright-crop point → view must match buffer→view via
     * the CameraX poly-to-poly for the same physical pixel.
     */
    fun uprightCropToBuffer(
        uprightCropX: Float,
        uprightCropY: Float,
        bufferWidth: Int,
        bufferHeight: Int,
        cropLeft: Int,
        cropTop: Int,
        cropRight: Int,
        cropBottom: Int,
        rotationDegrees: Int,
    ): OcrPoint {
        val rot = normalizeRotation(rotationDegrees)
        val uprightCrop = rotateCropToUpright(
            cropLeft, cropTop, cropRight, cropBottom,
            bufferWidth, bufferHeight, rot,
        )
        val uprightX = uprightCrop.left + uprightCropX
        val uprightY = uprightCrop.top + uprightCropY
        return rotateUprightPointToBuffer(
            uprightX, uprightY, bufferWidth, bufferHeight, rot,
        )
    }

    fun normalizeRotation(degrees: Int): Int {
        var d = degrees % 360
        if (d < 0) d += 360
        return when (d) {
            in 0..44, in 316..359 -> 0
            in 45..134 -> 90
            in 135..224 -> 180
            else -> 270
        }
    }

    fun uprightSize(bufferWidth: Int, bufferHeight: Int, rotationDegrees: Int): Pair<Int, Int> {
        val rot = normalizeRotation(rotationDegrees)
        return if (rot == 90 || rot == 270) {
            bufferHeight to bufferWidth
        } else {
            bufferWidth to bufferHeight
        }
    }

    /**
     * Rotate a buffer-space axis-aligned rect into upright (ML Kit) space.
     */
    fun rotateCropToUpright(
        left: Int,
        top: Int,
        right: Int,
        bottom: Int,
        bufferWidth: Int,
        bufferHeight: Int,
        rotationDegrees: Int,
    ): OcrBox {
        val rot = normalizeRotation(rotationDegrees)
        val corners = listOf(
            left.toFloat() to top.toFloat(),
            right.toFloat() to top.toFloat(),
            right.toFloat() to bottom.toFloat(),
            left.toFloat() to bottom.toFloat(),
        ).map { (x, y) -> rotateBufferPointToUpright(x, y, bufferWidth, bufferHeight, rot) }
        val xs = corners.map { it.x }
        val ys = corners.map { it.y }
        return OcrBox(
            left = xs.minOrNull() ?: 0f,
            top = ys.minOrNull() ?: 0f,
            right = xs.maxOrNull() ?: 0f,
            bottom = ys.maxOrNull() ?: 0f,
        )
    }

    fun rotateBufferPointToUpright(
        x: Float,
        y: Float,
        bufferWidth: Int,
        bufferHeight: Int,
        rotationDegrees: Int,
    ): OcrPoint {
        val w = bufferWidth.toFloat()
        val h = bufferHeight.toFloat()
        return when (normalizeRotation(rotationDegrees)) {
            0 -> OcrPoint(x, y)
            90 -> OcrPoint(h - y, x)
            180 -> OcrPoint(w - x, h - y)
            270 -> OcrPoint(y, w - x)
            else -> OcrPoint(x, y)
        }
    }

    /**
     * Inverse of [rotateBufferPointToUpright]: map an ML Kit / upright point back
     * onto the unrotated analysis buffer (same space as [FrameMetricsAndroid.yPlane]).
     */
    fun rotateUprightPointToBuffer(
        x: Float,
        y: Float,
        bufferWidth: Int,
        bufferHeight: Int,
        rotationDegrees: Int,
    ): OcrPoint {
        val w = bufferWidth.toFloat()
        val h = bufferHeight.toFloat()
        return when (normalizeRotation(rotationDegrees)) {
            0 -> OcrPoint(x, y)
            90 -> OcrPoint(y, h - x)
            180 -> OcrPoint(w - x, h - y)
            270 -> OcrPoint(w - y, x)
            else -> OcrPoint(x, y)
        }
    }
}

/** CameraX destination vertex shift for [rotationDegrees]. */
internal fun destinationVertices(
    viewWidth: Float,
    viewHeight: Float,
    rotationDegrees: Int,
): FloatArray {
    val base = floatArrayOf(
        0f, 0f,
        viewWidth, 0f,
        viewWidth, viewHeight,
        0f, viewHeight,
    )
    val rot = ScanCoordinateMapper.normalizeRotation(rotationDegrees)
    val shiftOffset = (rot / 90) * 2
    if (shiftOffset == 0) return base
    val out = FloatArray(8)
    for (toIndex in 0 until 8) {
        val fromIndex = (toIndex + shiftOffset) % 8
        out[toIndex] = base[fromIndex]
    }
    return out
}

/**
 * Map a point inside source quad (cropRect corners clockwise) into the
 * destination quad via bilinear coordinates — equivalent to setPolyToPoly for
 * an axis-aligned source rectangle.
 */
internal fun bilinearMapInQuad(
    x: Float,
    y: Float,
    src: FloatArray,
    dst: FloatArray,
): OcrPoint {
    val left = src[0]
    val top = src[1]
    val right = src[2]
    val bottom = src[5]
    val u = if (right - left == 0f) 0f else ((x - left) / (right - left)).coerceIn(0f, 1f)
    val v = if (bottom - top == 0f) 0f else ((y - top) / (bottom - top)).coerceIn(0f, 1f)
    // dst: (0,0)=(x0,y0), (1,0)=(x1,y1), (1,1)=(x2,y2), (0,1)=(x3,y3)
    val x0 = dst[0]
    val y0 = dst[1]
    val x1 = dst[2]
    val y1 = dst[3]
    val x2 = dst[4]
    val y2 = dst[5]
    val x3 = dst[6]
    val y3 = dst[7]
    val outX = (1 - u) * (1 - v) * x0 + u * (1 - v) * x1 + u * v * x2 + (1 - u) * v * x3
    val outY = (1 - u) * (1 - v) * y0 + u * (1 - v) * y1 + u * v * y2 + (1 - u) * v * y3
    return OcrPoint(outX, outY)
}
