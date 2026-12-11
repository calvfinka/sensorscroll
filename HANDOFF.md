# HANDOFF — SensorScroll

Dokumen serah-terima agar sesi Claude baru bisa langsung melanjutkan tanpa mengulang dari nol.
**Perbarui file ini di akhir setiap sesi.**

Terakhir diperbarui: 12 Desember 2026 (v0.5.5)

---

## 1. Ringkasan proyek

Aplikasi Android "SensorScroll": scroll hands-free di TikTok, Instagram Reels, YouTube Shorts, X, dan platform sejenis memakai kamera depan (gestur tangan, lalu kedipan/gerakan kepala). Pemrosesan semua di perangkat.

## 2. Tentang pemilik proyek

- Bahasa: Indonesia (santai, ramah; sapaan "kak").
- Perangkat kerja: HP Samsung Galaxy A36 5G (tidak mengandalkan laptop).
- Memakai GitHub untuk menyimpan kode.
- Sudah pernah membuat: jurkon.my.id, gowithdme.com, smartphone-empire.my.id (kemungkinan besar berbasis web).
- Pengalaman Android native: belum dikonfirmasi.

## 3. Status saat ini

- [x] Diskusi kelayakan selesai
- [x] Rencana fase disusun
- [x] README.md dan HANDOFF.md dibuat
- [x] Draf docs/ARCHITECTURE.md, docs/PERMISSIONS.md, docs/DECISIONS.md dibuat dan sudah disesuaikan dengan keputusan Kotlin + pribadi dulu
- [ ] Repo GitHub dibuat
- [x] Keputusan teknologi: Kotlin native
- [x] Keputusan target: pemakaian pribadi dulu (Galaxy A36 5G)
- [x] Draf struktur data & database lokal: `docs/DATA_MODEL.md` dan `docs/schema.sql` (Room + DataStore, tanpa server)
- [x] `.gitignore` Android disiapkan; semua file dikemas di `sensorscroll-repo.zip`
- [ ] Domain dibeli
- [x] Kode Fase 1 ditulis (11 Des 2026): kamera, deteksi tangan, pengenal gestur, Room, workflow build APK
- [x] Build di GitHub Actions berhasil (setelah checkout manual SHA-256, D-012)
- [x] Prototipe Fase 1 diuji di Galaxy A36 5G: gestur NAIK/TURUN terbaca benar
- [x] Fase 2 disetujui pemilik; kode bagian 1 ditulis (Accessibility Service + tombol "Uji swipe", v0.2.0) — belum dikompilasi
- [x] v0.2.1 (11 Des 2026): ikon aplikasi + kemudahan pengaktifan (status aksesibilitas/baterai, tombol Setelan terbatas & Baterai) — D-014, belum dikompilasi
- [x] v0.3.0 (11 Des 2026): foreground service kamera (gestur → swipe di aplikasi lain), layar satu tombol, kunci debug di-cache di Actions — belum dikompilasi/diuji
- [x] v0.3.1 (11 Des 2026): diagnosis di notifikasi + getar + callback hasil swipe + watchdog kamera (D-015) — belum dikompilasi/diuji. Laporan pemilik: v0.3.0 "Aktif" tetapi TikTok tidak berpindah video.
- [x] v0.3.1 diuji di A36 (11 Des 2026): swipe berhasil (4/4, gagal 0), tetapi sensor kurang akurat & lambat mengenali telapak
- [x] v0.3.2 (11 Des 2026): pengenalan telapak dipercepat + disaring (D-016) — belum dikompilasi/diuji
- [x] v0.3.2 diuji (11 Des 2026): bagus (42/42 swipe, 15–16 fps) tetapi masih kurang responsif/sensitif; pemilik minta gestur satu jari
- [x] v0.3.3 (11 Des 2026): gestur telunjuk atas/bawah, sensitivitas naik, kamera 30 fps 320x240 (D-017) — belum dikompilasi/diuji
- [x] v0.4.0 (11 Des 2026): Tahap 1 — kalibrasi otomatis ukuran tangan, ambang gerak ikut jarak HP (D-018, TESTING L) — belum dikompilasi/diuji
- [x] v0.4.1 (12 Des 2026): APK release signed (D-019): signing via GitHub Secrets, workflow build-release.yml, panduan docs/RELEASE_SIGNING.md — belum dijalankan; pemilik perlu membuat keystore & mengisi 4 secret
- [x] v0.5.0 (12 Des 2026): Tahap 2 — layar pemasangan 3 langkah, auto-kembali ke app setelah aksesibilitas nyala, bantuan "Setelan terbatas" otomatis, pilihan mode gestur, tema gelap ringan, docs/INSTALL.md (D-020) — belum dikompilasi/diuji
- [x] v0.5.1 (12 Des 2026): fitur Like — jempol 1 detik; TikTok/Reels = double tap tengah, YouTube Shorts = tap tombol Like kanan layar; getar 2x saat berhasil; tombol on/off di kartu Mulai (D-021, TESTING M) — belum dikompilasi/diuji
- [x] v0.5.2 (12 Des 2026): telapak terbuka ditahan 1,5 dtk = Home (GLOBAL_ACTION_HOME, getar 2x, jeda 2 dtk); HP tengkurap 1 dtk = Jangan Ganggu via accelerometer (mati lagi saat dibalik; izin DND ditawarkan sekali); dua tombol on/off terpisah, default nyala (D-022, TESTING N) — belum dikompilasi/diuji
- [x] v0.5.3 (12 Des 2026): onboarding 5 halaman sekali tampil (`OnboardingActivity`, flag `AppPrefs.onboardingDone`): Selamat Datang, Cara Pakai, Izin, Privasi & Ketentuan (draf umum, aman untuk Play, memuat pengungkapan aksesibilitas), Donasi (QRIS + rekening + Salin + Lewati) (D-023, TESTING O) — belum dikompilasi/diuji. Kebijakan privasi URL publik dan kontak pengembang masih perlu dibuat sebelum rilis Play.
- [x] v0.5.4 (12 Des 2026): gestur lebih tahan cahaya gelap/terang dan tidak mudah salah trigger — `LightNormalizer` (koreksi kecerahan), rentang fps kamera 15-30, ambang scroll/jempol/Home diperketat, pose telunjuk berbasis waktu, abaikan gerakan saat tangan baru muncul, tangan terpotong tepi diabaikan, diag "cahaya" (D-024, TESTING P) — belum dikompilasi/diuji. Laporan pemilik: v0.5.3 terlalu responsif dan kurang akurat di terang maupun gelap.
- [x] v0.5.5 (12 Des 2026): v0.5.4 terlalu ketat (kurang responsif) → pilihan Kepekaan Rendah/Sedang/Tinggi di layar utama, bawaan Sedang (titik tengah v0.5.3 dan v0.5.4), gerbang tepi gambar dilonggarkan, jempol/Home dilonggarkan (D-025) — belum dikompilasi/diuji.
- [ ] Fase 2 bagian 1 diuji di TikTok/Reels/Shorts/X
- [ ] Fase 2 bagian 2: diuji di A36 (kode sudah ada di v0.3.0)
- [ ] Fase 2 bagian 3: tombol melayang on/off

**Kode Fase 1 sudah ditulis atas persetujuan pemilik (11 Des 2026), tetapi belum pernah dikompilasi atau dijalankan** (lingkungan Claude tidak punya jaringan dan Android SDK). Versi library dipilih dari pengetahuan Claude dan belum diverifikasi; besar kemungkinan ada error build pertama. Mintalah pemilik menempelkan log error dari GitHub Actions, lalu perbaiki satu per satu.

## 4. Kesimpulan kelayakan (sudah dibahas)

- **Gestur tangan:** bisa (MediaPipe Hands, kamera depan).
- **Mata:** hanya kasar. Kedipan dan gerakan kepala lebih andal daripada arah pandang presisi. Jangan menjanjikan eye-tracking setajam alat khusus.
- **Scroll di aplikasi lain:** wajib lewat Android Accessibility Service. Pengguna mengaktifkan manual, dan Google Play ketat menilainya.
- **Kamera di background:** Android 14+ membatasi; perlu foreground service dengan notifikasi permanen. Baterai boros.
- **Privasi:** proses on-device, tanpa upload video, izin bertahap dengan penjelasan.
- **Kebijakan platform:** fitur harus membantu pengguna sendiri, bukan bot/otomatisasi massal.

## 5. Keputusan yang sudah diambil

- Pemrosesan on-device.
- Distribusi awal lewat APK di GitHub Releases, Play Store belakangan.
- Build otomatis memakai GitHub Actions.
- Mulai dari prototipe gestur tangan saja, mata menyusul.
- **Teknologi: Kotlin native** (diputuskan pemilik, 11 Des 2026).
- **Target: pemakaian pribadi dulu** di Galaxy A36 5G; repo private; rilis publik/Play Store ditunda.

## 6. Keputusan yang MASIH TERBUKA

1. ~~Kotlin atau Flutter~~ → **sudah diputuskan: Kotlin native.**
2. ~~Pribadi atau publik~~ → **sudah diputuskan: pribadi dulu.**
3. **Domain:** kandidat `sensorscroll.com` (promo Rp163.000 tahun pertama, lalu Rp225.000/tahun) dan `sensorscroll.id` (Rp219.000/tahun). TLD murah di tahun pertama seperti `.online`, `.site`, `.store`, `.xyz`, `.sbs` mahal saat perpanjang; dihindari. Belum dibeli.
4. **Lisensi** repo.

## 7. Rencana fase

| Fase | Fokus | Status |
|------|-------|--------|
| 0 | Perencanaan, struktur repo | Berjalan |
| 1 | Gestur tangan → scroll, uji di layar sendiri | Selesai |
| 2 | Accessibility Service, foreground service, tombol floating on/off | Berjalan (bagian 1) |
| 3 | Kedipan/kepala (Face Mesh), kalibrasi | Belum |
| 4 | Onboarding izin, hemat baterai, privacy policy, beta APK | Belum |

Rincian lengkap ada di `README.md`.

## 8. Langkah berikutnya (urut)

1. Unggah isi zip v0.3.3 ke repo, tunggu Build APK hijau (jika merah, kirim ± 30 baris log).
2. Pasang APK 0.3.3 (timpa), ketuk Mulai.
3. Uji di TikTok/Reels/Shorts/X; baca notifikasi (TESTING bagian I) dan lapor teksnya: terbaca atau tidak, salah trigger, baterai, panas.
4. Uji TESTING bagian K; setel ambang gestur dari hasil uji (kecepatan, salah trigger, fps). Tombol melayang (bagian 3) ditunda sampai diminta.

Catatan: izin Aksesibilitas tidak bisa dihapus (wajib untuk swipe). Setelah HP restart / force stop,
buka aplikasi lalu ketuk Mulai. Tombol "Uji swipe" dan "Tandai salah trigger" dihapus di v0.3.0.

- Uji v0.5.2 (TESTING N): terutama kemudahan Home (5 jari terbaca?), salah trigger telapak saat scroll, waktu respons Jangan Ganggu saat layar mati, dan apakah dialog izin DND muncul sekali.
- Uji v0.5.1 (TESTING M): terutama posisi tombol Like Shorts (`LIKE_BUTTON_X_PCT/Y_PCT`), nama paket TikTok di diag `app:`, dan salah trigger jempol. Ingat: Like YouTube Shorts itu toggle (tap kedua = batal Like).
- Uji v0.5.0 (layar baru): pasang bersih → ikuti 3 kartu; cek apakah aplikasi otomatis kembali setelah aksesibilitas nyala, kartu "Setelan terbatas" muncul, mode gestur tersimpan.

## 9. Catatan gaya kerja untuk Claude

- Jawab dalam bahasa Indonesia, ringkas, mudah dibaca di layar HP.
- Jelaskan langkah dengan jelas karena pemilik bekerja dari HP; hindari instruksi yang butuh laptop berat kecuali dikonfirmasi.
- Jujur soal keterbatasan (terutama akurasi mata dan risiko Play Store).
- Kode Fase 1 sudah disetujui pemilik. Untuk fase berikutnya (Fase 2 dst.), konfirmasi dulu sebelum menulis kode.
- Di akhir sesi, perbarui bagian 3, 6, dan 8 file ini.

## 10. Prompt untuk sesi Claude baru

Salin teks di bawah ini ke chat baru, lalu lampirkan README.md dan HANDOFF.md:

```
Halo Claude, aku melanjutkan proyek "SensorScroll" (aplikasi Android scroll hands-free
untuk TikTok/Reels/Shorts/X lewat gestur tangan dan kedipan/kepala). Aku melampirkan
README.md dan HANDOFF.md. Tolong baca keduanya dulu, rangkum status terakhir dalam
3-4 kalimat, lalu lanjutkan dari bagian "Langkah berikutnya". Aku bekerja dari HP
Galaxy A36 5G dan GitHub. Pakai bahasa Indonesia santai dan jangan mulai menulis
kode fase baru sebelum aku bilang siap.
```

## 11. Log sesi

| Tanggal | Ringkasan |
|---------|-----------|
| 2026-12-11 | Diskusi kelayakan, rencana 4 fase, pembuatan README.md & HANDOFF.md. Belum ada kode. |
| 2026-12-11 | Membuat draf ARCHITECTURE.md, PERMISSIONS.md, DECISIONS.md (asumsi Kotlin sementara). Belum ada kode. |
| 2026-12-11 | Pemilik memutuskan Kotlin native + pemakaian pribadi dulu. Semua docs diperbarui. Berikutnya: pemilik membuat repo private dan mengunggah file. Belum ada kode. |
| 2026-12-11 | Membuat DATA_MODEL.md + schema.sql (Room/DataStore, lokal saja), .gitignore, keputusan D-009 & D-010, dan zip repo lengkap. Belum ada kode. |
| 2026-12-11 | Pemilik menyetujui; kode Fase 1 ditulis (proyek Android Kotlin + CameraX + MediaPipe + Room + workflow build APK), docs/TESTING.md dibuat. Belum dikompilasi/diuji. |
| 2026-12-11 | Log run #4 dianalisis: penyebab gagal = repo SHA-256 vs actions/checkout (SHA-1). Workflow diganti checkout manual (zip v3). Menunggu hasil build berikutnya. |
| 2026-12-11 | Build hijau, Fase 1 lolos uji di A36. Fase 2 bagian 1 ditulis: ScrollAccessibilityService + tombol "Uji swipe" (v0.2.0), D-013, TESTING bagian G. Belum dikompilasi. |
| 2026-12-11 | Pemilik minta pengaktifan aksesibilitas lebih mudah + ikon app: v0.2.1, D-014, TESTING G diperbarui. Belum dikompilasi; menunggu hasil uji. |
| 2026-12-11 | Sesi lanjutan (limit): v0.3.0 tidak menggeser TikTok. Ditambah diagnosis notifikasi, getar, callback swipe, watchdog kamera → v0.3.1 (D-015, TESTING I). Belum dikompilasi. |
| 2026-12-11 | Uji v0.3.1: swipe jalan, tapi lambat/kurang akurat. Dibuat v0.3.2 (D-016, TESTING J): ambang lebih longgar, 20 fps, penghalusan, filter vertikal, rotasi di MediaPipe. Belum dikompilasi. |
| 2026-12-11 | Uji v0.3.2 bagus tapi kurang responsif; minta gestur satu jari. v0.3.3: FingerPoseRecognizer, ambang lebih sensitif, 30 fps 320x240 (D-017, TESTING K). Belum dikompilasi. |
| 2026-12-11 | Sesi kena limit saat membuat kalibrasi + onboarding; kode tidak sampai tersimpan. Dikerjakan ulang bertahap: Tahap 1 selesai (v0.4.0: HandSizeCalibrator, AppPrefs, GestureConfig.scaled, kalibrasi di GestureService, D-018, TESTING L). Tahap 2 (onboarding) menunggu. Belum dikompilasi. |
| 2026-12-12 | Pemilik minta APK signed release: signingConfig dari env, build-release.yml, RELEASE_SIGNING.md, nama file jelas (debug vs signed), D-019. Belum dijalankan. |
| 2026-12-12 | Pemilik minta redesign tampilan & alur pemasangan (Play Protect, aksesibilitas) dan optimasi HP kelas bawah. v0.5.0: layar 3 langkah, auto-kembali, bantuan setelan terbatas, mode gestur, INSTALL.md, D-020. Belum dikompilasi. |
| 2026-12-12 | Pemilik minta fitur Like: v0.5.1 — ThumbsUpRecognizer (tahan 1 dtk), deteksi aplikasi via packageName event aksesibilitas, double tap (TikTok/IG) vs tap tombol (YouTube), getar 2x saat berhasil, tombol on/off (D-021). Belum dikompilasi. |
| 2026-12-12 | Pemilik minta 2 fitur: telapak ditahan 1,5 dtk = Home, HP tengkurap = Jangan Ganggu, dengan tombol on/off terpisah. v0.5.2: OpenPalmHoldRecognizer, FaceDownDetector (accelerometer), goHome(), izin ACCESS_NOTIFICATION_POLICY sekali, 2 switch (D-022). Belum dikompilasi. |
