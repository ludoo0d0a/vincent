package fr.geoking.vincent.ai

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

internal object MlKitLabelOcr : LabelOcr {
    private val client by lazy {
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    }

    override suspend fun recognize(jpeg: ByteArray): OcrResult = withContext(Dispatchers.IO) {
        if (jpeg.isEmpty()) return@withContext OcrResult("")
        try {
            val bitmap = decodeJpegOriented(jpeg) ?: return@withContext OcrResult("")
            try {
                recognizeBitmap(bitmap)
            } finally {
                bitmap.recycle()
            }
        } catch (_: Exception) {
            OcrResult("")
        }
    }

    override suspend fun recognizeWithEnhancement(jpeg: ByteArray, first: OcrResult): OcrResult =
        withContext(Dispatchers.IO) {
            if (!OcrResultChooser.needsEnhancedPass(first)) return@withContext first
            if (jpeg.isEmpty()) return@withContext first
            try {
                val bitmap = decodeJpegOriented(jpeg) ?: return@withContext first
                try {
                    val enhanced = enhanceContrast(bitmap)
                    try {
                        val second = recognizeBitmap(enhanced)
                        OcrResultChooser.preferBetter(first, second)
                    } finally {
                        if (enhanced !== bitmap) enhanced.recycle()
                    }
                } finally {
                    bitmap.recycle()
                }
            } catch (_: Exception) {
                first
            }
        }

    /** OCR a Bitmap already upright (rotation applied). Does not recycle [bitmap]. */
    suspend fun recognizeBitmap(bitmap: Bitmap): OcrResult {
        if (bitmap.width <= 0 || bitmap.height <= 0) return OcrResult("")
        return try {
            val result = client.process(InputImage.fromBitmap(bitmap, 0)).await()
            // Raw display-space geometry only. Do NOT assemble / rotate here:
            // BottleGrouper needs per-line boxes on whole-rack photos; live scan
            // calls [OcrUprightNormalizer.forReading] after grouping / for the session.
            toOcrResult(result, bitmap.width, bitmap.height)
        } catch (_: Exception) {
            OcrResult("")
        }
    }

    /**
     * OCR an [InputImage] (e.g. from CameraX ImageProxy with correct rotation).
     * Caller closes the underlying image.
     */
    suspend fun recognizeInputImage(image: InputImage, width: Int, height: Int): OcrResult {
        return try {
            val result = client.process(image).await()
            toOcrResult(result, width, height)
        } catch (_: Exception) {
            OcrResult("")
        }
    }
}

internal fun toOcrResult(result: Text, width: Int, height: Int): OcrResult {
    data class Raw(val text: String, val box: OcrBox, val conf: Float, val corners: List<OcrPoint>?)
    val rawLines = mutableListOf<Raw>()
    for (block in result.textBlocks) {
        for (line in block.lines) {
            val text = line.text.trim().replace(Regex("""\s+"""), " ")
            if (text.isEmpty()) continue
            val rect = line.boundingBox
            val box = if (rect != null) {
                OcrBox(
                    left = rect.left.toFloat(),
                    top = rect.top.toFloat(),
                    right = rect.right.toFloat(),
                    bottom = rect.bottom.toFloat(),
                )
            } else {
                OcrBox(0f, 0f, 0f, 0f)
            }
            val corners = line.cornerPoints
                ?.takeIf { it.size >= 3 }
                ?.map { OcrPoint(it.x.toFloat(), it.y.toFloat()) }
            val conf = lineConfidence(line)
            rawLines += Raw(text, box, conf, corners)
        }
    }
    val maxH = rawLines.maxOfOrNull { it.box.height }?.takeIf { it > 0f } ?: 1f
    val lines = rawLines.map { raw ->
        val hasGeom = raw.box.width > 0f || raw.box.height > 0f
        OcrLine(
            text = raw.text,
            box = raw.box.takeIf { hasGeom },
            relativeHeight = if (hasGeom) (raw.box.height / maxH).coerceIn(0f, 1f) else 0f,
            confidence = raw.conf,
            corners = raw.corners,
        )
    }
    val full = result.text.trim().ifBlank { lines.joinToString("\n") { it.text } }
    return OcrResult(
        fullText = full,
        lines = lines,
        imageWidth = width,
        imageHeight = height,
    )
}

private fun lineConfidence(line: Text.Line): Float {
    // Prefer per-symbol confidence when available; fall back to a neutral default.
    var sum = 0f
    var n = 0
    for (el in line.elements) {
        for (sym in el.symbols) {
            val c = sym.confidence
            if (c in 0f..1f) {
                sum += c
                n++
            }
        }
    }
    return if (n > 0) (sum / n).coerceIn(0f, 1f) else 0.5f
}

/**
 * Mild contrast boost for a second OCR pass on weak still photos.
 * Does not invent pixels beyond a linear contrast/brightness matrix.
 */
internal fun enhanceContrast(source: Bitmap): Bitmap {
    val out = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(out)
    val contrast = 1.45f
    val translate = (-0.5f * contrast + 0.5f) * 255f
    val matrix = ColorMatrix(
        floatArrayOf(
            contrast, 0f, 0f, 0f, translate,
            0f, contrast, 0f, 0f, translate,
            0f, 0f, contrast, 0f, translate,
            0f, 0f, 0f, 1f, 0f,
        ),
    )
    val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
        colorFilter = ColorMatrixColorFilter(matrix)
    }
    canvas.drawBitmap(source, 0f, 0f, paint)
    return out
}

actual fun labelOcr(): LabelOcr = MlKitLabelOcr
