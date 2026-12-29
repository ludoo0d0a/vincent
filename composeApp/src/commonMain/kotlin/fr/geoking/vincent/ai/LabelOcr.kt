package fr.geoking.vincent.ai

/**
 * On-device OCR over a label JPEG.
 * Returns structured lines (text, box, relative height, confidence) plus full text.
 * Implementations must apply EXIF orientation before recognition.
 */
interface LabelOcr {
    suspend fun recognize(jpeg: ByteArray): OcrResult

    /**
     * When the first pass is weak, run a contrast-enhanced second pass and keep
     * the better [OcrResult] (see [OcrResultChooser]). Default: no-op (returns [first]).
     */
    suspend fun recognizeWithEnhancement(jpeg: ByteArray, first: OcrResult): OcrResult = first

    /** Legacy convenience — full text only. */
    suspend fun recognizeText(jpeg: ByteArray): String = recognize(jpeg).fullText
}

expect fun labelOcr(): LabelOcr
