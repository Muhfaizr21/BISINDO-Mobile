package com.example.mobile

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class YuvFrameDecoderTest {

    @Test
    fun `decodes YUV420 with row stride padding and 270 degree rotation`() {
        // 4x2 landscape buffer with row stride padding on Y (stride = 6)
        val width = 4
        val height = 2
        val yStride = 6
        val yPlane = ByteArray(yStride * height)
        // Row 0: [20, 40, 210, 240, pad, pad]
        yPlane[0] = 20
        yPlane[1] = 40
        yPlane[2] = 210.toByte()
        yPlane[3] = 240.toByte()
        // Row 1: [10, 30, 180, 200, pad, pad]
        yPlane[yStride + 0] = 10
        yPlane[yStride + 1] = 30
        yPlane[yStride + 2] = 180.toByte()
        yPlane[yStride + 3] = 200.toByte()

        // Neutral chroma (U=128, V=128) in 2x1 chroma planes
        val uPlane = ByteArray(4) { 128.toByte() }
        val vPlane = ByteArray(4) { 128.toByte() }

        val decoded = YuvFrameDecoder.decodeToRotatedArgb(
            format = "yuv420",
            planes = listOf(yPlane, uPlane, vPlane),
            bytesPerRow = listOf(yStride, 2, 2),
            bytesPerPixel = listOf(1, 1, 1),
            width = width,
            height = height,
            rotationDegrees = 270,
        )

        assertNotNull(decoded)
        decoded!!
        // 4x2 rotated 270 deg CW (90 CCW) -> 2x4 portrait
        assertEquals(2, decoded.width)
        assertEquals(4, decoded.height)

        // Top-right of source (sx=3, sy=0, Y=240) -> top-left (dstX=0, dstY=0)
        val topLeftRed = (decoded.argbPixels[0] shr 16) and 0xFF
        assertEquals(240, topLeftRed)

        // Top-left of source (sx=0, sy=0, Y=20) -> bottom-left (dstX=0, dstY=3)
        val bottomLeftRed = (decoded.argbPixels[3 * decoded.width + 0] shr 16) and 0xFF
        assertEquals(20, bottomLeftRed)
    }

    @Test
    fun `decodes NV21 with 90 degree rotation correctly`() {
        val width = 4
        val height = 2
        val nv21 = ByteArray(width * height + (width * height) / 2)
        // Top-left pixel (0,0) = white (Y=255), bottom-left (0,1) = dark (Y=15)
        nv21[0] = 255.toByte()
        nv21[width * 1 + 0] = 15.toByte()
        // Fill VU plane with neutral 128
        for (i in (width * height) until nv21.size) {
            nv21[i] = 128.toByte()
        }

        val decoded = YuvFrameDecoder.decodeToRotatedArgb(
            format = "nv21",
            planes = listOf(nv21),
            bytesPerRow = listOf(width),
            bytesPerPixel = listOf(1),
            width = width,
            height = height,
            rotationDegrees = 90,
        )

        assertNotNull(decoded)
        decoded!!
        assertEquals(2, decoded.width)
        assertEquals(4, decoded.height)

        // (sx=0, sy=0) rotated 90 CW -> (dstX=1, dstY=0)
        val topRightLuma = (decoded.argbPixels[0 * decoded.width + 1] shr 16) and 0xFF
        assertEquals(255, topRightLuma)

        // (sx=0, sy=1) rotated 90 CW -> (dstX=0, dstY=0)
        val topLeftLuma = (decoded.argbPixels[0 * decoded.width + 0] shr 16) and 0xFF
        assertEquals(15, topLeftLuma)
    }

    @Test
    fun `returns null safely on invalid dimensions or truncated buffer`() {
        val result = YuvFrameDecoder.decodeToRotatedArgb(
            format = "nv21",
            planes = listOf(byteArrayOf(1, 2, 3)),
            bytesPerRow = listOf(4),
            bytesPerPixel = listOf(1),
            width = 4,
            height = 4,
            rotationDegrees = 0,
        )
        assertNull(result)
    }
}
