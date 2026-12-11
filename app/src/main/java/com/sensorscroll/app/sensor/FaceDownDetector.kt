package com.sensorscroll.app.sensor

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.SystemClock

/**
 * Mendeteksi HP tengkurap (layar menghadap bawah, rebah) lewat Accelerometer.
 *
 * - Tengkurap: sumbu Z ≤ [FACE_DOWN_Z] (≈ miring < 35° dari rebah penuh), bertahan ≥ [HOLD_MS].
 * - Kembali normal: Z ≥ [FACE_UP_Z] (HP sudah terangkat/dibalik), bertahan ≥ [RELEASE_MS].
 *   Dua ambang berbeda (hysteresis) supaya getaran di meja tidak membuat status bolak-balik.
 *
 * Hitungan waktu memakai timestamp sensor, jadi tetap benar walau event datang berkelompok
 * (batching saat layar mati). [onChange] dipanggil di thread utama hanya saat status BERUBAH:
 * true = tengkurap, false = kembali normal.
 *
 * Saat layar mati dipakai accelerometer "wake-up" dengan batching agar bisa mendeteksi tanpa
 * menahan CPU terus menyala (lihat [SCREEN_OFF_BATCH_US]).
 */
class FaceDownDetector(
    context: Context,
    private val onChange: (faceDown: Boolean) -> Unit
) : SensorEventListener {

    private val manager = context.applicationContext.getSystemService(Context.SENSOR_SERVICE) as SensorManager

    private var registered = false
    private var screenOn = true

    /** Status yang sudah dilaporkan ke [onChange]. */
    var isFaceDown = false
        private set

    private var candidateSinceNs = 0L // 0 = belum ada kandidat perubahan
    private var candidateFaceDown = false

    /** True bila HP punya accelerometer. */
    val isAvailable: Boolean get() = manager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) != null

    fun start(screenOn: Boolean) {
        this.screenOn = screenOn
        register()
    }

    /** Layar nyala/mati: ganti mode sensor (langsung vs batching). */
    fun setScreenOn(on: Boolean) {
        if (screenOn == on) return
        screenOn = on
        if (registered) register()
    }

    fun stop() {
        if (registered) manager.unregisterListener(this)
        registered = false
        candidateSinceNs = 0L
    }

    private fun register() {
        if (registered) manager.unregisterListener(this)
        val sensor = pickSensor() ?: return
        val latencyUs = if (screenOn) 0 else SCREEN_OFF_BATCH_US
        registered = try {
            manager.registerListener(this, sensor, SensorManager.SENSOR_DELAY_NORMAL, latencyUs)
        } catch (e: Exception) {
            false
        }
    }

    /** Layar mati: utamakan sensor wake-up (membangunkan CPU saat batch penuh); layar nyala: biasa. */
    private fun pickSensor(): Sensor? {
        if (!screenOn) {
            val wake = manager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER, true)
            if (wake != null) return wake
        }
        return manager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    }

    override fun onSensorChanged(event: SensorEvent) {
        if (event.sensor.type != Sensor.TYPE_ACCELEROMETER || event.values.size < 3) return
        val z = event.values[2]
        val ts = event.timestamp

        val wantFaceDown = when {
            z <= FACE_DOWN_Z -> true
            z >= FACE_UP_Z -> false
            else -> isFaceDown // zona tengah: pertahankan status sekarang
        }
        if (wantFaceDown == isFaceDown) {
            candidateSinceNs = 0L
            return
        }
        if (candidateSinceNs == 0L || candidateFaceDown != wantFaceDown) {
            candidateSinceNs = ts
            candidateFaceDown = wantFaceDown
            return
        }
        val needNs = (if (wantFaceDown) HOLD_MS else RELEASE_MS) * 1_000_000L
        if (ts - candidateSinceNs >= needNs) {
            isFaceDown = wantFaceDown
            candidateSinceNs = 0L
            onChange(wantFaceDown)
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    companion object {
        /** Tengkurap bila Z ≤ nilai ini (m/s²; rebah penuh ≈ −9,8). */
        const val FACE_DOWN_Z = -8.0f
        /** Dianggap sudah normal bila Z ≥ nilai ini (≈ 60° dari tengkurap). */
        const val FACE_UP_Z = -5.0f
        /** Harus tengkurap selama ini sebelum Jangan Ganggu menyala (ms). */
        const val HOLD_MS = 1000L
        /** Harus sudah normal selama ini sebelum Jangan Ganggu dimatikan (ms). */
        const val RELEASE_MS = 300L
        /** Saat layar mati, event dikumpulkan sensor hub dan dikirim tiap ± ini (µs). Lebih besar = hemat baterai, tapi respons lebih lambat. */
        const val SCREEN_OFF_BATCH_US = 2_000_000
    }
}
