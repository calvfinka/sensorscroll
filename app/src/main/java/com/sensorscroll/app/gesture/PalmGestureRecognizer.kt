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

    private class Sample(val tMs: Long, val y: Float)

    private val samples = ArrayDeque<Sample>()
    private var lastHandMs = 0L
    private var cooldownUntilMs = 0L
    private var streakDir = 0
    private var streakCount = 0

    /** Dipanggil saat ada tangan. [palmY] = posisi vertikal telapak (0 = atas, 1 = bawah). */
    fun onHand(tMs: Long, palmY: Float): RecognizerOutput {
        val cfg = config

        // Tangan sempat hilang cukup lama: mulai dari awal
        if (lastHandMs != 0L && tMs - lastHandMs > MAX_GAP_MS) {
            samples.clear()
            resetStreak()
        }
        lastHandMs = tMs

        if (tMs < cooldownUntilMs) {
            samples.clear()
            resetStreak()
            return RecognizerOutput(true, 0f, 0, null, "COOLDOWN")
        }

        samples.addLast(Sample(tMs, palmY))
        while (samples.isNotEmpty() && tMs - samples.first().tMs > cfg.windowMs) {
            samples.removeFirst()
        }

        val first = samples.first()
        val dy = palmY - first.y
        val span = tMs - first.tMs

        val dir = if (span >= cfg.holdMs && abs(dy) >= cfg.moveThreshold) {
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
        }
        return RecognizerOutput(false, 0f, 0, null, null)
    }

    private fun resetStreak() {
        streakDir = 0
        streakCount = 0
    }

    private companion object {
        /** Jika tangan hilang lebih lama dari ini, riwayat gerakan dibuang (ms). */
        const val MAX_GAP_MS = 300L
    }
}
