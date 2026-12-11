package com.example.mobile

import android.os.Handler
import android.os.Looper
import io.flutter.embedding.android.FlutterActivity
import io.flutter.embedding.engine.FlutterEngine
import io.flutter.plugin.common.MethodChannel
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

class MainActivity : FlutterActivity() {

    companion object {
        private const val HAND_LANDMARKER_CHANNEL = "com.example.mobile/hand_landmarker"
    }

    private val mainHandler = Handler(Looper.getMainLooper())
    private val mlExecutor: ExecutorService = Executors.newSingleThreadExecutor()
    private var handLandmarkerHelper: HandLandmarkerHelper? = null

    @Volatile
    private var isDisposed = false

    @Volatile
    private var isDetectingFrame = false

    override fun configureFlutterEngine(flutterEngine: FlutterEngine) {
        super.configureFlutterEngine(flutterEngine)

        handLandmarkerHelper = HandLandmarkerHelper(applicationContext)

        MethodChannel(
            flutterEngine.dartExecutor.binaryMessenger,
            HAND_LANDMARKER_CHANNEL,
        ).setMethodCallHandler { call, result ->
            when (call.method) {
                "initialize" -> {
                    mlExecutor.execute {
                        if (isDisposed) {
                            mainHandler.post {
                                result.success(
                                    mapOf(
                                        "initialized" to false,
                                        "delegate" to null,
                                        "error" to "Activity disposed",
                                    ),
                                )
                            }
                            return@execute
                        }
                        val status = handLandmarkerHelper?.initializeBlocking()
                        mainHandler.post {
                            result.success(
                                mapOf(
                                    "initialized" to (status?.initialized ?: false),
                                    "delegate" to status?.delegate,
                                    "error" to status?.error,
                                ),
                            )
                        }
                    }
                }
                "detectFrame" -> {
                    val args = call.arguments as? Map<*, *>
                    if (args == null || isDisposed || isDetectingFrame) {
                        result.success(
                            mapOf(
                                "hands" to emptyList<Map<String, Any>>(),
                                "initialized" to true,
                                "error" to null,
                            ),
                        )
                        return@setMethodCallHandler
                    }
                    isDetectingFrame = true
                    mlExecutor.execute {
                        val response = try {
                            if (isDisposed) {
                                HandLandmarkerHelper.DetectionResponse(
                                    hands = emptyList(),
                                    initialized = false,
                                    error = "Activity disposed",
                                )
                            } else {
                                handLandmarkerHelper?.detectFrame(args)
                                    ?: HandLandmarkerHelper.DetectionResponse(
                                        hands = emptyList(),
                                        initialized = false,
                                        error = "Helper unavailable",
                                    )
                            }
                        } catch (t: Throwable) {
                            HandLandmarkerHelper.DetectionResponse(
                                hands = emptyList(),
                                initialized = false,
                                error = "${t.javaClass.simpleName}: ${t.message}",
                            )
                        } finally {
                            isDetectingFrame = false
                        }
                        mainHandler.post {
                            result.success(
                                mapOf(
                                    "hands" to response.hands,
                                    "initialized" to response.initialized,
                                    "error" to response.error,
                                ),
                            )
                        }
                    }
                }
                "dispose" -> {
                    mlExecutor.execute {
                        handLandmarkerHelper?.close()
                        mainHandler.post { result.success(null) }
                    }
                }
                else -> result.notImplemented()
            }
        }
    }

    override fun onDestroy() {
        isDisposed = true
        mlExecutor.execute {
            handLandmarkerHelper?.close()
            handLandmarkerHelper = null
        }
        mlExecutor.shutdown()
        super.onDestroy()
    }
}
