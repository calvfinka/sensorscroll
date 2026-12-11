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
import com.sensorscroll.app.gesture.GestureConfig
import com.sensorscroll.app.gesture.GestureType
import com.sensorscroll.app.gesture.PalmGestureRecognizer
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
    @Volatile private var detector: HandDetector? = null
    private var camera: CameraRunner? = null
    private var session: UsageSession? = null
    private var gestures = 0
    private var actions = 0
    private var lastThermalCheckMs = 0L
    private var stopReason = "USER"

    /** Layar mati: kamera dilepas untuk hemat baterai. Layar nyala: dibuka lagi. */
    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                Intent.ACTION_SCREEN_OFF -> camera?.stop()
                Intent.ACTION_SCREEN_ON -> camera?.start()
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
        publish("Aktif. Buka TikTok/Reels, lalu ayunkan telapak tangan.")
        lifecycleScope.launch { startDetection() }
        return START_NOT_STICKY
    }

    private suspend fun startDetection() {
        try {
            val db = AppDatabase.get(applicationContext)
            val config = withContext(Dispatchers.IO) {
                val up = db.gestureMappingDao().byType(GestureType.PALM_MOVE_UP.name)
                val cal = db.calibrationDao().active()
                val newSession = UsageSession(
                    startedAt = System.currentTimeMillis(),
                    calibrationProfileId = cal?.id
                )
                session = newSession.copy(id = db.usageSessionDao().insert(newSession))
                val base = GestureConfig()
                base.copy(
                    moveThreshold = cal?.palmMoveThreshold ?: base.moveThreshold,
                    holdMs = cal?.palmHoldMs?.toLong() ?: base.holdMs,
                    minConfidence = up?.minConfidence ?: base.minConfidence,
                    minStableFrames = up?.minStableFrames ?: base.minStableFrames,
                    cooldownMs = up?.cooldownMs?.toLong() ?: base.cooldownMs
                )
            }

            val det = HandDetector(applicationContext, config.minConfidence, ::onHandResult) {
                ContextCompat.getMainExecutor(this).execute { fail("Kesalahan deteksi: $it") }
            }
            det.start()
            detector = det
            recognizer = PalmGestureRecognizer(config)

            val cam = CameraRunner(
                context = this,
                owner = this,
                targetFps = config.targetFps,
                onFrame = { proxy ->
                    val d = detector
                    if (d != null) d.detect(proxy) else proxy.close()
                },
                onError = { fail("Kamera bermasalah: $it") }
            )
            camera = cam
            // Jika layar mati saat persiapan, kamera dibuka oleh screenReceiver
            if ((getSystemService(POWER_SERVICE) as PowerManager).isInteractive) cam.start()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            fail("Gagal memulai: ${e.message}")
        }
    }

    /** Dipanggil dari thread MediaPipe. */
    private fun onHandResult(result: HandLandmarkerResult) {
        val rec = recognizer ?: return
        val hand = result.landmarks().firstOrNull()
        val out = if (hand == null || hand.size < 21) {
            rec.onNoHand(result.timestampMs())
        } else {
            var sum = 0f
            for (i in PALM_INDICES) sum += hand[i].y()
            rec.onHand(result.timestampMs(), sum / PALM_INDICES.size)
        }
        val gesture = out.gesture
        ContextCompat.getMainExecutor(this).execute {
            if (recognizer == null) return@execute
            checkThermal()
            if (gesture != null) onGesture(gesture)
        }
    }

    private fun onGesture(gesture: GestureType) {
        gestures++
        val next = gesture == GestureType.PALM_MOVE_UP
        val label = if (next) "⬆ NAIK" else "⬇ TURUN"
        // Di layar SensorScroll sendiri gestur hanya ditampilkan (untuk latihan)
        if (appVisible) {
            publish("Terbaca: $label")
            return
        }
        val service = ScrollAccessibilityService.instance
        if (service == null) {
            fail("Aksesibilitas mati. Nyalakan lagi, lalu ketuk Mulai.")
        } else if (service.swipe(next)) {
            actions++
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
        unregisterReceiver(screenReceiver)
        recognizer = null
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
        publish(failure ?: "Berhenti.")
        failure = null
        super.onDestroy()
    }

    private fun buildNotification(): Notification {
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
            .setContentText("Ayunkan telapak tangan untuk scroll")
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

        /** Semua variabel di bawah hanya diakses dari thread utama. */
        var isRunning = false
            private set
        var message = ""
            private set
        var appVisible = false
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
