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
| `data/` | Pengaturan dipecah per sub seperti UI: `akun/`, `tubuh/`, `ai/`, `tampilan/` (satu repository per folder, SharedPreferences `settings` lewat `SettingsPrefs.kt`). Room (`FoodDatabase.kt`) dan analisis makanan (`FoodAnalyzer.kt`). Semua panggilan AI lewat `ai/AiClient.kt` (`requestAiJson`): memilih provider dari Profile dan selalu mencatat ke AI log. Fitur AI baru cukup membuat `AiRequest`, jangan memanggil API sendiri. Data disimpan di Supabase (`SupabaseClient.kt`, kunci di `local.properties`): Room dan SharedPreferences hanya cache yang dibaca UI. Setiap tulis lokal yang harus sampai ke server memanggil `SyncWorker.request()` (makanan) atau `ProfileSync.markDirty()` (pengaturan); lihat `sync/`. Login lewat `akun/AuthRepository.kt` (lihat bagian Mode tamu). Update aplikasi (APK langsung, belum ada Play Store) lewat `update/`: izin "Install unknown apps" dan state sheet ada di sana, UI-nya `ui/components/UpdateSheet.kt`. Versi terbaru dibaca dari tabel `app_releases` + bucket `releases`; dicek `update/UpdateChecker.kt` setiap app ke foreground dan manual dari Profile → About; rilis baru hanya lewat `scripts/release.sh` (naikkan versi, build bertanda tangan, upload). Log AI, API key, setelan AI, dan cache rekomendasi AI tetap lokal, jangan dikirim ke Supabase; kecuali pilihan jalur AI (`profiles.ai_plan`: `pro` / `byok` yang ditawarkan, `free` diarsipkan; lewat `ai/AiPlan.kt`). Jalur Pro memanggil Edge Function `ai-proxy` dengan kunci server; status Pro (pembayaran Midtrans atau voucher) hanya ditulis server, app cukup membaca `ai_entitlement()`. |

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

## Mode tamu (keputusan desain)

- App bisa dipakai tanpa login: buka app → Welcome (layar sapaan dengan tombol Lanjut, lalu form target; disimpan lokal) → Home. Input manual, berat, dan pengaturan jalan tanpa akun; datanya hanya di Room/SharedPreferences sampai login.
- Fitur AI (scan kamera, "Estimate with AI" di `ManualMealSheet`, AI insight di Analysis, menu AI & scan di Profile) butuh login **dan** jalur AI Pro atau BYOK. Status ini `data/ai/AiAccess.kt` (`GUEST` / `NEEDS_PLAN` / `READY`).
- Setiap titik masuk AI memanggil `LocalAuth.current.requestAi { ... }` (`ui/components/LocalAuth.kt`): tamu dibawa ke Login, akun tanpa jalur ke Plan, lalu aksinya dijalankan setelah selesai. Jangan cek sesi sendiri di layar. `requestAiJson` juga menolak tanpa sesi.
- Login, ForgotPassword, dan Plan adalah halaman penuh di atas app (`AppGate` di `MainActivity`), jadi Back kembali ke layar semula. Setiap kali halaman login dibuka (dari tombol atau aksi apa pun), ia naik dari bawah ke atas (slide up penuh), dan turun lagi saat ditutup. Plan punya "Not now" dan tidak lagi memblokir app (Pro berakhir hanya membuat fitur AI mengarah ke Plan).
- Login pertama dari mode tamu: `data/akun/GuestMigration.kt` mengunggah profil (kalau akun belum pernah onboarding; kalau sudah, profil server menang), makanan, lalu berat, dengan progres di `ui/components/GuestUploadSheet.kt`. Selama tanda tamu masih ada, `SyncWorker` tidak jalan. Data tamu digabung dengan data akun yang sudah ada.
- Sign out tetap menghapus data lokal, jadi HP kembali ke tamu baru (Welcome lagi).

## Tur pengenalan (keputusan desain)

- Hanya sekali, tepat setelah Welcome selesai (`data/tampilan/AppTour.kt`, tanda `tour_pending` lokal). Akun yang profilnya ditarik dari server tidak mendapat tur.
- Welcome → layar polos (putih) → Home memudar masuk (`OnboardingGate`). Lalu `TourIntroSheet` wajib: tidak bisa di-swipe, tap luar, atau Back (sheet melompat sebagai tanda); hanya "Kenalkan saya" / "Nanti saja" yang menutupnya.
- Spotlight buatan sendiri di `ui/components/AppTour.kt` (`AppTourHost` membungkus `CaloriesApp`): layar gelap penuh dengan lubang kotak membulat di sekitar target, tanpa animasi denyut; hanya tap di dalam lubang yang lanjut. (Library Intro Showcase sempat dicoba lalu dibuang: overlay-nya lingkaran yang tidak menutup layar dan selalu berdenyut.) Layar menandai target dengan `Modifier.tourTarget(LocalTour.current, TourStep.X)`. Urutan: tanggal → kalori → rincian sekilas → tombol + (menu dibuka) → item Scan.
- Scan latihan: `ScanBottomSheet(demo = true)` memakai foto `tour_meal`, hasil dummy, tanpa kamera/login/AI. Spotlight tidak bisa menjangkau window sheet, jadi di dalam sheet ("Before you scan", Edit/Save) tur menunjuk dengan `tourPulse` + `TourTip` (`ui/components/TourCues.kt`). Sheet yang wajib dijawab selama tur memakai `RequiredBottomSheet` (tidak bisa ditutup, melompat saat dicoba). Makanan latihan disimpan tanpa `pendingSync` (tidak pernah ke Supabase) dan dihapus saat `TourDoneSheet` ditutup.

## Kebijakan privasi

- Halaman web statis `docs/privacy/index.html` (EN + ID dalam satu file, `?lang=id|en`), disajikan GitHub Pages dari folder `docs/` di `main`: `https://fadhilmanfa.github.io/calories/privacy/`. Dibuka di dalam app (WebView, bukan browser) dari menu "Kebijakan privasi" di hub Profile (`ui/pages/tampilan/KebijakanPrivasi.kt`), dengan `?lang=` dan `?theme=` mengikuti app; link lain di halaman dibuka di browser.
- Gaya mengikuti app (warna `CaloriesTheme`, kartu `Section` 24dp, tanpa web font/skrip pihak ketiga).
- Setiap perubahan data yang dikirim ke server, penyedia AI, pihak ketiga, atau izin Android baru: perbarui halaman ini (kedua bahasa) dan tanggal "Terakhir diperbarui" di commit yang sama.

## Bahasa

- Teks yang tampil ke pengguna: Inggris dan Indonesia. Jangan hardcode di composable: tulis di `res/values/strings_<area>.xml` (Inggris) dan key yang sama di `res/values-in/strings_<area>.xml` (Indonesia), lalu pakai `stringResource` / `pluralStringResource`. Satuan (`kcal`, `g`, `kg`) dan nama brand tidak diterjemahkan.
- Nilai yang disimpan/disinkron (theme, activity, sex, meal type, pace, nama fitur AI) tetap Inggris; teks tampilnya lewat `ui/components/ValueLabels.kt`. `ChoiceSheet` punya parameter `label` untuk itu.
- Bahasa dipilih di Profile → Display & preferences dan di Login (`LanguageSheet`), lewat `data/tampilan/AppLanguage.kt`. Disimpan lokal per HP (Android 13+ di per-app language sistem), tidak dikirim ke Supabase.
- Prompt AI punya versi EN dan ID (`SYSTEM_PROMPT_EN` / `SYSTEM_PROMPT_ID`), dipilih dengan `isIndonesian(context)`. Key JSON dan nilai enum di prompt tetap Inggris karena dibaca parser.
- Komentar kode: singkat, hanya untuk menjelaskan alasan.
