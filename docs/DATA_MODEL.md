# DATA MODEL — SensorScroll

Letak di repo: `docs/DATA_MODEL.md`
Skema SQL acuan: `docs/schema.sql`
Status: **rancangan** (belum ada kode; sesuai keputusan D-001, D-005, D-006)

---

## 1. Prinsip

1. **Tidak ada database server.** Pemrosesan on-device (D-001) dan target pribadi (D-006), jadi semua data tersimpan lokal di HP.
2. **Tidak menyimpan gambar, video, maupun titik landmark.** Yang disimpan hanya angka ringkasan (confidence, hitungan, ambang kalibrasi).
3. **Dua tempat penyimpanan:**
   - **DataStore** → pengaturan sederhana (kunci-nilai).
   - **Room (SQLite)** → data berstruktur: aplikasi target, pemetaan gestur, kalibrasi, sesi pemakaian, log event.
4. Pengguna bisa **menghapus semua data** dengan satu tombol, dan log event otomatis dibersihkan.

---

## 2. Struktur data di memori (tidak disimpan)

Dipakai saat aplikasi berjalan, lalu dibuang.

| Struktur | Isi | Umur |
|----------|-----|------|
| `CameraFrame` | Frame dari CameraX | Dibuang segera setelah diproses |
| `LandmarkFrame` | Titik landmark tangan/wajah + timestamp | Hanya beberapa frame terakhir (jendela geser) |
| `GestureCandidate` | Jenis gestur, confidence, jumlah frame stabil | Sampai lolos/ditolak penstabil |
| `GestureEvent` | Gestur sah yang lolos penstabil | Sesaat, diteruskan ke pengendali aksi |
| `ActionCommand` | Aksi (`SCROLL_NEXT`, dll.) + paket aplikasi target | Sesaat, diteruskan ke Accessibility Service |
| `ServiceState` | `IDLE`, `STARTING`, `RUNNING`, `PAUSED`, `STOPPING`, `ERROR` | Selama layanan hidup |

Alur: `CameraFrame → LandmarkFrame → GestureCandidate → GestureEvent → ActionCommand`.

---

## 3. DataStore (pengaturan)

| Kunci | Tipe | Default | Keterangan |
|-------|------|---------|------------|
| `onboarding_done` | Boolean | false | Sudah lewat onboarding izin |
| `master_enabled` | Boolean | false | Saklar utama fitur |
| `camera_fps` | Int | 12 | Target fps kamera (10–15) |
| `camera_resolution_preset` | String | `LOW_480P` | Resolusi analisis |
| `battery_saver_mode` | Boolean | true | Turunkan fps saat tak ada tangan |
| `auto_pause_screen_off` | Boolean | true | Berhenti saat layar mati |
| `auto_pause_not_target_app` | Boolean | true | Jeda jika aplikasi di depan bukan target |
| `floating_button_enabled` | Boolean | false | Tombol on/off melayang |
| `show_camera_indicator` | Boolean | true | Indikator kamera aktif (tidak bisa dimatikan untuk notifikasi sistem) |
| `debug_event_log_enabled` | Boolean | false | Simpan `gesture_events` untuk debugging |
| `event_log_retention_days` | Int | 7 | Lama simpan log event |
| `thermal_stop_level` | Int | 3 | Level suhu perangkat saat layanan berhenti otomatis |

---

## 4. Room (SQLite)

### 4.1 Diagram relasi

```
calibration_profiles 1 ──< usage_sessions 1 ──< gesture_events
target_apps (berdiri sendiri; dirujuk lewat package_name di log)
gesture_mappings (berdiri sendiri)
```

### 4.2 Tabel

**`target_apps`** — aplikasi yang boleh dikendalikan.

| Kolom | Tipe | Keterangan |
|-------|------|------------|
| `package_name` | TEXT PK | Contoh: `com.instagram.android` |
| `display_name` | TEXT | Nama tampilan |
| `is_enabled` | INTEGER (0/1) | Boleh di-scroll atau tidak |
| `swipe_distance_pct` | INTEGER | Jarak swipe, % tinggi layar (20–90) |
| `swipe_duration_ms` | INTEGER | Durasi swipe (100–800 ms) |
| `created_at`, `updated_at` | INTEGER | Epoch milidetik |

**`gesture_mappings`** — gestur apa memicu aksi apa.

| Kolom | Tipe | Keterangan |
|-------|------|------------|
| `id` | INTEGER PK | |
| `gesture_type` | TEXT UNIQUE | `PALM_MOVE_UP`, `PALM_MOVE_DOWN`, `DOUBLE_BLINK`, `HEAD_NOD_DOWN`, `HEAD_NOD_UP` |
| `action` | TEXT | `SCROLL_NEXT`, `SCROLL_PREVIOUS`, `TOGGLE_PAUSE` |
| `is_enabled` | INTEGER | Gestur mata/kepala mati sampai Fase 3 |
| `min_confidence` | REAL | Ambang keyakinan (0–1) |
| `min_stable_frames` | INTEGER | Jumlah frame berturut-turut agar dianggap sah |
| `cooldown_ms` | INTEGER | Jeda setelah aksi |

Catatan istilah: di aplikasi video pendek, "video berikutnya" = swipe **ke atas**. Karena itu aksi dinamai `SCROLL_NEXT` / `SCROLL_PREVIOUS`, bukan "atas/bawah", supaya tidak membingungkan. Pemetaan bawaan: telapak bergerak naik → `SCROLL_NEXT`. Pengguna bisa menukarnya.

**`calibration_profiles`** — hasil kalibrasi per pengguna/kondisi.

| Kolom | Tipe | Keterangan |
|-------|------|------------|
| `id` | INTEGER PK | |
| `name` | TEXT | Misal "Siang di kamar" |
| `is_active` | INTEGER | Hanya satu profil aktif |
| `palm_move_threshold` | REAL | Jarak gerak telapak minimum (relatif) |
| `palm_hold_ms` | INTEGER | Lama tahan gerak |
| `blink_ear_threshold` | REAL | Ambang rasio bukaan mata (EAR) |
| `blink_max_gap_ms` | INTEGER | Selang maksimum untuk kedipan ganda |
| `head_pitch_threshold_deg` | REAL | Sudut anggukan minimum |
| `lighting_note` | TEXT | Catatan kondisi cahaya (opsional) |
| `created_at`, `updated_at` | INTEGER | |

**`usage_sessions`** — satu baris per sekali layanan dinyalakan.

| Kolom | Tipe | Keterangan |
|-------|------|------------|
| `id` | INTEGER PK | |
| `started_at`, `ended_at` | INTEGER | `ended_at` kosong jika masih jalan |
| `stop_reason` | TEXT | `USER`, `SCREEN_OFF`, `OVERHEAT`, `PERMISSION_LOST`, `ERROR` |
| `gestures_detected` | INTEGER | Total gestur terdeteksi |
| `actions_executed` | INTEGER | Total scroll yang dijalankan |
| `false_trigger_marked` | INTEGER | Salah-trigger yang ditandai pengguna |
| `avg_fps` | REAL | Rata-rata fps |
| `battery_start_pct`, `battery_end_pct` | INTEGER | Untuk menghitung konsumsi baterai |
| `max_thermal_status` | INTEGER | Level suhu tertinggi selama sesi |
| `calibration_profile_id` | INTEGER FK | Profil yang dipakai (boleh kosong) |

**`gesture_events`** — log rinci (opsional, default mati, hanya untuk debugging).

| Kolom | Tipe | Keterangan |
|-------|------|------------|
| `id` | INTEGER PK | |
| `session_id` | INTEGER FK | Hapus sesi → event ikut terhapus |
| `ts` | INTEGER | Epoch milidetik |
| `gesture_type` | TEXT | |
| `confidence` | REAL | |
| `accepted` | INTEGER | Lolos jadi aksi atau tidak |
| `reject_reason` | TEXT | `LOW_CONFIDENCE`, `NOT_STABLE`, `COOLDOWN`, `APP_NOT_TARGET`, `PAUSED` |
| `action` | TEXT | Aksi yang dijalankan (jika lolos) |
| `target_package` | TEXT | Aplikasi di depan saat itu |

### 4.3 Retensi & penghapusan

- `gesture_events` dihapus otomatis jika lebih tua dari `event_log_retention_days`.
- `usage_sessions` boleh disimpan lama karena hanya berisi angka ringkasan; tetap ada tombol hapus.
- Tombol **"Hapus semua data"**: kosongkan semua tabel + reset DataStore (kecuali `onboarding_done` jika pengguna mau).

---

## 5. Data awal (seed)

Diisi saat database pertama dibuat (isi lengkapnya ada di `schema.sql`):

- `target_apps`: TikTok, Instagram, YouTube, X.
- `gesture_mappings`: telapak naik/turun aktif; kedipan ganda dan anggukan kepala **nonaktif** sampai Fase 3.
- `calibration_profiles`: satu profil "Default" aktif.

**Penting:** nama paket aplikasi bisa berbeda antar versi/varian (misalnya TikTok Lite). Verifikasi di Galaxy A36 sebelum dianggap final.

---

## 6. Versi & migrasi

- Room versi awal = 1.
- Aktifkan ekspor skema Room ke folder `app/schemas/` agar riwayat skema tercatat di Git.
- Setiap perubahan tabel → naikkan versi + tulis migrasi + perbarui `schema.sql` dan dokumen ini.
- `schema.sql` adalah **acuan desain**; sumber kebenaran saat kode ada adalah entity Room, dan keduanya harus dijaga sama.

## 7. Di luar cakupan (sengaja)

- Sinkronisasi cloud atau akun pengguna.
- Backend/server (mis. Supabase, Firebase).
- Analitik/telemetri yang dikirim keluar perangkat.

Jika nanti rilis publik, keputusan ini perlu ditinjau ulang dan dicatat di `DECISIONS.md`.

## 8. Catatan implementasi Room (Fase 1)

- Entity ada di `app/.../data/Entities.kt`; seed di `AppDatabase.kt` (callback `onCreate`).
- Dipakai di Fase 1: **baca** `gesture_mappings` (ambang) dan `calibration_profiles` (profil aktif); **tulis** `usage_sessions` (satu baris per sesi, diperbarui saat berhenti).
- Belum dipakai: `target_apps`, `gesture_events`, dan seluruh DataStore (menunggu Fase 2–4).
- Batasan `CHECK` dan indeks unik parsial pada `schema.sql` tidak bisa ditulis di entity Room, jadi "satu profil aktif" dan rentang nilai dijaga lewat kode saat fitur pengaturan dibuat.
- Setelah build pertama, Room menulis skema ke `app/schemas/`; berkas itu sebaiknya di-commit.
