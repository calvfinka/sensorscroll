# Panduan 1x: APK Release Signed

Tujuan: APK memakai kunci milikmu sendiri, bernama jelas `SensorScroll-release-signed.apk`, dan update berikutnya bisa menimpa yang lama.

**Aturan emas:** keystore dan password **tidak pernah** masuk repo atau chat. Semuanya hanya di GitHub Secrets + cadangan pribadimu.

## 0. Jujur soal Play Protect

Tanda tangan sendiri membuat APK sah dipasang dan bisa di-update. Tetapi Play Protect bisa tetap menampilkan peringatan "aplikasi tidak dikenal" untuk APK di luar Play Store (apalagi yang minta Aksesibilitas). Itu normal untuk sideload: ketuk **Detail → Tetap instal**. Peringatan benar-benar hilang hanya jika rilis lewat Play Store.

## 1. Buat keystore (sekali seumur hidup)

keytool butuh Java. Dari HP, dua cara:

- **Codespaces** (browser): github.com/codespaces → buka terminal.
- **Termux**: `pkg install openjdk-17`

Buat di folder **di luar repo** (home), bukan di dalam folder proyek:

```
cd ~
keytool -genkeypair -v -keystore sensorscroll-release.jks \
  -alias sensorscroll -keyalg RSA -keysize 2048 -validity 10000
```

keytool akan menanyakan sendiri (ketik langsung, jangan tulis di perintah):

1. `Enter keystore password:` → buat password kuat, **catat di password manager**.
2. Nama, organisasi, dst → boleh diisi seadanya.
3. `Enter key password` → tekan **Enter** (= sama dengan password keystore) atau isi lain.

Alias di contoh: `sensorscroll` (ini nilai `KEY_ALIAS`).

## 2. Ubah ke Base64

```
base64 -w0 sensorscroll-release.jks > keystore.b64.txt
```

(Termux: sama. Jika `-w0` ditolak: `base64 sensorscroll-release.jks | tr -d '\n' > keystore.b64.txt`.)

Salin isi `keystore.b64.txt` (satu baris panjang) untuk langkah 3: `cat keystore.b64.txt`.

## 3. Isi GitHub Secrets

Repo di GitHub → **Settings → Secrets and variables → Actions → New repository secret**. Buat 4 secret, nama harus persis:

| Nama | Isi |
|------|-----|
| `KEYSTORE_BASE64` | isi `keystore.b64.txt` |
| `KEYSTORE_PASSWORD` | `<password keystore>` |
| `KEY_ALIAS` | `sensorscroll` (alias yang kamu pakai) |
| `KEY_PASSWORD` | `<password kunci>` (sama dengan password keystore jika tadi menekan Enter) |

## 4. Cadangkan lalu bersihkan

- **Simpan `sensorscroll-release.jks` + passwordnya di tempat aman di luar GitHub** (password manager / penyimpanan pribadi). Jika hilang, kamu tidak bisa membuat update untuk aplikasi yang sudah terpasang; semua orang harus copot-pasang.
- Setelah dicadangkan, hapus `keystore.b64.txt` (dan hapus `.jks` dari Codespace): `rm ~/keystore.b64.txt`.
- `.gitignore` sudah memblokir `*.jks`, `*.keystore`, dan `keystore.properties` sebagai pengaman tambahan.

## 5. Build

Tab **Actions → Build APK Release (signed) → Run workflow**. Setelah hijau, buka run → **Artifacts** → `SensorScroll-release-signed` (zip berisi `SensorScroll-release-signed.apk`).

Opsional: buat tag `v0.4.0` di GitHub (Releases → Draft new release → tag baru) dan APK ikut terlampir otomatis.

Workflow memverifikasi tanda tangan dengan `apksigner` dan mencetak sidik jarinya di log. Jika ada secret yang kosong, build berhenti dengan pesan jelas.

## 6. Penting: pemasangan pertama setelah ganti kunci

APK debug lama memakai kunci debug, APK signed memakai kunci barumu, jadi Android menolak menimpa. **Copot SensorScroll debug dulu, lalu pasang yang signed.** Izin Aksesibilitas perlu diaktifkan ulang sekali. Setelah itu semua update signed bisa menimpa tanpa copot.

## Penamaan file

| File | Asal |
|------|------|
| `SensorScroll-debug.apk` | workflow "Build APK Debug" (untuk uji cepat) |
| `SensorScroll-release-signed.apk` | workflow "Build APK Release (signed)" (untuk dipasang/dibagikan) |
