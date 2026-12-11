package com.sensorscroll.app.detection

import android.content.Context
import android.graphics.Bitmap
import android.os.SystemClock
import androidx.camera.core.ImageProxy
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.vision.core.ImageProcessingOptions
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.handlandmarker.HandLandmarker
import com.google.mediapipe.tasks.vision.handlandmarker.HandLandmarkerResult

/**
 * Pembungkus MediaPipe Hand Landmarker (mode LIVE_STREAM).
 * Semua pemrosesan terjadi di perangkat; frame tidak disimpan.
 *
 * Model "hand_landmarker.task" harus ada di folder assets
 * (diunduh otomatis oleh workflow GitHub Actions saat build).
 */
class HandDetector(
    private val context: Context,
    private val minConfidence: Float,
    private val onResult: (HandLandmarkerResult) -> Unit,
    private val onError: (String) -> Unit
) {

    @Volatile
    private var landmarker: HandLandmarker? = null

    private val light = LightNormalizer()

    /** Kecerahan rata-rata gambar kamera, 0..255 (untuk menyesuaikan ambang gestur). */
    val lightLevel: Float get() = light.meanLuma

    /** Memuat model. Melempar exception jika model tidak ditemukan atau gagal dimuat. */
    fun start() {
        val baseOptions = BaseOptions.builder()
            .setModelAssetPath(MODEL_FILE)
            .build()

        val options = HandLandmarker.HandLandmarkerOptions.builder()
            .setBaseOptions(baseOptions)
            .setNumHands(1)
            .setMinHandDetectionConfidence(minConfidence)
            .setMinHandPresenceConfidence(minConfidence)
            .setMinTrackingConfidence((minConfidence - 0.1f).coerceAtLeast(0.3f))
            .setRunningMode(RunningMode.LIVE_STREAM)
            .setResultListener { result, _ -> onResult(result) }
            .setErrorListener { error -> onError(error.message ?: "kesalahan tidak dikenal") }
            .build()

        landmarker = HandLandmarker.createFromOptions(context, options)
    }

    /** Mengirim satu frame kamera ke detektor. [imageProxy] selalu ditutup di sini. */
    fun detect(imageProxy: ImageProxy) {
        val current = landmarker
        if (current == null) {
            imageProxy.close()
            return
        }

        val frameTimeMs = SystemClock.uptimeMillis()
        val rotationDegrees = imageProxy.imageInfo.rotationDegrees.toFloat()

        val raw: Bitmap = try {
            imageProxy.toBitmap()
        } finally {
            imageProxy.close()
        }
        // Samakan kecerahan (gelap/silau) sebelum deteksi; bila gagal pakai gambar asli
        val bitmap: Bitmap = try {
            light.process(raw)
        } catch (e: RuntimeException) {
            raw
        }

        // Rotasi diserahkan ke MediaPipe (tanpa menyalin bitmap kedua kali)
        val options = ImageProcessingOptions.builder()
            .setRotationDegrees(rotationDegrees.toInt())
            .build()

        try {
            current.detectAsync(BitmapImageBuilder(bitmap).build(), options, frameTimeMs)
        } catch (e: RuntimeException) {
            // Terjadi jika detektor ditutup saat frame masih diproses; aman diabaikan.
        }
    }

    fun close() {
        val current = landmarker
        landmarker = null
        try {
            current?.close()
        } catch (e: RuntimeException) {
            // diabaikan
        }
    }

    companion object {
        const val MODEL_FILE = "hand_landmarker.task"
    }
}
