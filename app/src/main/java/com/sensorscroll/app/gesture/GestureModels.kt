package com.sensorscroll.app.gesture

/** Jenis gestur yang dikenali. Nama enum sama dengan kolom gesture_type di database. */
enum class GestureType {
    PALM_MOVE_UP,
    PALM_MOVE_DOWN
}

/**
 * Ambang pengenalan gestur. Nilai default dipakai jika database belum terisi;
 * nilai sebenarnya dibaca dari tabel gesture_mappings dan calibration_profiles.
 */
data class GestureConfig(
    /** Jarak gerak telapak minimum, relatif terhadap tinggi gambar (0..1). */
    val moveThreshold: Float = 0.15f,
    /** Gerakan harus berlangsung minimal selama ini (ms). */
    val holdMs: Long = 200L,
    /** Jendela waktu untuk membandingkan posisi awal dan sekarang (ms). */
    val windowMs: Long = 900L,
    /** Ambang keyakinan deteksi tangan (0..1), diteruskan ke MediaPipe. */
    val minConfidence: Float = 0.7f,
    /** Jumlah frame berturut-turut agar gestur dianggap sah. */
    val minStableFrames: Int = 5,
    /** Jeda setelah gestur sah, supaya gerakan kembali tidak terhitung (ms). */
    val cooldownMs: Long = 1200L,
    /** Target frame per detik untuk analisis kamera. */
    val targetFps: Int = 12
)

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
