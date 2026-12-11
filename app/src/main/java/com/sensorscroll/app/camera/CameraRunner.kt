package com.sensorscroll.app.camera

import android.os.SystemClock
import android.util.Size
import androidx.appcompat.app.AppCompatActivity
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * Mengelola kamera depan (CameraX): pratinjau di layar + aliran frame untuk analisis.
 * Frame dibatasi sesuai [targetFps] dengan membuang frame yang datang terlalu cepat.
 * Penerima frame ([onFrame]) bertanggung jawab menutup ImageProxy.
 */
class CameraRunner(
    private val activity: AppCompatActivity,
    private val previewView: PreviewView,
    targetFps: Int,
    private val onFrame: (ImageProxy) -> Unit,
    private val onError: (String) -> Unit
) {

    private val executor: ExecutorService = Executors.newSingleThreadExecutor()
    private val minIntervalMs: Long = 1000L / targetFps.coerceIn(1, 30)
    private var provider: ProcessCameraProvider? = null
    private var lastFrameMs = 0L

    fun start() {
        val future = ProcessCameraProvider.getInstance(activity)
        future.addListener({
            try {
                val cameraProvider = future.get()
                provider = cameraProvider

                val preview = Preview.Builder().build()
                preview.setSurfaceProvider(previewView.surfaceProvider)

                val resolutionSelector = ResolutionSelector.Builder()
                    .setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
                    .setResolutionStrategy(
                        ResolutionStrategy(
                            Size(640, 480),
                            ResolutionStrategy.FALLBACK_RULE_CLOSEST_LOWER_THEN_HIGHER
                        )
                    )
                    .build()

                val analysis = ImageAnalysis.Builder()
                    .setResolutionSelector(resolutionSelector)
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
                    .build()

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
                    activity,
                    CameraSelector.DEFAULT_FRONT_CAMERA,
                    preview,
                    analysis
                )
            } catch (e: Exception) {
                onError(e.message ?: "gagal membuka kamera")
            }
        }, ContextCompat.getMainExecutor(activity))
    }

    fun stop() {
        provider?.unbindAll()
    }

    fun shutdown() {
        executor.shutdown()
    }
}
