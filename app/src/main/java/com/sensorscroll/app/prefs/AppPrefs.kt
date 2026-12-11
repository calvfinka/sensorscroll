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

    /** Mode gestur: 0 = telunjuk + telapak, 1 = telunjuk saja, 2 = telapak saja. */
    var gestureMode: Int
        get() = sp.getInt(KEY_MODE, MODE_BOTH)
        set(value) {
            sp.edit().putInt(KEY_MODE, value).apply()
        }

    /** True setelah pengguna dikirim ke setelan Aksesibilitas dan layanan belum tersambung. */
    var awaitingAccessibility: Boolean
        get() = sp.getBoolean(KEY_AWAITING_A11Y, false)
        set(value) {
            sp.edit().putBoolean(KEY_AWAITING_A11Y, value).apply()
        }

    /** Fitur Like (jempol 1 detik). Dibaca langsung oleh layanan, jadi berlaku seketika. */
    var likeEnabled: Boolean
        get() = sp.getBoolean(KEY_LIKE_ENABLED, true)
        set(value) {
            sp.edit().putBoolean(KEY_LIKE_ENABLED, value).apply()
        }

    /** Telapak ditahan 1,5 detik = Home. Dibaca langsung oleh layanan, jadi berlaku seketika. */
    var homeEnabled: Boolean
        get() = sp.getBoolean(KEY_HOME_ENABLED, true)
        set(value) {
            sp.edit().putBoolean(KEY_HOME_ENABLED, value).apply()
        }

    /** HP tengkurap = Jangan Ganggu. Layanan memeriksanya tiap ±1,5 detik. */
    var silentEnabled: Boolean
        get() = sp.getBoolean(KEY_SILENT_ENABLED, true)
        set(value) {
            sp.edit().putBoolean(KEY_SILENT_ENABLED, value).apply()
        }

    /** True setelah izin Jangan Ganggu pernah ditawarkan otomatis (hanya sekali). */
    var dndAsked: Boolean
        get() = sp.getBoolean(KEY_DND_ASKED, false)
        set(value) {
            sp.edit().putBoolean(KEY_DND_ASKED, value).apply()
        }

    /** Kepekaan gestur: 0 = rendah, 1 = sedang (bawaan), 2 = tinggi. Berlaku saat Mulai berikutnya. */
    var sensitivity: Int
        get() = sp.getInt(KEY_SENSITIVITY, SENS_MID)
        set(value) {
            sp.edit().putInt(KEY_SENSITIVITY, value).apply()
        }

    /** True setelah onboarding v0.5.3 selesai atau dilewati. Onboarding hanya muncul sekali. */
    var onboardingDone: Boolean
        get() = sp.getBoolean(KEY_ONBOARDING_DONE, false)
        set(value) {
            sp.edit().putBoolean(KEY_ONBOARDING_DONE, value).apply()
        }

    fun saveCalibration(size: Float) {
        handSize = size
        calibratedAt = System.currentTimeMillis()
    }

    companion object {
        const val MODE_BOTH = 0
        const val MODE_FINGER = 1
        const val MODE_PALM = 2

        const val SENS_LOW = 0
        const val SENS_MID = 1
        const val SENS_HIGH = 2

        private const val KEY_LIKE_ENABLED = "like_enabled"
        private const val KEY_HOME_ENABLED = "home_enabled"
        private const val KEY_SILENT_ENABLED = "silent_enabled"
        private const val KEY_SENSITIVITY = "sensitivity"
        private const val KEY_ONBOARDING_DONE = "onboarding_done"
        private const val KEY_DND_ASKED = "dnd_asked"
        private const val KEY_MODE = "gesture_mode"
        private const val KEY_AWAITING_A11Y = "awaiting_a11y"
        private const val FILE = "sensorscroll_prefs"
        private const val KEY_HAND_SIZE = "hand_size"
        private const val KEY_CALIBRATED_AT = "calibrated_at"
        private const val KEY_AUTO_CALIBRATE = "auto_calibrate"
    }
}
