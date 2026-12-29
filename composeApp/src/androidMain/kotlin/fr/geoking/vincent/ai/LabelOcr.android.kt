package fr.geoking.vincent.ai

import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

private object MlKitLabelOcr : LabelOcr {
    private val client by lazy {
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    }

    override suspend fun recognize(jpeg: ByteArray): OcrResult = withContext(Dispatchers.IO) {
        if (jpeg.isEmpty()) return@withContext OcrResult("")
        try {
            val bitmap = decodeJpegOriented(jpeg) ?: return@withContext OcrResult("")
            try {
                val result = client.process(InputImage.fromBitmap(bitmap, 0)).await()
                val rawLines = mutableListOf<Pair<String, OcrBox>>()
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
                            null
                        }
                        rawLines += text to (box ?: OcrBox(0f, 0f, 0f, 0f))
                    }
                }
                val maxH = rawLines.maxOfOrNull { (_, b) -> b.height }?.takeIf { it > 0f } ?: 1f
                val lines = rawLines.map { (text, box) ->
                    val hasGeom = box.width > 0f || box.height > 0f
                    OcrLine(
                        text = text,
                        box = box.takeIf { hasGeom },
                        relativeHeight = if (hasGeom) (box.height / maxH).coerceIn(0f, 1f) else 0f,
                    )
                }
                val full = result.text.trim().ifBlank { lines.joinToString("\n") { it.text } }
                OcrResult(
                    fullText = full,
                    lines = lines,
                    imageWidth = bitmap.width,
                    imageHeight = bitmap.height,
                )
            } finally {
                bitmap.recycle()
            }
        } catch (_: Exception) {
            OcrResult("")
        }
    }
}

actual fun labelOcr(): LabelOcr = MlKitLabelOcr
