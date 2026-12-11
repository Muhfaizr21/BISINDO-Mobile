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
                            mainHandler.post { result.success(false) }
                            return@execute
                        }
                        val ok = handLandmarkerHelper?.initializeBlocking() ?: false
                        mainHandler.post { result.success(ok) }
                    }
                }
                "detectFrame" -> {
                    val args = call.arguments as? Map<*, *>
                    if (args == null || isDisposed || isDetectingFrame) {
                        result.success(emptyList<Map<String, Any>>())
                        return@setMethodCallHandler
                    }
                    isDetectingFrame = true
                    mlExecutor.execute {
                        val hands = try {
                            if (isDisposed) {
                                emptyList()
                            } else {
                                handLandmarkerHelper?.detectFrame(args) ?: emptyList()
                            }
                        } catch (_: Throwable) {
                            emptyList()
                        } finally {
                            isDetectingFrame = false
                        }
                        mainHandler.post { result.success(hands) }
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
