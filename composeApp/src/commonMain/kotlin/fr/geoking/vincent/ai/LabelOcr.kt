package fr.geoking.vincent.ai

/**
 * On-device OCR over a label JPEG.
 * Returns structured lines (text, box, relative height) plus full text.
 * Implementations must apply EXIF orientation before recognition.
 */
interface LabelOcr {
    suspend fun recognize(jpeg: ByteArray): OcrResult

    /** Legacy convenience — full text only. */
    suspend fun recognizeText(jpeg: ByteArray): String = recognize(jpeg).fullText
}

expect fun labelOcr(): LabelOcr
