package com.example.mobile

/**
 * Pure Kotlin YUV (NV21 & YUV_420_888) decoder with clockwise rotation support.
 * Kept free of Android framework classes so rotation and pixel decoding math
 * can be verified directly via JVM unit tests.
 */
object YuvFrameDecoder {

    data class DecodedFrame(
        val width: Int,
        val height: Int,
        val argbPixels: IntArray,
    )

    fun decodeToRotatedArgb(
        format: String,
        planes: List<*>,
        bytesPerRow: List<*>?,
        bytesPerPixel: List<*>?,
        width: Int,
        height: Int,
        rotationDegrees: Int,
        reuseBuffer: IntArray? = null,
    ): DecodedFrame? {
        if (width <= 0 || height <= 0 || planes.isEmpty()) return null

        val normalizedRotation = ((rotationDegrees % 360) + 360) % 360
        val step = if (maxOf(width, height) > 720) 2 else 1
        val srcW = width / step
        val srcH = height / step
        if (srcW <= 0 || srcH <= 0) return null

        val outW = if (normalizedRotation == 90 || normalizedRotation == 270) srcH else srcW
        val outH = if (normalizedRotation == 90 || normalizedRotation == 270) srcW else srcH
        val totalPixels = outW * outH

        val argb = if (reuseBuffer != null && reuseBuffer.size == totalPixels) {
            reuseBuffer
        } else {
            IntArray(totalPixels)
        }

        val ok = if (planes.size >= 3 && format != "nv21") {
            decodeYuv420ThreePlanes(
                planes = planes,
                bytesPerRow = bytesPerRow,
                bytesPerPixel = bytesPerPixel,
                width = width,
                height = height,
                step = step,
                srcW = srcW,
                srcH = srcH,
                outW = outW,
                rotationDegrees = normalizedRotation,
                argbOut = argb,
            )
        } else {
            decodeNv21SinglePlane(
                planes = planes,
                width = width,
                height = height,
                step = step,
                srcW = srcW,
                srcH = srcH,
                outW = outW,
                rotationDegrees = normalizedRotation,
                argbOut = argb,
            )
        }

        return if (ok) DecodedFrame(width = outW, height = outH, argbPixels = argb) else null
    }

    private fun decodeNv21SinglePlane(
        planes: List<*>,
        width: Int,
        height: Int,
        step: Int,
        srcW: Int,
        srcH: Int,
        outW: Int,
        rotationDegrees: Int,
        argbOut: IntArray,
    ): Boolean {
        val nv21 = planes.getOrNull(0) as? ByteArray ?: return false
        val ySize = width * height
        if (nv21.size < ySize + (width * height) / 2) return false

        for (sy in 0 until srcH) {
            val origY = sy * step
            val yRowOffset = origY * width
            val uvRowOffset = ySize + (origY shr 1) * width
            for (sx in 0 until srcW) {
                val origX = sx * step
                val yVal = nv21[yRowOffset + origX].toInt() and 0xFF
                val uvIndex = uvRowOffset + (origX and 1.inv())
                if (uvIndex + 1 >= nv21.size) continue
                val vVal = (nv21[uvIndex].toInt() and 0xFF) - 128
                val uVal = (nv21[uvIndex + 1].toInt() and 0xFF) - 128
                writeRotatedPixel(
                    sx = sx,
                    sy = sy,
                    srcW = srcW,
                    srcH = srcH,
                    outW = outW,
                    rotationDegrees = rotationDegrees,
                    color = yuvToArgb(yVal, uVal, vVal),
                    argbOut = argbOut,
                )
            }
        }
        return true
    }

    private fun decodeYuv420ThreePlanes(
        planes: List<*>,
        bytesPerRow: List<*>?,
        bytesPerPixel: List<*>?,
        width: Int,
        height: Int,
        step: Int,
        srcW: Int,
        srcH: Int,
        outW: Int,
        rotationDegrees: Int,
        argbOut: IntArray,
    ): Boolean {
        val yPlane = planes.getOrNull(0) as? ByteArray ?: return false
        val uPlane = planes.getOrNull(1) as? ByteArray ?: return false
        val vPlane = planes.getOrNull(2) as? ByteArray ?: return false

        val yStride = (bytesPerRow?.getOrNull(0) as? Number)?.toInt() ?: width
        val uStride = (bytesPerRow?.getOrNull(1) as? Number)?.toInt() ?: (width / 2)
        val vStride = (bytesPerRow?.getOrNull(2) as? Number)?.toInt() ?: uStride
        val uPixelStride = (bytesPerPixel?.getOrNull(1) as? Number)?.toInt() ?: 1
        val vPixelStride = (bytesPerPixel?.getOrNull(2) as? Number)?.toInt() ?: uPixelStride

        for (sy in 0 until srcH) {
            val origY = sy * step
            val yRowOffset = origY * yStride
            val uRowOffset = (origY shr 1) * uStride
            val vRowOffset = (origY shr 1) * vStride
            for (sx in 0 until srcW) {
                val origX = sx * step
                val yIdx = yRowOffset + origX
                val chromaX = origX shr 1
                val uIdx = uRowOffset + chromaX * uPixelStride
                val vIdx = vRowOffset + chromaX * vPixelStride
                if (yIdx >= yPlane.size || uIdx >= uPlane.size || vIdx >= vPlane.size) continue

                val yVal = yPlane[yIdx].toInt() and 0xFF
                val uVal = (uPlane[uIdx].toInt() and 0xFF) - 128
                val vVal = (vPlane[vIdx].toInt() and 0xFF) - 128
                writeRotatedPixel(
                    sx = sx,
                    sy = sy,
                    srcW = srcW,
                    srcH = srcH,
                    outW = outW,
                    rotationDegrees = rotationDegrees,
                    color = yuvToArgb(yVal, uVal, vVal),
                    argbOut = argbOut,
                )
            }
        }
        return true
    }

    private fun writeRotatedPixel(
        sx: Int,
        sy: Int,
        srcW: Int,
        srcH: Int,
        outW: Int,
        rotationDegrees: Int,
        color: Int,
        argbOut: IntArray,
    ) {
        val dstX: Int
        val dstY: Int
        when (rotationDegrees) {
            90 -> {
                dstX = srcH - 1 - sy
                dstY = sx
            }
            180 -> {
                dstX = srcW - 1 - sx
                dstY = srcH - 1 - sy
            }
            270 -> {
                dstX = sy
                dstY = srcW - 1 - sx
            }
            else -> {
                dstX = sx
                dstY = sy
            }
        }
        argbOut[dstY * outW + dstX] = color
    }

    private fun yuvToArgb(y: Int, u: Int, v: Int): Int {
        val r = (y + ((1436 * v) shr 10)).coerceIn(0, 255)
        val g = (y - ((352 * u + 731 * v) shr 10)).coerceIn(0, 255)
        val b = (y + ((1814 * u) shr 10)).coerceIn(0, 255)
        return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
    }
}
