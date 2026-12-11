package com.sensorscroll.app

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.sensorscroll.app.databinding.ActivityOnboardingBinding
import com.sensorscroll.app.prefs.AppPrefs

/**
 * Onboarding 5 halaman (v0.5.3): Selamat Datang, Cara Pakai, Izin, Privasi & Ketentuan, Donasi.
 * Hanya tampil sekali (AppPrefs.onboardingDone); sesudahnya MainActivity langsung terbuka.
 * Halaman ini tidak meminta izin apa pun, hanya menjelaskan. Izin tetap diminta di layar utama.
 */
class OnboardingActivity : AppCompatActivity() {

    private lateinit var b: ActivityOnboardingBinding
    private val prefs by lazy { AppPrefs(this) }
    private var page = 0

    private val pages by lazy { listOf(b.page1, b.page2, b.page3, b.page4, b.page5) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        b = ActivityOnboardingBinding.inflate(layoutInflater)
        setContentView(b.root)

        ViewCompat.setOnApplyWindowInsetsListener(b.onbRoot) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }

        page = savedInstanceState?.getInt(KEY_PAGE, 0)?.coerceIn(0, LAST) ?: 0

        b.accountNumber.text = ACCOUNT_NUMBER
        b.copyButton.setOnClickListener { copyAccount() }
        b.backButton.setOnClickListener { goTo(page - 1) }
        b.nextButton.setOnClickListener {
            if (page == LAST) finishOnboarding() else goTo(page + 1)
        }

        // Tombol Kembali sistem: mundur satu halaman; di halaman 1 keluar seperti biasa
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (page > 0) {
                    goTo(page - 1)
                } else {
                    isEnabled = false
                    onBackPressedDispatcher.onBackPressed()
                }
            }
        })

        render()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(KEY_PAGE, page)
    }

    private fun goTo(target: Int) {
        page = target.coerceIn(0, LAST)
        render()
    }

    private fun render() {
        pages.forEachIndexed { i, v ->
            v.visibility = if (i == page) android.view.View.VISIBLE else android.view.View.GONE
        }
        pages[page].scrollTo(0, 0)

        b.dots.text = (0..LAST).joinToString("  ") { if (it == page) "●" else "○" }
        b.dots.contentDescription = "Halaman ${page + 1} dari ${LAST + 1}"

        b.backButton.visibility =
            if (page == 0) android.view.View.INVISIBLE else android.view.View.VISIBLE
        b.nextButton.setText(
            when (page) {
                PAGE_PRIVACY -> R.string.onb_agree
                LAST -> R.string.onb_skip
                else -> R.string.onb_next
            }
        )
    }

    private fun copyAccount() {
        val cm = getSystemService(ClipboardManager::class.java)
        cm.setPrimaryClip(ClipData.newPlainText("Nomor rekening", ACCOUNT_NUMBER))
        // Android 13+ sudah menampilkan konfirmasi sendiri
        if (Build.VERSION.SDK_INT < 33) {
            Toast.makeText(this, "Nomor rekening disalin", Toast.LENGTH_SHORT).show()
        }
        b.copyButton.setText(R.string.onb_copied)
        b.copyButton.postDelayed({ b.copyButton.setText(R.string.onb_copy) }, 2000)
    }

    private fun finishOnboarding() {
        prefs.onboardingDone = true
        startActivity(Intent(this, MainActivity::class.java))
        finish()
    }

    private companion object {
        const val KEY_PAGE = "onboarding_page"
        const val LAST = 4
        const val PAGE_PRIVACY = 3

        /** Nomor rekening donasi (ditampilkan dan disalin apa adanya). */
        const val ACCOUNT_NUMBER = "668401031226536"
    }
}
