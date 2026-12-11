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
- **Status:** ⏳ **Belum diputuskan pemilik** (dokumen lain memakai asumsi Kotlin sementara)

## D-006 — Target pengguna awal: pribadi atau publik
- **Konteks:** Menentukan seberapa cepat urusan kebijakan privasi, Play Store, dan dukungan pengguna harus disiapkan.
- **Status:** ⏳ Belum diputuskan pemilik

## D-007 — Domain
- **Kandidat:** `sensorscroll.com` (promo Rp163.000 tahun pertama, lalu Rp225.000/tahun) dan `sensorscroll.id` (Rp219.000/tahun).
- **Catatan:** TLD murah di tahun pertama (`.online`, `.site`, `.store`, `.xyz`, `.sbs`) mahal saat perpanjang; dihindari. Harga dilihat dari tangkapan layar pemilik dan bisa berubah.
- **Status:** ⏳ Belum dibeli

## D-008 — Lisensi repo
- **Status:** ⏳ Belum diputuskan (putuskan sebelum rilis publik)
