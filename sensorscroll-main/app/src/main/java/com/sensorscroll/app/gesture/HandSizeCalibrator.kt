package com.sensorscroll.app.gesture

import kotlin.math.sqrt

/**
 * Ukuran tangan di kamera = panjang telapak (pergelangan → pangkal jari tengah),
 * dalam satuan tinggi gambar. HP jauh → angka kecil; HP dekat → angka besar.
 * Ambang gerak gestur dikalikan [factorFor] supaya ikut menyesuaikan.
 */
object HandSize {

    /**
     * Ukuran tangan acuan: ambang standar (0.035 naik / 0.07 turun) berlaku pada ukuran ini.
     * Perkiraan awal; jika hasil uji terasa selalu terlalu sensitif/ketat, setel angka ini
     * (lihat TESTING bagian L).
     */
    const val REFERENCE = 0.20f
    const val MIN_FACTOR = 0.6f
    const val MAX_FACTOR = 1.6f

    private const val ASPECT = 0.75f

    /** Mengukur panjang telapak dari 21 landmark; null jika bacaan tidak layak dipakai. */
    fun measure(xs: FloatArray, ys: FloatArray): Float? {
        if (xs.size < 21 || ys.size < 21) return null
        // Pangkal telapak harus ada di dalam gambar
        for (i in KEY_POINTS) {
            if (xs[i] < 0f || xs[i] > 1f || ys[i] < 0f || ys[i] > 1f) return null
        }
        val length = dist(xs, ys, 0, 9)
        val width = dist(xs, ys, 5, 17)
        if (length < 0.02f) return null
        // Lebar:panjang telapak yang wajar; di luar itu tangan miring/terbaca salah
        val ratio = width / length
        if (ratio < 0.35f || ratio > 1.3f) return null
        return length
    }

    fun factorFor(size: Float): Float = (size / REFERENCE).coerceIn(MIN_FACTOR, MAX_FACTOR)

    fun label(factor: Float): String = when {
        factor < 0.8f -> "jauh"
        factor > 1.25f -> "dekat"
        else -> "normal"
    }

    private fun dist(xs: FloatArray, ys: FloatArray, a: Int, b: Int): Float {
        val dx = (xs[a] - xs[b]) * ASPECT
        val dy = ys[a] - ys[b]
        return sqrt(dx * dx + dy * dy)
    }

    private val KEY_POINTS = intArrayOf(0, 5, 9, 17)
}

/**
 * Mengumpulkan ukuran tangan selama fase kalibrasi. Hasil sah bila [needed] bacaan terakhir
 * cukup stabil (tangan tidak bergerak maju-mundur). Dipakai dari satu thread saja.
 */
class HandSizeCalibrator(private val needed: Int = 20) {

    private val samples = ArrayDeque<Float>()

    /** 0..100 */
    val progress: Int get() = (samples.size * 100 / needed).coerceAtMost(100)

    /** Menambah satu bacaan. Mengembalikan ukuran akhir (median) jika sudah stabil, selain itu null. */
    fun add(size: Float): Float? {
        samples.addLast(size)
        if (samples.size > needed) samples.removeFirst()
        if (samples.size < needed) return null
        val sorted = samples.sorted()
        val median = sorted[needed / 2]
        val spread = (sorted[needed * 4 / 5] - sorted[needed / 5]) / median
        return if (spread <= MAX_SPREAD) median else null
    }

    /** Hasil sementara bila waktu habis: median jika bacaan cukup banyak, selain itu null. */
    fun bestEffort(): Float? {
        if (samples.size < MIN_PARTIAL) return null
        val sorted = samples.sorted()
        return sorted[sorted.size / 2]
    }

    private companion object {
        const val MAX_SPREAD = 0.15f
        const val MIN_PARTIAL = 8
    }
}
