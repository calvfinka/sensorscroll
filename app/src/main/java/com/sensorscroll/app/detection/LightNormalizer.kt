package com.sensorscroll.app.detection

import android.graphics.Bitmap
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.pow

/**
 * Menormalkan kecerahan frame sebelum masuk ke detektor tangan, supaya akurasi tetap baik di
 * ruangan gelap maupun terang/silau.
 *
 * Tiap frame: ukur histogram kecerahan (disampel jarang, murah), haluskan antar-frame agar
 * tidak berkedip, lalu bila gambar terlalu gelap, terlalu terang, atau kontrasnya rendah,
 * regangkan kontras dan geser gamma ke tengah. Frame yang sudah bagus dikembalikan apa adanya.
 * Hanya dipakai dari satu thread (thread analisis kamera). Frame tidak disimpan.
 */
class LightNormalizer {

    private var pixels = IntArray(0)
    private val hist = IntArray(256)
    private val lut = IntArray(256)

    private var smoothMean = -1f
    private var smoothLo = 0f
    private var smoothHi = 255f

    /** Rata-rata kecerahan frame terakhir, 0..255 (sudah dihaluskan). */
    @Volatile var meanLuma = 128f
        private set

    fun process(src: Bitmap): Bitmap {
        val w = src.width
        val h = src.height
        val n = w * h
        if (n == 0) return src
        if (pixels.size != n) pixels = IntArray(n)
        src.getPixels(pixels, 0, w, 0, 0, w, h)

        hist.fill(0)
        var sum = 0L
        var count = 0
        var i = 0
        while (i < n) {
            val p = pixels[i]
            val y = (((p shr 16) and 0xFF) * 77 + ((p shr 8) and 0xFF) * 150 + (p and 0xFF) * 29) shr 8
            hist[y]++
            sum += y
            count++
            i += STRIDE
        }
        if (count == 0) return src

        val mean = sum.toFloat() / count
        val lo = percentile(count, 0.02f).toFloat()
        val hi = percentile(count, 0.98f).toFloat()

        if (smoothMean < 0f) {
            smoothMean = mean
            smoothLo = lo
            smoothHi = hi
        } else {
            smoothMean += SMOOTH * (mean - smoothMean)
            smoothLo += SMOOTH * (lo - smoothLo)
            smoothHi += SMOOTH * (hi - smoothHi)
        }
        meanLuma = smoothMean

        val range = max(smoothHi - smoothLo, MIN_RANGE)
        val needFix = smoothMean < DARK_MEAN || smoothMean > BRIGHT_MEAN || (smoothHi - smoothLo) < FLAT_RANGE
        if (!needFix) return src

        // Gamma yang menggeser rata-rata (setelah regangan kontras) ke sekitar tengah
        val meanNorm = ((smoothMean - smoothLo) / range).coerceIn(0.05f, 0.95f)
        val gamma = (ln(TARGET) / ln(meanNorm)).coerceIn(0.5f, 2.0f)
        for (v in 0..255) {
            val s = ((v - smoothLo) / range).coerceIn(0f, 1f)
            lut[v] = (s.pow(gamma) * 255f + 0.5f).toInt().coerceIn(0, 255)
        }

        i = 0
        while (i < n) {
            val p = pixels[i]
            val r = lut[(p shr 16) and 0xFF]
            val g = lut[(p shr 8) and 0xFF]
            val b = lut[p and 0xFF]
            pixels[i] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
            i++
        }

        val out = if (src.isMutable) src else src.copy(Bitmap.Config.ARGB_8888, true)
        out.setPixels(pixels, 0, w, 0, 0, w, h)
        return out
    }

    private fun percentile(count: Int, fraction: Float): Int {
        val target = (count * fraction).toInt()
        var acc = 0
        for (v in 0..255) {
            acc += hist[v]
            if (acc > target) return v
        }
        return 255
    }

    companion object {
        private const val STRIDE = 7
        private const val SMOOTH = 0.25f
        private const val TARGET = 0.46f
        private const val MIN_RANGE = 60f
        private const val FLAT_RANGE = 110f

        /** Di bawah ini dianggap gelap, di atas ini dianggap terang (kecerahan 0..255). */
        const val DARK_MEAN = 80f
        const val BRIGHT_MEAN = 175f
    }
}
