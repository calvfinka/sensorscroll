# SensorScroll

Aplikasi Android untuk scroll **hands-free** di TikTok, Instagram Reels, YouTube Shorts, X, dan platform video pendek lainnya, memakai gestur tangan dan gerakan mata/kepala lewat kamera depan.

> Status: **Fase 1** — kode awal sudah ditulis, **belum pernah dikompilasi atau diuji di perangkat**. Lihat `HANDOFF.md` untuk kondisi terakhir proyek.

---

## Tujuan

- Scroll konten tanpa menyentuh layar.
- Semua pemrosesan kamera dilakukan **di perangkat** (tidak ada video yang diunggah).
- Izin diminta bertahap, dijelaskan jelas, dan bisa dimatikan kapan saja.

## Perangkat target

- Uji utama: Samsung Galaxy A36 5G (Android 15 / One UI)
- Target awal: **pemakaian pribadi** di perangkat pemilik (rilis publik ditunda)
- Minimum: Android 8.0 (API 26) — akan dikonfirmasi saat Fase 1

---

## Struktur Repo (direncanakan)

Repo ini memakai pola dua folder utama: aplikasi dan website.

```
sensorscroll/
├── README.md                  # Dokumen ini
├── HANDOFF.md                 # Catatan serah-terima antar sesi Claude
├── LICENSE
├── .gitignore
├── settings.gradle.kts        # Konfigurasi Gradle
├── build.gradle.kts           # Versi plugin build
├── gradle.properties
│
├── app/                       # Aplikasi Android (dibuat mulai Fase 1)
│   └── (proyek Android Kotlin + Gradle)
│
├── web/                       # Website sensorscroll + kebijakan privasi
│   ├── index.html
│   └── privacy.html
│
├── docs/
│   ├── ARCHITECTURE.md        # Arsitektur & alur data
│   ├── PERMISSIONS.md         # Daftar izin & alasan tiap izin
│   ├── PRIVACY_POLICY.md      # Draf kebijakan privasi
│   ├── TESTING.md             # Catatan uji di A36 & perangkat lain
│   ├── DATA_MODEL.md          # Struktur data & database lokal (Room/SQLite)
│   ├── schema.sql             # Skema SQLite acuan
│   └── DECISIONS.md           # Catatan keputusan teknis (kenapa X, bukan Y)
│
└── .github/
    └── workflows/
        ├── build-apk.yml      # Build APK debug via GitHub Actions
        └── build-release.yml  # Build APK release signed (butuh GitHub Secrets, lihat docs/RELEASE_SIGNING.md)
```

Catatan: aplikasi ditulis dengan **Kotlin native** (keputusan D-005). Folder `app/` sudah berisi kode Fase 1; folder `web/` belum dibuat.

---

## Roadmap

| Fase | Fokus | Estimasi | Status |
|------|-------|----------|--------|
| 0 | Perencanaan & struktur repo | 1 minggu | Selesai |
| 1 | Prototipe gestur tangan (MediaPipe Hands), uji di layar sendiri | 2–3 minggu | Selesai (lolos uji di A36) |
| 2 | Scroll di aplikasi lain (Accessibility Service, foreground service, tombol on/off) | 2–3 minggu | Berjalan (bagian 1: uji swipe) |
| 3 | Kedipan & gerakan kepala (Face Mesh), kalibrasi | 2–3 minggu | Belum |
| 4 | Onboarding izin, hemat baterai, kebijakan privasi, beta via GitHub Releases | 2–4 minggu | Belum |

## Fitur per fase

**Fase 1**
- Telapak naik = scroll ke atas, telapak turun = scroll ke bawah
- Target: deteksi stabil, minim salah trigger

**Fase 2**
- Accessibility Service untuk mengirim aksi scroll ke aplikasi lain
- Foreground service + notifikasi "Kamera aktif"
- Floating button untuk on/off cepat
- Gestur menyesuaikan cahaya gelap/terang; kepekaan bisa dipilih Rendah/Sedang/Tinggi (v0.5.5)
- Onboarding 5 halaman sekali tampil (v0.5.3): Selamat Datang, Cara Pakai, Izin, Privasi & Ketentuan, Donasi
- Telapak ditahan 1,5 detik = Home dan HP tengkurap 1 detik = Jangan Ganggu (v0.5.2), masing-masing punya tombol on/off
- Like hands-free (v0.5.1): jempol ke atas 1 detik. TikTok/Reels = double tap tengah layar, YouTube Shorts = tap tombol Like. Ada tombol on/off

**Fase 3**
- Kedipan / anggukan kepala sebagai pemicu
- Kalibrasi singkat saat pertama dipakai
- Catatan: arah pandang presisi tidak dijanjikan, akurasinya terbatas

**Fase 4**
- Izin bertahap dengan penjelasan
- Mode hemat baterai (frame rate kamera turun)
- Website + kebijakan privasi
- Rilis beta APK via GitHub Releases, Play Store menyusul

---

## Izin yang akan dibutuhkan

| Izin | Untuk apa | Fase |
|------|-----------|------|
| Kamera | Membaca gestur tangan/wajah | 1 |
| Foreground service (kamera) | Kamera tetap aktif saat aplikasi lain dibuka | 2 |
| Notifikasi | Menampilkan indikator "Kamera aktif" | 2 |
| Accessibility Service | Mengirim aksi scroll ke aplikasi lain | 2 |
| Tampil di atas aplikasi lain | Tombol floating on/off | 2 |

Prinsip: setiap izin dijelaskan sebelum diminta, dan aplikasi tetap berguna sebanyak mungkin tanpa izin yang ditolak.

---

## Risiko utama

1. **Salah trigger** saat pengguna bicara atau bergerak biasa → perlu ambang deteksi, jeda, dan mode kalibrasi.
2. **Baterai & panas** karena kamera aktif terus → frame rate rendah, auto-pause saat layar mati.
3. **Penolakan Google Play** soal Accessibility Service → siapkan deklarasi penggunaan yang jelas; mulai distribusi lewat APK.
4. **Perubahan aplikasi target** (TikTok/IG/X) bisa mengubah perilaku scroll → siapkan pengaturan yang mudah diperbarui.
5. **Kebijakan platform sosial media** → fitur hanya membantu pengguna sendiri, bukan otomatisasi massal atau bot.

## Prinsip privasi

- Pemrosesan kamera 100% on-device.
- Tidak ada penyimpanan atau pengunggahan gambar/video.
- Indikator jelas saat kamera aktif.
- Pengguna bisa mematikan kapan saja.

---

## Cara build & pasang di HP

APK dibangun otomatis oleh GitHub Actions (tidak perlu laptop):

1. `git push` ke cabang `main` (atau tab **Actions** → **Build APK** → **Run workflow**).
2. Setelah hijau, buka run tersebut → **Artifacts** → unduh `SensorScroll-debug` (zip).
3. Ekstrak, lalu pasang `SensorScroll-debug.apk` di Galaxy A36 5G (izinkan pemasangan dari sumber luar).
4. Ikuti skenario uji di `docs/TESTING.md`.

Model deteksi tangan (`hand_landmarker.task`) diunduh otomatis oleh workflow dan **tidak** disimpan di repo.
Proyek ini tidak memakai Gradle wrapper; workflow memasang Gradle 8.9 sendiri.

## Alur kerja pengembangan

1. Kembangkan di GitHub (cabang `main` stabil, fitur di cabang `feature/...`).
2. Build APK otomatis lewat GitHub Actions.
3. Unduh APK dari Releases/Artifacts, pasang di Galaxy A36 5G, lalu uji.
4. Catat hasil uji di `docs/TESTING.md`.
5. Perbarui `HANDOFF.md` di akhir setiap sesi kerja.

## Konvensi

- Bahasa dokumentasi: Indonesia.
- Pesan commit singkat dan jelas, contoh: `feat: deteksi telapak tangan naik/turun`.
- Satu fase = satu milestone di GitHub Issues.

## Proyek terkait milik pemilik

- jurkon.my.id
- gowithdme.com
- smartphone-empire.my.id
- Domain kandidat untuk proyek ini: `sensorscroll.com` / `sensorscroll.id` (belum dibeli)

## Lisensi

Belum ditentukan. Putuskan sebelum rilis publik.


## Memasang
Lihat [docs/INSTALL.md](docs/INSTALL.md) (Play Protect, aksesibilitas, setelan terbatas, baterai).
