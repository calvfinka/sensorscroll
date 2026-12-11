package com.sensorscroll.app.scroll

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Context
import android.graphics.Path
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent

/**
 * Layanan aksesibilitas yang melakukan swipe di layar seperti jari virtual.
 * Dipakai untuk pindah video di TikTok, Reels, Shorts, X, dll.
 *
 * Layanan ini TIDAK membaca isi layar dan tidak menyimpan apa pun.
 * Event aksesibilitas diabaikan; yang dipakai hanya kemampuan dispatchGesture().
 */
class ScrollAccessibilityService : AccessibilityService() {

    private val handler = Handler(Looper.getMainLooper())

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Sengaja kosong: SensorScroll tidak membaca isi aplikasi lain.
    }

    override fun onInterrupt() {
        // Tidak ada umpan balik yang perlu dihentikan.
    }

    override fun onUnbind(intent: android.content.Intent?): Boolean {
        cancelTest()
        instance = null
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        cancelTest()
        instance = null
        super.onDestroy()
    }

    /**
     * Melakukan swipe vertikal di tengah layar.
     * [next] = true → jari bergerak ke atas (video berikutnya).
     * [next] = false → jari bergerak ke bawah (video sebelumnya).
     * Mengembalikan false jika gestur ditolak sistem.
     */
    fun swipe(
        next: Boolean,
        distancePct: Int = DEFAULT_DISTANCE_PCT,
        durationMs: Long = DEFAULT_DURATION_MS
    ): Boolean {
        val metrics = resources.displayMetrics
        val w = metrics.widthPixels.toFloat()
        val h = metrics.heightPixels.toFloat()
        if (w <= 0f || h <= 0f) return false

        val half = h * distancePct.coerceIn(20, 90) / 200f
        val x = w / 2f
        val midY = h / 2f
        val fromY = if (next) midY + half else midY - half
        val toY = if (next) midY - half else midY + half

        val path = Path().apply {
            moveTo(x, fromY)
            lineTo(x, toY)
        }
        val stroke = GestureDescription.StrokeDescription(path, 0L, durationMs.coerceIn(50L, 1000L))
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        return dispatchGesture(gesture, null, null)
    }

    /**
     * Uji tanpa kamera: setelah jeda, swipe "berikutnya" dua kali lalu "sebelumnya" sekali.
     * Memberi waktu pengguna membuka TikTok/Reels terlebih dahulu.
     */
    fun runSwipeTest() {
        cancelTest()
        handler.postDelayed({ swipe(next = true) }, TEST_FIRST_DELAY_MS)
        handler.postDelayed({ swipe(next = true) }, TEST_FIRST_DELAY_MS + TEST_GAP_MS)
        handler.postDelayed({ swipe(next = false) }, TEST_FIRST_DELAY_MS + TEST_GAP_MS * 2)
    }

    fun cancelTest() {
        handler.removeCallbacksAndMessages(null)
    }

    companion object {
        /** Sama dengan nilai seed target_apps (swipe_distance_pct, swipe_duration_ms). */
        const val DEFAULT_DISTANCE_PCT = 60
        const val DEFAULT_DURATION_MS = 250L

        const val TEST_FIRST_DELAY_MS = 5000L
        const val TEST_GAP_MS = 3000L

        /** Terisi selama layanan aktif dan tersambung. Hanya diakses dari thread utama. */
        @Volatile
        var instance: ScrollAccessibilityService? = null
            private set

        /** Cek dari pengaturan sistem apakah layanan ini sudah diaktifkan pengguna. */
        fun isEnabledInSettings(context: Context): Boolean {
            val enabled = Settings.Secure.getString(
                context.contentResolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
            ) ?: return false
            val me = "${context.packageName}/${ScrollAccessibilityService::class.java.name}"
            return enabled.split(':').any { it.equals(me, ignoreCase = true) }
        }
    }
}
