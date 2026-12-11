package com.sensorscroll.app

import android.Manifest
import android.content.ComponentName
import android.content.Intent
import android.app.NotificationManager
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.view.View
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.sensorscroll.app.databinding.ActivityMainBinding
import com.sensorscroll.app.databinding.ItemStepBinding
import com.sensorscroll.app.prefs.AppPrefs
import com.sensorscroll.app.scroll.ScrollAccessibilityService
import com.sensorscroll.app.service.GestureService

/**
 * Pemasangan 3 langkah: Kamera → Aksesibilitas → Baterai (opsional), lalu kartu Mulai.
 * Hanya langkah aktif yang terbuka. Layar memeriksa ulang status setiap onResume,
 * jadi cukup kembali ke aplikasi setelah dari setelan sistem. Tanpa animasi/gambar berat.
 */
class MainActivity : AppCompatActivity() {

    private lateinit var b: ActivityMainBinding
    private val prefs by lazy { AppPrefs(this) }

    private val permissions =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
            if (!hasCamera() && !shouldShowRequestPermissionRationale(Manifest.permission.CAMERA)) {
                // Ditolak dengan "jangan tanya lagi": hanya bisa diizinkan lewat Info aplikasi
                Toast.makeText(this, "Ketuk Izin → Kamera → Izinkan", Toast.LENGTH_LONG).show()
                openAppInfo()
            }
            render()
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Pertama kali dibuka: tampilkan onboarding dulu (sekali saja), lalu kembali ke sini
        if (!prefs.onboardingDone) {
            startActivity(Intent(this, OnboardingActivity::class.java))
            finish()
            return
        }

        b = ActivityMainBinding.inflate(layoutInflater)
        setContentView(b.root)

        ViewCompat.setOnApplyWindowInsetsListener(b.rootLayout) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }

        b.step1.title.text = "Izinkan kamera"
        b.step2.title.text = "Nyalakan aksesibilitas"
        b.step3.title.text = "Hemat baterai (disarankan)"
        b.step1.badge.text = "1"
        b.step2.badge.text = "2"
        b.step3.badge.text = "3"

        b.step1.desc.text =
            "Kamera depan dipakai untuk melihat gestur tanganmu. Gambar diproses langsung di HP, " +
                "tidak disimpan dan tidak dikirim ke mana pun."
        b.step1.action.text = "Izinkan kamera"
        b.step1.action.setOnClickListener { askCameraAndNotif() }

        b.step2.desc.text =
            "Supaya SensorScroll bisa menggeser layar TikTok/Reels/Shorts. Tidak membaca isi layar, " +
                "pesan, atau kata sandi.\n\n" +
                "Di layar berikutnya:\n" +
                "1. Ketuk Aplikasi terinstal\n" +
                "2. Pilih SensorScroll\n" +
                "3. Nyalakan → Izinkan\n\n" +
                "Setelah menyala, aplikasi ini otomatis terbuka lagi."
        b.step2.action.text = "Buka setelan aksesibilitas"
        b.step2.action.setOnClickListener { openAccessibility() }
        b.restrictedButton.setOnClickListener { openAppInfo() }

        b.step3.desc.text =
            "Biar Android tidak mematikan SensorScroll saat kamera jalan lama. " +
                "Pilih Semua aplikasi → SensorScroll → Jangan optimalkan.\n\n" +
                "Boleh dilewati. Kalau sering berhenti sendiri, tambahkan juga di " +
                "Baterai → Batas penggunaan di latar belakang → Aplikasi yang tidak pernah tidur."
        b.step3.action.text = "Atur baterai"
        b.step3.action.setOnClickListener { openBattery() }

        b.mainButton.setOnClickListener {
            if (GestureService.isRunning) GestureService.stop(this) else onStartClicked()
        }

        b.modeGroup.check(
            when (prefs.gestureMode) {
                AppPrefs.MODE_FINGER -> R.id.modeFinger
                AppPrefs.MODE_PALM -> R.id.modePalm
                else -> R.id.modeBoth
            }
        )
        b.modeGroup.setOnCheckedChangeListener { _, id ->
            prefs.gestureMode = when (id) {
                R.id.modeFinger -> AppPrefs.MODE_FINGER
                R.id.modePalm -> AppPrefs.MODE_PALM
                else -> AppPrefs.MODE_BOTH
            }
            if (GestureService.isRunning) {
                Toast.makeText(this, "Berlaku saat Mulai berikutnya", Toast.LENGTH_SHORT).show()
            }
        }

        b.sensGroup.check(
            when (prefs.sensitivity) {
                AppPrefs.SENS_LOW -> R.id.sensLow
                AppPrefs.SENS_HIGH -> R.id.sensHigh
                else -> R.id.sensMid
            }
        )
        b.sensGroup.setOnCheckedChangeListener { _, id ->
            prefs.sensitivity = when (id) {
                R.id.sensLow -> AppPrefs.SENS_LOW
                R.id.sensHigh -> AppPrefs.SENS_HIGH
                else -> AppPrefs.SENS_MID
            }
            if (GestureService.isRunning) {
                Toast.makeText(this, "Berlaku saat Mulai berikutnya", Toast.LENGTH_SHORT).show()
            }
        }

        // Tombol on/off Like: disimpan di AppPrefs dan dibaca layanan langsung, jadi berlaku seketika
        b.likeSwitch.isChecked = prefs.likeEnabled
        b.likeSwitch.setOnCheckedChangeListener { _, on -> prefs.likeEnabled = on }

        // Tombol on/off Home: dibaca layanan langsung, berlaku seketika
        b.homeSwitch.isChecked = prefs.homeEnabled
        b.homeSwitch.setOnCheckedChangeListener { _, on -> prefs.homeEnabled = on }

        // Tombol on/off Jangan Ganggu: layanan memeriksanya tiap ±1,5 detik
        b.silentSwitch.isChecked = prefs.silentEnabled
        b.silentSwitch.setOnCheckedChangeListener { _, on ->
            prefs.silentEnabled = on
            render()
        }
        b.silentPermHint.setOnClickListener { openDndAccess() }

        b.installHelpButton.setOnClickListener { showInstallHelp() }
    }

    override fun onResume() {
        super.onResume()
        if (!::b.isInitialized) return
        GestureService.appVisible = true
        GestureService.onChange = ::render
        render()
    }

    override fun onPause() {
        super.onPause()
        if (!::b.isInitialized) return
        GestureService.appVisible = false
        GestureService.onChange = null
    }

    // ---------- Status ----------

    private fun hasCamera() = has(Manifest.permission.CAMERA)

    private fun has(permission: String) =
        ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED

    private fun a11yConnected() = ScrollAccessibilityService.instance != null

    private fun a11yEnabled() =
        a11yConnected() || ScrollAccessibilityService.isEnabledInSettings(this)

    private fun dndGranted(): Boolean =
        getSystemService(NotificationManager::class.java).isNotificationPolicyAccessGranted

    private fun batteryOk(): Boolean {
        val pm = getSystemService(POWER_SERVICE) as PowerManager
        return pm.isIgnoringBatteryOptimizations(packageName)
    }

    // ---------- Aksi ----------

    private fun askCameraAndNotif() {
        val needed = mutableListOf<String>()
        if (!hasCamera()) needed += Manifest.permission.CAMERA
        if (Build.VERSION.SDK_INT >= 33 && !has(Manifest.permission.POST_NOTIFICATIONS)) {
            needed += Manifest.permission.POST_NOTIFICATIONS
        }
        if (needed.isNotEmpty()) permissions.launch(needed.toTypedArray())
    }

    private fun openAccessibility() {
        prefs.awaitingAccessibility = true
        // Sorot SensorScroll di daftar (didukung sebagian HP; aman diabaikan bila tidak)
        val me = ComponentName(this, ScrollAccessibilityService::class.java).flattenToString()
        val args = Bundle().apply { putString(KEY_FRAGMENT_ARG, me) }
        val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
            .putExtra(KEY_FRAGMENT_ARG, me)
            .putExtra(KEY_SHOW_ARGS, args)
        try {
            startActivity(intent)
        } catch (e: Exception) {
            Toast.makeText(this, "Buka Pengaturan → Aksesibilitas", Toast.LENGTH_LONG).show()
        }
    }

    private fun openDndAccess() {
        try {
            startActivity(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
        } catch (e: Exception) {
            Toast.makeText(this, "Buka Pengaturan → Notifikasi → Jangan ganggu → Izin aplikasi", Toast.LENGTH_LONG).show()
        }
    }

    /** Ditawarkan SEKALI saja, saat pemasangan selesai dan fitur tengkurap menyala. */
    private fun askDndOnce() {
        prefs.dndAsked = true
        if (isFinishing || isDestroyed) return
        AlertDialog.Builder(this)
            .setTitle("Izin Jangan Ganggu")
            .setMessage(
                "Supaya HP bisa masuk mode Jangan Ganggu sendiri saat ditengkurapkan, Android " +
                    "meminta izin khusus.\n\n" +
                    "Di layar berikutnya: pilih SensorScroll → Izinkan.\n\n" +
                    "Izin ini hanya untuk menyalakan dan mematikan Jangan Ganggu. SensorScroll " +
                    "tidak membaca notifikasi atau pesanmu. Pertanyaan ini hanya muncul sekali."
            )
            .setPositiveButton("Buka setelan") { _, _ -> openDndAccess() }
            .setNegativeButton("Nanti", null)
            .show()
    }

    private fun openAppInfo() {
        try {
            startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName"))
            )
        } catch (e: Exception) {
            Toast.makeText(this, "Buka Pengaturan → Aplikasi → SensorScroll", Toast.LENGTH_LONG).show()
        }
    }

    private fun openBattery() {
        try {
            startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
        } catch (e: Exception) {
            openAppInfo()
        }
    }

    private fun onStartClicked() {
        when {
            !hasCamera() -> askCameraAndNotif()
            !a11yConnected() -> openAccessibility()
            else -> GestureService.start(this)
        }
    }

    private fun showInstallHelp() {
        AlertDialog.Builder(this)
            .setTitle("Pasang atau perbarui APK")
            .setMessage(
                "• Play Protect muncul “Aplikasi tidak dikenal”? Ketuk Detail → Tetap instal " +
                    "(jangan Batal).\n\n" +
                    "• Pemasangan diblokir di Samsung? Matikan Auto Blocker sebentar: Pengaturan → " +
                    "Keamanan dan privasi → Auto Blocker. Nyalakan lagi setelah selesai.\n\n" +
                    "• Diminta “Izinkan dari sumber ini”? Nyalakan untuk Chrome / Berkas Saya.\n\n" +
                    "• Pasang APK baru langsung menimpa yang lama, jangan dicopot, agar izin " +
                    "aksesibilitas tidak hilang."
            )
            .setPositiveButton("Mengerti", null)
            .show()
    }

    // ---------- Tampilan ----------

    private fun render() {
        val camOk = hasCamera()
        val a11yOk = a11yEnabled()
        val connected = a11yConnected()
        val batOk = batteryOk()
        val running = GestureService.isRunning
        val ready = camOk && connected

        // Sudah nyala di setelan = tidak lagi menunggu
        if (connected) prefs.awaitingAccessibility = false

        // Langkah aktif = langkah wajib pertama yang belum selesai
        val current = when {
            !camOk -> 1
            !a11yOk -> 2
            else -> 0
        }
        val doneCount = (if (camOk) 1 else 0) + (if (a11yOk) 1 else 0)
        b.progressText.text = when {
            ready && running -> "Aktif. Buka TikTok / Reels / Shorts dan coba gestur."
            ready -> "Siap dipakai."
            else -> "Langkah ${current.coerceAtLeast(1)} dari 2 · $doneCount selesai"
        }

        bindStep(b.step1, camOk, current == 1, if (camOk) "✓ Siap" else "Perlu")
        val a11yState = when {
            connected -> "✓ Siap"
            a11yOk -> "Menyambung…"
            else -> "Perlu"
        }
        bindStep(b.step2, connected, current == 2, a11yState)
        if (a11yOk && !connected) {
            b.step2.state.setTextColor(ContextCompat.getColor(this, R.color.warn))
        }
        // Langkah 3 opsional: terbuka hanya setelah dua langkah wajib selesai
        bindStep(b.step3, batOk, ready && !batOk, if (batOk) "✓ Siap" else "Opsional")

        // Bantuan "setelan terbatas" muncul otomatis setelah pengguna mencoba tapi belum berhasil
        b.restrictedHelp.visibility =
            if (Build.VERSION.SDK_INT >= 33 && camOk && !a11yOk && prefs.awaitingAccessibility) {
                View.VISIBLE
            } else {
                View.GONE
            }

        b.startCard.visibility = if (ready) View.VISIBLE else View.GONE
        if (ready) renderStart(running)

        // Peringatan izin Jangan Ganggu hanya tampil bila fitur menyala tapi izin belum ada
        val dndOk = dndGranted()
        b.silentPermHint.visibility =
            if (ready && prefs.silentEnabled && !dndOk) View.VISIBLE else View.GONE
        if (ready && prefs.silentEnabled && !dndOk && !prefs.dndAsked) askDndOnce()
    }

    private fun bindStep(s: ItemStepBinding, done: Boolean, active: Boolean, state: String) {
        s.state.text = state
        s.state.setTextColor(
            ContextCompat.getColor(this, if (done) R.color.ok else R.color.muted)
        )
        s.badge.setBackgroundResource(
            when {
                done -> R.drawable.bg_badge_done
                active -> R.drawable.bg_badge
                else -> R.drawable.bg_badge_idle
            }
        )
        if (done) s.badge.text = "✓"
        s.root.setBackgroundResource(if (active) R.drawable.bg_card_active else R.drawable.bg_card)
        s.body.visibility = if (active) View.VISIBLE else View.GONE
    }

    private fun renderStart(running: Boolean) {
        val base = GestureService.message.ifEmpty {
            "Ketuk Mulai, lalu buka TikTok / Reels / Shorts. Telunjuk untuk scroll, jempol 1 detik untuk Like, telapak ditahan 1,5 detik untuk Home."
        }
        val text =
            if (running && GestureService.diag.isNotEmpty()) "$base\n\n${GestureService.diag}" else base
        if (b.statusText.text.toString() != text) b.statusText.text = text

        val label = if (running) "Berhenti" else "Mulai"
        if (b.mainButton.text.toString() != label) {
            b.mainButton.text = label
            val color = if (running) R.color.danger else R.color.accent
            b.mainButton.backgroundTintList =
                ColorStateList.valueOf(ContextCompat.getColor(this, color))
        }
    }

    private companion object {
        const val KEY_FRAGMENT_ARG = ":settings:fragment_args_key"
        const val KEY_SHOW_ARGS = ":settings:show_fragment_args"
    }
}
