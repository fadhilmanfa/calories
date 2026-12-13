# Aturan Project Calories

Android, Kotlin, Jetpack Compose (Material 3). Package: `com.muhammadfadhil0.calories`.

## Struktur folder

Semua kode UI ada di `app/src/main/java/com/muhammadfadhil0/calories/`:

| Folder | Isi |
|---|---|
| `MainActivity.kt` | Hanya merangkai: `Scaffold`, pemilihan halaman, dan state navigasi. Jangan taruh UI halaman atau komponen di sini. |
| `ui/pages/` | Satu file per halaman, nama file = nama composable (contoh `Home.kt` berisi `Home`). Sub-halaman Profile ada di folder sendiri: `akun/`, `tubuh/`, `ai/`, `tampilan/`. `Profile.kt` hanya hub menu (gaya Settings Pixel) + state sub aktif. |
| `ui/components/` | Komponen UI yang bisa dipakai ulang (contoh `BottomNavBar.kt`). |
| `ui/theme/` | Warna, tipografi, tema. |
| `data/` | Pengaturan dipecah per sub seperti UI: `akun/`, `tubuh/`, `ai/`, `tampilan/` (satu repository per folder, SharedPreferences `settings` lewat `SettingsPrefs.kt`). Room (`FoodDatabase.kt`) dan analisis makanan (`FoodAnalyzer.kt`). Semua panggilan AI lewat `ai/AiClient.kt` (`requestAiJson`): memilih provider dari Profile dan selalu mencatat ke AI log. Fitur AI baru cukup membuat `AiRequest`, jangan memanggil API sendiri. Data disimpan di Supabase (`SupabaseClient.kt`, kunci di `local.properties`): Room dan SharedPreferences hanya cache yang dibaca UI. Setiap tulis lokal yang harus sampai ke server memanggil `SyncWorker.request()` (makanan) atau `ProfileSync.markDirty()` (pengaturan); lihat `sync/`. Login lewat `akun/AuthRepository.kt`. Update aplikasi (APK langsung, belum ada Play Store) lewat `update/`: izin "Install unknown apps" dan state sheet ada di sana, UI-nya `ui/components/UpdateSheet.kt`. Versi terbaru dibaca dari tabel `app_releases` + bucket `releases`; dicek `update/UpdateChecker.kt` setiap app ke foreground dan manual dari Profile → About; rilis baru hanya lewat `scripts/release.sh` (naikkan versi, build bertanda tangan, upload). Log AI, API key, setelan AI, dan cache rekomendasi AI tetap lokal, jangan dikirim ke Supabase; kecuali pilihan jalur AI (`profiles.ai_plan`: `pro` / `byok` yang ditawarkan, `free` diarsipkan; lewat `ai/AiPlan.kt`). Jalur Pro memanggil Edge Function `ai-proxy` dengan kunci server; status Pro (pembayaran Midtrans atau voucher) hanya ditulis server, app cukup membaca `ai_entitlement()`. |

## Aturan

1. Halaman baru dibuat sebagai file baru di `ui/pages/`, lalu disambungkan di `when (currentDestination)` pada `MainActivity.kt`.
2. Komponen yang dipakai lebih dari satu tempat, atau yang cukup besar, dibuat sebagai file di `ui/components/`.
3. Tujuan navigasi didaftarkan di enum `AppDestination` (`ui/components/BottomNavBar.kt`). Menambah tab berarti menambah entri di enum itu, ikon di `res/drawable`, dan satu cabang di `MainActivity.kt`.
4. Composable yang hanya dipakai di satu file ditulis `private`. Jadikan public hanya kalau dipanggil dari file lain.
5. Warna dan tipografi selalu lewat `MaterialTheme.colorScheme` / `MaterialTheme.typography`. Jangan tulis warna hardcode di composable.
6. Setiap halaman atau komponen baru diberi `@Preview` yang dibungkus `CaloriesTheme(dynamicColor = false)`.
7. Ikon memakai drawable vektor di `res/drawable` (`ic_*.xml`). Pasangan outline dan filled diberi nama `ic_x` dan `ic_x_filled`.

## Bottom navbar (keputusan desain)

- Tombol Add di tengah adalah `FloatingActionButtonMenu` + `ToggleFloatingActionButton` Material 3 Expressive: lingkaran 72dp (ukuran tetap, tidak menyusut saat terbuka), menonjol setengah ke atas bar. Bayangannya bawaan komponen itu. Ikon plus berputar 45° jadi × mengikuti `checkedProgress`.
- Item menu: "Scan meal" (kamera; tetap lewat "Before you scan" kalau belum disembunyikan) dan "Enter manually" (`ManualMealSheet`). Menu hanya memakai kotak 72dp di bar (`anchorButtonIn`), item digambar di atasnya di luar bounds.
- State menu (`addMenuOpen`) ada di `MainActivity`: Back menutupnya, dan scrim di belakang bar menutupnya saat halaman di-tap.
- Bar punya sudut atas membulat 28dp dan bayangan 8dp.
- Bar memakai `NavigationBar` + `NavigationBarItem` Material 3 (lebar item dibagi rata, inset navigasi sistem diurus `NavigationBar`). Slot tengah adalah `NavigationBarItem` kosong untuk label "Add"; lingkarannya digambar di atas bar.
- Tidak ada efek ripple saat diklik: item bar lewat `LocalRippleConfiguration provides null`, kecuali tombol dan item FAB menu yang memakai ripple bawaan komponen.
- Ikon item diberi ukuran tetap 24dp, karena drawable outline dan filled tidak sama ukuran bawaannya.

## Bahasa

- Teks yang tampil ke pengguna: Inggris dan Indonesia. Jangan hardcode di composable: tulis di `res/values/strings_<area>.xml` (Inggris) dan key yang sama di `res/values-in/strings_<area>.xml` (Indonesia), lalu pakai `stringResource` / `pluralStringResource`. Satuan (`kcal`, `g`, `kg`) dan nama brand tidak diterjemahkan.
- Nilai yang disimpan/disinkron (theme, activity, sex, meal type, pace, nama fitur AI) tetap Inggris; teks tampilnya lewat `ui/components/ValueLabels.kt`. `ChoiceSheet` punya parameter `label` untuk itu.
- Bahasa dipilih di Profile → Display & preferences dan di Login (`LanguageSheet`), lewat `data/tampilan/AppLanguage.kt`. Disimpan lokal per HP (Android 13+ di per-app language sistem), tidak dikirim ke Supabase.
- Prompt AI punya versi EN dan ID (`SYSTEM_PROMPT_EN` / `SYSTEM_PROMPT_ID`), dipilih dengan `isIndonesian(context)`. Key JSON dan nilai enum di prompt tetap Inggris karena dibaca parser.
- Komentar kode: singkat, hanya untuk menjelaskan alasan.
