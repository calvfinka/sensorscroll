# PERMISSIONS — SensorScroll

Letak di repo: `docs/PERMISSIONS.md`

Prinsip: **minta izin hanya saat dibutuhkan, jelaskan dulu alasannya, dan aplikasi harus tetap bisa dipakai sebisa mungkin jika izin ditolak.**

---

## Daftar izin

| Izin | Jenis | Dipakai untuk | Fase | Kapan diminta |
|------|-------|---------------|------|---------------|
| `CAMERA` | Runtime | Membaca gestur tangan/wajah dari kamera depan | 1 | Saat pengguna pertama menekan "Mulai" |
| `FOREGROUND_SERVICE` + `FOREGROUND_SERVICE_CAMERA` | Manifest | Menjaga kamera aktif saat aplikasi lain terbuka | 2 | Otomatis; dijelaskan di onboarding |
| `POST_NOTIFICATIONS` | Runtime (Android 13+) | Menampilkan notifikasi "Kamera aktif" | 2 | Sebelum layanan pertama dijalankan |
| Accessibility Service | Diaktifkan manual di Pengaturan | Mengirim aksi scroll ke aplikasi lain | 2 | Setelah gestur terbukti jalan di Fase 1 |
| `ACCESS_NOTIFICATION_POLICY` (Akses Jangan Ganggu) | Diaktifkan manual di Pengaturan | Menyalakan/mematikan Jangan Ganggu saat HP tengkurap (v0.5.2). Tidak membaca notifikasi | 2 | Ditawarkan SEKALI lewat dialog setelah pemasangan selesai; setelahnya lewat teks peringatan di kartu Mulai |
| `SYSTEM_ALERT_WINDOW` (tampil di atas aplikasi lain) | Diaktifkan manual di Pengaturan | Tombol floating on/off | 2 | Opsional, saat pengguna ingin tombol cepat |

Catatan: nama izin foreground service untuk kamera dan aturannya perlu diverifikasi ulang terhadap dokumentasi Android terbaru saat implementasi.

## Teks penjelasan untuk pengguna (draf)

- **Kamera:** "SensorScroll memakai kamera depan untuk melihat gerakan tangan kamu. Gambar diproses langsung di HP dan tidak disimpan atau dikirim ke mana pun."
- **Notifikasi:** "Notifikasi ini menandakan kamera sedang aktif, supaya kamu selalu tahu dan bisa mematikannya."
- **Aksesibilitas:** "Izin ini dibutuhkan agar SensorScroll bisa menggulir dan mengetuk (Like) di aplikasi lain atas perintah gestur kamu. SensorScroll hanya mengetahui nama aplikasi yang sedang terbuka; tidak membaca isi layar, pesan, atau kata sandi."
- **Jangan Ganggu:** "Izin ini hanya untuk menyalakan dan mematikan Jangan Ganggu saat HP ditengkurapkan. SensorScroll tidak membaca notifikasi atau pesanmu."
- **Tampil di atas aplikasi lain:** "Dipakai untuk menampilkan tombol kecil agar kamu bisa menyalakan/mematikan SensorScroll dengan cepat."

## Alur onboarding yang disarankan

1. Layar sambutan: apa fungsi aplikasi + janji privasi singkat.
2. Izin kamera + demo gestur di dalam aplikasi (belum menyentuh aplikasi lain).
3. Notifikasi.
4. Aktifkan Accessibility Service (dengan panduan langkah demi langkah).
5. (Opsional) Tombol floating.
6. Uji coba singkat, lalu selesai.

## Onboarding (v0.5.3)

Onboarding 5 halaman di dalam aplikasi (D-023) menjelaskan izin tetapi tidak memintanya; izin tetap diminta bertahap di layar utama. Teks Privasi & Ketentuan di halaman 4 sudah memuat pengungkapan Layanan Aksesibilitas.

## Catatan untuk Google Play (jika nanti dirilis di sana)

Target saat ini adalah pemakaian pribadi di Galaxy A36 5G, jadi bagian ini ditunda sampai ada keputusan rilis publik.

- Accessibility Service ditinjau ketat. Siapkan deklarasi penggunaan yang jelas bahwa fungsinya adalah membantu pengguna menggulir layar secara hands-free.
- Siapkan video demo yang menunjukkan fitur dan penjelasan izin.
- Kebijakan privasi harus bisa diakses publik (rencananya di `web/privacy.html`); isinya bisa disalin dari halaman 4 onboarding (`onb_p4_body` di `strings.xml`) dengan menambahkan kontak pengembang.
- Untuk tahap awal, distribusi lewat APK di GitHub Releases tidak melewati peninjauan ini, tapi pengguna perlu mengizinkan pemasangan dari sumber luar.

## Hal yang sengaja TIDAK diminta

- Akses lokasi, kontak, mikrofon, penyimpanan, atau internet untuk pemrosesan.
- Membaca isi layar atau teks dari aplikasi lain.
