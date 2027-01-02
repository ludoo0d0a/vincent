package fr.geoking.vincent.ai

import android.graphics.Bitmap
import android.graphics.ImageFormat
import android.graphics.Matrix
import android.graphics.Rect
import android.graphics.YuvImage
import android.media.Image
import androidx.camera.core.ImageProxy
import java.io.ByteArrayOutputStream
import kotlin.math.abs
import kotlin.math.max

/**
 * Cheap blur / brightness / glare measures on a downsampled luma patch.
 * Used to skip blurry CameraX frames and drive [ScanGuidance].
 */
internal object FrameMetricsAndroid {

    fun fromLuma(
        luma: ByteArray,
        width: Int,
        height: Int,
        ocr: OcrResult,
    ): FrameMetrics {
        if (width <= 0 || height <= 0 || luma.isEmpty()) {
            return FrameMetrics(lineCount = ocr.lines.size)
        }
        var sum = 0L
        var glare = 0
        val n = minOf(luma.size, width * height)
        for (i in 0 until n) {
            val v = luma[i].toInt() and 0xFF
            sum += v
            if (v >= 245) glare++
        }
        val brightness = (sum.toFloat() / (n * 255f)).coerceIn(0f, 1f)
        val glareRatio = glare.toFloat() / n.toFloat()
        val sharpness = laplacianVariance(luma, width, height)

        val heights = ocr.lines.map { it.relativeHeight }.filter { it > 0f }
        val meanH = if (heights.isEmpty()) 0f else heights.sum() / heights.size
        val coverage = textCoverage(ocr)

        return FrameMetrics(
            brightness = brightness,
            glareRatio = glareRatio,
            sharpness = sharpness,
            meanRelativeHeight = meanH,
            lineCount = ocr.lines.size,
            textCoverage = coverage,
        )
    }

    fun fromBitmap(bitmap: Bitmap, ocr: OcrResult, sample: Int = 8): FrameMetrics {
        val w = max(1, bitmap.width / sample)
        val h = max(1, bitmap.height / sample)
        val scaled = Bitmap.createScaledBitmap(bitmap, w, h, true)
        val pixels = IntArray(w * h)
        scaled.getPixels(pixels, 0, w, 0, 0, w, h)
        if (scaled !== bitmap) scaled.recycle()
        val luma = ByteArray(w * h)
        for (i in pixels.indices) {
            val p = pixels[i]
            val r = (p shr 16) and 0xFF
            val g = (p shr 8) and 0xFF
            val b = p and 0xFF
            luma[i] = ((r * 30 + g * 59 + b * 11) / 100).toByte()
        }
        return fromLuma(luma, w, h, ocr)
    }

    /**
     * Extract a downsampled Y plane from a CameraX [Image], honouring rowStride/pixelStride
     * via duplicated buffers (does not consume the Image plane positions).
     */
    fun yPlane(image: Image, step: Int = 4): Pair<ByteArray, Pair<Int, Int>>? {
        if (image.format != ImageFormat.YUV_420_888 && image.planes.isEmpty()) return null
        val plane = image.planes.getOrNull(0) ?: return null
        val yBytes = Yuv420Converters.snapshotPlane(plane.buffer)
        return Yuv420Converters.downsampleY(
            width = image.width,
            height = image.height,
            y = yBytes,
            yRowStride = plane.rowStride,
            yPixelStride = plane.pixelStride,
            step = step,
        )
    }

    fun yPlane(proxy: ImageProxy, step: Int = 4): Pair<ByteArray, Pair<Int, Int>>? {
        val planes = proxy.planes
        if (planes.isEmpty()) return null
        val yPlane = planes[0]
        val yBytes = Yuv420Converters.snapshotPlane(yPlane.buffer)
        return Yuv420Converters.downsampleY(
            width = proxy.width,
            height = proxy.height,
            y = yBytes,
            yRowStride = yPlane.rowStride,
            yPixelStride = yPlane.pixelStride,
            step = step,
        )
    }

    /**
     * Encode an upright JPEG for the bottle photo.
     * Uses stride-correct NV21 packing, then rotates pixels by [rotationDegrees]
     * so portrait captures are not saved sideways.
     */
    /** Long side cap for stored label photos (enough for OCR / cellar thumbnails). */
    const val MAX_LABEL_PHOTO_LONG_SIDE = 2400

    fun imageProxyToJpeg(proxy: ImageProxy, quality: Int = 70): ByteArray? {
        return imageProxyToJpegCapped(proxy, quality, MAX_LABEL_PHOTO_LONG_SIDE)
    }

    /**
     * Build an upright ARGB bitmap from an analysis [ImageProxy] for ML Kit OCR.
     *
     * **Crops to [ImageProxy.getCropRect] first** (CameraX ViewPort FOV — the same
     * region PreviewView shows), then rotates by [ImageProxy.imageInfo] rotation.
     * Coordinates from `InputImage.fromBitmap(bitmap, 0)` are then in
     * **upright-crop** space ([OcrSpace.UPRIGHT_CROP]) and map to the preview with
     * [ScanCoordinateMapper.compute] exact-fit. Do not OCR the full buffer: that
     * FOV is wider than the preview and produced a regular ~full/crop scale error.
     *
     * Caller must [Bitmap.recycle]. When [maxLongSide] > 0, callers must
     * [OcrUprightNormalizer.scaleToImageSize] boxes back to the uncropped upright
     * crop size before overlay mapping.
     */
    fun imageProxyToUprightBitmap(
        proxy: ImageProxy,
        maxLongSide: Int = 0,
    ): Bitmap? {
        return try {
            val rotation = proxy.imageInfo.rotationDegrees
            val raw = proxy.toBitmap()
            val crop = proxy.cropRect
            val cropped = if (
                crop.left <= 0 && crop.top <= 0 &&
                crop.right >= raw.width && crop.bottom >= raw.height
            ) {
                raw
            } else {
                val w = crop.width().coerceAtLeast(1).coerceAtMost(raw.width - crop.left.coerceAtLeast(0))
                val h = crop.height().coerceAtLeast(1).coerceAtMost(raw.height - crop.top.coerceAtLeast(0))
                val left = crop.left.coerceIn(0, raw.width - 1)
                val top = crop.top.coerceIn(0, raw.height - 1)
                Bitmap.createBitmap(raw, left, top, w.coerceAtMost(raw.width - left), h.coerceAtMost(raw.height - top))
            }
            if (cropped !== raw) raw.recycle()
            val upright = rotateBitmap(cropped, rotation)
            if (upright !== cropped) cropped.recycle()
            if (maxLongSide <= 0) return upright
            val capped = scaleToLongSide(upright, maxLongSide)
            if (capped !== upright) upright.recycle()
            capped
        } catch (_: Exception) {
            null
        }
    }

    fun imageProxyToJpegCapped(
        proxy: ImageProxy,
        quality: Int = 70,
        maxLongSide: Int = MAX_LABEL_PHOTO_LONG_SIDE,
    ): ByteArray? {
        return try {
            val rotation = proxy.imageInfo.rotationDegrees
            // Prefer CameraX's stride-aware toBitmap, then downscale **before**
            // rotate so a full-sensor capture never holds two huge bitmaps.
            val raw = proxy.toBitmap()
            val scaled = scaleToLongSide(raw, maxLongSide)
            if (scaled !== raw) raw.recycle()
            val capped = rotateBitmap(scaled, rotation)
            if (capped !== scaled) scaled.recycle()
            val out = ByteArrayOutputStream()
            val ok = capped.compress(Bitmap.CompressFormat.JPEG, quality.coerceIn(40, 95), out)
            capped.recycle()
            if (!ok) return null
            out.toByteArray().takeIf { it.isNotEmpty() }
        } catch (_: Exception) {
            // Fallback: manual NV21 path with rotation applied afterwards.
            try {
                imageProxyToJpegViaNv21(proxy, quality, maxLongSide)
            } catch (_: Exception) {
                null
            }
        }
    }

    internal fun decodeJpegSampled(jpeg: ByteArray, maxLongSide: Int): Bitmap? {
        val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
        android.graphics.BitmapFactory.decodeByteArray(jpeg, 0, jpeg.size, bounds)
        val longSide = max(bounds.outWidth, bounds.outHeight).coerceAtLeast(1)
        var sample = 1
        while (maxLongSide > 0 && longSide / (sample * 2) >= maxLongSide) {
            sample *= 2
        }
        val opts = android.graphics.BitmapFactory.Options().apply { inSampleSize = sample }
        return android.graphics.BitmapFactory.decodeByteArray(jpeg, 0, jpeg.size, opts)
    }

    internal fun scaleToLongSide(source: Bitmap, maxLongSide: Int): Bitmap {
        val longSide = max(source.width, source.height)
        if (longSide <= maxLongSide || maxLongSide <= 0) return source
        val scale = maxLongSide.toFloat() / longSide.toFloat()
        val w = max(1, (source.width * scale).toInt())
        val h = max(1, (source.height * scale).toInt())
        return Bitmap.createScaledBitmap(source, w, h, true)
    }

    private fun imageProxyToJpegViaNv21(
        proxy: ImageProxy,
        quality: Int,
        maxLongSide: Int = MAX_LABEL_PHOTO_LONG_SIDE,
    ): ByteArray? {
        if (proxy.format != ImageFormat.YUV_420_888 && proxy.planes.size < 3) return null
        val yP = proxy.planes[0]
        val uP = proxy.planes[1]
        val vP = proxy.planes[2]
        val nv21 = Yuv420Converters.yuv420888ToNv21(
            width = proxy.width,
            height = proxy.height,
            y = Yuv420Converters.snapshotPlane(yP.buffer),
            yRowStride = yP.rowStride,
            yPixelStride = yP.pixelStride,
            u = Yuv420Converters.snapshotPlane(uP.buffer),
            uRowStride = uP.rowStride,
            uPixelStride = uP.pixelStride,
            v = Yuv420Converters.snapshotPlane(vP.buffer),
            vRowStride = vP.rowStride,
            vPixelStride = vP.pixelStride,
        )
        val yuv = YuvImage(nv21, ImageFormat.NV21, proxy.width, proxy.height, null)
        val jpegOut = ByteArrayOutputStream()
        if (!yuv.compressToJpeg(Rect(0, 0, proxy.width, proxy.height), quality.coerceIn(40, 95), jpegOut)) {
            return null
        }
        val jpeg = jpegOut.toByteArray()
        val rotation = proxy.imageInfo.rotationDegrees
        val decoded = decodeJpegSampled(jpeg, maxLongSide) ?: return jpeg
        val scaled = scaleToLongSide(decoded, maxLongSide)
        if (scaled !== decoded) decoded.recycle()
        val capped = rotateBitmap(scaled, rotation)
        if (capped !== scaled) scaled.recycle()
        val rotatedOut = ByteArrayOutputStream()
        capped.compress(Bitmap.CompressFormat.JPEG, quality.coerceIn(40, 95), rotatedOut)
        capped.recycle()
        return rotatedOut.toByteArray()
    }

    internal fun rotateBitmap(source: Bitmap, rotationDegrees: Int): Bitmap {
        val deg = ((rotationDegrees % 360) + 360) % 360
        if (deg == 0) return source
        val matrix = Matrix().apply { postRotate(deg.toFloat()) }
        return Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
    }

    /**
     * Normalised Laplacian variance on the luma grid (0..~1 practical range).
     * Blurry frames score low.
     */
    private fun laplacianVariance(luma: ByteArray, width: Int, height: Int): Float {
        if (width < 3 || height < 3) return 0f
        fun at(x: Int, y: Int): Int = luma[y * width + x].toInt() and 0xFF
        var sum = 0.0
        var sumSq = 0.0
        var count = 0
        for (y in 1 until height - 1) {
            for (x in 1 until width - 1) {
                val lap = at(x, y - 1) + at(x - 1, y) + at(x + 1, y) + at(x, y + 1) - 4 * at(x, y)
                sum += lap
                sumSq += lap.toDouble() * lap
                count++
            }
        }
        if (count == 0) return 0f
        val mean = sum / count
        val variance = (sumSq / count) - mean * mean
        // Empirically map: sharp phone frames often > 200; blurry < 40.
        return (variance / 400.0).toFloat().coerceIn(0f, 1.5f)
    }

    private fun textCoverage(ocr: OcrResult): Float {
        if (ocr.imageWidth <= 0 || ocr.imageHeight <= 0) return 0f
        var area = 0f
        for (line in ocr.lines) {
            val b = line.box ?: continue
            area += b.width * b.height
        }
        val img = ocr.imageWidth.toFloat() * ocr.imageHeight.toFloat()
        if (img <= 0f) return 0f
        return (area / img).coerceIn(0f, 1f)
    }
}

/** Skip OCR when sharpness is below the blur threshold (unless almost no prior text). */
internal fun shouldSkipBlurry(metrics: FrameMetrics, priorLineCount: Int): Boolean {
    if (metrics.sharpness >= FrameMetrics.BLUR_THRESHOLD) return false
    // Still accept a blurry frame if we have nothing yet and brightness is OK
    // (first frames while focusing) - but only rarely.
    return priorLineCount > 0 || metrics.sharpness < FrameMetrics.BLUR_THRESHOLD * 0.5f
}

internal fun absDelta(a: Float, b: Float): Float = abs(a - b)
