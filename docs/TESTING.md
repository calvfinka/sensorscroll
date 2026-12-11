# TESTING — SensorScroll

Letak di repo: `docs/TESTING.md`

Catatan uji di Galaxy A36 5G. Kode Fase 1 **belum pernah dikompilasi atau dijalankan** saat ditulis, jadi urutan pertama adalah memastikan build berhasil, lalu menguji perilakunya.

---

## A. Cek build (GitHub Actions)

1. Buka repo → tab **Actions** → workflow **Build APK**.
2. Berjalan otomatis saat `git push` ke `main`, atau tekan **Run workflow**.
3. Hijau → buka run tersebut → bagian **Artifacts** → unduh `sensorscroll-debug-apk`.
4. Merah → buka langkah yang gagal, salin teks error (± 30 baris terakhir) dan berikan ke Claude.

Masalah build yang paling mungkin:

| Gejala di log | Kemungkinan penyebab |
|---------------|----------------------|
| `mismatched algorithms: client sha1; server sha256` atau `couldn't find remote ref` (64 karakter) | Repo memakai SHA-256; workflow harus checkout manual (lihat D-012) |
| `Could not resolve com.google.mediapipe:tasks-vision:...` | Versi library tidak ada; ganti ke versi yang tersedia |
| `Plugin ... was not found` atau versi KSP tidak cocok | Versi KSP harus cocok dengan versi Kotlin (lihat `build.gradle.kts`) |
| `Failed to install the following Android SDK packages` | Lisensi/platform SDK; jalankan ulang, atau laporkan |
| `Unresolved reference ...` di file Kotlin | Nama API library berbeda dari perkiraan; laporkan baris errornya |
| Langkah "Unduh model MediaPipe" gagal | URL model berubah; cek dokumentasi MediaPipe Hand Landmarker |

## B. Pasang di HP

1. Ekstrak zip artifact (My Files → ketuk zip → Ekstrak) sehingga ketemu `app-debug.apk`.
2. Ketuk APK → izinkan "Pasang dari sumber ini" jika diminta → Pasang.
3. Buka **SensorScroll**.

## C. Skenario uji Fase 1

Catat hasil di tabel bagian D. Gunakan tombol **Tandai salah trigger** setiap kali tulisan NAIK/TURUN muncul padahal kamu tidak bermaksud.

| # | Skenario | Yang diharapkan |
|---|----------|-----------------|
| 1 | Ketuk Mulai, izinkan kamera | Pratinjau kamera depan muncul, status "Berjalan" |
| 2 | Telapak terbuka menghadap kamera, gerak naik cepat lalu tahan sebentar | Muncul "⬆ NAIK" |
| 3 | Setelah ±2 detik, gerak turun cepat lalu tahan | Muncul "⬇ TURUN" |
| 4 | Gerakkan tangan naik lalu langsung turun (ayunan) | Maksimal satu gestur, bukan dua |
| 5 | Tidak ada tangan di depan kamera selama 1 menit | Tidak ada gestur; baris debug "Tangan: tidak" |
| 6 | Bicara, menggaruk kepala, menggeser HP | Catat berapa kali salah trigger |
| 7 | Ruangan redup | Catat apakah tangan masih terdeteksi |
| 8 | Jalankan 10 menit | Catat baterai turun berapa % dan apakah HP hangat |
| 9 | Ketuk Berhenti, lalu Mulai lagi | Tetap berjalan normal |
| 10 | Pindah ke aplikasi lain lalu kembali | Berhenti otomatis saat ditinggalkan (memang disengaja di Fase 1) |

Baris debug di bawah layar: `Tangan: ya/tidak | gerak: ±0.xx | streak: n | catatan`.
- **gerak** negatif = tangan naik, positif = turun. Ambang default ±0.15.
- **streak** menghitung frame berturut-turut; gestur sah di 5.

## D. Tabel hasil uji (isi sendiri)

| Tanggal | Skenario # | Hasil (berhasil/gagal) | Catatan (cahaya, jarak, dll.) |
|---------|------------|------------------------|-------------------------------|
|         |            |                        |                               |

## E. Penyetelan (tuning)

Jika gestur terlalu susah muncul atau terlalu sering salah, yang disetel:

| Gejala | Yang diubah | Arah |
|--------|-------------|------|
| Gerakan jelas tapi tidak terbaca | `palm_move_threshold` (default 0.15) | Turunkan, misalnya 0.12 |
| `minStableFrames` terasa lambat | `min_stable_frames` (default 5) | Turunkan ke 3–4 |
| Sering salah trigger | `palm_move_threshold` atau `min_stable_frames` | Naikkan |
| Gerakan kembali terbaca sebagai gestur kedua | `cooldown_ms` (default 1200) | Naikkan |

Nilai ini berasal dari data awal (seed) di `app/src/main/java/com/sensorscroll/app/data/AppDatabase.kt`. Setelah mengubahnya, **hapus data aplikasi** (Pengaturan HP → Aplikasi → SensorScroll → Penyimpanan → Hapus data) atau copot dan pasang ulang, supaya seed dijalankan lagi. Cara termudah: kirim hasil ujimu ke Claude dan minta angka baru.

## F. Keterbatasan Fase 1 yang diketahui

- Hanya gerak vertikal telapak; belum memeriksa apakah telapak terbuka (kepalan tangan yang naik juga terbaca).
- Belum menggulir aplikasi lain (Fase 2).
- Berhenti otomatis saat aplikasi ditinggalkan (belum ada layanan latar belakang).
- Ambang belum dikalibrasi per pengguna; semua masih nilai awal.

---

## G. Fase 2 bagian 1 — Uji swipe (Accessibility Service)

Hasil Fase 1 (11 Des 2026): gestur NAIK/TURUN terbaca dengan benar di Galaxy A36 5G.

### Mengaktifkan aksesibilitas (APK dari luar Play Store)

1. Pasang APK versi 0.2.1 (ikon baru: dua panah dengan cincin sensor), buka SensorScroll.
2. Ketuk **Aktifkan Aksesibilitas**. Jika "SensorScroll – Swipe tangan" abu-abu/diblokir, kembali ke aplikasi, ketuk **Setelan terbatas** (membuka Info aplikasi) → ⋮ kanan atas → **Izinkan setelan terbatas**. Menu ⋮ itu baru muncul setelah Android pernah memblokir.
3. Ketuk **Aktifkan Aksesibilitas** lagi → nyalakan layanan → Izinkan. Kembali ke SensorScroll: muncul "Aksesibilitas aktif ✓".
4. Ketuk **Baterai** → SensorScroll → Tidak dibatasi. Status "Baterai: tidak dibatasi ✓" tampil di layar utama.

### Skenario

| # | Skenario | Yang diharapkan |
|---|----------|-----------------|
| 11 | Buka SensorScroll setelah aksesibilitas aktif | Tulisan "Aksesibilitas: aktif ✓" |
| 12 | Ketuk "Uji swipe", buka TikTok dalam 5 detik | Pindah video berikutnya 2× lalu kembali 1× |
| 13 | Ulangi di Instagram Reels, YouTube Shorts, X | Catat mana yang berhasil |
| 14 | Swipe terasa terlalu pendek/panjang atau tidak pindah | Catat; nanti setel `swipe_distance_pct` / `swipe_duration_ms` |

## H. v0.3.0 — Pakai di aplikasi lain

Menggantikan langkah tombol di bagian C dan G (layar sekarang hanya Mulai/Berhenti).

1. Ketuk Mulai → izinkan kamera & notifikasi → nyalakan aksesibilitas (sekali) → ketuk Mulai lagi.
2. Di layar SensorScroll gestur hanya ditampilkan ("Terbaca: …"), untuk latihan.
3. Buka TikTok/Reels, ayunkan telapak: naik = video berikutnya.
4. Berhenti lewat notifikasi atau tombol di aplikasi. Layar mati = kamera jeda.

## I. v0.3.1 — Cara membaca diagnosis (saat di TikTok)

Tarik bar notifikasi ke bawah → "SensorScroll: kamera aktif" (ketuk untuk membuka detail).

| Yang terbaca | Artinya | Tindakan |
|--------------|---------|----------|
| kamera: BELUM ADA GAMBAR / MACET | Android memblokir kamera di latar belakang | Kirim ke Claude; catat merek/versi Android |
| tangan: tidak (padahal tangan di depan kamera) | Tangan terlalu jauh/gelap/terpotong | Dekatkan, terangkan ruangan |
| gestur naik, HP tidak bergetar | Gestur tidak terbaca | Turunkan ambang (bagian E) |
| HP bergetar, "swipe gagal" naik | Sistem/aplikasi menolak swipe | Kirim nama aplikasi ke Claude |
| HP bergetar, "swipe berhasil" naik, video tak pindah | Swipe sampai tetapi aplikasi mengabaikan | Setel `swipe_distance_pct`/durasi |

## J. v0.3.2 — Uji kecepatan & akurasi

Baca notifikasi (bagian I); kini ada `fps: N` (diharapkan ± 15–20; jika < 10, HP terlalu berat/panas).

| # | Skenario | Diharapkan |
|---|----------|------------|
| 1 | Telapak terbuka, naik cepat sekali | HP bergetar ≤ 0,3 dtk setelah gerak, video berpindah |
| 2 | Telapak muncul dari luar frame lalu langsung diayun | Tetap terbaca (tidak perlu menunggu lama) |
| 3 | Ayunan menyamping kiri-kanan | Tidak memicu swipe |
| 4 | Naik lalu turun cepat | Satu swipe saja |
| 5 | 5 menit menonton tanpa gestur (bicara, menggaruk) | Hitung gestur salah; catat |

Jika terlalu sensitif: naikkan `moveThreshold` (0.10 → 0.13) atau `minStableFrames` (2 → 3) di `GestureModels.kt`. Jika masih lambat: turunkan `moveThreshold` (→ 0.08).

## K. v0.3.3 — Telunjuk & respons

Notifikasi: `fps` kini diharapkan 25–30 (di ruangan terang). Jika masih ± 15, cahaya kurang atau HP membatasi kamera.

| # | Skenario | Diharapkan |
|---|----------|------------|
| 1 | Telunjuk lurus ke atas (jari lain menekuk), tahan ±0,3 dtk | Video berikutnya (1x, tidak berulang selama ditahan) |
| 2 | Telunjuk lurus ke bawah | Video sebelumnya |
| 3 | Turunkan tangan, ulangi | Memicu lagi |
| 4 | Telapak terbuka diam menghadap kamera | Tidak memicu |
| 5 | Ayun telapak naik/turun pelan dan cepat | Lebih mudah terbaca dari v0.3.2 |
| 6 | Telunjuk menunjuk ke samping/kamera | Tidak memicu |
| 7 | 5 menit menonton tanpa gestur | Catat salah trigger |

Penyetelan di `GestureModels.kt`: terlalu sensitif → `moveThreshold` 0.07→0.09, `poseFrames` 3→4; kurang sensitif → `moveThreshold` 0.07→0.05, `poseFrames` 3→2.

## L. v0.4.0 — Kalibrasi ukuran tangan (Tahap 1)

Ketuk Mulai di layar SensorScroll, lalu tunjukkan telapak terbuka ke kamera. Teks status: "Kalibrasi… 25/50/75%" lalu "Kalibrasi selesai ✓ Jarak HP: jauh/normal/dekat" (HP bergetar sekali). Notifikasi/diag memuat baris `kalibrasi: tangan: 0.xx • ambang ×y.yy`.

| # | Skenario | Diharapkan |
|---|----------|------------|
| 1 | Mulai, telapak terbuka ±30 cm dari kamera | Selesai ≤ 3 dtk, jarak "normal", ambang ×0.8–1.2 |
| 2 | Mulai dengan HP di tripod/jauh (±60 cm) | Ukuran tangan kecil, ambang lebih kecil (× < 0.8), gestur tetap terbaca |
| 3 | Mulai dengan HP sangat dekat (±15 cm) | Ukuran besar, ambang lebih besar, getaran kecil tidak memicu |
| 4 | Mulai tanpa menunjukkan tangan | Setelah 12 dtk: "Kalibrasi dilewati" / "memakai kalibrasi terakhir", gestur aktif |
| 5 | Tangan digerak maju-mundur saat kalibrasi | Tidak selesai sampai tangan stabil (atau habis waktu) |

Lapor ke Claude: angka `tangan: 0.xx` pada jarak biasa kamu. Jika di jarak biasa selalu keluar ×0.7 atau ×1.4, acuan `HandSize.REFERENCE` (0.20) di `HandSizeCalibrator.kt` perlu diganti ke angka itu.

## M. v0.5.1 — Like dengan jempol

Nyalakan "Like dengan jempol 👍" di kartu Mulai (default nyala). Notifikasi/diag memuat baris `like: N • gagal: N • app tak dikenal: N • app: <nama paket>`.

| # | Skenario | Diharapkan |
|---|----------|------------|
| 1 | Di TikTok, jempol ke atas (jari menekuk) tahan 1 detik | Video ter-Like (double tap tengah), HP getar 2x pendek, `like: 1` |
| 2 | Tahan jempol 5 detik | Hanya 1 Like; turunkan tangan ±1 detik, ulangi → Like lagi |
| 3 | Jempol ditahan < 1 detik lalu diturunkan | Tidak ada Like |
| 4 | Di Instagram Reels, ulangi nomor 1 | Ter-Like (double tap) |
| 5 | Di YouTube Shorts, ulangi nomor 1 | Tombol Like di kanan layar terketuk. Catat: kena atau meleset? |
| 6 | Di Shorts, Like video yang SUDAH di-Like | Like batal (toggle). Ini perilaku yang diketahui (D-021) |
| 7 | Di app lain (Chrome, WhatsApp), jempol 1 detik | Tidak ada ketukan, tidak getar, `app tak dikenal` +1 |
| 8 | Matikan tombol Like saat layanan berjalan | Jempol tidak lagi memicu, diag `like: nonaktif` |
| 9 | Telunjuk atas/bawah dan ayun telapak | Tetap scroll seperti biasa |
| 10 | 5 menit menonton tanpa gestur (kepalan, mengacung jempol sambil bicara) | Catat Like salah |
| 11 | Di layar SensorScroll sendiri, jempol 1 detik | Teks "Terbaca: 👍 LIKE (hanya latihan)", tidak ada ketukan |

Penyetelan:
- Like Shorts meleset: ubah `LIKE_BUTTON_X_PCT` / `LIKE_BUTTON_Y_PCT` di `ScrollAccessibilityService.kt` (default 93 / 48). Naikkan Y bila ketukan terlalu tinggi.
- Aplikasi tidak dikenali: baca nama paket di baris `app:` pada diag (mis. TikTok versi lain) lalu tambahkan ke `DOUBLE_TAP_APPS` / `TAP_BUTTON_APPS`.
- Jempol sulit terbaca: longgarkan `VERTICAL_DOMINANCE` (1.2 → 1.0) atau `THUMB_MIN_RATIO` (0.45 → 0.35) di `ThumbsUpRecognizer.kt`. Terlalu mudah salah trigger: sebaliknya, atau naikkan `likeHoldMs` di `GestureModels.kt`.

## N. v0.5.2 — Telapak ditahan = Home, HP tengkurap = Jangan Ganggu

Dua tombol baru di kartu Mulai: "Telapak ditahan = Home ✋" dan "HP tengkurap = Jangan Ganggu 🔕" (default nyala). Diag memuat baris `home: N • gagal: N • silent: <status>`.

| # | Skenario | Diharapkan |
|---|----------|------------|
| 1 | Di TikTok/Chrome, telapak terbuka 5 jari ditahan diam 1,5 detik | Kembali ke Home, HP getar 2x, `home: 1` |
| 2 | Tahan telapak 6 detik | Hanya 1 Home. Turunkan tangan ±1 detik, ulangi → Home lagi |
| 3 | Telapak ditahan < 1,5 detik lalu diturunkan | Tidak ada Home |
| 4 | Setelah Home, langsung tahan telapak lagi | Tidak memicu selama 2 detik pertama |
| 5 | Ayun telapak naik/turun untuk scroll | Scroll seperti biasa, tidak jadi Home |
| 6 | Telapak digoyang pelan saat ditahan | Hitungan mulai ulang; Home hanya bila diam 1,5 detik |
| 7 | Mulai (kalibrasi dengan telapak terbuka) lalu tetap menahan telapak | Tidak langsung Home; harus diturunkan dulu |
| 8 | Di layar SensorScroll sendiri, tahan telapak 1,5 detik | Teks "Terbaca: ✋ HOME (di layar ini hanya latihan)", tidak ada Home |
| 9 | Matikan tombol Home saat layanan berjalan | Telapak tidak lagi memicu, diag `home: nonaktif` |
| 10 | Pertama kali membuka app setelah pasang v0.5.2 | Dialog izin Jangan Ganggu muncul SEKALI; tutup dan buka app lagi → tidak muncul lagi, tapi teks peringatan kuning tampil sampai izin diberikan |
| 11 | Beri izin, layar nyala, balik HP tengkurap di meja 1 detik | Jangan Ganggu menyala (ikon di status bar), diag `silent: AKTIF` |
| 12 | Balik HP ke posisi normal | Jangan Ganggu mati, diag `silent: siap` |
| 13 | Nyalakan Jangan Ganggu manual, balik tengkurap lalu normal | Jangan Ganggu manual TETAP menyala |
| 14 | Kunci layar, taruh HP telentang, balik tengkurap, tunggu ± 5 detik | Jangan Ganggu menyala; catat berapa detik |
| 15 | Angkat HP lagi (layar mati) | Jangan Ganggu mati; catat berapa detik |
| 16 | Matikan tombol tengkurap saat sedang aktif | Jangan Ganggu dikembalikan, diag `silent: nonaktif` |
| 17 | HP miring di tumpukan buku / di saku / dipegang tegak | Tidak menyalakan Jangan Ganggu |

Penyetelan:
- Home sulit terbaca: longgarkan `MCP_RATIO` (1,45 → 1,3), `PIP_RATIO` (1,12 → 1,05), atau `THUMB_OUT_RATIO` (0,5 → 0,35) di `OpenPalmHoldRecognizer.kt`. Terlalu mudah salah trigger: sebaliknya, atau naikkan `homeHoldMs` di `GestureModels.kt`.
- Tengkurap terlalu sensitif/tidak terbaca: ubah `FACE_DOWN_Z` (−8,0) dan `FACE_UP_Z` (−5,0) di `FaceDownDetector.kt`.
- Respons lambat saat layar mati atau baterai boros semalaman: ubah `SCREEN_OFF_BATCH_US` (2 detik) di `FaceDownDetector.kt`.

---

## O. Onboarding v0.5.3

| # | Skenario | Diharapkan |
|---|----------|------------|
| 1 | Pasang bersih / hapus data, buka app | Onboarding halaman 1 muncul, bukan layar utama |
| 2 | Ketuk Lanjut sampai halaman 5 | 5 halaman berurutan; titik indikator ikut berubah; tombol Kembali muncul mulai halaman 2 |
| 3 | Di halaman 4 | Tombol kanan berbunyi "Setuju & Lanjut"; teks bisa digulir sampai akhir |
| 4 | Halaman 5: ketuk Salin nomor rekening, tempel di kolom teks | Tertempel `668401031226536`; tombol sebentar berubah "✓ Tersalin" |
| 5 | Halaman 5: scan QRIS dari HP lain/e-wallet | Terbaca, nama merchant sesuai |
| 6 | Halaman 5: ketuk Lewati | Layar utama terbuka; tutup lalu buka app lagi → langsung layar utama, onboarding tidak muncul lagi |
| 7 | Tombol Kembali sistem di halaman 3 | Mundur ke halaman 2; di halaman 1 keluar dari app (onboarding muncul lagi saat dibuka berikutnya) |
| 8 | Putar layar / kirim app ke latar lalu kembali di halaman 3 | Tetap di halaman 3 |
| 9 | Pasang v0.5.3 menimpa v0.5.2 | Onboarding muncul sekali, izin aksesibilitas tetap aktif |
| 10 | Ukuran font sistem Besar / HP kecil | Semua teks terbaca dan tombol tidak terpotong |

---

## P. Cahaya dan akurasi gestur (v0.5.4-0.5.5)

Uji tiap skenario di tiga kondisi: **terang** (siang / lampu menyala), **redup** (lampu kamar mati, layar saja), **silau** (membelakangi jendela terang). Lihat baris "cahaya: ..." di notifikasi.

| # | Skenario | Diharapkan |
|---|----------|------------|
| 1 | Mulai, tangan diangkat ke kamera lalu langsung diam | Tidak ada swipe saat tangan baru muncul |
| 2 | Tangan diam di depan kamera 10 detik | Tidak ada swipe/Like/Home sendiri (kecuali pose Home/Like memang dibuat) |
| 3 | Telunjuk ke atas, tahan ±0,3 detik | Satu swipe naik; lepas dan ulangi → swipe lagi |
| 4 | Telunjuk ke bawah | Satu swipe turun |
| 5 | Ayun telapak naik/turun dengan tegas | Swipe sesuai arah; ayunan pelan/goyang kecil tidak memicu |
| 6 | Jempol ke atas 1 detik, tangan diam | Like; jempol sambil tangan digerakkan tidak memicu |
| 7 | Telapak terbuka menghadap kamera 1,5 detik | Home; telapak miring/dari samping tidak memicu |
| 8 | Tangan setengah keluar dari gambar | Tidak ada gestur |
| 9 | Ruangan redup: ulangi 3-7 | Tetap terbaca; fps boleh turun ke ±15; catat berapa kali salah trigger per menit |
| 10 | Silau/backlight: ulangi 3-7 | Tetap terbaca; catat salah trigger per menit |
| 11 | Biarkan 5 menit tanpa tangan di gambar | `gestur: 0` bertambah 0 |

Penyetelan (semua di `GestureModels.kt` kecuali dicatat):
- Masih terlalu sering terpicu sendiri: naikkan `moveThresholdUp`/`moveThreshold`, `holdMs`, `poseStableMs`, atau `ENTRY_GRACE_MS` (PalmGestureRecognizer).
- Jadi terlalu susah terpicu: turunkan angka yang sama sedikit demi sedikit (±20%), atau turunkan `minConfidence` ke 0,55.
- Gelap masih buruk: turunkan `DARK_MEAN` ke 70 atau naikkan ke 95 di `LightNormalizer.kt` (mengatur kapan koreksi menyala) dan ubah faktor ×1,3 di `noiseScaleFor` (GestureService).
- Gambar terlihat berisik/blur di gelap: ubah filter fps di `CameraRunner.pickFpsRange` (mis. `it.lower >= 20`).
- Mulai dari Kepekaan **Sedang**. Terlalu sering terpicu sendiri → Rendah. Susah/lambat terbaca → Tinggi. Catat pilihan dan hasilnya per kondisi cahaya.
- Preset ada di `GestureConfig.forSensitivity` (`GestureModels.kt`); setel angka di sana bila ketiganya masih meleset.
