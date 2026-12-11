package com.sensorscroll.app

import android.Manifest
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.lifecycleScope
import com.google.mediapipe.tasks.components.containers.NormalizedLandmark
import com.google.mediapipe.tasks.vision.handlandmarker.HandLandmarkerResult
import com.sensorscroll.app.camera.CameraRunner
import com.sensorscroll.app.data.AppDatabase
import com.sensorscroll.app.data.UsageSession
import com.sensorscroll.app.databinding.ActivityMainBinding
import com.sensorscroll.app.detection.HandDetector
import com.sensorscroll.app.gesture.GestureConfig
import com.sensorscroll.app.gesture.GestureType
import com.sensorscroll.app.gesture.PalmGestureRecognizer
import com.sensorscroll.app.gesture.RecognizerOutput
import com.sensorscroll.app.scroll.ScrollAccessibilityService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import java.util.concurrent.atomic.AtomicInteger

/**
 * Layar uji Fase 1: kamera depan membaca gerakan telapak tangan,
 * lalu menampilkan "NAIK" atau "TURUN" di layar.
 * Fase 2 bagian 1: tombol "Uji swipe" untuk mencoba Accessibility Service di aplikasi lain.
 */
class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding

    private val uiHandler = Handler(Looper.getMainLooper())
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile private var running = false
    @Volatile private var recognizer: PalmGestureRecognizer? = null
    @Volatile private var detector: HandDetector? = null
    private var camera: CameraRunner? = null
    private var session: UsageSession? = null
    private var startedAtMs = 0L

    private val gestureCount = AtomicInteger(0)
    private val frameCount = AtomicInteger(0)
    private val falseTriggerCount = AtomicInteger(0)
    @Volatile private var maxThermal = 0
    @Volatile private var lastThermalCheckMs = 0L

    private var accessWasConnected = false

    private val clearGestureText = Runnable { binding.gestureText.text = "" }

    private val cameraPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) {
                startDetection()
            } else {
                setStatus("Izin kamera ditolak. Tanpa kamera, gerakan tangan tidak bisa dibaca.")
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        // Android 15 menampilkan aplikasi sampai ke bawah status bar; beri ruang secukupnya.
        ViewCompat.setOnApplyWindowInsetsListener(binding.rootLayout) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }

        binding.startButton.setOnClickListener { onStartClicked() }
        binding.stopButton.setOnClickListener { stopDetection("USER") }
        binding.falseTriggerButton.setOnClickListener {
            falseTriggerCount.incrementAndGet()
            Toast.makeText(this, "Ditandai sebagai salah trigger", Toast.LENGTH_SHORT).show()
            updateStats()
        }
        binding.swipeTestButton.setOnClickListener { onSwipeTestClicked() }
        binding.restrictedButton.setOnClickListener { openAppInfo() }
        binding.batteryButton.setOnClickListener { openBatterySettings() }

        setStatus("Siap. Ketuk Mulai, lalu gerakkan telapak tangan ke atas atau ke bawah.")
        updateButtons()
        updateStats()
    }

    override fun onResume() {
        super.onResume()
        val wasConnected = accessWasConnected
        updateAccessibilityUi()
        // Pengguna baru saja menyalakan layanan lalu kembali ke aplikasi
        if (!wasConnected && accessWasConnected) {
            Toast.makeText(this, "Aksesibilitas aktif ✓", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onStop() {
        super.onStop()
        // Fase 1 belum punya layanan latar belakang, jadi berhenti saat aplikasi ditinggalkan.
        stopDetection("USER")
    }

    override fun onDestroy() {
        super.onDestroy()
        uiHandler.removeCallbacksAndMessages(null)
    }

    // ---------------------------------------------------------------------
    // Mulai / berhenti
    // ---------------------------------------------------------------------

    private fun onStartClicked() {
        if (running) return
        val granted = ContextCompat.checkSelfPermission(
            this, Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) startDetection() else cameraPermission.launch(Manifest.permission.CAMERA)
    }

    private fun startDetection() {
        if (running) return
        running = true
        gestureCount.set(0)
        frameCount.set(0)
        falseTriggerCount.set(0)
        maxThermal = 0
        lastThermalCheckMs = 0L
        updateButtons()
        updateStats()
        setStatus("Menyiapkan…")

        lifecycleScope.launch {
            val db = AppDatabase.get(applicationContext)
            val loaded = withContext(Dispatchers.IO) { loadConfig(db) }

            val startedAt = System.currentTimeMillis()
            val newSession = UsageSession(
                startedAt = startedAt,
                batteryStartPct = batteryPct(),
                calibrationProfileId = loaded.calibrationId
            )
            val sessionId = withContext(Dispatchers.IO) { db.usageSessionDao().insert(newSession) }
            val savedSession = newSession.copy(id = sessionId)

            // Pengguna menekan Berhenti saat masih menyiapkan
            if (!running) {
                ioScope.launch {
                    db.usageSessionDao().update(
                        savedSession.copy(endedAt = System.currentTimeMillis(), stopReason = "USER")
                    )
                }
                return@launch
            }

            session = savedSession
            startedAtMs = startedAt

            val det = HandDetector(
                applicationContext,
                loaded.config.minConfidence,
                ::onHandResult,
                ::onDetectorError
            )
            try {
                det.start()
            } catch (e: Exception) {
                stopDetection("ERROR", "Gagal memuat model deteksi tangan: ${e.message}")
                return@launch
            }

            recognizer = PalmGestureRecognizer(loaded.config)
            detector = det
            val cam = CameraRunner(
                activity = this@MainActivity,
                previewView = binding.previewView,
                targetFps = loaded.config.targetFps,
                onFrame = { proxy ->
                    val d = detector
                    if (d != null) d.detect(proxy) else proxy.close()
                },
                onError = { msg ->
                    runOnUiThread { stopDetection("ERROR", "Kamera bermasalah: $msg") }
                }
            )
            camera = cam
            cam.start()
            setStatus("Berjalan. Gerakkan telapak tangan ke atas atau ke bawah di depan kamera.")
        }
    }

    private fun stopDetection(reason: String, message: String? = null) {
        if (!running) return
        running = false
        recognizer = null

        camera?.stop()
        camera?.shutdown()
        camera = null
        detector?.close()
        detector = null

        val s = session
        session = null
        if (s != null) {
            val endedAt = System.currentTimeMillis()
            val seconds = (endedAt - startedAtMs) / 1000.0
            val avgFps = if (seconds > 0) (frameCount.get() / seconds).toFloat() else null
            val updated = s.copy(
                endedAt = endedAt,
                stopReason = reason,
                gesturesDetected = gestureCount.get(),
                actionsExecuted = 0, // Fase 1 belum menjalankan aksi ke aplikasi lain
                falseTriggerMarked = falseTriggerCount.get(),
                avgFps = avgFps,
                batteryEndPct = batteryPct(),
                maxThermalStatus = maxThermal
            )
            ioScope.launch {
                AppDatabase.get(applicationContext).usageSessionDao().update(updated)
            }
        }

        updateButtons()
        setStatus(message ?: "Berhenti.")
    }

    // ---------------------------------------------------------------------
    // Fase 2 bagian 1: uji swipe (tanpa kamera)
    // ---------------------------------------------------------------------

    private fun onSwipeTestClicked() {
        val service = ScrollAccessibilityService.instance
        if (service == null) {
            Toast.makeText(
                this,
                "Aktifkan \"SensorScroll – Swipe tangan\" di Aplikasi terinstal",
                Toast.LENGTH_LONG
            ).show()
            openAccessibilitySettings()
            return
        }
        service.runSwipeTest()
        Toast.makeText(
            this,
            "Buka TikTok/Reels sekarang. Swipe mulai dalam 5 detik.",
            Toast.LENGTH_LONG
        ).show()
        // Kembali ke layar utama supaya pengguna bisa membuka aplikasi video
        moveTaskToBack(true)
    }

    /** Membuka setelan Aksesibilitas; di sebagian HP, layanan SensorScroll langsung disorot. */
    private fun openAccessibilitySettings() {
        val component = ComponentName(this, ScrollAccessibilityService::class.java).flattenToString()
        val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
            putExtra(EXTRA_FRAGMENT_ARG_KEY, component)
            putExtra(EXTRA_SHOW_FRAGMENT_ARGS, Bundle().apply { putString(EXTRA_FRAGMENT_ARG_KEY, component) })
        }
        try {
            startActivity(intent)
        } catch (e: Exception) {
            Toast.makeText(this, "Buka Pengaturan → Aksesibilitas secara manual", Toast.LENGTH_LONG).show()
        }
    }

    /** Halaman Info aplikasi; di sinilah menu ⋮ → "Izinkan setelan terbatas" berada. */
    private fun openAppInfo() {
        Toast.makeText(
            this,
            "Ketuk ⋮ di kanan atas → Izinkan setelan terbatas",
            Toast.LENGTH_LONG
        ).show()
        try {
            startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName"))
            )
        } catch (e: Exception) {
            Toast.makeText(this, "Buka Pengaturan → Aplikasi → SensorScroll", Toast.LENGTH_LONG).show()
        }
    }

    /** Daftar pengecualian baterai, agar sistem tidak mematikan layanan di latar belakang. */
    private fun openBatterySettings() {
        Toast.makeText(
            this,
            "Cari SensorScroll → pilih Tidak dibatasi / Jangan optimalkan",
            Toast.LENGTH_LONG
        ).show()
        try {
            startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
        } catch (e: Exception) {
            openAppInfo()
        }
    }

    private fun isBatteryUnrestricted(): Boolean {
        val pm = getSystemService(POWER_SERVICE) as PowerManager
        return pm.isIgnoringBatteryOptimizations(packageName)
    }

    private fun updateAccessibilityUi() {
        val connected = ScrollAccessibilityService.instance != null
        val enabled = ScrollAccessibilityService.isEnabledInSettings(this)
        accessWasConnected = connected
        binding.accessText.text = when {
            connected -> "Aksesibilitas: aktif ✓"
            enabled -> "Aksesibilitas: dinyalakan tapi belum tersambung. Matikan lalu nyalakan lagi."
            else -> "Aksesibilitas: belum aktif. Ketuk tombol di bawah. Jika dikunci/abu-abu, ketuk \"Setelan terbatas\" dulu."
        }
        binding.batteryText.text =
            if (isBatteryUnrestricted()) "Baterai: tidak dibatasi ✓"
            else "Baterai: masih dioptimalkan. Ketuk \"Baterai\" agar layanan tidak dimatikan sistem."
        binding.swipeTestButton.text =
            if (connected) "Uji swipe (mulai 5 detik lagi)" else "Aktifkan Aksesibilitas"
    }

    // ---------------------------------------------------------------------
    // Hasil deteksi (dipanggil dari thread MediaPipe)
    // ---------------------------------------------------------------------

    private fun onHandResult(result: HandLandmarkerResult) {
        if (!running) return
        val rec = recognizer ?: return
        frameCount.incrementAndGet()

        val t = result.timestampMs()
        val hand = result.landmarks().firstOrNull()
        val out = if (hand == null || hand.size < LANDMARK_COUNT) {
            rec.onNoHand(t)
        } else {
            rec.onHand(t, palmCenterY(hand))
        }
        if (out.gesture != null) gestureCount.incrementAndGet()

        checkThermal()

        runOnUiThread {
            if (!running) return@runOnUiThread
            updateDebug(out)
            out.gesture?.let { showGesture(it) }
            updateStats()
        }
    }

    private fun onDetectorError(message: String) {
        runOnUiThread { stopDetection("ERROR", "Kesalahan deteksi: $message") }
    }

    /** Posisi vertikal pusat telapak: rata-rata pergelangan dan pangkal keempat jari. */
    private fun palmCenterY(hand: List<NormalizedLandmark>): Float {
        var sum = 0f
        for (i in PALM_INDICES) sum += hand[i].y()
        return sum / PALM_INDICES.size
    }

    private fun checkThermal() {
        val now = SystemClock.uptimeMillis()
        if (now - lastThermalCheckMs < THERMAL_CHECK_INTERVAL_MS) return
        lastThermalCheckMs = now
        val status = thermalStatus()
        if (status > maxThermal) maxThermal = status
        if (status >= THERMAL_STOP_LEVEL) {
            runOnUiThread { stopDetection("OVERHEAT", "Dihentikan otomatis: HP terlalu panas.") }
        }
    }

    // ---------------------------------------------------------------------
    // Konfigurasi dari database
    // ---------------------------------------------------------------------

    private class LoadedConfig(val config: GestureConfig, val calibrationId: Long?)

    private suspend fun loadConfig(db: AppDatabase): LoadedConfig {
        val up = db.gestureMappingDao().byType(GestureType.PALM_MOVE_UP.name)
        val calibration = db.calibrationDao().active()
        val base = GestureConfig()
        val config = base.copy(
            moveThreshold = calibration?.palmMoveThreshold ?: base.moveThreshold,
            holdMs = calibration?.palmHoldMs?.toLong() ?: base.holdMs,
            minConfidence = up?.minConfidence ?: base.minConfidence,
            minStableFrames = up?.minStableFrames ?: base.minStableFrames,
            cooldownMs = up?.cooldownMs?.toLong() ?: base.cooldownMs
        )
        return LoadedConfig(config, calibration?.id)
    }

    // ---------------------------------------------------------------------
    // Info perangkat
    // ---------------------------------------------------------------------

    private fun batteryPct(): Int? {
        val bm = getSystemService(BATTERY_SERVICE) as BatteryManager
        val value = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
        return if (value in 0..100) value else null
    }

    private fun thermalStatus(): Int {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return 0
        val pm = getSystemService(POWER_SERVICE) as PowerManager
        return pm.currentThermalStatus
    }

    // ---------------------------------------------------------------------
    // Tampilan
    // ---------------------------------------------------------------------

    private fun setStatus(text: String) {
        binding.statusText.text = text
    }

    private fun updateButtons() {
        binding.startButton.isEnabled = !running
        binding.stopButton.isEnabled = running
        binding.falseTriggerButton.isEnabled = running
    }

    private fun updateStats() {
        binding.statsText.text =
            "Gestur terdeteksi: ${gestureCount.get()}  |  Salah trigger: ${falseTriggerCount.get()}"
    }

    private fun updateDebug(out: RecognizerOutput) {
        val hand = if (out.handVisible) "ya" else "tidak"
        binding.debugText.text = String.format(
            Locale.US,
            "Tangan: %s | gerak: %+.2f | streak: %d | %s",
            hand, out.dy, out.streak, out.note ?: "-"
        )
    }

    private fun showGesture(gesture: GestureType) {
        binding.gestureText.text = when (gesture) {
            GestureType.PALM_MOVE_UP -> "⬆ NAIK"
            GestureType.PALM_MOVE_DOWN -> "⬇ TURUN"
        }
        uiHandler.removeCallbacks(clearGestureText)
        uiHandler.postDelayed(clearGestureText, GESTURE_TEXT_MS)
    }

    private companion object {
        const val LANDMARK_COUNT = 21
        /** Pergelangan (0) dan pangkal jari telunjuk, tengah, manis, kelingking. */
        val PALM_INDICES = intArrayOf(0, 5, 9, 13, 17)
        const val THERMAL_STOP_LEVEL = 3 // THERMAL_STATUS_SEVERE
        const val THERMAL_CHECK_INTERVAL_MS = 3000L
        const val GESTURE_TEXT_MS = 800L
        const val EXTRA_FRAGMENT_ARG_KEY = ":settings:fragment_args_key"
        const val EXTRA_SHOW_FRAGMENT_ARGS = ":settings:show_fragment_args"
    }
}
