package com.sensorscroll.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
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
import com.sensorscroll.app.scroll.ScrollAccessibilityService
import com.sensorscroll.app.service.GestureService

/** Satu tombol: Mulai / Berhenti. Izin yang belum ada diminta saat dibutuhkan. */
class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding

    private val permissions =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
            // Notifikasi boleh ditolak; hanya kamera yang wajib
            if (has(Manifest.permission.CAMERA)) {
                continueStart()
            } else {
                binding.statusText.text =
                    "Izin kamera ditolak. Ketuk Mulai lagi, atau izinkan lewat Info aplikasi."
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        ViewCompat.setOnApplyWindowInsetsListener(binding.rootLayout) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }

        binding.mainButton.setOnClickListener {
            if (GestureService.isRunning) GestureService.stop(this) else onStartClicked()
        }
        binding.helpButton.setOnClickListener { openAppInfo() }
    }

    override fun onResume() {
        super.onResume()
        GestureService.appVisible = true
        GestureService.onChange = ::render
        render()
    }

    override fun onPause() {
        super.onPause()
        GestureService.appVisible = false
        GestureService.onChange = null
    }

    private fun has(permission: String) =
        ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED

    private fun onStartClicked() {
        val needed = mutableListOf<String>()
        if (!has(Manifest.permission.CAMERA)) needed += Manifest.permission.CAMERA
        if (Build.VERSION.SDK_INT >= 33 && !has(Manifest.permission.POST_NOTIFICATIONS)) {
            needed += Manifest.permission.POST_NOTIFICATIONS
        }
        if (needed.isEmpty()) continueStart() else permissions.launch(needed.toTypedArray())
    }

    private fun continueStart() {
        if (ScrollAccessibilityService.instance == null) {
            askAccessibility()
        } else {
            GestureService.start(this)
        }
    }

    private fun askAccessibility() {
        AlertDialog.Builder(this)
            .setTitle("Satu langkah lagi (sekali saja)")
            .setMessage(
                "Di layar berikutnya: Aplikasi terinstal → SensorScroll → nyalakan. " +
                    "Lalu kembali ke sini dan ketuk Mulai.\n\n" +
                    "Kalau tombolnya abu-abu, tutup dulu, ketuk \"Tombolnya abu-abu?\"."
            )
            .setPositiveButton("Buka setelan") { _, _ ->
                try {
                    startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                } catch (e: Exception) {
                    Toast.makeText(this, "Buka Pengaturan → Aksesibilitas", Toast.LENGTH_LONG).show()
                }
            }
            .setNegativeButton("Nanti", null)
            .show()
    }

    private fun openAppInfo() {
        Toast.makeText(this, "Ketuk ⋮ kanan atas → Izinkan setelan terbatas", Toast.LENGTH_LONG).show()
        try {
            startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName"))
            )
        } catch (e: Exception) {
            Toast.makeText(this, "Buka Pengaturan → Aplikasi → SensorScroll", Toast.LENGTH_LONG).show()
        }
    }

    private fun render() {
        val running = GestureService.isRunning
        binding.mainButton.text = if (running) "Berhenti" else "Mulai"
        val base = GestureService.message.ifEmpty { "Scroll tanpa sentuh. Ketuk Mulai." }
        binding.statusText.text =
            if (running && GestureService.diag.isNotEmpty()) "$base\n\n${GestureService.diag}" else base
        binding.helpButton.visibility =
            if (ScrollAccessibilityService.instance == null) View.VISIBLE else View.GONE
    }
}
