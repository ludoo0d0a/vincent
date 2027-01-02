package fr.geoking.vincent.ai

import android.graphics.Bitmap
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.barcode.BarcodeScanner
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import java.util.concurrent.TimeUnit

/**
 * Bundled ML Kit barcode scanning for the live continuous scan path.
 * Offline — no Play Services model download. Formats limited to retail wine EANs.
 */
object LiveBarcodeScan {
    private val options: BarcodeScannerOptions = BarcodeScannerOptions.Builder()
        .setBarcodeFormats(
            Barcode.FORMAT_EAN_13,
            Barcode.FORMAT_EAN_8,
            Barcode.FORMAT_UPC_A,
            Barcode.FORMAT_UPC_E,
        )
        .build()

    @Volatile
    private var scanner: BarcodeScanner? = null

    private fun client(): BarcodeScanner =
        scanner ?: BarcodeScanning.getClient(options).also { scanner = it }

    /**
     * Synchronously scan a bitmap (already upright). Returns the first valid
     * normalized EAN, or null. Bounded wait so a hung Task cannot stall OCR.
     */
    fun scanBitmap(bitmap: Bitmap, timeoutMs: Long = 400L): String? {
        return runCatching {
            val image = InputImage.fromBitmap(bitmap, 0)
            val task = client().process(image)
            val codes = Tasks.await(task, timeoutMs, TimeUnit.MILLISECONDS)
            codes.asSequence()
                .mapNotNull { it.rawValue }
                .mapNotNull { EanCodes.normalize(it) }
                .firstOrNull()
        }.getOrNull()
    }

    fun close() {
        runCatching { scanner?.close() }
        scanner = null
    }
}
