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
 * Dari event aksesibilitas hanya NAMA PAKET aplikasi yang sedang terbuka yang dicatat
 * (di memori, tidak disimpan) supaya Like tahu harus double tap atau tap tombol.
 * Selain itu yang dipakai hanya kemampuan dispatchGesture().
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
        // Hanya nama paket jendela yang berganti. Isi layar tidak dibaca (canRetrieveWindowContent=false).
        if (event?.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkg = event.packageName?.toString() ?: return
        if (isOverlayPackage(pkg)) return
        foregroundPackage = pkg
    }

    override fun onInterrupt() {
        // Tidak ada umpan balik yang perlu dihentikan.
    }

    override fun onUnbind(intent: android.content.Intent?): Boolean {
        instance = null
        foregroundPackage = null
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        instance = null
        foregroundPackage = null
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


    /**
     * Kembali ke layar Home (aplikasi yang terbuka hanya dikecilkan, tidak dimatikan).
     * Mengembalikan true bila sistem menerima perintahnya.
     */
    fun goHome(): Boolean = try {
        performGlobalAction(GLOBAL_ACTION_HOME)
    } catch (e: Exception) {
        false
    }

    /** Aplikasi terakhir yang membuka jendela (bukan keyboard/status bar). Thread utama saja. */
    @Volatile
    var foregroundPackage: String? = null
        private set

    /**
     * Memberi Like sesuai aplikasi yang sedang terbuka:
     * TikTok / Reels → double tap tengah layar; YouTube Shorts → tap tombol Like di kanan layar.
     * [onDone] dipanggil di thread utama: true = tap selesai dijalankan sistem.
     * Tidak membaca layar, jadi tidak tahu apakah video SUDAH di-Like (lihat D-021).
     */
    fun like(onDone: (Boolean) -> Unit): LikeStart {
        val metrics = resources.displayMetrics
        val w = metrics.widthPixels.toFloat()
        val h = metrics.heightPixels.toFloat()
        if (w <= 0f || h <= 0f) return LikeStart.REJECTED

        val builder = GestureDescription.Builder()
        try {
            when (likeMethodFor(foregroundPackage)) {
                LikeMethod.DOUBLE_TAP_CENTER -> {
                    builder.addStroke(tapStroke(w / 2f, h / 2f, 0L))
                    builder.addStroke(tapStroke(w / 2f, h / 2f, DOUBLE_TAP_GAP_MS))
                }
                LikeMethod.TAP_LIKE_BUTTON -> {
                    builder.addStroke(tapStroke(w * LIKE_BUTTON_X_PCT / 100f, h * LIKE_BUTTON_Y_PCT / 100f, 0L))
                }
                null -> return LikeStart.UNSUPPORTED_APP
            }
        } catch (e: Exception) {
            return LikeStart.REJECTED
        }

        val callback = object : GestureResultCallback() {
            override fun onCompleted(gestureDescription: GestureDescription?) {
                onDone(true)
            }

            override fun onCancelled(gestureDescription: GestureDescription?) {
                onDone(false)
            }
        }
        val accepted = try {
            dispatchGesture(builder.build(), callback, null)
        } catch (e: Exception) {
            false
        }
        return if (accepted) LikeStart.STARTED else LikeStart.REJECTED
    }

    /** Satu ketukan singkat di titik ([x], [y]) yang mulai pada [startMs]. */
    private fun tapStroke(x: Float, y: Float, startMs: Long): GestureDescription.StrokeDescription {
        val path = Path().apply { moveTo(x, y) }
        return GestureDescription.StrokeDescription(path, startMs, TAP_DURATION_MS)
    }

    enum class LikeMethod { DOUBLE_TAP_CENTER, TAP_LIKE_BUTTON }

    enum class LikeStart {
        /** Tap sudah dikirim ke sistem; hasil akhirnya lewat callback. */
        STARTED,
        /** Aplikasi yang terbuka bukan TikTok/Reels/Shorts. Tidak ada yang diketuk. */
        UNSUPPORTED_APP,
        /** Sistem menolak gestur. */
        REJECTED
    }

    companion object {
        /** Sama dengan nilai seed target_apps (swipe_distance_pct, swipe_duration_ms). */
        const val DEFAULT_DISTANCE_PCT = 60
        const val DEFAULT_DURATION_MS = 220L

        // ---- Like ----
        private const val TAP_DURATION_MS = 40L
        /** Jarak antar awal dua ketukan pada double tap (ms), di bawah batas double tap TikTok/IG. */
        private const val DOUBLE_TAP_GAP_MS = 130L

        /**
         * Posisi tombol Like YouTube Shorts (persen lebar/tinggi layar). PERKIRAAN: tata letak
         * Shorts bisa berbeda per HP dan versi aplikasi. Jika Like meleset, setel dua angka ini
         * (lihat TESTING bagian M).
         */
        private const val LIKE_BUTTON_X_PCT = 93
        private const val LIKE_BUTTON_Y_PCT = 48

        /** Paket aplikasi yang Like-nya double tap di tengah layar (TikTok, Instagram Reels). */
        private val DOUBLE_TAP_APPS = setOf(
            "com.zhiliaoapp.musically",     // TikTok (global)
            "com.ss.android.ugc.trill",     // TikTok (Asia, termasuk Indonesia)
            "com.zhiliaoapp.musically.go",  // TikTok Lite
            "com.instagram.android",        // Instagram (Reels)
            "com.instagram.lite"            // Instagram Lite
        )

        /** Paket aplikasi yang Like-nya tap tombol di kanan layar (YouTube Shorts). */
        private val TAP_BUTTON_APPS = setOf(
            "com.google.android.youtube"
        )

        fun likeMethodFor(pkg: String?): LikeMethod? {
            if (pkg == null) return null
            return when {
                pkg in DOUBLE_TAP_APPS -> LikeMethod.DOUBLE_TAP_CENTER
                pkg in TAP_BUTTON_APPS -> LikeMethod.TAP_LIKE_BUTTON
                else -> null
            }
        }

        /** Jendela keyboard / status bar tidak dianggap "aplikasi yang sedang dibuka". */
        private fun isOverlayPackage(pkg: String): Boolean =
            pkg == "com.android.systemui" ||
                pkg.contains("inputmethod") ||
                pkg.contains("honeyboard") ||
                pkg.contains("keyboard")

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
