# DECISIONS — SensorScroll

Letak di repo: `docs/DECISIONS.md`

Catatan keputusan teknis. Format: konteks → keputusan → alasan → status.
Tambahkan entri baru di bagian bawah; jangan hapus yang lama, cukup ubah statusnya.

---

## D-001 — Pemrosesan di perangkat
- **Keputusan:** Semua pemrosesan kamera dilakukan di HP, tanpa upload.
- **Alasan:** Privasi, kepercayaan pengguna, lebih mudah lolos tinjauan Play Store, tidak butuh server.
- **Status:** ✅ Diputuskan

## D-002 — Distribusi awal lewat APK GitHub Releases
- **Keputusan:** Rilis awal berupa APK di GitHub Releases; Play Store menyusul setelah stabil.
- **Alasan:** Lebih cepat, tidak terhambat peninjauan Accessibility Service di awal.
- **Status:** ✅ Diputuskan

## D-003 — Mulai dari gestur tangan, mata menyusul
- **Keputusan:** Fase 1 hanya gestur tangan. Kedipan/kepala di Fase 3.
- **Alasan:** Deteksi tangan lebih mudah dan lebih akurat; arah pandang presisi di HP biasa terbatas.
- **Status:** ✅ Diputuskan

## D-004 — Build lewat GitHub Actions
- **Keputusan:** APK dibangun otomatis di GitHub Actions, bukan di HP.
- **Alasan:** Pemilik bekerja dari HP; tidak perlu laptop kuat.
- **Status:** ✅ Diputuskan

## D-005 — Kotlin native vs Flutter
- **Opsi A (Kotlin native):** akses Accessibility Service, CameraX, dan foreground service lebih langsung dan stabil; dokumentasi MediaPipe Android lengkap.
- **Opsi B (Flutter):** satu basis kode, cepat untuk UI; namun kamera real-time, MediaPipe, dan layanan aksesibilitas tetap butuh kode native lewat platform channel, sehingga kompleksitas bertambah.
- **Rekomendasi Claude:** Kotlin native.
- **Keputusan pemilik (11 Des 2026):** Kotlin native.
- **Status:** ✅ Diputuskan

## D-006 — Target pengguna awal: pribadi atau publik
- **Konteks:** Menentukan seberapa cepat urusan kebijakan privasi, Play Store, dan dukungan pengguna harus disiapkan.
- **Keputusan pemilik (11 Des 2026):** Pemakaian pribadi dulu, dipasang di Galaxy A36 5G milik pemilik. Rilis publik dan Play Store ditunda sampai prototipe stabil.
- **Dampak:** Repo dibuat **private**; kebijakan privasi publik, deklarasi Play Store, dan dukungan pengguna lain belum diurus sekarang.
- **Status:** ✅ Diputuskan

## D-007 — Domain
- **Kandidat:** `sensorscroll.com` (promo Rp163.000 tahun pertama, lalu Rp225.000/tahun) dan `sensorscroll.id` (Rp219.000/tahun).
- **Catatan:** TLD murah di tahun pertama (`.online`, `.site`, `.store`, `.xyz`, `.sbs`) mahal saat perpanjang; dihindari. Harga dilihat dari tangkapan layar pemilik dan bisa berubah.
- **Status:** ⏳ Belum dibeli

## D-008 — Lisensi repo
- **Status:** ⏳ Belum diputuskan (putuskan sebelum rilis publik)

## D-009 — Penyimpanan data: lokal saja (Room + DataStore)
- **Keputusan:** Data disimpan di HP memakai Room (SQLite) untuk data berstruktur dan DataStore untuk pengaturan. Tidak ada database server, akun, atau sinkronisasi cloud.
- **Alasan:** Sejalan dengan D-001 (on-device) dan D-006 (pribadi dulu); lebih sederhana, privat, dan tanpa biaya server.
- **Rincian:** `docs/DATA_MODEL.md` dan `docs/schema.sql`.
- **Status:** ✅ Diputuskan

## D-010 — Tidak menyimpan gambar, video, atau landmark
- **Keputusan:** Hanya angka ringkasan (confidence, hitungan, ambang kalibrasi) yang boleh disimpan. Log event rinci default mati dan otomatis dibersihkan.
- **Alasan:** Privasi dan kepercayaan; mengurangi risiko jika HP hilang atau aplikasi dirilis nanti.
- **Status:** ✅ Diputuskan

## D-011 — Alat build & versi library (Fase 1)
- **Keputusan:** Android Gradle Plugin 8.7.3, Gradle 8.9, Kotlin 2.0.21, KSP 2.0.21-1.0.28, compileSdk/targetSdk 35, minSdk 26, CameraX 1.4.1, MediaPipe tasks-vision 0.10.21, Room 2.6.1.
- **Build:** hanya lewat GitHub Actions (`setup-gradle`), tanpa Gradle wrapper di repo. Model `hand_landmarker.task` diunduh saat build, tidak di-commit.
- **Antarmuka:** View klasik (XML + ViewBinding), bukan Jetpack Compose, agar lebih sedikit bagian yang bisa error pada prototipe.
- **Catatan jujur:** versi dipilih dari pengetahuan Claude dan **belum diverifikasi** terhadap build nyata. Jika ada versi yang tidak ditemukan, ganti ke versi terdekat yang tersedia dan catat di sini.
- **Status:** ✅ Diputuskan (perlu verifikasi saat build pertama)

## D-012 — Repo memakai format SHA-256; checkout manual di workflow
- **Temuan** (log GitHub Actions run #4, 11 Des 2026): `fatal: mismatched algorithms: client sha1; server sha256`. Repo `calvfinka/sensorscroll` memakai format objek SHA-256 (nomor commit 64 karakter), sedangkan `actions/checkout@v4` membuat repositori SHA-1 sehingga tidak cocok. Error "couldn't find remote ref" pada run #1–#3 adalah gejala yang sama.
- **Keputusan:** langkah "Ambil kode" memakai perintah git manual (`git init --object-format=sha256`, `fetch --depth=1`, `checkout`) sebagai pengganti `actions/checkout`.
- **Status:** ✅ Diterapkan (perlu verifikasi di build berikutnya)

## D-013 — Fase 2 bagian 1: Accessibility Service hanya untuk swipe
- **Keputusan:** `ScrollAccessibilityService` hanya memakai `dispatchGesture()` (swipe vertikal di tengah layar, jarak 60% tinggi layar, durasi 250 ms, sama dengan seed `target_apps`). `canRetrieveWindowContent=false`; event aksesibilitas diabaikan.
- **Alasan:** cukup untuk pindah video di semua aplikasi tanpa API/login sosmed; izin seminimal mungkin demi privasi dan peluang lolos Play Store nanti.
- **Urutan Fase 2:** (1) Accessibility + tombol "Uji swipe" tanpa kamera → (2) foreground service kamera → (3) tombol melayang. Tiap bagian di-build dan diuji dulu.
- **Status:** ✅ Kode ditulis 11 Des 2026, belum dikompilasi

## D-014 — Kemudahan pengaktifan + ikon (v0.2.1)
- **Keputusan:** layar utama menampilkan status aksesibilitas dan baterai, tombol "Setelan terbatas" (Info aplikasi) dan "Baterai" (daftar pengecualian optimasi baterai), serta membuka setelan Aksesibilitas dengan sorotan ke layanan SensorScroll (bekerja di sebagian HP, aman jika tidak). Notifikasi singkat saat layanan baru tersambung.
- **Batas:** Android tidak mengizinkan aplikasi menyalakan aksesibilitas sendiri atau "mengunci" izinnya; pengguna tetap menyalakan manual sekali. Setelah itu layanan tetap aktif selama tidak dimatikan pengguna/sistem (pengecualian baterai membantu).
- **Ikon:** adaptive icon vektor buatan sendiri (dua panah + cincin sensor), termasuk versi monokrom untuk ikon bertema Android 13+. Tanpa aset eksternal.
- **Status:** ✅ Kode ditulis 11 Des 2026, belum dikompilasi

## D-015 — v0.3.1: diagnosis di notifikasi, getar, hasil swipe, kamera macet dibuka ulang

- Konteks: v0.3.0 menampilkan "Aktif" tetapi di TikTok tidak ada swipe, dan pemilik tidak bisa melihat penyebabnya (kamera mati? tangan tak terbaca? swipe ditolak?).
- Keputusan: (1) HP bergetar singkat tiap gestur terbaca di luar aplikasi; (2) notifikasi menampilkan status kamera, tangan, jumlah gestur, swipe berhasil/gagal; (3) swipe memakai GestureResultCallback sehingga penolakan sistem tercatat; (4) watchdog membuka ulang kamera bila tidak ada frame 4 detik; (5) swipe sedikit melengkung, durasi 220 ms.
- Alasan: tanpa laptop/logcat, notifikasi adalah satu-satunya jendela diagnosis saat TikTok di depan.
- Status: belum dikompilasi/diuji.

## D-016 — v0.3.2: pengenalan telapak lebih cepat dan lebih akurat

- Konteks: uji v0.3.1 di A36 (11 Des 2026): swipe berjalan (4 gestur, 4 swipe berhasil, 0 gagal), tetapi sensor terasa kurang akurat dan lambat mengenali telapak.
- Temuan di kode: (1) gestur sah setelah 5 frame stabil pada 12 fps (± 0,4 dtk jeda) di atas waktu gerak; (2) keyakinan deteksi/pelacakan 0,7 membuat tangan lambat tertangkap dan mudah hilang; (3) nilai seed database lama (0,7 / 5 frame / 1200 ms / 0,15) tetap dipakai walau default kode diubah; (4) tiap frame disalin dan diputar dua kali sebagai bitmap; (5) gerakan menyamping tidak disaring.
- Keputusan: ambang gerak 0,15 → 0,10; tahan 200 → 60 ms; jendela 900 → 600 ms; keyakinan 0,7 → 0,5; frame stabil 5 → 2; cooldown 1200 → 900 ms; 12 → 20 fps; tangan hilang ≤ 500 ms tidak mereset riwayat; posisi dihaluskan (EMA 0,6); gerakan harus dominan vertikal (|dy| ≥ 1,5 × |dx|, x diskalakan 0,75); rotasi frame diserahkan ke MediaPipe (ImageProcessingOptions); konfigurasi gestur kini dari kode, bukan database; notifikasi menampilkan fps.
- Risiko: ambang lebih longgar bisa menambah salah trigger; cooldown dan syarat vertikal menahannya. fps 20 menambah baterai/panas. Belum dikompilasi/diuji.
- Status: belum dikompilasi/diuji.

## D-017 — v0.3.3: gestur satu jari + respons lebih cepat

- Konteks: uji v0.3.2 di A36 (42 gestur, 42 swipe berhasil, fps 15–16): "sudah bagus" tetapi masih kurang responsif/sensitif; pemilik minta pengenalan satu jari (telunjuk) ke atas dan ke bawah.
- Keputusan: (1) `FingerPoseRecognizer`: telunjuk lurus + minimal 2 dari 3 jari lain menekuk + arah pangkal→ujung dominan vertikal; stabil 3 frame; memicu sekali per pose (re-arm saat pose dilepas/arah berganti), cooldown 600 ms. Telunjuk ke atas = video berikutnya, ke bawah = sebelumnya. (2) Telunjuk didahulukan bila bersamaan dengan ayun telapak; cooldown global 500 ms agar tidak ada dua swipe. (3) Ayun telapak lebih sensitif: ambang 0.10→0.07, tahan 60→40 ms, jendela 600→500 ms, cooldown 900→700 ms, penghalusan 0.6→0.75, dominasi vertikal 1.5→1.3. (4) Responsivitas: fps analisis diminta tetap 30 (Camera2 AE_TARGET_FPS_RANGE) karena kamera depan turun ke 15 fps saat redup; resolusi 640x480→320x240; batas throttle 40 fps (tidak membuang frame).
- Risiko: ambang longgar + pose bisa menambah salah trigger; 30 fps tetap bisa membuat gambar lebih gelap/berisik di ruangan redup dan menambah baterai/panas. `enablePalm`/`enableFinger` di `GestureModels.kt` bisa dimatikan salah satu.
- Status: belum dikompilasi/diuji.

## D-018 — v0.4.0 (Tahap 1): kalibrasi otomatis ukuran tangan

- Konteks: ambang gerak telapak masih angka mati (naik 0.035, turun 0.07). Saat HP jauh, tangan tampak kecil sehingga gerakan sulit melewati ambang; saat HP dekat, getaran kecil mudah memicu.
- Keputusan: (1) Tiap ketuk Mulai ada fase kalibrasi (maks 12 detik): layanan mengukur panjang telapak (landmark 0→9, satuan tinggi gambar, sumbu x diskalakan 0.75) dari 20 bacaan terakhir, memakai median bila cukup stabil (selisih persentil 20–80 ≤ 15%). (2) Faktor = ukuran / 0.20 (acuan), dibatasi 0.6–1.6; ambang naik dan turun dikalikan faktor. HP jauh → ambang lebih kecil, HP dekat → lebih besar. (3) Selama kalibrasi gestur belum aktif; selesai ditandai getar + pesan. (4) Bila tangan tidak terlihat sampai waktu habis: pakai hasil kalibrasi terakhir (disimpan di SharedPreferences via `AppPrefs`), atau ambang standar jika belum pernah. (5) Pose telunjuk memakai rasio sehingga tidak perlu diskalakan.
- Catatan: ukuran acuan 0.20 adalah perkiraan; perlu disetel dari hasil uji (TESTING L). Kalibrasi hanya di awal; bila HP digeser jauh/dekat saat berjalan, Berhenti lalu Mulai untuk mengulang.
- Status: belum dikompilasi/diuji.

## D-019 — APK release signed lewat GitHub Secrets

- Konteks: APK debug memicu peringatan saat pasang dan memakai kunci debug dari cache Actions.
- Keputusan: (1) `signingConfigs.release` di `app/build.gradle.kts` membaca `KEYSTORE_PATH`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD` dari environment; tidak ada kunci/password di repo. (2) `assembleRelease` gagal jelas bila variabel kosong (mencegah APK unsigned lolos). (3) Workflow baru `build-release.yml`: keystore dipulihkan dari secret `KEYSTORE_BASE64` ke folder sementara runner, dihapus setelah build, tanda tangan diverifikasi dengan `apksigner`, hasil bernama `SensorScroll-release-signed.apk`; debug kini `SensorScroll-debug.apk`. (4) R8/minify dimatikan, lint tidak menggagalkan build. (5) Tag `v*` melampirkan APK ke GitHub Releases.
- Konsekuensi: kunci beda dari debug, jadi pemasangan pertama harus copot versi debug (izin Aksesibilitas diaktifkan ulang). Play Protect tetap bisa memperingatkan sideload; hanya Play Store yang menghilangkannya.
- Status: belum dijalankan; menunggu secrets diisi pemilik.

## D-020 — v0.5.0: pemasangan 3 langkah + tampilan ringan

- Konteks: pemasangan APK harus melewati Play Protect dan izin aksesibilitas (termasuk "Setelan terbatas" Android 13+); layar lama satu tombol + tombol bantuan abu-abu membingungkan.
- Keputusan: (1) layar bertahap: Kamera (+notifikasi) → Aksesibilitas → Baterai (opsional), hanya langkah aktif terbuka, status dicek ulang tiap onResume; (2) setelah aksesibilitas menyala, layanan membawa aplikasi kembali ke depan otomatis (flag `awaitingAccessibility`); (3) kartu bantuan "Setelan terbatas" muncul otomatis bila aksesibilitas belum nyala setelah dicoba (Android 13+); (4) kartu Mulai + pilihan mode (telunjuk+telapak / telunjuk saja / telapak saja) disimpan di AppPrefs dan dibaca GestureService; (5) tema selalu gelap, tanpa animasi/gambar/dependensi baru, target sentuh ≥ 48dp, layar bisa digulir untuk HP kecil; (6) panduan Play Protect/Auto Blocker di `docs/INSTALL.md` dan dialog bantuan di aplikasi.
- Batas: Android tidak mengizinkan aplikasi menyalakan aksesibilitas, melewati Play Protect, atau mendeteksi "setelan terbatas" secara pasti; semuanya tetap langkah manual sekali. Teks menu Samsung bisa berbeda per versi One UI.
- Status: ditulis 12 Des 2026, belum dikompilasi/diuji.

## D-021 — v0.5.1: Like dengan jempol 1 detik

- Konteks: pemilik minta Like hands-free. Jempol ke atas ditahan 1 detik = Like; caranya mengikuti aplikasi yang terbuka.
- Keputusan: (1) `ThumbsUpRecognizer`: empat jari menekuk + jempol lurus dominan vertikal ke atas, ujung jempol di atas pergelangan dan semua ujung jari; tahan `likeHoldMs` = 1000 ms (berbasis timestamp, putus ≤ 250 ms tidak mengulang hitungan); memicu sekali per tahanan, re-arm setelah pose hilang ≥ 600 ms. (2) Deteksi aplikasi: `ScrollAccessibilityService` mencatat `packageName` dari event `TYPE_WINDOW_STATE_CHANGED` (di memori saja), mengabaikan systemui dan keyboard. Config `canRetrieveWindowContent` tetap false: isi layar tidak dibaca. (3) TikTok (`com.zhiliaoapp.musically`, `com.ss.android.ugc.trill`, TikTok Lite) dan Instagram → double tap tengah layar (dua ketukan 40 ms, selang 130 ms, satu gestur). YouTube (`com.google.android.youtube`) → satu ketukan di titik tetap kanan layar (93% lebar, 48% tinggi). App lain: tidak ada yang diketuk, dihitung "app tak dikenal". (4) Getar dua pulse pendek hanya setelah sistem melaporkan tap selesai (`onCompleted`); getar scroll tetap satu pulse. (5) Tombol on/off `likeEnabled` di AppPrefs (default nyala), dibaca layanan tiap frame sehingga berlaku seketika. (6) Di layar SensorScroll sendiri Like hanya latihan, tidak mengetuk.
- Batas yang diketahui: (a) Tanpa membaca layar, aplikasi tidak tahu apakah video sudah di-Like. TikTok/Reels: double tap pada video yang sudah di-Like tetap Like. YouTube Shorts: tombol Like bersifat toggle, jadi tap kedua membatalkan Like. (b) Tidak bisa membedakan Shorts dari video YouTube biasa; di video biasa ketukan kanan layar hanya memunculkan kontrol. (c) Posisi tombol Like Shorts dan daftar nama paket adalah perkiraan; perlu diuji di A36 dan disetel (TESTING M). (d) Alternatif lebih akurat: cari tombol lewat teks/ID elemen dengan `canRetrieveWindowContent=true`, tetapi itu mengubah janji privasi dan ditinjau ketat Google Play; tidak dipilih.
- Status: ditulis 12 Des 2026, belum dikompilasi/diuji.

## D-022 — v0.5.2: Telapak ditahan = Home, HP tengkurap = Jangan Ganggu

- Konteks: pemilik minta dua pintasan baru, masing-masing dengan tombol on/off sendiri (default nyala).
- Keputusan Home: (1) `OpenPalmHoldRecognizer`: empat jari lurus (ujung > 1,12× sendi tengah dan > 1,45× pangkal jari, dari pergelangan) + jempol menjauh dari pangkal telunjuk; tahan `homeHoldMs` = 1500 ms berbasis timestamp frame. Pusat telapak tidak boleh bergeser > 0,35× panjang telapak selama menahan, dan gestur scroll yang terbaca membatalkan hitungan, jadi ayunan telapak tidak jadi Home. (2) Aksi: `performGlobalAction(GLOBAL_ACTION_HOME)` lewat `ScrollAccessibilityService.goHome()`; tidak butuh izin tambahan. (3) Getar 2x (waveform yang sama dengan Like) hanya bila sistem menerima perintah. (4) Jeda `homeCooldownMs` = 2000 ms setelah memicu; ditambah pose harus dilepas ≥ 600 ms sebelum bisa memicu lagi, jadi menahan telapak lama tidak menekan Home berulang. (5) Setelah kalibrasi (yang juga memakai telapak terbuka) pose harus dilepas dulu. (6) Di layar SensorScroll sendiri hanya latihan, tidak menekan Home.
- Keputusan Jangan Ganggu: (1) `FaceDownDetector` membaca accelerometer: tengkurap bila sumbu Z ≤ −8,0 m/s² (±35° dari rebah) selama 1000 ms; kembali normal bila Z ≥ −5,0 selama 300 ms (hysteresis supaya tidak bolak-balik). Waktu dari timestamp sensor, jadi benar walau event datang berkelompok. (2) Mode yang dipakai `INTERRUPTION_FILTER_PRIORITY` (sama seperti tombol Jangan Ganggu biasa; alarm dan pengecualian pilihan pengguna tetap lewat), bukan Total Silence yang juga membisukan alarm. (3) Kita hanya mematikan Jangan Ganggu yang kita nyalakan sendiri (`dndByUs`) dan hanya bila filter masih PRIORITY; Jangan Ganggu yang sudah dinyalakan pengguna dibiarkan. Berhenti/Stop atau tombol dimatikan saat sedang tengkurap juga mengembalikannya. (4) Izin `ACCESS_NOTIFICATION_POLICY` (akses Jangan Ganggu) ditawarkan SEKALI lewat dialog saat kartu Mulai pertama tampil (`AppPrefs.dndAsked`); bila ditolak, teks peringatan di kartu bisa diketuk untuk memberi izin kapan saja. (5) Layar mati: dipakai accelerometer wake-up dengan batching 2 detik (`SCREEN_OFF_BATCH_US`) supaya bisa mendeteksi tanpa menahan CPU terus menyala. Layar nyala: sensor biasa tanpa batching. (6) Tombol silent dibaca layanan tiap ±1,5 detik (watchdog), jadi berlaku dalam beberapa detik.
- Batas yang diketahui: (a) Home hanya mengecilkan aplikasi ke layar Home, tidak mematikan prosesnya. (b) Saat layar mati, Jangan Ganggu menyala ± 1-3 detik setelah tengkurap dan mati beberapa detik setelah HP diangkat (batching); mode Doze lama bisa menunda lebih jauh. Batching 2 detik menambah konsumsi baterai semalaman; naikkan `SCREEN_OFF_BATCH_US` bila boros. (c) Bila proses aplikasi dimatikan paksa saat sedang tengkurap, Jangan Ganggu tetap menyala sampai dimatikan manual. (d) Deteksi telapak mengandalkan 5 jari menghadap kamera; jari yang terlalu miring/menunjuk ke kamera bisa gagal terbaca.
- Status: ditulis 12 Des 2026, belum dikompilasi/diuji.

## D-023 — v0.5.3: onboarding 5 halaman (sekali tampil)

- Konteks: pemilik minta panduan awal di dalam aplikasi, termasuk teks Privasi & Ketentuan yang layak untuk Google Play dan halaman donasi.
- Keputusan: (1) `OnboardingActivity` dengan 5 halaman: Selamat Datang, Cara Pakai, Izin yang dipakai, Privasi & Ketentuan, Donasi (QRIS + nomor rekening + tombol Salin + tombol Lewati). Satu layout, halaman diganti lewat visibility (tanpa dependensi ViewPager baru), tombol Kembali sistem mundur satu halaman. (2) `MainActivity` tetap launcher: bila `AppPrefs.onboardingDone` false, membuka onboarding lalu `finish()`; setelah selesai/Lewati flag jadi true dan MainActivity langsung terbuka. Pengguna yang memperbarui dari v0.5.2 juga melihatnya sekali. (3) Onboarding tidak meminta izin apa pun; hanya menjelaskan. Izin tetap diminta bertahap di layar utama. (4) Tombol di halaman 4 berbunyi "Setuju & Lanjut" sebagai tindakan persetujuan eksplisit. (5) Teks privasi memuat pengungkapan Layanan Aksesibilitas (hanya nama aplikasi terbuka, tidak membaca isi layar), kamera diproses di perangkat tanpa simpan/kirim, tanpa izin internet/akun/iklan/analitik, data lokal (pengaturan + catatan sesi) tanpa cadangan cloud, serta ketentuan: pemakaian pribadi, bukan afiliasi TikTok/Instagram/YouTube, jangan dipakai saat mengemudi, tanpa jaminan, donasi sukarela. (6) Gambar QRIS diperkecil ke 900 px dan dikuantisasi 64 warna (±96 KB); hasilnya diverifikasi tetap terbaca dan isinya sama dengan gambar asli. Tombol Salin menyalin nomor rekening apa adanya.
- Batas yang diketahui: (a) Google Play mewajibkan kebijakan privasi di URL publik; teks dalam aplikasi saja tidak cukup (rencana `web/privacy.html`, lihat PERMISSIONS). Teks di aplikasi belum memuat kontak pengembang karena belum ada alamat resmi. (b) Permintaan donasi di dalam aplikasi di Play Store bisa ditanyai peninjau; pertahankan sifat sukarela dan tanpa membuka fitur, dan pertimbangkan menyembunyikan halaman donasi di build Play bila ditolak. (c) Teks hukum ini draf umum, bukan nasihat hukum.
- Status: ditulis 12 Des 2026, belum dikompilasi/diuji.

## D-024 — v0.5.4: gestur lebih tahan cahaya (gelap/terang) dan tidak mudah salah trigger

- Konteks: hasil uji v0.5.3 di A36: semua deteksi gestur terlalu responsif (sering terpicu sendiri) dan kurang akurat, baik di ruangan terang maupun gelap. Penyebab yang ditemukan di kode: (a) ambang scroll sengaja dilonggarkan di v0.3.3/D-018 (naik 0.035, turun 0.07, tahan 40 ms, 2 frame); (b) stabilitas pose dihitung per frame, padahal fps bisa 15-30 tergantung cahaya; (c) kamera dipaksa tetap 30 fps sehingga eksposur pendek dan gambar gelap/berisik di ruangan redup; (d) tidak ada koreksi kecerahan, jadi tangan kurang terbaca saat gelap atau silau; (e) tangan yang terpotong tepi gambar tetap dianggap sah; (f) gerakan mengangkat tangan terbaca sebagai swipe.
- Keputusan, cahaya: (1) `LightNormalizer`: tiap frame diukur kecerahan (histogram disampel jarang, dihaluskan antar-frame); bila rata-rata < 80 (gelap), > 175 (terang), atau kontras rendah, kontras diregangkan dan gamma digeser ke tengah sebelum masuk ke MediaPipe. Frame normal tidak diubah. Gambar tidak disimpan. (2) `CameraRunner` memilih rentang fps kamera depan 15-30 dari yang dilaporkan perangkat, jadi di ruangan gelap kamera boleh menurunkan fps demi eksposur lebih panjang; cadangan tetap 30-30. (3) Saat gelap (<80) ambang gerak dan waktu stabil pose ×1,3, saat terang (>175) ×1,15, karena landmark lebih bergetar. (4) Notifikasi dan layar utama menampilkan "cahaya: gelap/normal/terang".
- Keputusan, akurasi: (1) Ambang scroll: naik 0.035→0.06, turun 0.07→0.10, tahan 40→90 ms, jendela 500→600 ms, 2→3 frame stabil, cooldown 700→900 ms, dominasi vertikal 1,3→1,6, penghalusan 0,75→0,6. (2) Gerakan 400 ms pertama sejak tangan muncul diabaikan (mengangkat tangan bukan swipe). (3) Pose telunjuk kini berbasis waktu: stabil 180 ms (bukan 3 frame), toleransi putus 100 ms, cooldown 800 ms, ambang jari lebih ketat (lurus 1,15/1,55, menekuk ≤1,0, dominasi vertikal 1,6). (4) Jempol: jari menekuk ≤1,0, panjang jempol ≥0,6 telapak, dominasi vertikal 1,5, margin di atas jari 0,15, dan tangan tidak boleh bergeser >0,5 telapak selama 1 detik menahan. (5) Home: jari lurus 1,15/1,5, jempol terbuka ≥0,6, telapak harus menghadap kamera (lebar ≥0,55 panjang), batas bergeser 0,35→0,25. (6) Keyakinan deteksi MediaPipe 0,5→0,6 (pelacakan 0,5). (7) Tangan yang landmark-nya keluar dari gambar (>2% dari tepi) dianggap tidak ada.
- Risiko: ambang lebih ketat bisa membuat gestur terasa kurang peka atau perlu lebih tegas; koreksi gamma menambah ±3-6 ms per frame dan bisa menguatkan noise di ruangan sangat gelap; fps turun ke 15 di gelap membuat swipe terasa sedikit lambat. Semua angka disetel di bagian TESTING P.
- Status: ditulis 12 Des 2026, belum dikompilasi/diuji.

## D-025 — v0.5.5: kepekaan bisa dipilih pengguna, nilai bawaan digeser ke tengah

- Konteks: v0.5.3 terlalu responsif dan kurang akurat; v0.5.4 memperketat semuanya sekaligus sehingga jadi kurang responsif (D-024 terlalu keras). Satu set angka tidak cocok untuk semua orang, ruangan, dan jarak HP.
- Keputusan: (1) Pilihan **Kepekaan gestur: Rendah / Sedang / Tinggi** di kartu Mulai (`AppPrefs.sensitivity`, bawaan Sedang, berlaku saat Mulai berikutnya), dipetakan lewat `GestureConfig.forSensitivity`. Rendah = nilai D-024 (paling jarang salah trigger); Tinggi = nilai v0.5.3 (paling cepat); Sedang = titik tengah (naik 0,045 / turun 0,085, tahan 60 ms, 2 frame, cooldown 800 ms, pose telunjuk stabil 120 ms, abaikan 250 ms pertama setelah tangan muncul, dominasi vertikal 1,45, keyakinan 0,55). (2) Perbaikan struktural D-024 dipertahankan: koreksi cahaya `LightNormalizer`, pose telunjuk berbasis waktu, toleransi putus bacaan, faktor derau gelap/terang. (3) Dilonggarkan: faktor derau gelap 1,3→1,2 dan terang 1,15→1,1; gerbang tepi gambar kini hanya memeriksa pangkal telapak dengan toleransi 6% (sebelumnya semua 21 titik, 2%), karena ujung jari yang sedikit keluar gambar tidak perlu membatalkan gestur; jempol (panjang ≥0,5, dominasi 1,35, margin 0,12, menekuk ≤1,03) dan Home (jari 1,13/1,47, jempol ≥0,55, menghadap ≥0,5, batas geser 0,3) dikembalikan ke titik tengah; rentang fps kamera condong ke batas bawah setinggi mungkin (maks 24) supaya tetap responsif.
- Risiko: tiga tingkat tetap perkiraan; perlu diuji di A36 (TESTING P). Bila Sedang masih meleset, pakai Tinggi atau Rendah dan laporkan angka salah-trigger per menit agar bawaan bisa disetel lagi.
- Status: ditulis 12 Des 2026, belum dikompilasi/diuji.

## D-026 — v0.5.6: ambang Sedang naik 0,035 / turun 0,07 + kestabilan semua gestur

- Konteks: pemilik minta ambang bawaan naik 0,035 dan turun 0,07, serta gestur lebih stabil dan akurat. Angka ini sama dengan v0.3.3 yang dulu terlalu mudah salah trigger (D-024), jadi pelonggaran ambang diimbangi penguat kestabilan.
- Keputusan, ambang: Sedang = naik 0,035 / turun 0,07 (juga acuan `HandSize.REFERENCE`). Rendah = nilai Sedang lama (0,045 / 0,085). Tinggi digeser ke 0,028 / 0,055.
- Keputusan, kestabilan: (1) Ayun telapak: frame stabil bawaan 2→3; penghalusan 0,68→0,6; cek "ekor gerakan" (`tailFraction`, jendela 120 ms): perpindahan terakhir harus masih searah dan minimal sebagian ambang, jadi gerak kembali tangan tidak terbaca sebagai gestur. (2) Telunjuk: waktu stabil 120→140 ms, toleransi putus 100→160 ms, re-arm 2→4 frame tanpa pose. (3) Jempol/Home: toleransi putus 300/250→350/300 ms dan re-arm 600→800 ms.
- Risiko: bila masih terlalu peka, naikkan ke Rendah atau setel `tailFraction`/`minStableFrames`; bila kurang peka, turunkan `tailFraction`. Perlu uji di A36 (TESTING P).
- Status: ditulis 12 Des 2026, belum dikompilasi/diuji.
