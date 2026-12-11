package com.sensorscroll.app.gesture

import kotlin.math.abs
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Mengenali jempol ke atas (👍) yang ditahan [GestureConfig.likeHoldMs] (default 1 detik).
 *
 * Pose sah bila: keempat jari menekuk (kepalan) dan jempol lurus mengarah ke atas,
 * dengan ujung jempol berada di atas semua ujung jari dan pergelangan.
 *
 * Memicu SATU kali per tahanan. Setelah memicu, pose harus dilepas (≥ [REARM_MS])
 * sebelum bisa memicu lagi, jadi menahan jempol lama tidak memberi Like berkali-kali.
 * Putus bacaan sangat singkat (≤ [DROPOUT_MS], mis. 1-2 frame buram) tidak mengulang hitungan.
 *
 * Dipanggil dari satu thread saja (thread hasil MediaPipe).
 */
class ThumbsUpRecognizer(@Volatile var config: GestureConfig) {

    private var holdStartMs = 0L // 0 = belum menahan
    private var lastPoseMs = 0L
    private var armed = true
    private var anchorX = 0f
    private var anchorY = 0f

    /** Mengembalikan true tepat saat tahanan mencapai batas waktu. */
    fun onHand(tMs: Long, xs: FloatArray, ys: FloatArray): Boolean {
        if (!isThumbsUp(xs, ys)) {
            release(tMs)
            return false
        }
        lastPoseMs = tMs
        val cx = (xs[0] + xs[5] + xs[9] + xs[13] + xs[17]) / 5f
        val cy = (ys[0] + ys[5] + ys[9] + ys[13] + ys[17]) / 5f
        if (holdStartMs == 0L) {
            holdStartMs = tMs
            anchorX = cx
            anchorY = cy
        } else if (dist(cx, cy, anchorX, anchorY) > MOVE_LIMIT * dist(xs, ys, 0, 9)) {
            // Tangan bergerak jauh: bukan tahanan, hitung ulang dari sini
            holdStartMs = tMs
            anchorX = cx
            anchorY = cy
            return false
        }
        if (armed && tMs - holdStartMs >= config.likeHoldMs) {
            armed = false
            return true
        }
        return false
    }

    /** Tidak ada tangan pada frame ini. */
    fun onNoHand(tMs: Long) {
        release(tMs)
    }

    /** Dipanggil saat fitur dimatikan, supaya tidak ada hitungan yang menggantung. */
    fun reset() {
        holdStartMs = 0L
        lastPoseMs = 0L
        armed = true
    }

    private fun release(tMs: Long) {
        if (lastPoseMs == 0L) return
        val gap = tMs - lastPoseMs
        if (gap > DROPOUT_MS) holdStartMs = 0L
        if (gap > REARM_MS) {
            armed = true
            lastPoseMs = 0L
        }
    }

    private fun isThumbsUp(xs: FloatArray, ys: FloatArray): Boolean {
        val palm = dist(xs, ys, 0, 9)
        if (palm < 0.02f) return false

        // Empat jari menekuk: ujung tidak lebih jauh dari pergelangan daripada sendi tengahnya
        for (i in FINGERS) {
            val tip = dist(xs, ys, 0, i)
            val pip = dist(xs, ys, 0, i - 2)
            if (tip >= pip * 1.03f) return false
        }

        // Jempol cukup panjang terlihat (tidak terlipat ke telapak)
        if (dist(xs, ys, 2, 4) < THUMB_MIN_RATIO * palm) return false

        // Jempol mengarah ke atas dan dominan vertikal
        val vx = (xs[4] - xs[2]) * ASPECT
        val vy = ys[4] - ys[2]
        if (vy >= 0f || -vy < VERTICAL_DOMINANCE * abs(vx)) return false

        // Ujung jempol di atas pergelangan dan semua ujung jari lain
        val margin = ABOVE_MARGIN * palm
        if (ys[4] > ys[0] - margin) return false
        val highestFinger = min(min(ys[8], ys[12]), min(ys[16], ys[20]))
        return ys[4] < highestFinger - margin
    }

    private fun dist(xs: FloatArray, ys: FloatArray, a: Int, b: Int): Float =
        dist(xs[a], ys[a], xs[b], ys[b])

    private fun dist(ax: Float, ay: Float, bx: Float, by: Float): Float {
        val dx = (ax - bx) * ASPECT
        val dy = ay - by
        return sqrt(dx * dx + dy * dy)
    }

    private companion object {
        const val ASPECT = 0.75f
        const val VERTICAL_DOMINANCE = 1.35f
        const val THUMB_MIN_RATIO = 0.5f
        const val ABOVE_MARGIN = 0.12f
        /** Batas pergeseran pusat telapak selama menahan, kelipatan panjang telapak. */
        const val MOVE_LIMIT = 0.5f
        /** Putus bacaan sependek ini masih dianggap tahanan yang sama (ms). */
        const val DROPOUT_MS = 300L
        /** Pose harus hilang selama ini sebelum boleh memberi Like lagi (ms). */
        const val REARM_MS = 600L

        /** Ujung telunjuk, tengah, manis, kelingking (sendi tengahnya = indeks − 2). */
        val FINGERS = intArrayOf(8, 12, 16, 20)
    }
}
