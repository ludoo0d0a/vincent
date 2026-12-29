package fr.geoking.vincent.ai

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class Yuv420ConvertersTest {

    @Test
    fun yuv420888ToNv21_tightPacking_matchesLayout() {
        val w = 4
        val h = 4
        // Tight Y: 16 bytes, then U and V as 2x2 (pixelStride 1).
        val y = ByteArray(w * h) { (it + 1).toByte() }
        val u = byteArrayOf(10, 11, 12, 13)
        val v = byteArrayOf(20, 21, 22, 23)
        val nv21 = Yuv420Converters.yuv420888ToNv21(
            width = w,
            height = h,
            y = y,
            yRowStride = w,
            yPixelStride = 1,
            u = u,
            uRowStride = w / 2,
            uPixelStride = 1,
            v = v,
            vRowStride = w / 2,
            vPixelStride = 1,
        )
        assertEquals(w * h + w * h / 2, nv21.size)
        // Y plane copied verbatim.
        for (i in y.indices) assertEquals(y[i], nv21[i])
        // NV21 chroma is VU interleaved.
        assertEquals(20, nv21[16].toInt())
        assertEquals(10, nv21[17].toInt())
        assertEquals(21, nv21[18].toInt())
        assertEquals(11, nv21[19].toInt())
    }

    @Test
    fun yuv420888ToNv21_paddedRows_skipsRowPadding() {
        val w = 4
        val h = 2
        // Y rowStride 8 (4 pixels + 4 pad bytes per row).
        val yRowStride = 8
        val y = ByteArray(yRowStride * h) { 0 }
        // Meaningful Y samples in columns 0..3; pad columns 4..7 with 0x7F.
        for (row in 0 until h) {
            for (col in 0 until w) {
                y[row * yRowStride + col] = (10 + row * 10 + col).toByte()
            }
            for (col in w until yRowStride) {
                y[row * yRowStride + col] = 0x7F.toByte()
            }
        }
        // Chroma 2x1 with rowStride 4 (2 samples + 2 pad), pixelStride 1.
        val chromaW = w / 2
        val chromaH = h / 2
        val uRowStride = 4
        val vRowStride = 4
        val u = ByteArray(uRowStride * chromaH) { 0x55 }
        val v = ByteArray(vRowStride * chromaH) { 0x66 }
        for (row in 0 until chromaH) {
            for (col in 0 until chromaW) {
                u[row * uRowStride + col] = (30 + col).toByte()
                v[row * vRowStride + col] = (40 + col).toByte()
            }
        }

        val nv21 = Yuv420Converters.yuv420888ToNv21(
            width = w,
            height = h,
            y = y,
            yRowStride = yRowStride,
            yPixelStride = 1,
            u = u,
            uRowStride = uRowStride,
            uPixelStride = 1,
            v = v,
            vRowStride = vRowStride,
            vPixelStride = 1,
        )

        assertEquals(w * h + w * h / 2, nv21.size)
        // No pad bytes (0x7F) in the packed Y region.
        for (i in 0 until w * h) {
            assertTrue(nv21[i] != 0x7F.toByte(), "pad leaked at Y index $i")
        }
        assertEquals(10, nv21[0].toInt())
        assertEquals(13, nv21[3].toInt())
        assertEquals(20, nv21[4].toInt())
        assertEquals(23, nv21[7].toInt())
        // VU pair for the single chroma row.
        assertEquals(40, nv21[8].toInt())
        assertEquals(30, nv21[9].toInt())
        assertEquals(41, nv21[10].toInt())
        assertEquals(31, nv21[11].toInt())
    }

    @Test
    fun yuv420888ToNv21_sharedUvPixelStride2_readsCorrectSamples() {
        // Common CameraX layout: V/U interleaved with pixelStride 2.
        // V plane buffer starts at V0; U plane buffer is typically positioned one byte later
        // so a snapshot of U begins at U0 (then V1, U1, ...).
        val w = 4
        val h = 2
        val y = ByteArray(w * h) { 1 }
        val v = byteArrayOf(50, 60, 51, 61) // V0 U0 V1 U1
        val u = byteArrayOf(60, 51, 61, 0) // U0 V1 U1 ... (U plane offset by 1)
        val nv21 = Yuv420Converters.yuv420888ToNv21(
            width = w,
            height = h,
            y = y,
            yRowStride = w,
            yPixelStride = 1,
            u = u,
            uRowStride = 4,
            uPixelStride = 2,
            v = v,
            vRowStride = 4,
            vPixelStride = 2,
        )
        // Chroma starts after 8 Y bytes: V0 U0 V1 U1
        assertEquals(50, nv21[8].toInt())
        assertEquals(60, nv21[9].toInt())
        assertEquals(51, nv21[10].toInt())
        assertEquals(61, nv21[11].toInt())
    }

    @Test
    fun downsampleY_respectsPaddedRowStride() {
        val w = 8
        val h = 4
        val rowStride = 16
        val y = ByteArray(rowStride * h) { 0x7F.toByte() }
        for (row in 0 until h) {
            for (col in 0 until w) {
                y[row * rowStride + col] = (row * 10 + col).toByte()
            }
        }
        val (luma, size) = Yuv420Converters.downsampleY(
            width = w,
            height = h,
            y = y,
            yRowStride = rowStride,
            yPixelStride = 1,
            step = 2,
        )
        assertEquals(4, size.first)
        assertEquals(2, size.second)
        assertEquals(4 * 2, luma.size)
        // Sample (0,0) -> 0; (2,0) -> 2; no 0x7F pad.
        assertEquals(0, luma[0].toInt())
        assertEquals(2, luma[1].toInt())
        for (b in luma) assertTrue(b != 0x7F.toByte())
    }
}
