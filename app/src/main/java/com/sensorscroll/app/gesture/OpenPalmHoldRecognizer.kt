package com.sensorscroll.app.gesture

import kotlin.math.sqrt

/**
 * Mengenali telapak terbuka (5 jari lurus) yang DITAHAN diam selama
 * [GestureConfig.homeHoldMs] (default 1,5 detik) → aksi kembali ke Home.
 *
 * Pose sah bila keempat jari lurus (ujung jauh dari pergelangan dibanding sendi dan pangkalnya)
 * dan jempol menjauh dari pangkal telunjuk. Tangan harus relatif diam: bila pusat telapak
 * bergeser lebih dari [MOVE_LIMIT] × panjang telapak dari titik awal, hitungan mulai ulang.
 * Jadi ayunan telapak untuk scroll tidak ikut terhitung sebagai tahanan.
 *
 * Memicu SATU kali per tahanan, lalu jeda [GestureConfig.homeCooldownMs] (default 2 detik).
 * Setelah itu pose harus dilepas (≥ [REARM_MS]) sebelum bisa memicu lagi, jadi menahan telapak
 * lama tidak menekan Home berulang. Putus bacaan sangat singkat (≤ [DROPOUT_MS]) tidak
 * mengulang hitungan. Semua waktu memakai timestamp frame, bukan jam dinding.
 *
 * Dipanggil dari satu thread saja (thread hasil MediaPipe).
 */
class OpenPalmHoldRecognizer(@Volatile var config: GestureConfig) {

    private var holdStartMs = 0L // 0 = belum menahan
    private var anchorX = 0f
    private var anchorY = 0f
    private var absentSinceMs = -1L // -1 = pose sedang terlihat
    private var armed = true
    private var cooldownUntilMs = 0L

    /** Mengembalikan true tepat saat tahanan mencapai batas waktu. */
    fun onHand(tMs: Long, xs: FloatArray, ys: FloatArray): Boolean {
        if (!isOpenPalm(xs, ys)) {
            release(tMs)
            return false
        }
        absentSinceMs = -1L

        // Masa jeda setelah memicu: tidak ada hitungan sama sekali
        if (tMs < cooldownUntilMs) {
            holdStartMs = 0L
            return false
        }

        val cx = (xs[0] + xs[5] + xs[9] + xs[13] + xs[17]) / 5f
        val cy = (ys[0] + ys[5] + ys[9] + ys[13] + ys[17]) / 5f
        if (holdStartMs == 0L) {
            startHold(tMs, cx, cy)
            return false
        }
        // Tangan bergeser terlalu jauh: ini ayunan, bukan tahanan
        if (dist(cx, cy, anchorX, anchorY) > MOVE_LIMIT * dist(xs, ys, 0, 9)) {
            startHold(tMs, cx, cy)
            return false
        }
        if (armed && tMs - holdStartMs >= config.homeHoldMs) {
            armed = false
            holdStartMs = 0L
            cooldownUntilMs = tMs + config.homeCooldownMs
            return true
        }
        return false
    }

    /** Tidak ada tangan pada frame ini. */
    fun onNoHand(tMs: Long) {
        release(tMs)
    }

    /** Hitungan mulai ulang (mis. setelah gestur scroll terbaca), tanpa mengubah jeda/re-arm. */
    fun restartHold() {
        holdStartMs = 0L
    }

    /**
     * Mengosongkan semua keadaan. [requireRelease] = true: pose harus dilepas dulu sebelum
     * bisa memicu (dipakai setelah kalibrasi, saat telapak masih terangkat).
     */
    fun reset(requireRelease: Boolean = false) {
        holdStartMs = 0L
        absentSinceMs = -1L
        cooldownUntilMs = 0L
        armed = !requireRelease
    }

    private fun startHold(tMs: Long, cx: Float, cy: Float) {
        holdStartMs = tMs
        anchorX = cx
        anchorY = cy
    }

    private fun release(tMs: Long) {
        if (absentSinceMs < 0L) absentSinceMs = tMs
        val gap = tMs - absentSinceMs
        if (gap > DROPOUT_MS) holdStartMs = 0L
        if (gap > REARM_MS) armed = true
    }

    private fun isOpenPalm(xs: FloatArray, ys: FloatArray): Boolean {
        val palm = dist(xs, ys, 0, 9)
        if (palm < MIN_PALM) return false

        // Telapak menghadap kamera (tidak dilihat dari samping): lebar telapak sebanding panjangnya
        if (dist(xs, ys, 5, 17) < FACING_RATIO * palm) return false

        // Empat jari lurus: ujung jauh dari pergelangan dibanding sendi tengah dan pangkal jari
        for (tip in FINGERS) {
            val dTip = dist(xs, ys, 0, tip)
            if (dTip < dist(xs, ys, 0, tip - 2) * PIP_RATIO) return false
            if (dTip < dist(xs, ys, 0, tip - 3) * MCP_RATIO) return false
        }

        // Jempol terbuka: ujungnya menjauh dari pangkal telunjuk (tidak terlipat ke telapak)
        return dist(xs, ys, 4, 5) >= THUMB_OUT_RATIO * palm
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
        const val MIN_PALM = 0.02f
        const val PIP_RATIO = 1.13f
        const val MCP_RATIO = 1.47f
        const val THUMB_OUT_RATIO = 0.55f
        const val FACING_RATIO = 0.5f

        /** Batas pergeseran pusat telapak selama menahan, kelipatan panjang telapak. */
        const val MOVE_LIMIT = 0.3f
        /** Putus bacaan sependek ini masih dianggap tahanan yang sama (ms). */
        const val DROPOUT_MS = 250L
        /** Pose harus hilang selama ini sebelum boleh memicu lagi (ms). */
        const val REARM_MS = 600L

        /** Ujung telunjuk, tengah, manis, kelingking (sendi tengah = indeks − 2, pangkal = indeks − 3). */
        val FINGERS = intArrayOf(8, 12, 16, 20)
    }
}
