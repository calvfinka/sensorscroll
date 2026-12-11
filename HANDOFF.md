# HANDOFF — SensorScroll

Dokumen serah-terima agar sesi Claude baru bisa langsung melanjutkan tanpa mengulang dari nol.
**Perbarui file ini di akhir setiap sesi.**

Terakhir diperbarui: 11 Desember 2026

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
- [ ] Build pertama di GitHub Actions berhasil (hambatan 11 Des: repo berformat SHA-256 membuat `actions/checkout` gagal; workflow diganti checkout manual, lihat DECISIONS D-012)
- [ ] Prototipe diuji di Galaxy A36 5G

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
| 1 | Gestur tangan → scroll, uji di layar sendiri | Belum |
| 2 | Accessibility Service, foreground service, tombol floating on/off | Belum |
| 3 | Kedipan/kepala (Face Mesh), kalibrasi | Belum |
| 4 | Onboarding izin, hemat baterai, privacy policy, beta APK | Belum |

Rincian lengkap ada di `README.md`.

## 8. Langkah berikutnya (urut)

1. Pastikan repo `sensorscroll` (private) berisi isi zip terbaru (di Codespace: `unzip` → `cp -r` → `git push`).
2. Buka tab **Actions** → **Build APK**. Jika merah, salin ± 30 baris terakhir log error ke Claude untuk diperbaiki.
3. Unduh artifact `sensorscroll-debug-apk`, ekstrak, pasang `app-debug.apk` di Galaxy A36 5G.
4. Uji sesuai `docs/TESTING.md` dan isi tabel hasil (akurasi naik/turun, salah trigger, baterai, suhu).
5. Setel ambang (`palm_move_threshold`, `min_stable_frames`, `cooldown_ms`) berdasarkan hasil uji.
6. Setelah Fase 1 stabil → konfirmasi pemilik → mulai Fase 2 (Accessibility Service, foreground service, tombol melayang).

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