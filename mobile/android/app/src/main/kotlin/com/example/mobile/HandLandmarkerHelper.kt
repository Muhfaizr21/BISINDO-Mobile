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
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Wraps MediaPipe HandLandmarker in VIDEO mode for on-device 21-point hand
 * skeleton detection. Uses CPU (XNNPACK) delegate by default for universal
 * compatibility across Android SoCs, and falls back to loading the model via
 * direct ByteBuffer if openFd on compressed APK assets ever fails.
 */
class HandLandmarkerHelper(private val context: Context) {

    companion object {
        private const val TAG = "BisindoHandLandmarker"
        private const val MODEL_ASSET_PATH = "hand_landmarker.task"
    }

    data class InitStatus(
        val initialized: Boolean,
        val delegate: String?,
        val error: String?,
    )

    data class DetectionResponse(
        val hands: List<Map<String, Any>>,
        val initialized: Boolean,
        val error: String?,
    )

    private var handLandmarker: HandLandmarker? = null
    private var activeDelegateName: String? = null
    private var lastInitError: String? = null
    private var argbBuffer: IntArray = IntArray(0)
    private var reusableBitmap: Bitmap? = null
    private var lastTimestampMs: Long = 0L

    fun initializeBlocking(): InitStatus {
        handLandmarker?.let {
            return InitStatus(initialized = true, delegate = activeDelegateName, error = null)
        }

        val errors = mutableListOf<String>()

        // 1. CPU (XNNPACK) via uncompressed asset path (preferred) or direct ByteBuffer
        createWithAssetPath(Delegate.CPU, errors)?.let {
            handLandmarker = it
            activeDelegateName = "CPU"
            lastInitError = null
            return InitStatus(initialized = true, delegate = "CPU", error = null)
        }
        createWithAssetBuffer(Delegate.CPU, errors)?.let {
            handLandmarker = it
            activeDelegateName = "CPU_BUFFER"
            lastInitError = null
            return InitStatus(initialized = true, delegate = "CPU_BUFFER", error = null)
        }

        // 2. Fallback to GPU delegate if CPU creation ever failed
        createWithAssetPath(Delegate.GPU, errors)?.let {
            handLandmarker = it
            activeDelegateName = "GPU"
            lastInitError = null
            return InitStatus(initialized = true, delegate = "GPU", error = null)
        }

        lastInitError = errors.joinToString(" | ").ifBlank { "HandLandmarker init failed" }
        Log.e(TAG, "Initialization failed: $lastInitError")
        return InitStatus(initialized = false, delegate = null, error = lastInitError)
    }

    private fun createWithAssetPath(delegate: Delegate, errors: MutableList<String>): HandLandmarker? {
        return try {
            val baseOptions = BaseOptions.builder()
                .setModelAssetPath(MODEL_ASSET_PATH)
                .setDelegate(delegate)
                .build()
            buildLandmarker(baseOptions)
        } catch (t: Throwable) {
            val msg = "path/$delegate: ${t.javaClass.simpleName}: ${t.message}"
            Log.w(TAG, msg)
            errors.add(msg)
            null
        }
    }

    private fun createWithAssetBuffer(delegate: Delegate, errors: MutableList<String>): HandLandmarker? {
        return try {
            val bytes = context.assets.open(MODEL_ASSET_PATH).use { it.readBytes() }
            val buffer = ByteBuffer.allocateDirect(bytes.size).apply {
                order(ByteOrder.nativeOrder())
                put(bytes)
                rewind()
            }
            val baseOptions = BaseOptions.builder()
                .setModelAssetBuffer(buffer)
                .setDelegate(delegate)
                .build()
            buildLandmarker(baseOptions)
        } catch (t: Throwable) {
            val msg = "buffer/$delegate: ${t.javaClass.simpleName}: ${t.message}"
            Log.w(TAG, msg)
            errors.add(msg)
            null
        }
    }

    private fun buildLandmarker(baseOptions: BaseOptions): HandLandmarker {
        val options = HandLandmarker.HandLandmarkerOptions.builder()
            .setBaseOptions(baseOptions)
            .setRunningMode(RunningMode.VIDEO)
            .setNumHands(2)
            .setMinHandDetectionConfidence(0.45f)
            .setMinHandPresenceConfidence(0.45f)
            .setMinTrackingConfidence(0.45f)
            .build()

        return HandLandmarker.createFromOptions(context, options)
    }

    @Suppress("UNCHECKED_CAST")
    fun detectFrame(args: Map<*, *>): DetectionResponse {
        val landmarker = handLandmarker ?: run {
            val status = initializeBlocking()
            handLandmarker ?: return DetectionResponse(
                hands = emptyList(),
                initialized = false,
                error = status.error,
            )
        }

        val width = (args["width"] as? Number)?.toInt() ?: 0
        val height = (args["height"] as? Number)?.toInt() ?: 0
        val rawRotation = (args["rotationDegrees"] as? Number)?.toInt() ?: 0
        val format = args["format"] as? String ?: "yuv420"
        val planes = args["planes"] as? List<*> ?: emptyList<Any>()
        val bytesPerRow = args["bytesPerRow"] as? List<*>
        val bytesPerPixel = args["bytesPerPixel"] as? List<*>

        val decoded = YuvFrameDecoder.decodeToRotatedArgb(
            format = format,
            planes = planes,
            bytesPerRow = bytesPerRow,
            bytesPerPixel = bytesPerPixel,
            width = width,
            height = height,
            rotationDegrees = rawRotation,
            reuseBuffer = argbBuffer,
        ) ?: return DetectionResponse(
            hands = emptyList(),
            initialized = true,
            error = "Invalid camera frame ($format ${width}x$height)",
        )

        argbBuffer = decoded.argbPixels
        val bitmap = obtainBitmap(decoded.width, decoded.height)
        bitmap.setPixels(decoded.argbPixels, 0, decoded.width, 0, 0, decoded.width, decoded.height)

        val mpImage = BitmapImageBuilder(bitmap).build()
        return try {
            val nowMs = SystemClock.uptimeMillis()
            val timestampMs = if (nowMs > lastTimestampMs) nowMs else lastTimestampMs + 1L
            lastTimestampMs = timestampMs

            val result = landmarker.detectForVideo(mpImage, timestampMs)
            DetectionResponse(
                hands = serializeResult(result),
                initialized = true,
                error = null,
            )
        } catch (t: Throwable) {
            val msg = "${t.javaClass.simpleName}: ${t.message}"
            Log.w(TAG, "detectForVideo error: $msg")
            DetectionResponse(
                hands = emptyList(),
                initialized = true,
                error = msg,
            )
        } finally {
            mpImage.close()
        }
    }

    private fun obtainBitmap(outW: Int, outH: Int): Bitmap {
        val current = reusableBitmap
        if (current != null &&
            !current.isRecycled &&
            current.width == outW &&
            current.height == outH
        ) {
            return current
        }
        current?.recycle()
        return Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888).also {
            reusableBitmap = it
        }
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
        activeDelegateName = null
        lastInitError = null
        reusableBitmap?.recycle()
        reusableBitmap = null
        argbBuffer = IntArray(0)
    }
}
