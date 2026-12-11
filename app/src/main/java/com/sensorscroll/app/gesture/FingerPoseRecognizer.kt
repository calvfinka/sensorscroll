package com.sensorscroll.app.gesture

import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Mengenali pose SATU JARI (telunjuk) yang mengarah ke atas atau ke bawah.
 * Telunjuk ke atas = PALM_MOVE_UP (video berikutnya), ke bawah = PALM_MOVE_DOWN (sebelumnya).
 *
 * Pose dianggap sah setelah stabil [GestureConfig.poseFrames] frame, lalu hanya
 * memicu satu kali; baru bisa memicu lagi setelah pose dilepas (atau arah berganti).
 * Dipanggil dari satu thread saja (thread hasil MediaPipe).
 */
class FingerPoseRecognizer(@Volatile var config: GestureConfig) {

    private var streakDir = 0
    private var streakCount = 0
    private var noPoseFrames = 0
    private var armed = true
    private var cooldownUntilMs = 0L

    /** [xs]/[ys]: 21 landmark tangan (0..1, y=0 di atas). */
    fun onHand(tMs: Long, xs: FloatArray, ys: FloatArray): GestureType? {
        val cfg = config
        val cls = classify(xs, ys)

        if (cls == 0) {
            noPoseFrames++
            if (noPoseFrames >= REARM_FRAMES) armed = true
            streakDir = 0
            streakCount = 0
            return null
        }
        noPoseFrames = 0

        if (cls != streakDir) {
            streakDir = cls
            streakCount = 1
            armed = true // arah berganti: boleh memicu lagi
        } else {
            streakCount++
        }

        if (tMs < cooldownUntilMs || !armed) return null

        if (streakCount >= cfg.poseFrames) {
            armed = false
            cooldownUntilMs = tMs + cfg.poseCooldownMs
            return if (cls < 0) GestureType.PALM_MOVE_UP else GestureType.PALM_MOVE_DOWN
        }
        return null
    }

    fun onNoHand() {
        noPoseFrames++
        if (noPoseFrames >= REARM_FRAMES) armed = true
        streakDir = 0
        streakCount = 0
    }

    /** -1 = telunjuk ke atas, 1 = ke bawah, 0 = bukan pose satu jari. */
    private fun classify(xs: FloatArray, ys: FloatArray): Int {
        val wristTo = { i: Int -> dist(xs, ys, 0, i) }

        // Telunjuk lurus: ujung jauh dari pergelangan dibanding sendi & pangkalnya
        val indexExtended = wristTo(8) > wristTo(6) * 1.12f && wristTo(8) > wristTo(5) * 1.5f
        if (!indexExtended) return 0

        // Minimal 2 dari 3 jari lain menekuk (ujung tidak lebih jauh dari sendi tengah)
        var curled = 0
        if (wristTo(12) < wristTo(10) * 1.05f) curled++
        if (wristTo(16) < wristTo(14) * 1.05f) curled++
        if (wristTo(20) < wristTo(18) * 1.05f) curled++
        if (curled < 2) return 0

        // Arah telunjuk: dari pangkal (5) ke ujung (8); harus dominan vertikal
        val vx = (xs[8] - xs[5]) * ASPECT
        val vy = ys[8] - ys[5]
        if (abs(vy) < VERTICAL_DOMINANCE * abs(vx)) return 0
        return if (vy < 0f) -1 else 1
    }

    private fun dist(xs: FloatArray, ys: FloatArray, a: Int, b: Int): Float {
        val dx = (xs[a] - xs[b]) * ASPECT
        val dy = ys[a] - ys[b]
        return sqrt(dx * dx + dy * dy)
    }

    private companion object {
        const val ASPECT = 0.75f
        const val VERTICAL_DOMINANCE = 1.3f
        const val REARM_FRAMES = 2
    }
}
