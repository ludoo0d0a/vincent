package fr.geoking.vincent.ai

import android.graphics.Bitmap
import android.graphics.ImageFormat
import android.graphics.Rect
import android.graphics.YuvImage
import android.media.Image
import java.io.ByteArrayOutputStream
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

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
 val n = min(luma.size, width * height)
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

 /** Extract Y plane from YUV_420_888 Image (CameraX). */
 fun yPlane(image: Image): Pair<ByteArray, Pair<Int, Int>>? {
 if (image.format != ImageFormat.YUV_420_888 && image.planes.isEmpty()) return null
 val plane = image.planes.getOrNull(0) ?: return null
 val rowStride = plane.rowStride
 val pixelStride = plane.pixelStride
 val w = image.width
 val h = image.height
 val buf = plane.buffer
 // Downsample 4x for cheap metrics.
 val step = 4
 val dw = max(1, w / step)
 val dh = max(1, h / step)
 val out = ByteArray(dw * dh)
 var oi = 0
 for (y in 0 until dh) {
 val srcY = y * step
 for (x in 0 until dw) {
 val srcX = x * step
 val index = srcY * rowStride + srcX * pixelStride
 if (index < buf.capacity()) {
 out[oi++] = buf.get(index)
 } else {
 out[oi++] = 0
 }
 }
 }
 return out to (dw to dh)
 }

 fun imageProxyToJpeg(image: Image, quality: Int = 70): ByteArray? {
 return try {
 if (image.format != ImageFormat.YUV_420_888) return null
 val nv21 = yuv420ToNv21(image) ?: return null
 val yuv = YuvImage(nv21, ImageFormat.NV21, image.width, image.height, null)
 val out = ByteArrayOutputStream()
 yuv.compressToJpeg(Rect(0, 0, image.width, image.height), quality, out)
 out.toByteArray()
 } catch (_: Exception) {
 null
 }
 }

 private fun yuv420ToNv21(image: Image): ByteArray? {
 val yBuffer = image.planes[0].buffer
 val uBuffer = image.planes[1].buffer
 val vBuffer = image.planes[2].buffer
 val ySize = yBuffer.remaining()
 val uSize = uBuffer.remaining()
 val vSize = vBuffer.remaining()
 val nv21 = ByteArray(ySize + uSize + vSize)
 yBuffer.get(nv21, 0, ySize)
 // NV21 = Y + interleave V/U
 val pixelStride = image.planes[2].pixelStride
 if (pixelStride == 1) {
 vBuffer.get(nv21, ySize, vSize)
 uBuffer.get(nv21, ySize + vSize, uSize)
 } else {
 // Common CameraX layout: VU interleaved in plane 2 with pixelStride 2
 val chromaRowStride = image.planes[1].rowStride
 val chromaWidth = image.width / 2
 val chromaHeight = image.height / 2
 var offset = ySize
 val vRow = ByteArray(image.planes[2].rowStride)
 val uRow = ByteArray(image.planes[1].rowStride)
 for (row in 0 until chromaHeight) {
 vBuffer.position(row * image.planes[2].rowStride)
 uBuffer.position(row * chromaRowStride)
 vBuffer.get(vRow, 0, min(vRow.size, vBuffer.remaining()))
 uBuffer.get(uRow, 0, min(uRow.size, uBuffer.remaining()))
 for (col in 0 until chromaWidth) {
 nv21[offset++] = vRow[col * image.planes[2].pixelStride]
 nv21[offset++] = uRow[col * image.planes[1].pixelStride]
 }
 }
 }
 return nv21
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
