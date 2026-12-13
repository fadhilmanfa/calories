# Calories

Aplikasi Android untuk mencatat kalori (Kotlin, Jetpack Compose, Supabase). Aturan kode ada di [AGENTS.md](AGENTS.md); dokumen lain di [`docs/`](docs/).

Aplikasi belum ada di Play Store. APK dibagikan langsung, dan update berjalan di dalam aplikasi (lihat [Update di dalam aplikasi](#update-di-dalam-aplikasi)).

## Build dan rilis

| Tujuan | Perintah | Jenis | Upload ke bucket? | Pengguna dapat notifikasi update? | Hasil |
|---|---|---|---|---|---|
| Coba di HP/emulator | `./gradlew :app:installDebug` | Debug | Tidak | Tidak | Langsung terpasang di HP yang tersambung |
| **APK prod, tanpa upload** | `./gradlew :app:assembleRelease` | Release (prod, bertanda tangan) | Tidak | Tidak | `app/build/outputs/apk/release/app-release.apk` |
| Pasang APK prod ke HP | `adb install -r app/build/outputs/apk/release/app-release.apk` | Release | Tidak | Tidak | Terpasang di HP yang tersambung |
| Rilis ke semua pengguna | `./scripts/release.sh "Catatan rilis"` | Release | Ya | Ya | Versi naik, APK di-upload, baris baru di `app_releases` (lihat [Merilis versi baru](#merilis-versi-baru)) |

- `assembleRelease` tidak menaikkan versi dan tidak mengirim apa pun ke Supabase. Butuh `keystore.properties` (lihat [Keystore](#keystore-kunci-tanda-tangan-release)); tanpa itu hasilnya `app-release-unsigned.apk` yang tidak bisa dipasang.
- Lewat Android Studio: panel **Build Variants** → ubah `app` ke `release` → Run.
- Build release hanya membawa library untuk HP (`arm64-v8a`, `armeabi-v7a`). Library x86 untuk emulator dibuang supaya APK di bawah batas 50 MB Supabase. Build debug tetap membawa semuanya.

> Build debug dan release ditandatangani dengan kunci berbeda. Android menolak memasang yang satu di atas yang lain. Untuk pindah, uninstall dulu: `adb uninstall com.muhammadfadhil0.calories` (data lokal ikut terhapus; data yang sudah tersinkron kembali setelah login).

## Persiapan sekali saja

### `local.properties`

Tidak masuk git. Selain `sdk.dir`, isinya:

| Kunci | Dipakai untuk |
|---|---|
| `SUPABASE_URL`, `SUPABASE_PUBLISHABLE_KEY` | Ikut dimasukkan ke aplikasi |
| `GOOGLE_WEB_CLIENT_ID` | Login Google |
| `SUPABASE_SERVICE_ROLE_KEY` | **Hanya** untuk `scripts/release.sh` di laptop. Tidak pernah masuk APK. Ambil dari Supabase Dashboard → Project Settings → API Keys (secret key `sb_secret_...` atau `service_role` lama). |

### Keystore (kunci tanda tangan release)

Android hanya mau memasang update yang ditandatangani dengan **kunci yang sama** dengan versi yang sudah terpasang. Kalau keystore atau password-nya hilang, semua pengguna harus uninstall (data lokal hilang) sebelum bisa memasang versi baru. **Simpan cadangan file `.jks` dan password-nya di tempat aman.**

Keystore dibuat sekali saja:

```sh
keytool -genkeypair -v -keystore ~/calories-release.jks -alias calories -keyalg RSA -keysize 2048 -validity 10000
```

Lalu buat `keystore.properties` di root project (sudah di-gitignore, jangan di-commit):

```properties
storeFile=/Users/<anda>/calories-release.jks
keyAlias=calories
storePassword=<password keystore>
keyPassword=<password kunci, biasanya sama>
```

Tanpa file ini build release tetap jalan, tapi hasilnya `app-release-unsigned.apk` yang tidak bisa dipasang.

## Update di dalam aplikasi

### Cara kerja

- Rilis disimpan di Supabase: file APK di bucket Storage `releases` (publik), datanya di tabel `app_releases`. Lihat migration `supabase/migrations/20261213100000_app_releases.sql`.
- Aplikasi mengecek `app_releases` setiap kali dibuka atau kembali ke depan (paling sering tiap 15 menit), dan saat user menekan **Profile → About → Check for updates**.
- Kalau ada versi yang lebih baru, muncul bottom sheet:
  1. **Update available**: versi dan catatan rilis.
  2. **Panduan izin "Install unknown apps"** (hanya sekali): tombol Open settings langsung membuka switch Calories di pengaturan sistem. Setelah user kembali, aplikasi mendeteksi switch sudah ON.
  3. **Download** dengan progres, lalu sha256 dicocokkan supaya file yang rusak atau diganti tidak pernah dipasang.
  4. **Installer Android** terbuka dan user mengonfirmasi. Data tetap ada.
- **Later** menyembunyikan sheet selama 24 jam. Check for updates di About mengabaikan snooze ini.
- Rilis yang dikirim dengan `--required` membuat semua versi lama wajib update: Later hilang dan sheet tidak bisa ditutup.

Kode: `data/update/` (cek versi, download, izin) dan `ui/components/UpdateSheet.kt` (sheet).

### Merilis versi baru

```sh
./scripts/release.sh "Faster scans and a new update screen"
```

Script menampilkan versi lama → baru dan meminta konfirmasi `y` sebelum mengirim apa pun. Setelah itu:

1. Menaikkan `versionCode` (+1) dan `versionName` (angka terakhir +1, misalnya `1.1` → `1.2`) di `app/build.gradle.kts`.
2. Menjalankan `./gradlew :app:assembleRelease` dan memastikan APK ditandatangani dan ≤ 50 MB.
3. Menghitung sha256, lalu upload APK ke bucket `releases` sebagai `calories-<versionCode>.apk`.
4. Menambah satu baris di `app_releases`. Baris ini ditulis paling akhir, supaya aplikasi tidak pernah melihat rilis yang file-nya belum ada.

Kalau ada langkah yang gagal, versi di `build.gradle.kts` dikembalikan seperti semula. Kalau berhasil, commit kenaikan versinya:

```sh
git commit -am "Release 1.2"
```

Opsi:

| Opsi | Arti |
|---|---|
| `--required` | Semua versi yang lebih lama wajib update |
| `--name 2.0` | Tentukan sendiri `versionName` |
| `--help` | Tampilkan bantuan |

### Menguji update

1. Pasang APK release versi lama di HP (uninstall build debug dulu kalau ada):
   ```sh
   adb uninstall com.muhammadfadhil0.calories
   adb install app/build/outputs/apk/release/app-release.apk
   ```
2. Rilis versi berikutnya dengan `scripts/release.sh`.
3. Tutup aplikasi sepenuhnya lalu buka lagi, atau tekan Profile → About → Check for updates.

Kalau ingin mengulang panduan izin dari awal:

```sh
adb shell appops set com.muhammadfadhil0.calories REQUEST_INSTALL_PACKAGES default
```

### Masalah yang sering terjadi

| Gejala | Penyebab |
|---|---|
| Sheet tidak muncul | Later pernah ditekan (snooze 24 jam; pakai Check for updates), versi terpasang sudah sama atau lebih baru, atau HP offline |
| Installer menolak / "App not installed" | Kunci tanda tangan berbeda: APK terpasang adalah build debug atau dibuat dengan keystore lain |
| `release.sh`: APK lebih dari 50 MB | Batas file Supabase paket gratis. Kecilkan APK, atau naikkan `file_size_limit` bucket kalau paket Supabase-nya mendukung |
| `release.sh`: no signed APK | `keystore.properties` tidak ada atau password-nya salah |
| Peringatan "Berbahaya" saat menyalakan switch (Xiaomi/HyperOS) | Bawaan ROM. User perlu mencentang persetujuan dan menunggu hitung mundur, lalu menekan OK |

### Kalau nanti masuk Play Store

Kebijakan Google Play melarang aplikasi mengupdate dirinya sendiri, dan izin `REQUEST_INSTALL_PACKAGES` dibatasi. Sebelum upload ke Play, buat product flavor terpisah (misalnya `direct` dan `play`), lalu buang izin itu dan updater di flavor `play`.
