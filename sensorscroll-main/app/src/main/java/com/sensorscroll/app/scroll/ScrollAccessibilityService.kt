package com.sensorscroll.app.scroll

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Context
import android.content.Intent
import com.sensorscroll.app.MainActivity
import com.sensorscroll.app.prefs.AppPrefs
import android.graphics.Path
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

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        bringAppToFrontIfWaiting()
    }

    /**
     * Pengguna baru saja menyalakan layanan dari setelan sistem: bawa SensorScroll
     * kembali ke depan otomatis supaya tidak perlu mencari aplikasinya lagi.
     */
    private fun bringAppToFrontIfWaiting() {
        val prefs = AppPrefs(this)
        if (!prefs.awaitingAccessibility) return
        prefs.awaitingAccessibility = false
        try {
            startActivity(
                Intent(this, MainActivity::class.java).addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT
                )
            )
        } catch (e: Exception) {
            // Boleh gagal; pengguna tetap bisa membuka aplikasi manual.
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Sengaja kosong: SensorScroll tidak membaca isi aplikasi lain.
    }

    override fun onInterrupt() {
        // Tidak ada umpan balik yang perlu dihentikan.
    }

    override fun onUnbind(intent: android.content.Intent?): Boolean {
        instance = null
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        instance = null
        super.onDestroy()
    }

    /**
     * Melakukan swipe vertikal di tengah layar.
     * [next] = true → jari bergerak ke atas (video berikutnya).
     * [next] = false → jari bergerak ke bawah (video sebelumnya).
     * [onDone] dipanggil di thread utama: true = swipe selesai dijalankan sistem,
     * false = dibatalkan/ditolak. Mengembalikan false jika langsung ditolak.
     */
    fun swipe(
        next: Boolean,
        distancePct: Int = DEFAULT_DISTANCE_PCT,
        durationMs: Long = DEFAULT_DURATION_MS,
        onDone: ((Boolean) -> Unit)? = null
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

        // Sedikit melengkung (seperti jempol sungguhan), bukan garis lurus sempurna
        val path = Path().apply {
            moveTo(x, fromY)
            quadTo(x + w * 0.04f, (fromY + toY) / 2f, x + w * 0.02f, toY)
        }
        val stroke = GestureDescription.StrokeDescription(path, 0L, durationMs.coerceIn(50L, 1000L))
        val gesture = GestureDescription.Builder().addStroke(stroke).build()

        val callback = object : GestureResultCallback() {
            override fun onCompleted(gestureDescription: GestureDescription?) {
                onDone?.invoke(true)
            }

            override fun onCancelled(gestureDescription: GestureDescription?) {
                onDone?.invoke(false)
            }
        }
        return try {
            dispatchGesture(gesture, callback, null)
        } catch (e: Exception) {
            false
        }
    }

    companion object {
        /** Sama dengan nilai seed target_apps (swipe_distance_pct, swipe_duration_ms). */
        const val DEFAULT_DISTANCE_PCT = 60
        const val DEFAULT_DURATION_MS = 220L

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
