package fr.geoking.vincent.ai

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapRegionDecoder
import android.graphics.Matrix
import android.graphics.Rect
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Crop a bottle frame from a group JPEG, OCR it, and optionally enhance.
 * Applies EXIF orientation once; prefers [BitmapRegionDecoder] on large photos
 * to limit peak memory; recycles intermediate bitmaps.
 */
internal object AndroidGroupPhotoOcr : GroupPhotoOcr {

    private const val MAX_CROP_EDGE = 1600
    private const val MIN_UPSCALE_EDGE = 480

    override suspend fun recognizeCrop(
        jpeg: ByteArray,
        frame: OcrBox,
        imageWidth: Int,
        imageHeight: Int,
        marginFraction: Float,
    ): Pair<OcrResult, ByteArray?> = withContext(Dispatchers.IO) {
        if (jpeg.isEmpty()) return@withContext OcrResult("") to null
        try {
            val rotation = exifRotationDegrees(jpeg)
            val (rawW, rawH) = jpegBounds(jpeg) ?: return@withContext OcrResult("") to null

            // Frames from ML Kit are in upright (post-EXIF) space -- map back to file space for region decode.
            val uprightW = if (rotation == 90 || rotation == 270) rawH else rawW
            val uprightH = if (rotation == 90 || rotation == 270) rawW else rawH
            val refW = if (imageWidth > 0) imageWidth else uprightW
            val refH = if (imageHeight > 0) imageHeight else uprightH

            val marginX = frame.width * marginFraction.coerceIn(0.02f, 0.25f)
            val marginY = frame.height * marginFraction.coerceIn(0.02f, 0.25f)
            val expanded = BottleGrouper.expandBounds(
                frame,
                margin = max(marginX, marginY),
                imageWidth = refW,
                imageHeight = refH,
            )

            // Scale frame from OCR image space to upright full-res space.
            val sx = uprightW.toFloat() / refW.coerceAtLeast(1)
            val sy = uprightH.toFloat() / refH.coerceAtLeast(1)
            val uprightRect = Rect(
                (expanded.left * sx).roundToInt().coerceIn(0, uprightW - 1),
                (expanded.top * sy).roundToInt().coerceIn(0, uprightH - 1),
                (expanded.right * sx).roundToInt().coerceIn(1, uprightW),
                (expanded.bottom * sy).roundToInt().coerceIn(1, uprightH),
            )
            if (uprightRect.width() < 4 || uprightRect.height() < 4) {
                return@withContext OcrResult("") to null
            }

            val fileRect = mapUprightRectToFile(uprightRect, rawW, rawH, rotation)
            var crop: Bitmap? = decodeRegion(jpeg, fileRect)
            if (crop == null) {
                // Fallback: full oriented decode + canvas crop (sampled if huge).
                val full = decodeJpegOriented(jpeg) ?: return@withContext OcrResult("") to null
                try {
                    val fsx = full.width.toFloat() / uprightW
                    val fsy = full.height.toFloat() / uprightH
                    val x = (uprightRect.left * fsx).roundToInt().coerceIn(0, full.width - 1)
                    val y = (uprightRect.top * fsy).roundToInt().coerceIn(0, full.height - 1)
                    val w = (uprightRect.width() * fsx).roundToInt().coerceAtLeast(1)
                        .coerceAtMost(full.width - x)
                    val h = (uprightRect.height() * fsy).roundToInt().coerceAtLeast(1)
                        .coerceAtMost(full.height - y)
                    crop = Bitmap.createBitmap(full, x, y, w, h)
                } finally {
                    full.recycle()
                }
            } else if (rotation != 0) {
                val matrix = Matrix().apply { postRotate(rotation.toFloat()) }
                val rotated = Bitmap.createBitmap(crop, 0, 0, crop.width, crop.height, matrix, true)
                if (rotated !== crop) {
                    crop.recycle()
                    crop = rotated
                }
            }

            var working = crop
            try {
                working = maybeDownscale(working)
                working = maybeUpscale(working)

                val first = MlKitLabelOcr.recognizeBitmap(working)
                val chosen = if (OcrResultChooser.needsEnhancedPass(first)) {
                    val enhanced = enhanceContrast(working)
                    try {
                        val second = MlKitLabelOcr.recognizeBitmap(enhanced)
                        OcrResultChooser.preferBetter(first, second)
                    } finally {
                        if (enhanced !== working) enhanced.recycle()
                    }
                } else {
                    first
                }

                val out = ByteArrayOutputStream()
                working.compress(Bitmap.CompressFormat.JPEG, 85, out)
                val bytes = out.toByteArray().takeIf { it.isNotEmpty() }
                chosen to bytes
            } finally {
                working.recycle()
            }
        } catch (_: Exception) {
            OcrResult("") to null
        }
    }

    private fun maybeDownscale(src: Bitmap): Bitmap {
        val longest = max(src.width, src.height)
        if (longest <= MAX_CROP_EDGE) return src
        val scale = MAX_CROP_EDGE.toFloat() / longest
        val tw = (src.width * scale).roundToInt().coerceAtLeast(1)
        val th = (src.height * scale).roundToInt().coerceAtLeast(1)
        val scaled = Bitmap.createScaledBitmap(src, tw, th, true)
        if (scaled !== src) src.recycle()
        return scaled
    }

    private fun maybeUpscale(src: Bitmap): Bitmap {
        val longest = max(src.width, src.height)
        if (longest >= MIN_UPSCALE_EDGE) return src
        val scale = MIN_UPSCALE_EDGE.toFloat() / longest.coerceAtLeast(1)
        if (scale <= 1.05f) return src
        val tw = (src.width * scale).roundToInt().coerceAtLeast(1)
        val th = (src.height * scale).roundToInt().coerceAtLeast(1)
        val scaled = Bitmap.createScaledBitmap(src, tw, th, true)
        if (scaled !== src) src.recycle()
        return scaled
    }

    private fun jpegBounds(jpeg: ByteArray): Pair<Int, Int>? {
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(jpeg, 0, jpeg.size, opts)
        if (opts.outWidth <= 0 || opts.outHeight <= 0) return null
        return opts.outWidth to opts.outHeight
    }

    private fun decodeRegion(jpeg: ByteArray, fileRect: Rect): Bitmap? {
        return try {
            val decoder = if (Build.VERSION.SDK_INT >= 31) {
                BitmapRegionDecoder.newInstance(ByteArrayInputStream(jpeg))
            } else {
                @Suppress("DEPRECATION")
                BitmapRegionDecoder.newInstance(ByteArrayInputStream(jpeg), false)
            } ?: return null
            try {
                val opts = BitmapFactory.Options().apply {
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                    var sample = 1
                    val longest = max(fileRect.width(), fileRect.height())
                    while (longest / sample > MAX_CROP_EDGE * 2) sample *= 2
                    inSampleSize = sample
                }
                val safe = Rect(
                    fileRect.left.coerceIn(0, decoder.width - 1),
                    fileRect.top.coerceIn(0, decoder.height - 1),
                    fileRect.right.coerceIn(1, decoder.width),
                    fileRect.bottom.coerceIn(1, decoder.height),
                )
                if (safe.width() < 2 || safe.height() < 2) null
                else decoder.decodeRegion(safe, opts)
            } finally {
                decoder.recycle()
            }
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Map an upright (EXIF-applied) crop rect back into the JPEG file's native pixel space
     * so [BitmapRegionDecoder] can read only that region.
     */
    private fun mapUprightRectToFile(upright: Rect, rawW: Int, rawH: Int, rotation: Int): Rect {
        return when (rotation) {
            90 -> Rect(
                upright.top,
                rawH - upright.right,
                upright.bottom,
                rawH - upright.left,
            )
            180 -> Rect(
                rawW - upright.right,
                rawH - upright.bottom,
                rawW - upright.left,
                rawH - upright.top,
            )
            270 -> Rect(
                rawW - upright.bottom,
                upright.left,
                rawW - upright.top,
                upright.right,
            )
            else -> Rect(upright)
        }
    }
}

actual fun groupPhotoOcr(): GroupPhotoOcr = AndroidGroupPhotoOcr
