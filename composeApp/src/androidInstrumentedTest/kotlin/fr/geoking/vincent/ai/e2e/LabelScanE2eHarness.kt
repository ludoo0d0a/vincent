package fr.geoking.vincent.ai.e2e

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.util.Log
import com.google.android.gms.common.moduleinstall.ModuleInstall
import com.google.android.gms.common.moduleinstall.ModuleInstallRequest
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import fr.geoking.vincent.ai.FrameMetrics
import fr.geoking.vincent.ai.GroupPhotoSession
import fr.geoking.vincent.ai.LabelScanSession
import fr.geoking.vincent.ai.LiveBarcodeScan
import fr.geoking.vincent.ai.OcrResult
import fr.geoking.vincent.ai.OcrUprightNormalizer
import fr.geoking.vincent.ai.WineLabelDictionary
import fr.geoking.vincent.ai.WineLabelFields
import fr.geoking.vincent.ai.groupPhotoOcr
import fr.geoking.vincent.ai.labelOcr
import kotlinx.coroutines.delay
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull
import java.io.ByteArrayOutputStream
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Runs the production OCR + LabelScanSession / GroupPhotoSession path on fixture JPEGs.
 *
 * Uses app [labelOcr] (unbundled Play Services Latin OCR 19.0.1 by default).
 * CI may rebuild with `-Pvincent.e2e.bundledOcr=true` when ModuleInstall cannot
 * download the unbundled model on the emulator (app production default unchanged).
 */
object LabelScanE2eHarness {
    private const val TAG = "LabelScanE2e"

    data class OcrEngineState(
        val primary: String,
        val active: String,
        val fallbackUsed: Boolean,
        val fallbackReason: String?,
    )

    @Volatile
    var engineState: OcrEngineState = OcrEngineState(
        primary = "play-services-mlkit-text-recognition:19.0.1",
        active = "play-services-mlkit-text-recognition:19.0.1",
        fallbackUsed = false,
        fallbackReason = null,
    )
        private set

    suspend fun ensureOcrReady(context: Context) {
        WineLabelDictionary.load()
        val bundledBuild = isBundledBuild()
        if (!bundledBuild) {
            tryInstallUnbundled(context)
        }
        val probe = Bitmap.createBitmap(128, 64, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(probe)
        canvas.drawColor(0xFFFFFFFF.toInt())
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF000000.toInt()
            textSize = 28f
        }
        canvas.drawText("VINCENT", 8f, 40f, paint)
        val jpeg = encodeJpeg(probe, 90)
        probe.recycle()
        val warm = labelOcr().recognize(jpeg)
        if (warm.lines.isEmpty() && warm.fullText.isBlank()) {
            val hint = if (bundledBuild) {
                "Bundled OCR warm-up returned empty text"
            } else {
                "Unbundled OCR warm-up empty — rebuild with -Pvincent.e2e.bundledOcr=true"
            }
            throw IllegalStateException(hint)
        }
        engineState = if (bundledBuild) {
            OcrEngineState(
                primary = "play-services-mlkit-text-recognition:19.0.1",
                active = "com.google.mlkit:text-recognition (bundled via -Pvincent.e2e.bundledOcr=true)",
                fallbackUsed = true,
                fallbackReason = "E2E build forced bundled Latin OCR because unbundled Play Services " +
                    "model could not be used on the CI emulator. Production default remains unbundled.",
            )
        } else {
            OcrEngineState(
                primary = "play-services-mlkit-text-recognition:19.0.1",
                active = "play-services-mlkit-text-recognition:19.0.1",
                fallbackUsed = false,
                fallbackReason = null,
            )
        }
    }

    private fun isBundledBuild(): Boolean {
        return try {
            fr.geoking.vincent.BuildConfig.E2E_BUNDLED_OCR ||
                InstrumentationRegistryHint.bundledRequested
        } catch (_: Throwable) {
            InstrumentationRegistryHint.bundledRequested
        }
    }

    private suspend fun tryInstallUnbundled(context: Context): Boolean {
        return try {
            val client = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
            val request = ModuleInstallRequest.newBuilder()
                .addApi(client)
                .build()
            val response = withTimeoutOrNull(180_000L) {
                ModuleInstall.getClient(context).installModules(request).await()
            }
            if (response == null) {
                Log.w(TAG, "ModuleInstall timed out")
                return false
            }
            delay(1_500)
            true
        } catch (t: Throwable) {
            Log.w(TAG, "ModuleInstall failed: ${t.message}")
            false
        }
    }

    suspend fun recognizeJpeg(jpeg: ByteArray): OcrResult {
        val first = labelOcr().recognize(jpeg)
        return labelOcr().recognizeWithEnhancement(jpeg, first)
    }

    /**
     * Feed OCR through the live-scan session (several identical frames) plus the still path.
     * Returns the still-path fields (same parser) which are what the form uses for gallery shots.
     */
    fun parseViaSession(ocr: OcrResult, jpeg: ByteArray?): WineLabelFields {
        val upright = OcrUprightNormalizer.forReading(ocr)
        val dict = WineLabelDictionary.peek()
        val live = LabelScanSession(dictionary = dict, minStableHits = 3, minFramesBeforeAutoFinish = 4)
        val metrics = FrameMetrics(
            brightness = 0.55f,
            glareRatio = 0.02f,
            sharpness = 0.95f,
            meanRelativeHeight = upright.lines.map { it.relativeHeight }.let { list ->
                if (list.isEmpty()) 0f else list.sum() / list.size
            },
            lineCount = upright.lines.size,
            textCoverage = 0.25f,
        )
        repeat(4) { idx ->
            live.acceptFrame(upright, metrics, jpeg, nowMs = idx * 40L)
        }
        live.forceFinish()
        val still = LabelScanSession(dictionary = dict)
        still.acceptStill(upright, jpeg)
        return if (still.fields.hasAnySignal) still.fields else live.fields
    }

    suspend fun runSingleLabel(jpeg: ByteArray): Pair<OcrResult, WineLabelFields> {
        val ocr = recognizeJpeg(jpeg)
        val fields = parseViaSession(ocr, jpeg)
        return ocr to fields
    }

    suspend fun runGroup(jpeg: ByteArray): Pair<OcrResult, GroupPhotoSession> {
        val ocr = recognizeJpeg(jpeg)
        val session = GroupPhotoSession(
            sourceJpeg = jpeg,
            initialOcr = ocr,
            dictionary = WineLabelDictionary.peek(),
        )
        val engine = groupPhotoOcr()
        for (d in session.drafts()) {
            val (cropOcr, cropJpeg) = engine.recognizeCrop(
                jpeg = jpeg,
                frame = d.frame,
                imageWidth = session.ocr.imageWidth,
                imageHeight = session.ocr.imageHeight,
            )
            session.applyCropOcr(d.id, cropOcr, cropJpeg)
        }
        return ocr to session
    }

    fun jpegFromAssets(context: Context, name: String): ByteArray =
        context.assets.open("e2e-labels/$name").use { it.readBytes() }

    /**
     * Decode a retail EAN from a fixture JPEG via production [LiveBarcodeScan]
     * (bundled ML Kit barcode model). Longer timeout than live preview for stills.
     */
    fun scanBarcode(jpeg: ByteArray, timeoutMs: Long = 5_000L): String? {
        val src = BitmapFactory.decodeByteArray(jpeg, 0, jpeg.size) ?: return null
        return try {
            LiveBarcodeScan.scanBitmap(src, timeoutMs = timeoutMs)
                ?: run {
                    // Still photos: retry a 2× upscale so thin EAN bars survive crop resize.
                    val scaled = Bitmap.createScaledBitmap(
                        src,
                        (src.width * 2).coerceAtMost(3200),
                        (src.height * 2).coerceAtMost(3200),
                        true,
                    )
                    try {
                        LiveBarcodeScan.scanBitmap(scaled, timeoutMs = timeoutMs)
                    } finally {
                        if (scaled !== src) scaled.recycle()
                    }
                }
        } finally {
            src.recycle()
        }
    }

    fun rotateJpeg(jpeg: ByteArray, degrees: Float): ByteArray {
        val src = BitmapFactory.decodeByteArray(jpeg, 0, jpeg.size) ?: return jpeg
        return try {
            val matrix = Matrix().apply { postRotate(degrees, src.width / 2f, src.height / 2f) }
            val out = Bitmap.createBitmap(src, 0, 0, src.width, src.height, matrix, true)
            try {
                encodeJpeg(out, 92)
            } finally {
                if (out !== src) out.recycle()
            }
        } finally {
            src.recycle()
        }
    }

    fun downscaleToFrame(jpeg: ByteArray, maxW: Int = 1280, maxH: Int = 720): ByteArray {
        val src = BitmapFactory.decodeByteArray(jpeg, 0, jpeg.size) ?: return jpeg
        return try {
            val scale = minOf(maxW / src.width.toFloat(), maxH / src.height.toFloat(), 1f)
            if (scale >= 0.999f) {
                encodeJpeg(src, 92)
            } else {
                val w = max(1, (src.width * scale).roundToInt())
                val h = max(1, (src.height * scale).roundToInt())
                val scaled = Bitmap.createScaledBitmap(src, w, h, true)
                try {
                    encodeJpeg(scaled, 88)
                } finally {
                    if (scaled !== src) scaled.recycle()
                }
            }
        } finally {
            src.recycle()
        }
    }

    fun mildBlurJpeg(jpeg: ByteArray): ByteArray {
        val src = BitmapFactory.decodeByteArray(jpeg, 0, jpeg.size) ?: return jpeg
        return try {
            val smallW = max(1, src.width / 4)
            val smallH = max(1, src.height / 4)
            val small = Bitmap.createScaledBitmap(src, smallW, smallH, true)
            val blurred = try {
                Bitmap.createScaledBitmap(small, src.width, src.height, true)
            } finally {
                if (small !== src) small.recycle()
            }
            try {
                val soft = Bitmap.createBitmap(blurred.width, blurred.height, Bitmap.Config.ARGB_8888)
                val canvas = Canvas(soft)
                val matrix = ColorMatrix().apply { setScale(0.98f, 0.98f, 0.98f, 1f) }
                val paint = Paint(Paint.FILTER_BITMAP_FLAG).apply {
                    colorFilter = ColorMatrixColorFilter(matrix)
                }
                canvas.drawBitmap(blurred, 0f, 0f, paint)
                try {
                    encodeJpeg(soft, 85)
                } finally {
                    soft.recycle()
                }
            } finally {
                if (blurred !== src) blurred.recycle()
            }
        } finally {
            src.recycle()
        }
    }

    fun encodeJpeg(bitmap: Bitmap, quality: Int): ByteArray {
        val out = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, quality, out)
        return out.toByteArray()
    }
}

/** Reads instrumentation arguments without hard dependency in @Before. */
internal object InstrumentationRegistryHint {
    val bundledRequested: Boolean
        get() = try {
            val args = androidx.test.platform.app.InstrumentationRegistry.getArguments()
            args.getString("bundled_ocr", "false").equals("true", ignoreCase = true) ||
                args.getString("vincent.e2e.bundledOcr", "false").equals("true", ignoreCase = true)
        } catch (_: Throwable) {
            false
        }
}
