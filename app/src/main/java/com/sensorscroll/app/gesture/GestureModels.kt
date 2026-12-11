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
    /** Jarak gerak telapak minimum ke ATAS (video berikutnya). Setengah dari ambang turun. */
    val moveThresholdUp: Float = 0.035f,
    /** Gerakan harus berlangsung minimal selama ini (ms). */
    val holdMs: Long = 60L,
    /** Jendela waktu untuk membandingkan posisi awal dan sekarang (ms). */
    val windowMs: Long = 550L,
    /** Ambang keyakinan deteksi tangan (0..1), diteruskan ke MediaPipe. */
    val minConfidence: Float = 0.55f,
    /** Jumlah frame berturut-turut agar gestur dianggap sah. */
    val minStableFrames: Int = 3,
    /** Jeda setelah gestur sah, supaya gerakan kembali tidak terhitung (ms). */
    val cooldownMs: Long = 800L,
    /** Target frame per detik untuk analisis kamera. */
    val targetFps: Int = 40,
    /** Pose satu jari harus stabil selama ini agar sah (ms). Berbasis waktu, jadi sama di terang maupun redup. */
    val poseStableMs: Long = 140L,
    /** Jeda setelah pose satu jari memicu (ms). */
    val poseCooldownMs: Long = 700L,
    /** Gerakan sependek ini sejak tangan muncul diabaikan (ms): mengangkat tangan bukan swipe. */
    val entryGraceMs: Long = 250L,
    /** Gerakan/pose harus sekian kali lebih vertikal daripada horizontal. */
    val verticalDominance: Float = 1.45f,
    /**
     * Gerak telapak sah hanya jika gerakan masih berlanjut searah di ujung jendela:
     * perpindahan ~[tailMs] terakhir minimal sekian bagian dari ambang. Mencegah tangan yang
     * baru berbalik arah (gerak kembali) terbaca sebagai gestur.
     */
    val tailFraction: Float = 0.25f,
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

    companion object {
        const val SENS_LOW = 0
        const val SENS_MID = 1
        const val SENS_HIGH = 2

        /**
         * Tiga tingkat kepekaan (pilihan pengguna di layar utama, D-025). Sedang = nilai bawaan (naik 0,035 / turun 0,07, D-026).
         * Rendah = paling jarang salah trigger, Tinggi = paling cepat bereaksi.
         */
        fun forSensitivity(level: Int, enablePalm: Boolean, enableFinger: Boolean): GestureConfig {
            val base = GestureConfig(enablePalm = enablePalm, enableFinger = enableFinger)
            return when (level) {
                SENS_LOW -> base.copy(
                    moveThreshold = 0.085f, moveThresholdUp = 0.045f, holdMs = 90L,
                    minStableFrames = 3, cooldownMs = 900L, poseStableMs = 180L,
                    poseCooldownMs = 800L, minConfidence = 0.6f,
                    entryGraceMs = 400L, verticalDominance = 1.6f, tailFraction = 0.35f
                )
                SENS_HIGH -> base.copy(
                    moveThreshold = 0.055f, moveThresholdUp = 0.028f, holdMs = 50L,
                    minStableFrames = 3, cooldownMs = 700L, poseStableMs = 100L,
                    poseCooldownMs = 600L, minConfidence = 0.5f,
                    entryGraceMs = 200L, verticalDominance = 1.4f, tailFraction = 0.2f
                )
                else -> base
            }
        }
    }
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
