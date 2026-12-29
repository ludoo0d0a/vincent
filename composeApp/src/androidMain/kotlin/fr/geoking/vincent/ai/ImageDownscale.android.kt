package fr.geoking.vincent.ai

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import androidx.exifinterface.media.ExifInterface
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Shrinks a label JPEG before Gemini vision upload (and for OCR when helpful).
 * Applies EXIF orientation first so downscaled pixels match upright reading.
 * No-op when already small enough or decode fails.
 */
internal fun downscaleJpeg(
    jpeg: ByteArray,
    maxEdge: Int = 1280,
    quality: Int = 70,
): ByteArray {
    if (jpeg.isEmpty()) return jpeg
    val oriented = decodeJpegOriented(jpeg) ?: return jpeg
    val longest = max(oriented.width, oriented.height)
    if (longest <= maxEdge && jpeg.size <= 350_000) {
        // Still re-encode when EXIF rotation was applied (pixels may differ from source).
        if (!wasExifRotated(jpeg)) {
            oriented.recycle()
            return jpeg
        }
    }

    val dw = oriented.width
    val dh = oriented.height
    val scale = maxEdge.toFloat() / max(dw, dh).toFloat()
    val scaled = if (scale < 1f) {
        val tw = (dw * scale).roundToInt().coerceAtLeast(1)
        val th = (dh * scale).roundToInt().coerceAtLeast(1)
        Bitmap.createScaledBitmap(oriented, tw, th, true).also {
            if (it !== oriented) oriented.recycle()
        }
    } else {
        oriented
    }

    val out = ByteArrayOutputStream()
    scaled.compress(Bitmap.CompressFormat.JPEG, quality.coerceIn(40, 95), out)
    scaled.recycle()
    val bytes = out.toByteArray()
    return if (bytes.isNotEmpty()) bytes else jpeg
}

/** Decode JPEG applying EXIF orientation into upright pixel data. */
internal fun decodeJpegOriented(jpeg: ByteArray): Bitmap? {
    if (jpeg.isEmpty()) return null
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(jpeg, 0, jpeg.size, bounds)
    val w = bounds.outWidth
    val h = bounds.outHeight
    if (w <= 0 || h <= 0) return null

    var sample = 1
    val longest = max(w, h)
    while (longest / sample > 4096) sample *= 2
    val decoded = BitmapFactory.decodeByteArray(
        jpeg,
        0,
        jpeg.size,
        BitmapFactory.Options().apply { inSampleSize = sample },
    ) ?: return null

    val rotation = exifRotationDegrees(jpeg)
    if (rotation == 0) return decoded
    val matrix = Matrix().apply { postRotate(rotation.toFloat()) }
    return try {
        Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true).also {
            if (it !== decoded) decoded.recycle()
        }
    } catch (_: Exception) {
        decoded
    }
}

internal fun exifRotationDegrees(jpeg: ByteArray): Int {
    return try {
        val exif = ExifInterface(ByteArrayInputStream(jpeg))
        when (exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90
            ExifInterface.ORIENTATION_ROTATE_180 -> 180
            ExifInterface.ORIENTATION_ROTATE_270 -> 270
            else -> 0
        }
    } catch (_: Exception) {
        0
    }
}

private fun wasExifRotated(jpeg: ByteArray): Boolean = exifRotationDegrees(jpeg) != 0
