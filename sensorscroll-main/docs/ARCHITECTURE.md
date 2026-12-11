# ARCHITECTURE — SensorScroll

Letak di repo: `docs/ARCHITECTURE.md`
Status: **draf perencanaan** (Kotlin native, lihat keputusan D-005 di `DECISIONS.md`)

---

## 1. Gambaran besar

```
Kamera depan
    │
    ▼
[CameraX] ──frame──▶ [Detektor (MediaPipe)] ──landmark──▶ [Pengenal Gestur]
                                                              │
                                                       event gestur
                                                              ▼
                                                      [Pengendali Aksi]
                                                              │
                                                    perintah scroll naik/turun
                                                              ▼
                                              [Accessibility Service] ──▶ TikTok / IG / X / dll
```

Semua langkah berjalan di perangkat. Tidak ada frame yang disimpan atau dikirim keluar.

## 2. Komponen

| Komponen | Tugas | Fase |
|----------|-------|------|
| **CameraX** | Mengambil frame kamera depan dengan resolusi & fps rendah | 1 |
| **Detektor tangan** (MediaPipe Hands) | Mengubah frame menjadi titik landmark tangan | 1 |
| **Pengenal gestur** | Mengubah rangkaian landmark menjadi event: `SCROLL_UP`, `SCROLL_DOWN` | 1 |
| **Penstabil (debounce)** | Mengabaikan gestur singkat/tidak sengaja, memberi jeda antar aksi | 1 |
| **Pengendali aksi** | Menerima event, memeriksa apakah fitur aktif, meneruskan ke layanan aksesibilitas | 2 |
| **Accessibility Service** | Mengirim gestur scroll ke aplikasi di layar | 2 |
| **Foreground Service** | Menjaga kamera tetap hidup + notifikasi "Kamera aktif" | 2 |
| **Overlay floating button** | Tombol on/off cepat di atas aplikasi lain | 2 |
| **Detektor wajah** (MediaPipe Face Mesh/Face Landmarker) | Kedipan & anggukan kepala | 3 |
| **Kalibrasi** | Menyesuaikan ambang deteksi per pengguna | 3 |
| **Pengaturan** | Sensitivitas, jeda, pilih gestur, mode hemat baterai | 4 |

## 3. Alur data (Fase 1–2)

1. Pengguna menyalakan SensorScroll (tombol di aplikasi atau floating button).
2. Foreground service mulai, notifikasi "Kamera aktif" muncul.
3. CameraX mengirim frame (target 10–15 fps) ke detektor.
4. Detektor mengeluarkan landmark; pengenal gestur menilai posisi/gerakan telapak.
5. Penstabil memastikan gestur konsisten beberapa frame sebelum dianggap sah.
6. Pengendali aksi memerintahkan Accessibility Service melakukan swipe vertikal.
7. Setelah aksi, ada jeda (cooldown) agar tidak scroll berkali-kali.

## 4. Struktur modul yang disarankan (Kotlin)

```
app/src/main/java/.../sensorscroll/
├── camera/          # CameraX, pengelola frame
├── detection/       # Pembungkus MediaPipe (tangan, wajah)
├── gesture/         # Pengenal gestur + penstabil
├── action/          # Pengendali aksi
├── service/         # Foreground service, Accessibility Service
├── overlay/         # Floating button
├── data/            # Room (SQLite) + DataStore, lihat DATA_MODEL.md
├── settings/        # Penyimpanan pengaturan
└── ui/              # Layar utama, onboarding izin, kalibrasi
```

## 5. Pertimbangan performa & baterai

- Resolusi frame kecil (mis. sekitar 480p) sudah cukup untuk deteksi tangan.
- Turunkan fps saat tidak ada tangan terdeteksi.
- Otomatis berhenti saat layar mati atau saat aplikasi target tidak di depan.
- Pantau suhu perangkat; matikan sementara jika terlalu panas.

## 6. Keamanan & privasi

- Frame hanya hidup di memori, tidak ditulis ke penyimpanan.
- Tidak ada permintaan jaringan untuk pemrosesan.
- Accessibility Service hanya dipakai untuk aksi scroll; tidak membaca isi layar atau input pengguna.
- Indikator kamera selalu terlihat saat aktif.

## 7. Hal yang masih perlu diuji

- Seberapa andal swipe via Accessibility Service di TikTok, Reels, Shorts, X di A36.
- Perilaku kamera depan saat aplikasi lain di foreground (Android 14/15).
- Tingkat salah-trigger dalam pemakaian sehari-hari.
- Konsumsi baterai per jam pada fps berbeda.

## 8. Status implementasi (Fase 1)

| Komponen | Status |
|----------|--------|
| CameraX (kamera depan, ±12 fps, 640×480) | Ditulis, belum diuji |
| Detektor tangan (MediaPipe Hand Landmarker, LIVE_STREAM) | Ditulis, belum diuji |
| Pengenal gestur telapak naik/turun + penstabil + cooldown | Ditulis, belum diuji |
| Database Room (seed, baca konfigurasi, catat sesi) | Ditulis, belum diuji |
| Layar uji (pratinjau, status, tombol Mulai/Berhenti/Tandai salah trigger) | Ditulis, belum diuji |
| Berhenti otomatis saat suhu HP tinggi | Ditulis, belum diuji |
| Pengendali aksi, Accessibility Service, Foreground Service, overlay | Belum (Fase 2) |
| Detektor wajah, kalibrasi, DataStore | Belum (Fase 3–4) |

Kode ada di `app/src/main/java/com/sensorscroll/app/` dengan paket `camera/`, `detection/`, `gesture/`, `data/`.
