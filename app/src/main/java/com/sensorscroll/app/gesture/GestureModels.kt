package com.sensorscroll.app.gesture

/** Jenis gestur yang dikenali. Nama enum sama dengan kolom gesture_type di database. */
enum class GestureType {
    PALM_MOVE_UP,
    PALM_MOVE_DOWN,

    /** Jempol ke atas ditahan [GestureConfig.likeHoldMs] → Like. */
    THUMBS_UP,

    /** Telapak terbuka ditahan [GestureConfig.homeHoldMs] → kembali ke Home. */
    PALM_HOLD
}

/**
 * Ambang pengenalan gestur. Nilai default dipakai jika database belum terisi;
 * nilai sebenarnya dibaca dari tabel gesture_mappings dan calibration_profiles.
 */
data class GestureConfig(
    /** Jarak gerak telapak minimum ke BAWAH (video sebelumnya), relatif terhadap tinggi gambar (0..1). */
    val moveThreshold: Float = 0.07f,
    /** Jarak gerak telapak minimum ke ATAS (video berikutnya). Sengaja lebih kecil agar lebih sensitif. */
    val moveThresholdUp: Float = 0.035f,
    /** Gerakan harus berlangsung minimal selama ini (ms). */
    val holdMs: Long = 40L,
    /** Jendela waktu untuk membandingkan posisi awal dan sekarang (ms). */
    val windowMs: Long = 500L,
    /** Ambang keyakinan deteksi tangan (0..1), diteruskan ke MediaPipe. */
    val minConfidence: Float = 0.5f,
    /** Jumlah frame berturut-turut agar gestur dianggap sah. */
    val minStableFrames: Int = 2,
    /** Jeda setelah gestur sah, supaya gerakan kembali tidak terhitung (ms). */
    val cooldownMs: Long = 700L,
    /** Target frame per detik untuk analisis kamera. */
    val targetFps: Int = 40,
    /** Frame stabil agar pose satu jari sah. */
    val poseFrames: Int = 3,
    /** Jeda setelah pose satu jari memicu (ms). */
    val poseCooldownMs: Long = 600L,
    /** Gestur ayun telapak aktif. */
    val enablePalm: Boolean = true,
    /** Gestur telunjuk ke atas/bawah aktif. */
    val enableFinger: Boolean = true,
    /** Jempol harus ditahan selama ini sebelum Like terkirim (ms). */
    val likeHoldMs: Long = 1000L,
    /** Telapak terbuka harus ditahan diam selama ini sebelum Home (ms). */
    val homeHoldMs: Long = 1500L,
    /** Jeda setelah Home terpicu, sebelum tahanan berikutnya dihitung (ms). */
    val homeCooldownMs: Long = 2000L
) {
    /**
     * Ambang gerak dikalikan [factor] hasil kalibrasi ukuran tangan (HandSize.factorFor).
     * Selalu dipanggil dari konfigurasi dasar, jangan dari hasil [scaled] sebelumnya.
     */
    fun scaled(factor: Float): GestureConfig = copy(
        moveThreshold = moveThreshold * factor,
        moveThresholdUp = moveThresholdUp * factor
    )
}

/** Hasil pemrosesan satu frame oleh pengenal gestur. */
data class RecognizerOutput(
    val handVisible: Boolean,
    /** Selisih posisi vertikal telapak dalam jendela waktu. Negatif = bergerak ke atas. */
    val dy: Float,
    val streak: Int,
    val gesture: GestureType?,
    /** Catatan singkat untuk debugging, misalnya COOLDOWN atau NOT_STABLE. */
    val note: String?
)
