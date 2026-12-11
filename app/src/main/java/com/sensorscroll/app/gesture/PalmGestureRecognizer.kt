package com.sensorscroll.app.gesture

import kotlin.math.abs

/**
 * Mengubah rangkaian posisi telapak tangan menjadi gestur "naik" atau "turun".
 *
 * Cara kerja:
 * 1. Simpan posisi vertikal telapak selama jendela waktu terakhir.
 * 2. Bandingkan posisi sekarang dengan posisi tertua di jendela.
 * 3. Jika selisihnya cukup besar dan arahnya konsisten selama beberapa frame, gestur sah.
 * 4. Setelah gestur sah, masuk masa jeda (cooldown) agar gerakan kembali tidak terhitung.
 *
 * Kelas ini dipanggil dari satu thread saja (thread hasil MediaPipe).
 */
class PalmGestureRecognizer(@Volatile var config: GestureConfig) {

    private class Sample(val tMs: Long, val x: Float, val y: Float)

    private val samples = ArrayDeque<Sample>()
    private var lastHandMs = 0L
    private var cooldownUntilMs = 0L
    private var streakDir = 0
    private var streakCount = 0
    private var smoothX = 0f
    private var smoothY = 0f
    private var hasSmooth = false
    private var handStartMs = 0L

    /**
     * Pengali ambang gerak saat bacaan lebih berisik (cahaya redup/silau). Diisi layanan
     * dari tingkat cahaya; 1.0 = normal.
     */
    @Volatile var noiseScale = 1f

    /** Dipanggil saat ada tangan. [palmY] = posisi vertikal telapak (0 = atas, 1 = bawah). */
    fun onHand(tMs: Long, palmX: Float, palmY: Float): RecognizerOutput {
        val cfg = config

        // Tangan sempat hilang cukup lama: mulai dari awal
        if (lastHandMs != 0L && tMs - lastHandMs > MAX_GAP_MS) {
            samples.clear()
            resetStreak()
            hasSmooth = false
            handStartMs = 0L
        }
        lastHandMs = tMs
        if (handStartMs == 0L) handStartMs = tMs

        // Haluskan getaran kecil (EMA ringan) tanpa menambah jeda berarti
        if (hasSmooth) {
            smoothX += SMOOTH_ALPHA * (palmX - smoothX)
            smoothY += SMOOTH_ALPHA * (palmY - smoothY)
        } else {
            smoothX = palmX
            smoothY = palmY
            hasSmooth = true
        }

        if (tMs < cooldownUntilMs) {
            samples.clear()
            resetStreak()
            return RecognizerOutput(true, 0f, 0, null, "COOLDOWN")
        }

        // Tangan baru masuk ke gambar: gerakan saat mengangkat tangan bukan gestur
        if (tMs - handStartMs < cfg.entryGraceMs) {
            samples.clear()
            resetStreak()
            return RecognizerOutput(true, 0f, 0, null, "ENTRY")
        }

        samples.addLast(Sample(tMs, smoothX, smoothY))
        while (samples.isNotEmpty() && tMs - samples.first().tMs > cfg.windowMs) {
            samples.removeFirst()
        }

        val first = samples.first()
        val dy = smoothY - first.y
        // Skala x ke satuan yang sebanding dengan y (gambar 3:4 tegak)
        val dx = (smoothX - first.x) * ASPECT
        val span = tMs - first.tMs

        // Gerakan harus dominan vertikal; ayunan menyamping/diagonal diabaikan
        val vertical = abs(dy) >= cfg.verticalDominance * abs(dx)
        // Ambang naik lebih kecil dari turun: naik sedikit sudah terhitung,
        // sementara turun tetap ketat agar tangan yang kembali tidak memicu video sebelumnya.
        val threshold = (if (dy < 0f) cfg.moveThresholdUp else cfg.moveThreshold) * noiseScale
        // Ekor gerakan: perpindahan beberapa puluh ms terakhir harus searah dengan gerakan total.
        // Tangan yang sudah berbalik arah (gerak kembali) tidak lagi lolos.
        var tailDy = dy
        for (s in samples) {
            if (tMs - s.tMs <= TAIL_MS) {
                tailDy = smoothY - s.y
                break
            }
        }
        val tailOk = if (dy < 0f) tailDy <= -cfg.tailFraction * threshold
                     else tailDy >= cfg.tailFraction * threshold
        val dir = if (span >= cfg.holdMs && abs(dy) >= threshold && vertical && tailOk) {
            if (dy < 0f) -1 else 1
        } else {
            0
        }

        if (dir == 0) {
            resetStreak()
            return RecognizerOutput(true, dy, 0, null, null)
        }

        if (dir == streakDir) {
            streakCount++
        } else {
            streakDir = dir
            streakCount = 1
        }

        if (streakCount >= cfg.minStableFrames) {
            cooldownUntilMs = tMs + cfg.cooldownMs
            samples.clear()
            resetStreak()
            val gesture = if (dir < 0) GestureType.PALM_MOVE_UP else GestureType.PALM_MOVE_DOWN
            return RecognizerOutput(true, dy, cfg.minStableFrames, gesture, null)
        }

        return RecognizerOutput(true, dy, streakCount, null, "NOT_STABLE")
    }

    /** Dipanggil saat tidak ada tangan pada frame ini. */
    fun onNoHand(tMs: Long): RecognizerOutput {
        if (lastHandMs != 0L && tMs - lastHandMs > MAX_GAP_MS) {
            samples.clear()
            resetStreak()
            hasSmooth = false
            handStartMs = 0L
        }
        return RecognizerOutput(false, 0f, 0, null, null)
    }

    private fun resetStreak() {
        streakDir = 0
        streakCount = 0
    }

    private companion object {
        /** Jika tangan hilang lebih lama dari ini, riwayat gerakan dibuang (ms). */
        const val MAX_GAP_MS = 500L
        const val SMOOTH_ALPHA = 0.6f
        /** Lebar jendela "ekor" untuk memeriksa gerakan masih searah (ms). */
        const val TAIL_MS = 120L
        const val ASPECT = 0.75f

    }
}
