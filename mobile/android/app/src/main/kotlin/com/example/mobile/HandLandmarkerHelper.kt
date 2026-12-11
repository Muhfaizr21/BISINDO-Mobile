package com.example.mobile

import android.content.Context
import android.graphics.Bitmap
import android.os.SystemClock
import android.util.Log
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.core.Delegate
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.handlandmarker.HandLandmarker
import com.google.mediapipe.tasks.vision.handlandmarker.HandLandmarkerResult

/**
 * Wraps MediaPipe HandLandmarker in VIDEO mode for low-latency on-device
 * 21-point hand skeleton detection from CameraX NV21 / YUV420 frames.
 */
class HandLandmarkerHelper(private val context: Context) {

    companion object {
        private const val TAG = "BisindoHandLandmarker"
        private const val MODEL_ASSET_PATH = "hand_landmarker.task"
    }

    private var handLandmarker: HandLandmarker? = null
    private var argbBuffer: IntArray = IntArray(0)
    private var reusableBitmap: Bitmap? = null
    private var lastTimestampMs: Long = 0L

    fun initializeBlocking(): Boolean {
        if (handLandmarker != null) return true

        handLandmarker = createLandmarker(Delegate.GPU) ?: createLandmarker(Delegate.CPU)
        return handLandmarker != null
    }

    private fun createLandmarker(delegate: Delegate): HandLandmarker? {
        return try {
            val baseOptions = BaseOptions.builder()
                .setModelAssetPath(MODEL_ASSET_PATH)
                .setDelegate(delegate)
                .build()

            val options = HandLandmarker.HandLandmarkerOptions.builder()
                .setBaseOptions(baseOptions)
                .setRunningMode(RunningMode.VIDEO)
                .setNumHands(2)
                .setMinHandDetectionConfidence(0.45f)
                .setMinHandPresenceConfidence(0.45f)
                .setMinTrackingConfidence(0.45f)
                .build()

            HandLandmarker.createFromOptions(context, options)
        } catch (t: Throwable) {
            Log.w(TAG, "Failed to init HandLandmarker with delegate=$delegate: ${t.message}")
            null
        }
    }

    @Suppress("UNCHECKED_CAST")
    fun detectFrame(args: Map<*, *>): List<Map<String, Any>> {
        val landmarker = handLandmarker ?: run {
            if (!initializeBlocking()) return emptyList()
            handLandmarker ?: return emptyList()
        }

        val width = (args["width"] as? Number)?.toInt() ?: 0
        val height = (args["height"] as? Number)?.toInt() ?: 0
        if (width <= 0 || height <= 0) return emptyList()

        val rawRotation = (args["rotationDegrees"] as? Number)?.toInt() ?: 0
        val rotationDegrees = ((rawRotation % 360) + 360) % 360
        val format = args["format"] as? String ?: "nv21"
        val planes = args["planes"] as? List<*> ?: return emptyList()
        val bytesPerRow = args["bytesPerRow"] as? List<*>
        val bytesPerPixel = args["bytesPerPixel"] as? List<*>

        val bitmap = decodeAndRotateToBitmap(
            format = format,
            planes = planes,
            bytesPerRow = bytesPerRow,
            bytesPerPixel = bytesPerPixel,
            width = width,
            height = height,
            rotationDegrees = rotationDegrees,
        ) ?: return emptyList()

        val mpImage = BitmapImageBuilder(bitmap).build()
        return try {
            val nowMs = SystemClock.uptimeMillis()
            val timestampMs = if (nowMs > lastTimestampMs) nowMs else lastTimestampMs + 1L
            lastTimestampMs = timestampMs

            val result = landmarker.detectForVideo(mpImage, timestampMs)
            serializeResult(result)
        } catch (t: Throwable) {
            Log.w(TAG, "detectForVideo error: ${t.message}")
            emptyList()
        } finally {
            mpImage.close()
        }
    }

    private fun decodeAndRotateToBitmap(
        format: String,
        planes: List<*>,
        bytesPerRow: List<*>?,
        bytesPerPixel: List<*>?,
        width: Int,
        height: Int,
        rotationDegrees: Int,
    ): Bitmap? {
        val step = if (maxOf(width, height) > 720) 2 else 1
        val srcW = width / step
        val srcH = height / step
        if (srcW <= 0 || srcH <= 0) return null

        val outW = if (rotationDegrees == 90 || rotationDegrees == 270) srcH else srcW
        val outH = if (rotationDegrees == 90 || rotationDegrees == 270) srcW else srcH
        val totalPixels = outW * outH

        if (argbBuffer.size != totalPixels) {
            argbBuffer = IntArray(totalPixels)
        }

        if (format == "nv21" || planes.size == 1) {
            val nv21 = planes.getOrNull(0) as? ByteArray ?: return null
            val ySize = width * height
            if (nv21.size < ySize + (width * height) / 2) return null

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
                    )
                }
            }
        } else if (planes.size >= 3) {
            val yPlane = planes.getOrNull(0) as? ByteArray ?: return null
            val uPlane = planes.getOrNull(1) as? ByteArray ?: return null
            val vPlane = planes.getOrNull(2) as? ByteArray ?: return null
            val yStride = (bytesPerRow?.getOrNull(0) as? Number)?.toInt() ?: width
            val uvStride = (bytesPerRow?.getOrNull(1) as? Number)?.toInt() ?: width
            val uvPixelStride = (bytesPerPixel?.getOrNull(1) as? Number)?.toInt() ?: 1

            for (sy in 0 until srcH) {
                val origY = sy * step
                val yRowOffset = origY * yStride
                val uvRowOffset = (origY shr 1) * uvStride
                for (sx in 0 until srcW) {
                    val origX = sx * step
                    val yIdx = yRowOffset + origX
                    val uvIdx = uvRowOffset + (origX shr 1) * uvPixelStride
                    if (yIdx >= yPlane.size || uvIdx >= uPlane.size || uvIdx >= vPlane.size) continue

                    val yVal = yPlane[yIdx].toInt() and 0xFF
                    val uVal = (uPlane[uvIdx].toInt() and 0xFF) - 128
                    val vVal = (vPlane[uvIdx].toInt() and 0xFF) - 128
                    writeRotatedPixel(
                        sx = sx,
                        sy = sy,
                        srcW = srcW,
                        srcH = srcH,
                        outW = outW,
                        rotationDegrees = rotationDegrees,
                        color = yuvToArgb(yVal, uVal, vVal),
                    )
                }
            }
        } else {
            return null
        }

        val currentBitmap = reusableBitmap
        val bitmap = if (currentBitmap != null &&
            !currentBitmap.isRecycled &&
            currentBitmap.width == outW &&
            currentBitmap.height == outH
        ) {
            currentBitmap
        } else {
            currentBitmap?.recycle()
            Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888).also {
                reusableBitmap = it
            }
        }

        bitmap.setPixels(argbBuffer, 0, outW, 0, 0, outW, outH)
        return bitmap
    }

    private fun writeRotatedPixel(
        sx: Int,
        sy: Int,
        srcW: Int,
        srcH: Int,
        outW: Int,
        rotationDegrees: Int,
        color: Int,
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
        argbBuffer[dstY * outW + dstX] = color
    }

    private fun yuvToArgb(y: Int, u: Int, v: Int): Int {
        val r = (y + ((1436 * v) shr 10)).coerceIn(0, 255)
        val g = (y - ((352 * u + 731 * v) shr 10)).coerceIn(0, 255)
        val b = (y + ((1814 * u) shr 10)).coerceIn(0, 255)
        return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
    }

    private fun serializeResult(result: HandLandmarkerResult): List<Map<String, Any>> {
        val landmarksPerHand = result.landmarks()
        if (landmarksPerHand.isEmpty()) return emptyList()

        val handednessPerHand = result.handedness()
        val output = ArrayList<Map<String, Any>>(landmarksPerHand.size)

        for (i in landmarksPerHand.indices) {
            val rawPoints = landmarksPerHand[i]
            if (rawPoints.size < 21) continue

            val category = handednessPerHand.getOrNull(i)?.firstOrNull()
            val handedness = category?.categoryName() ?: "Right"
            val confidence = (category?.score() ?: 0.95f).toDouble()

            val pointsList = ArrayList<Map<String, Double>>(rawPoints.size)
            for (lm in rawPoints) {
                pointsList.add(
                    mapOf(
                        "x" to lm.x().toDouble().coerceIn(0.0, 1.0),
                        "y" to lm.y().toDouble().coerceIn(0.0, 1.0),
                        "z" to lm.z().toDouble(),
                    ),
                )
            }

            output.add(
                mapOf(
                    "handedness" to handedness,
                    "confidence" to confidence,
                    "landmarks" to pointsList,
                ),
            )
        }

        return output
    }

    fun close() {
        try {
            handLandmarker?.close()
        } catch (_: Throwable) {
        }
        handLandmarker = null
        reusableBitmap?.recycle()
        reusableBitmap = null
        argbBuffer = IntArray(0)
    }
}
