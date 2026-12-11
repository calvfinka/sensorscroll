package com.sensorscroll.app.camera

import android.content.Context
import android.hardware.camera2.CaptureRequest
import android.util.Range
import androidx.camera.camera2.interop.Camera2Interop
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import android.os.SystemClock
import android.util.Size
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * Mengelola kamera depan (CameraX): aliran frame untuk analisis (tanpa pratinjau).
 * Frame dibatasi sesuai [targetFps] dengan membuang frame yang datang terlalu cepat.
 * Penerima frame ([onFrame]) bertanggung jawab menutup ImageProxy.
 */
@androidx.annotation.OptIn(markerClass = [ExperimentalCamera2Interop::class])
class CameraRunner(
    private val context: Context,
    private val owner: LifecycleOwner,
    targetFps: Int,
    private val onFrame: (ImageProxy) -> Unit,
    private val onError: (String) -> Unit
) {

    private val executor: ExecutorService = Executors.newSingleThreadExecutor()
    private val minIntervalMs: Long = 1000L / targetFps.coerceIn(1, 60)
    private var provider: ProcessCameraProvider? = null
    private var lastFrameMs = 0L
    private var active = false

    fun start() {
        active = true
        val future = ProcessCameraProvider.getInstance(context)
        future.addListener({
            if (!active) return@addListener
            try {
                val cameraProvider = future.get()
                provider = cameraProvider

                val resolutionSelector = ResolutionSelector.Builder()
                    .setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
                    .setResolutionStrategy(
                        ResolutionStrategy(
                            Size(320, 240),
                            ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER
                        )
                    )
                    .build()

                val analysisBuilder = ImageAnalysis.Builder()
                    .setResolutionSelector(resolutionSelector)
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
                // Minta 30 fps tetap: kamera depan sering turun ke 15 fps saat cahaya redup
                Camera2Interop.Extender(analysisBuilder)
                    .setCaptureRequestOption(CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE, Range(30, 30))
                val analysis = analysisBuilder.build()

                analysis.setAnalyzer(executor) { proxy ->
                    val now = SystemClock.uptimeMillis()
                    if (now - lastFrameMs < minIntervalMs) {
                        proxy.close()
                    } else {
                        lastFrameMs = now
                        onFrame(proxy)
                    }
                }

                cameraProvider.unbindAll()
                cameraProvider.bindToLifecycle(
                    owner,
                    CameraSelector.DEFAULT_FRONT_CAMERA,
                    analysis
                )
            } catch (e: Exception) {
                onError(e.message ?: "gagal membuka kamera")
            }
        }, ContextCompat.getMainExecutor(context))
    }

    fun stop() {
        active = false
        provider?.unbindAll()
    }

    fun shutdown() {
        executor.shutdown()
    }
}
