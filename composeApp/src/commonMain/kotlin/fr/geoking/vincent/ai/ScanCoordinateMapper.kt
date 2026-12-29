package fr.geoking.vincent.ai

import kotlin.math.max

/**
 * Maps **upright analysis** coordinates onto a PreviewView that uses FILL_CENTER.
 *
 * Coordinate space contract (see [OcrUprightNormalizer]): OCR boxes / corners must
 * already be in upright analysis pixels. CameraX [crop*] is still in the unrotated
 * buffer — this mapper rotates the crop into upright space, then applies the same
 * FILL_CENTER scale/offset as the preview. Do not rotate OCR points again here.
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
) {
    val cropWidth: Int get() = (cropRight - cropLeft).coerceAtLeast(0)
    val cropHeight: Int get() = (cropBottom - cropTop).coerceAtLeast(0)
}

/**
 * Precomputed FILL_CENTER transform from upright-crop space → view pixels.
 */
data class ScanViewMapping(
    val scale: Float,
    val offsetX: Float,
    val offsetY: Float,
    /** Upright crop width (after rotation). */
    val uprightCropWidth: Float,
    /** Upright crop height (after rotation). */
    val uprightCropHeight: Float,
    /** Upright full-buffer size (ML Kit coordinate space). */
    val uprightWidth: Float,
    val uprightHeight: Float,
    /** Crop origin in upright full-buffer space. */
    val uprightCropLeft: Float,
    val uprightCropTop: Float,
    val rotationDegrees: Int,
    val viewWidth: Float,
    val viewHeight: Float,
) {
    fun mapX(uprightX: Float): Float =
        (uprightX - uprightCropLeft) * scale + offsetX

    fun mapY(uprightY: Float): Float =
        (uprightY - uprightCropTop) * scale + offsetY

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

    /** Debug one-liner for debug_scan_overlay. */
    fun debugLine(): String =
        "map rot=$rotationDegrees scale=${"%.3f".format(scale)} " +
            "off=${"%.1f".format(offsetX)},${"%.1f".format(offsetY)} " +
            "crop=${uprightCropWidth.toInt()}x${uprightCropHeight.toInt()} " +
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
        // FILL_CENTER: scale so the crop covers the view on both axes (may overflow).
        val scale = max(viewW / cropW, viewH / cropH)
        val scaledW = cropW * scale
        val scaledH = cropH * scale
        val offsetX = (viewW - scaledW) / 2f
        val offsetY = (viewH - scaledH) / 2f
        return ScanViewMapping(
            scale = scale,
            offsetX = offsetX,
            offsetY = offsetY,
            uprightCropWidth = cropW,
            uprightCropHeight = cropH,
            uprightWidth = uprightW.toFloat(),
            uprightHeight = uprightH.toFloat(),
            uprightCropLeft = uprightCrop.left,
            uprightCropTop = uprightCrop.top,
            rotationDegrees = rot,
            viewWidth = viewW,
            viewHeight = viewH,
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
