package fr.geoking.vincent.ai

import kotlin.math.min

/**
 * Pure YUV_420_888 plane packing helpers (rowStride / pixelStride aware).
 * Kept free of Android Image / ImageProxy so padded-row layouts can be unit-tested.
 */
internal object Yuv420Converters {

    /**
     * Pack YUV_420_888 planes into NV21 (Y + interleaved VU).
     *
     * [y]/[u]/[v] are full plane buffers as returned by CameraX (may include row padding).
     * Strides must match the device layout; pixelStride of 2 with shared UV is the common case.
     */
    fun yuv420888ToNv21(
        width: Int,
        height: Int,
        y: ByteArray,
        yRowStride: Int,
        yPixelStride: Int,
        u: ByteArray,
        uRowStride: Int,
        uPixelStride: Int,
        v: ByteArray,
        vRowStride: Int,
        vPixelStride: Int,
    ): ByteArray {
        require(width > 0 && height > 0)
        val nv21 = ByteArray(width * height + width * height / 2)

        // Y plane - copy row by row, skipping padding.
        var out = 0
        for (row in 0 until height) {
            val rowStart = row * yRowStride
            if (yPixelStride == 1) {
                val copy = min(width, y.size - rowStart)
                if (copy > 0) {
                    System.arraycopy(y, rowStart, nv21, out, min(width, copy))
                }
                out += width
            } else {
                var col = 0
                while (col < width) {
                    val idx = rowStart + col * yPixelStride
                    nv21[out++] = if (idx < y.size) y[idx] else 0
                    col++
                }
            }
        }

        // VU interleaved chroma (NV21).
        val chromaHeight = height / 2
        val chromaWidth = width / 2
        for (row in 0 until chromaHeight) {
            val vRowStart = row * vRowStride
            val uRowStart = row * uRowStride
            for (col in 0 until chromaWidth) {
                val vIdx = vRowStart + col * vPixelStride
                val uIdx = uRowStart + col * uPixelStride
                nv21[out++] = if (vIdx < v.size) v[vIdx] else 0
                nv21[out++] = if (uIdx < u.size) u[uIdx] else 0
            }
        }
        return nv21
    }

    /**
     * Downsample the Y plane for blur / brightness metrics, honouring rowStride and pixelStride.
     * [step] >= 1 (4 keeps metrics cheap even at 1080p analysis).
     */
    fun downsampleY(
        width: Int,
        height: Int,
        y: ByteArray,
        yRowStride: Int,
        yPixelStride: Int,
        step: Int = 4,
    ): Pair<ByteArray, Pair<Int, Int>> {
        val s = step.coerceAtLeast(1)
        val dw = (width / s).coerceAtLeast(1)
        val dh = (height / s).coerceAtLeast(1)
        val out = ByteArray(dw * dh)
        var oi = 0
        for (row in 0 until dh) {
            val srcY = row * s
            val rowStart = srcY * yRowStride
            for (col in 0 until dw) {
                val srcX = col * s
                val idx = rowStart + srcX * yPixelStride
                out[oi++] = if (idx in y.indices) y[idx] else 0
            }
        }
        return out to (dw to dh)
    }

    /** Snapshot a plane ByteBuffer into a heap array without mutating its position. */
    fun snapshotPlane(buffer: java.nio.ByteBuffer): ByteArray {
        val dup = buffer.duplicate()
        dup.rewind()
        val bytes = ByteArray(dup.remaining())
        dup.get(bytes)
        return bytes
    }
}
