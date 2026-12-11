package com.sensorscroll.app.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.os.PowerManager
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleService
import androidx.lifecycle.lifecycleScope
import com.google.mediapipe.tasks.vision.handlandmarker.HandLandmarkerResult
import com.sensorscroll.app.MainActivity
import com.sensorscroll.app.R
import com.sensorscroll.app.camera.CameraRunner
import com.sensorscroll.app.data.AppDatabase
import com.sensorscroll.app.data.UsageSession
import com.sensorscroll.app.detection.HandDetector
import com.sensorscroll.app.detection.LightNormalizer
import com.sensorscroll.app.gesture.GestureConfig
import com.sensorscroll.app.gesture.FingerPoseRecognizer
import com.sensorscroll.app.gesture.GestureType
import com.sensorscroll.app.gesture.HandSize
import com.sensorscroll.app.gesture.HandSizeCalibrator
import com.sensorscroll.app.gesture.OpenPalmHoldRecognizer
import com.sensorscroll.app.gesture.PalmGestureRecognizer
import com.sensorscroll.app.gesture.ThumbsUpRecognizer
import com.sensorscroll.app.prefs.AppPrefs
import com.sensorscroll.app.sensor.FaceDownDetector
import com.sensorscroll.app.scroll.ScrollAccessibilityService
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Foreground service: membaca gestur dari kamera depan dan memicu swipe
 * di aplikasi yang sedang terbuka. Harus dimulai saat MainActivity terlihat
 * (aturan Android untuk foreground service kamera).
 */
class GestureService : LifecycleService() {

    private var started = false
    @Volatile private var recognizer: PalmGestureRecognizer? = null
    @Volatile private var pose: FingerPoseRecognizer? = null
    @Volatile private var thumb: ThumbsUpRecognizer? = null
    @Volatile private var palmHold: OpenPalmHoldRecognizer? = null
    @Volatile private var cfg = GestureConfig()
    private var baseCfg = GestureConfig()

    // Kalibrasi ukuran tangan (awal tiap Mulai)
    private val prefs by lazy { AppPrefs(applicationContext) }
    @Volatile private var calibrating = false
    private var calibrator: HandSizeCalibrator? = null
    private var calibStartMs = 0L
    private var calibLastStep = -1
    @Volatile private var calibInfo = ""
    private var lastActionMs = 0L
    @Volatile private var detector: HandDetector? = null
    private var camera: CameraRunner? = null
    private var session: UsageSession? = null
    private var gestures = 0
    private var actions = 0
    private var lastThermalCheckMs = 0L
    private var stopReason = "USER"

    // Penghitung diagnosis (ditampilkan di notifikasi & layar aplikasi)
    @Volatile private var frames = 0L
    @Volatile private var lastFrameMs = 0L
    @Volatile private var lastHandMs = 0L
    @Volatile private var results = 0L
    private var fpsMark = 0L
    private var fpsCount = 0L
    private var fpsValue = 0
    private var swipeOk = 0
    private var swipeFail = 0
    private var likeOk = 0
    private var likeFail = 0
    private var likeSkipped = 0
    private var homeOk = 0
    private var homeFail = 0
    private var cameraRestarts = 0

    // HP tengkurap = Jangan Ganggu (thread utama saja)
    private var faceDown: FaceDownDetector? = null
    private var silentNoSensor = false
    /** True bila Jangan Ganggu dinyalakan oleh kita; hanya itu yang boleh kita matikan lagi. */
    private var dndByUs = false
    private val mainHandler = Handler(Looper.getMainLooper())
    private val watchdog = object : Runnable {
        override fun run() {
            checkCamera()
            syncSilent()
            refreshDiag()
            mainHandler.postDelayed(this, WATCHDOG_MS)
        }
    }

    /** Layar mati: kamera dilepas untuk hemat baterai. Layar nyala: dibuka lagi. */
    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                Intent.ACTION_SCREEN_OFF -> {
                    camera?.stop()
                    faceDown?.setScreenOn(false)
                }
                Intent.ACTION_SCREEN_ON -> {
                    camera?.start()
                    faceDown?.setScreenOn(true)
                }
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        val filter = IntentFilter(Intent.ACTION_SCREEN_OFF).apply { addAction(Intent.ACTION_SCREEN_ON) }
        ContextCompat.registerReceiver(this, screenReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        if (intent == null || intent.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (started) return START_NOT_STICKY
        started = true

        try {
            val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA
            } else {
                0
            }
            ServiceCompat.startForeground(this, NOTIFICATION_ID, buildNotification(), type)
        } catch (e: Exception) {
            fail("Tidak bisa memulai: ${e.message}")
            return START_NOT_STICKY
        }

        isRunning = true
        publish("Aktif. Buka TikTok/Reels/Shorts: telunjuk/telapak untuk scroll, jempol 1 detik untuk Like, telapak ditahan 1,5 detik untuk Home.")
        lifecycleScope.launch { startDetection() }
        return START_NOT_STICKY
    }

    private suspend fun startDetection() {
        try {
            val db = AppDatabase.get(applicationContext)
            val config = withContext(Dispatchers.IO) {
                val cal = db.calibrationDao().active()
                val newSession = UsageSession(
                    startedAt = System.currentTimeMillis(),
                    calibrationProfileId = cal?.id
                )
                session = newSession.copy(id = db.usageSessionDao().insert(newSession))
                // Ambang gerak/keyakinan/frame/cooldown memakai nilai kode (D-016):
                // nilai lama di database hasil seed v0.3.x terlalu ketat dan tidak dipakai lagi.
                GestureConfig.forSensitivity(
                    prefs.sensitivity,
                    enablePalm = prefs.gestureMode != AppPrefs.MODE_FINGER,
                    enableFinger = prefs.gestureMode != AppPrefs.MODE_PALM
                )
            }

            val det = HandDetector(applicationContext, config.minConfidence, ::onHandResult) {
                ContextCompat.getMainExecutor(this).execute { fail("Kesalahan deteksi: $it") }
            }
            det.start()
            detector = det
            cfg = config
            pose = FingerPoseRecognizer(config)
            thumb = ThumbsUpRecognizer(config)
            palmHold = OpenPalmHoldRecognizer(config)
            recognizer = PalmGestureRecognizer(config)
            baseCfg = config
            beginCalibration()
            syncSilent()

            val cam = CameraRunner(
                context = this,
                owner = this,
                targetFps = config.targetFps,
                onFrame = { proxy ->
                    frames++
                    lastFrameMs = SystemClock.uptimeMillis()
                    val d = detector
                    if (d != null) d.detect(proxy) else proxy.close()
                },
                onError = { fail("Kamera bermasalah: $it") }
            )
            camera = cam
            // Jika layar mati saat persiapan, kamera dibuka oleh screenReceiver
            if ((getSystemService(POWER_SERVICE) as PowerManager).isInteractive) cam.start()
            lastFrameMs = SystemClock.uptimeMillis()
            mainHandler.postDelayed(watchdog, WATCHDOG_MS)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            fail("Gagal memulai: ${e.message}")
        }
    }

    /** Dipanggil dari thread MediaPipe. */
    private fun onHandResult(result: HandLandmarkerResult) {
        val rec = recognizer ?: return
        results++
        val hand = result.landmarks().firstOrNull()
        if (hand != null) lastHandMs = SystemClock.uptimeMillis()
        val valid = hand != null && hand.size >= 21
        val xs = if (valid) FloatArray(21) { hand!![it].x() } else null
        val ys = if (valid) FloatArray(21) { hand!![it].y() } else null

        // Fase kalibrasi: hanya mengukur tangan, gestur belum aktif
        if (calibrating) {
            stepCalibration(xs, ys)
            return
        }

        // Tangan terpotong tepi gambar: landmark tidak bisa dipercaya, anggap tidak ada tangan
        val hx = if (xs != null && ys != null && fullyInFrame(xs, ys)) xs else null
        val hy = if (hx != null) ys else null

        // Cahaya redup/silau membuat bacaan lebih berisik: ambang gerak dan waktu stabil dinaikkan
        val noise = noiseScaleFor(detector?.lightLevel ?: 128f)
        rec.noiseScale = noise
        pose?.noiseScale = noise

        var gesture: GestureType? = null
        if (hx == null || hy == null) {
            rec.onNoHand(result.timestampMs())
            pose?.onNoHand()
            thumb?.onNoHand(result.timestampMs())
            palmHold?.onNoHand(result.timestampMs())
        } else {
            var sum = 0f
            var sumX = 0f
            for (i in PALM_INDICES) {
                sum += hy[i]
                sumX += hx[i]
            }
            val palm = rec.onHand(result.timestampMs(), sumX / PALM_INDICES.size, sum / PALM_INDICES.size)
            if (cfg.enablePalm) gesture = palm.gesture
            // Telunjuk ke atas/bawah didahulukan bila terbaca bersamaan
            if (cfg.enableFinger) {
                val g = pose?.onHand(result.timestampMs(), hx, hy)
                if (g != null) gesture = g
            }
            // Telapak terbuka ditahan diam 1,5 detik = Home. Gestur scroll yang terbaca di frame
            // yang sama membatalkan hitungan (ayunan bukan tahanan).
            if (prefs.homeEnabled) {
                if (palmHold?.onHand(result.timestampMs(), hx, hy) == true) {
                    gesture = GestureType.PALM_HOLD
                } else if (gesture != null) {
                    palmHold?.restartHold()
                }
            } else {
                palmHold?.reset()
            }
            // Jempol ditahan 1 detik = Like; mengalahkan gestur scroll yang kebetulan terbaca bersamaan
            if (prefs.likeEnabled) {
                if (thumb?.onHand(result.timestampMs(), hx, hy) == true) gesture = GestureType.THUMBS_UP
            } else {
                thumb?.reset()
            }
        }
        ContextCompat.getMainExecutor(this).execute {
            if (recognizer == null) return@execute
            checkThermal()
            if (gesture != null) onGesture(gesture)
        }
    }

    /** True bila pangkal telapak ada di dalam gambar (ujung jari boleh sedikit keluar). */
    private fun fullyInFrame(xs: FloatArray, ys: FloatArray): Boolean {
        for (i in PALM_INDICES) {
            if (xs[i] < -0.06f || xs[i] > 1.06f || ys[i] < -0.06f || ys[i] > 1.06f) return false
        }
        return true
    }

    private fun noiseScaleFor(luma: Float): Float = when {
        luma < LightNormalizer.DARK_MEAN -> 1.2f
        luma > LightNormalizer.BRIGHT_MEAN -> 1.1f
        else -> 1f
    }

    private fun lightLabel(luma: Float): String = when {
        luma < LightNormalizer.DARK_MEAN -> "gelap"
        luma > LightNormalizer.BRIGHT_MEAN -> "terang"
        else -> "normal"
    }

    /** Mulai kalibrasi ukuran tangan (thread utama). */
    private fun beginCalibration() {
        if (!prefs.autoCalibrate) {
            // Kalibrasi dimatikan: pakai hasil terakhir bila ada
            val saved = prefs.handSize
            applyScale(if (saved > 0f) HandSize.factorFor(saved) else 1f, saved)
            return
        }
        calibrator = HandSizeCalibrator()
        calibStartMs = 0L
        calibLastStep = -1
        calibrating = true
        publish("Kalibrasi: tunjukkan telapak terbuka ke kamera, di jarak yang biasa kamu pakai. Tahan sebentar.")
    }

    /** Satu langkah kalibrasi, dipanggil dari thread MediaPipe. */
    private fun stepCalibration(xs: FloatArray?, ys: FloatArray?) {
        val cal = calibrator ?: return
        val now = SystemClock.uptimeMillis()
        if (calibStartMs == 0L) calibStartMs = now

        var size: Float? = null
        if (xs != null && ys != null) {
            val measured = HandSize.measure(xs, ys)
            if (measured != null) size = cal.add(measured)
        }
        if (size != null) {
            finishCalibration(size, false)
            return
        }
        if (now - calibStartMs > CALIBRATION_TIMEOUT_MS) {
            finishCalibration(cal.bestEffort(), true)
            return
        }
        val step = cal.progress / 25
        if (step != calibLastStep) {
            calibLastStep = step
            val percent = cal.progress
            ContextCompat.getMainExecutor(this).execute {
                if (calibrating) publish("Kalibrasi… $percent%. Tahan telapak terbuka.")
            }
        }
    }

    /** [size] = ukuran tangan hasil ukur; null jika tangan tidak cukup terlihat sampai waktu habis. */
    private fun finishCalibration(size: Float?, timedOut: Boolean) {
        calibrating = false
        calibrator = null
        // Telapak biasanya masih terangkat saat kalibrasi selesai: harus dilepas dulu sebelum bisa memicu Home
        palmHold?.reset(requireRelease = true)
        val savedSize = prefs.handSize
        val usedSize: Float
        val message: String
        if (size != null) {
            prefs.saveCalibration(size)
            usedSize = size
            val f = HandSize.factorFor(size)
            message = "Kalibrasi selesai ✓ Jarak HP: ${HandSize.label(f)}. " +
                "Sekarang gestur aktif. Buka TikTok/Reels, lalu telapak atau telunjuk naik/turun."
        } else if (savedSize > 0f) {
            usedSize = savedSize
            message = "Tangan kurang terlihat, memakai kalibrasi terakhir. Gestur aktif."
        } else {
            usedSize = 0f
            message = "Kalibrasi dilewati (tangan kurang terlihat), memakai pengaturan standar. " +
                "Gestur aktif. Ketuk Berhenti lalu Mulai untuk mengulang."
        }
        val factor = if (usedSize > 0f) HandSize.factorFor(usedSize) else 1f
        applyScale(factor, usedSize)
        ContextCompat.getMainExecutor(this).execute {
            if (recognizer == null) return@execute
            buzz()
            publish(message)
            refreshDiag()
        }
    }

    /** Menerapkan faktor ukuran tangan ke ambang gerak kedua pengenal. */
    private fun applyScale(factor: Float, handSize: Float) {
        val scaled = baseCfg.scaled(factor)
        cfg = scaled
        recognizer?.config = scaled
        pose?.config = scaled
        thumb?.config = scaled
        palmHold?.config = scaled
        calibInfo = if (handSize > 0f) {
            "tangan: ${"%.2f".format(handSize)} • ambang ×${"%.2f".format(factor)}"
        } else {
            "ambang standar"
        }
    }

    private fun onGesture(gesture: GestureType) {
        val nowMs = SystemClock.uptimeMillis()
        if (gesture == GestureType.PALM_HOLD) {
            // Pengenalnya sudah punya jeda 2 detik sendiri, jadi tidak ikut jeda scroll
            lastActionMs = nowMs
            gestures++
            onHome()
            return
        }
        // Satu gerakan tidak boleh memicu dua swipe (ayun telapak + telunjuk bersamaan)
        if (nowMs - lastActionMs < GLOBAL_COOLDOWN_MS) return
        lastActionMs = nowMs
        gestures++
        if (gesture == GestureType.THUMBS_UP) {
            onLike()
            return
        }
        val next = gesture == GestureType.PALM_MOVE_UP
        val label = if (next) "⬆ NAIK" else "⬇ TURUN"
        // Di layar SensorScroll sendiri gestur hanya ditampilkan (untuk latihan)
        if (appVisible) {
            publish("Terbaca: $label")
            refreshDiag()
            return
        }
        buzz()
        val service = ScrollAccessibilityService.instance
        if (service == null) {
            fail("Aksesibilitas mati. Nyalakan lagi, lalu ketuk Mulai.")
            return
        }
        val accepted = service.swipe(next) { done ->
            if (done) {
                actions++
                swipeOk++
            } else {
                swipeFail++
            }
            refreshDiag()
        }
        if (!accepted) {
            swipeFail++
            refreshDiag()
        }
    }

    /** Telapak ditahan 1,5 detik terbaca: kembali ke Home lewat Aksesibilitas (thread utama). */
    private fun onHome() {
        // Di layar SensorScroll sendiri hanya latihan: tidak ada yang ditekan
        if (appVisible) {
            publish("Terbaca: ✋ HOME (di layar ini hanya latihan)")
            refreshDiag()
            return
        }
        val service = ScrollAccessibilityService.instance
        if (service == null) {
            fail("Aksesibilitas mati. Nyalakan lagi, lalu ketuk Mulai.")
            return
        }
        if (service.goHome()) {
            homeOk++
            actions++
            buzzDouble() // getar hanya bila perintah Home benar-benar diterima sistem
        } else {
            homeFail++
        }
        refreshDiag()
    }

    /** Jempol 1 detik terbaca: kirim Like sesuai aplikasi yang sedang terbuka (thread utama). */
    private fun onLike() {
        // Di layar SensorScroll sendiri hanya latihan: tidak ada yang diketuk
        if (appVisible) {
            publish("Terbaca: 👍 LIKE (di layar ini hanya latihan)")
            refreshDiag()
            return
        }
        val service = ScrollAccessibilityService.instance
        if (service == null) {
            fail("Aksesibilitas mati. Nyalakan lagi, lalu ketuk Mulai.")
            return
        }
        val start = service.like { done ->
            if (done) {
                likeOk++
                actions++
                buzzDouble() // getar hanya bila Like benar-benar terkirim
            } else {
                likeFail++
            }
            refreshDiag()
        }
        when (start) {
            ScrollAccessibilityService.LikeStart.STARTED -> Unit
            ScrollAccessibilityService.LikeStart.UNSUPPORTED_APP -> {
                likeSkipped++
                refreshDiag()
            }
            ScrollAccessibilityService.LikeStart.REJECTED -> {
                likeFail++
                refreshDiag()
            }
        }
    }

    /** Getar singkat: tanda gestur terbaca saat kamu sedang di aplikasi lain. */
    private fun buzz() {
        vibrate(VibrationEffect.createOneShot(35L, VibrationEffect.DEFAULT_AMPLITUDE))
    }

    /** Dua getaran pendek: tanda Like / Home berhasil (beda dari getar tunggal tanda scroll). */
    private fun buzzDouble() {
        vibrate(VibrationEffect.createWaveform(longArrayOf(0L, 40L, 60L, 40L), -1))
    }

    private fun vibrate(effect: VibrationEffect) {
        try {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                getSystemService(VibratorManager::class.java).defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                getSystemService(VIBRATOR_SERVICE) as Vibrator
            }
            vibrator.vibrate(effect)
        } catch (e: Exception) {
            // getar hanya bantuan; boleh gagal
        }
    }

    /** Kamera yang diam (tidak ada frame) dibuka ulang, mis. direbut aplikasi lain. */
    private fun checkCamera() {
        val cam = camera ?: return
        val pm = getSystemService(POWER_SERVICE) as PowerManager
        if (!pm.isInteractive) return
        val now = SystemClock.uptimeMillis()
        if (now - lastFrameMs > CAMERA_STALL_MS) {
            cameraRestarts++
            lastFrameMs = now
            cam.stop()
            cam.start()
        }
    }

    /** Ringkasan kondisi: dibaca dari notifikasi saat kamu di TikTok. */
    private fun refreshDiag() {
        if (!isRunning) return
        val now = SystemClock.uptimeMillis()
        val cameraText = when {
            frames == 0L -> "kamera: BELUM ADA GAMBAR"
            now - lastFrameMs > CAMERA_STALL_MS -> "kamera: MACET"
            cameraRestarts > 0 -> "kamera: ok (dibuka ulang ${cameraRestarts}x)"
            else -> "kamera: ok"
        }
        val handText = if (now - lastHandMs < 600L) "tangan: terlihat" else "tangan: tidak"
        if (now - fpsMark >= 3000L) {
            fpsValue = if (fpsMark == 0L) 0 else ((results - fpsCount) * 1000L / (now - fpsMark)).toInt()
            fpsMark = now
            fpsCount = results
        }
        val homeText = if (prefs.homeEnabled) "home: $homeOk • gagal: $homeFail" else "home: nonaktif"
        val calibText = if (calibrating) "kalibrasi: berjalan" else "kalibrasi: $calibInfo"
        val likeText = if (prefs.likeEnabled) {
            "like: $likeOk • gagal: $likeFail • app tak dikenal: $likeSkipped • app: " +
                (ScrollAccessibilityService.instance?.foregroundPackage ?: "belum terbaca")
        } else {
            "like: nonaktif"
        }
        val lightText = "cahaya: ${lightLabel(detector?.lightLevel ?: 128f)}"
        val text = "$cameraText • $handText • fps: $fpsValue • $lightText\ngestur: $gestures • swipe berhasil: $swipeOk • gagal: $swipeFail\n$likeText\n$homeText • ${silentStatus()}\n$calibText"
        diag = text
        onChange?.invoke()
        try {
            getSystemService(NotificationManager::class.java)
                .notify(NOTIFICATION_ID, buildNotification(text))
        } catch (e: Exception) {
            // notifikasi hanya informasi
        }
    }

    // ---------- HP tengkurap = Jangan Ganggu ----------

    /** Menyalakan/mematikan pembaca accelerometer sesuai tombol di layar utama. */
    private fun syncSilent() {
        if (prefs.silentEnabled) {
            if (faceDown != null || silentNoSensor) return
            val det = FaceDownDetector(this, ::onFaceDown)
            if (!det.isAvailable) {
                silentNoSensor = true
                return
            }
            det.start((getSystemService(POWER_SERVICE) as PowerManager).isInteractive)
            faceDown = det
        } else if (faceDown != null) {
            stopSilent()
        }
    }

    /** Berhenti membaca accelerometer; Jangan Ganggu yang kita nyalakan ikut dikembalikan. */
    private fun stopSilent() {
        faceDown?.stop()
        faceDown = null
        if (dndByUs) {
            try {
                restoreDnd(getSystemService(NotificationManager::class.java))
            } catch (e: SecurityException) {
                // izin dicabut; tidak ada yang bisa dilakukan
            }
        }
    }

    /** true = HP tengkurap (≥ 1 detik), false = sudah kembali normal. Thread utama. */
    private fun onFaceDown(down: Boolean) {
        val nm = getSystemService(NotificationManager::class.java)
        if (!nm.isNotificationPolicyAccessGranted) {
            refreshDiag()
            return
        }
        try {
            if (down) {
                // Jangan Ganggu yang sudah dinyalakan pengguna sendiri dibiarkan, dan tidak kita matikan nanti
                if (nm.currentInterruptionFilter == NotificationManager.INTERRUPTION_FILTER_ALL) {
                    nm.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_PRIORITY)
                    dndByUs = true
                }
            } else {
                restoreDnd(nm)
            }
        } catch (e: SecurityException) {
            // izin dicabut saat berjalan
        }
        refreshDiag()
    }

    /** Matikan Jangan Ganggu hanya bila kita yang menyalakan dan pengguna belum mengubahnya. */
    private fun restoreDnd(nm: NotificationManager) {
        if (!dndByUs) return
        dndByUs = false
        if (nm.currentInterruptionFilter == NotificationManager.INTERRUPTION_FILTER_PRIORITY) {
            nm.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_ALL)
        }
    }

    private fun silentStatus(): String {
        if (!prefs.silentEnabled) return "silent: nonaktif"
        return when {
            silentNoSensor -> "silent: HP tanpa accelerometer"
            !getSystemService(NotificationManager::class.java).isNotificationPolicyAccessGranted ->
                "silent: izin Jangan Ganggu belum diberikan"
            dndByUs -> "silent: AKTIF (HP tengkurap)"
            else -> "silent: siap"
        }
    }

    private fun checkThermal() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return
        val now = SystemClock.uptimeMillis()
        if (now - lastThermalCheckMs < 3000L) return
        lastThermalCheckMs = now
        val pm = getSystemService(POWER_SERVICE) as PowerManager
        if (pm.currentThermalStatus >= PowerManager.THERMAL_STATUS_SEVERE) {
            fail("Dihentikan otomatis: HP terlalu panas.", "OVERHEAT")
        }
    }

    private fun fail(message: String, reason: String = "ERROR") {
        stopReason = reason
        failure = message
        stopSelf()
    }

    override fun onDestroy() {
        mainHandler.removeCallbacks(watchdog)
        unregisterReceiver(screenReceiver)
        calibrating = false
        calibrator = null
        calibInfo = ""
        recognizer = null
        pose = null
        thumb = null
        palmHold = null
        stopSilent()
        camera?.stop()
        camera?.shutdown()
        camera = null
        detector?.close()
        detector = null

        session?.let {
            val done = it.copy(
                endedAt = System.currentTimeMillis(),
                stopReason = stopReason,
                gesturesDetected = gestures,
                actionsExecuted = actions
            )
            val context = applicationContext
            CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                AppDatabase.get(context).usageSessionDao().update(done)
            }
        }
        isRunning = false
        diag = ""
        publish(failure ?: "Berhenti.")
        failure = null
        super.onDestroy()
    }

    private fun buildNotification(detail: String = "Ayunkan telapak tangan untuk scroll"): Notification {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            getSystemService(NotificationManager::class.java).createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "Kamera aktif", NotificationManager.IMPORTANCE_LOW)
            )
        }
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
        )
        val stop = PendingIntent.getService(
            this, 1, Intent(this, GestureService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("SensorScroll: kamera aktif")
            .setContentText(detail.lineSequence().first())
            .setStyle(NotificationCompat.BigTextStyle().bigText(detail))
            .setOnlyAlertOnce(true)
            .setContentIntent(open)
            .addAction(0, "Berhenti", stop)
            .setOngoing(true)
            .build()
    }

    companion object {
        private const val ACTION_STOP = "com.sensorscroll.app.STOP"
        private const val CHANNEL_ID = "camera"
        private const val NOTIFICATION_ID = 1
        private val PALM_INDICES = intArrayOf(0, 5, 9, 13, 17)
        private const val WATCHDOG_MS = 1500L
        private const val GLOBAL_COOLDOWN_MS = 500L
        private const val CAMERA_STALL_MS = 4000L
        private const val CALIBRATION_TIMEOUT_MS = 12000L

        /** Semua variabel di bawah hanya diakses dari thread utama. */
        var isRunning = false
            private set
        var message = ""
            private set
        var appVisible = false
        var diag = ""
            private set
        var onChange: (() -> Unit)? = null
        private var failure: String? = null

        private fun publish(text: String) {
            message = text
            onChange?.invoke()
        }

        fun start(context: Context) {
            ContextCompat.startForegroundService(context, Intent(context, GestureService::class.java))
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, GestureService::class.java))
        }
    }
}
