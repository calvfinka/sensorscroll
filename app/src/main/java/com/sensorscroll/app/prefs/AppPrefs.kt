package com.sensorscroll.app.prefs

import android.content.Context

/**
 * Pengaturan ringan aplikasi (SharedPreferences, tanpa dependensi baru).
 * Semua data tersimpan lokal di HP; tidak ada yang dikirim ke mana pun.
 */
class AppPrefs(context: Context) {

    private val sp = context.applicationContext
        .getSharedPreferences(FILE, Context.MODE_PRIVATE)

    /** Ukuran tangan terakhir hasil kalibrasi (panjang telapak, satuan tinggi gambar). 0 = belum pernah. */
    var handSize: Float
        get() = sp.getFloat(KEY_HAND_SIZE, 0f)
        private set(value) {
            sp.edit().putFloat(KEY_HAND_SIZE, value).apply()
        }

    /** Waktu kalibrasi terakhir (epoch ms). 0 = belum pernah. */
    var calibratedAt: Long
        get() = sp.getLong(KEY_CALIBRATED_AT, 0L)
        private set(value) {
            sp.edit().putLong(KEY_CALIBRATED_AT, value).apply()
        }

    /** Kalibrasi otomatis tiap kali ketuk Mulai. */
    var autoCalibrate: Boolean
        get() = sp.getBoolean(KEY_AUTO_CALIBRATE, true)
        set(value) {
            sp.edit().putBoolean(KEY_AUTO_CALIBRATE, value).apply()
        }

    val hasCalibration: Boolean get() = handSize > 0f

    fun saveCalibration(size: Float) {
        handSize = size
        calibratedAt = System.currentTimeMillis()
    }

    private companion object {
        const val FILE = "sensorscroll_prefs"
        const val KEY_HAND_SIZE = "hand_size"
        const val KEY_CALIBRATED_AT = "calibrated_at"
        const val KEY_AUTO_CALIBRATE = "auto_calibrate"
    }
}
