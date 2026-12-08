# Aturan Project Calories

Android, Kotlin, Jetpack Compose (Material 3). Package: `com.muhammadfadhil0.calories`.

## Struktur folder

Semua kode UI ada di `app/src/main/java/com/muhammadfadhil0/calories/`:

| Folder | Isi |
|---|---|
| `MainActivity.kt` | Hanya merangkai: `Scaffold`, pemilihan halaman, dan state navigasi. Jangan taruh UI halaman atau komponen di sini. |
| `ui/pages/` | Satu file per halaman, nama file = nama composable (contoh `Home.kt` berisi `Home`). |
| `ui/components/` | Komponen UI yang bisa dipakai ulang (contoh `BottomNavBar.kt`). |
| `ui/theme/` | Warna, tipografi, tema. |
| `data/` | Room (`FoodDatabase.kt`) dan analisis makanan (`FoodAnalyzer.kt`, masih fake sampai backend ada). |

## Aturan

1. Halaman baru dibuat sebagai file baru di `ui/pages/`, lalu disambungkan di `when (currentDestination)` pada `MainActivity.kt`.
2. Komponen yang dipakai lebih dari satu tempat, atau yang cukup besar, dibuat sebagai file di `ui/components/`.
3. Tujuan navigasi didaftarkan di enum `AppDestination` (`ui/components/BottomNavBar.kt`). Menambah tab berarti menambah entri di enum itu, ikon di `res/drawable`, dan satu cabang di `MainActivity.kt`.
4. Composable yang hanya dipakai di satu file ditulis `private`. Jadikan public hanya kalau dipanggil dari file lain.
5. Warna dan tipografi selalu lewat `MaterialTheme.colorScheme` / `MaterialTheme.typography`. Jangan tulis warna hardcode di composable.
6. Setiap halaman atau komponen baru diberi `@Preview` yang dibungkus `CaloriesTheme(dynamicColor = false)`.
7. Ikon memakai drawable vektor di `res/drawable` (`ic_*.xml`). Pasangan outline dan filled diberi nama `ic_x` dan `ic_x_filled`.

## Bottom navbar (keputusan desain)

- Tombol Scan di tengah berbentuk lingkaran 72dp, menonjol setengah ke atas bar. Tanpa border dan tanpa bayangan.
- Bar punya sudut atas membulat 28dp dan bayangan 8dp.
- Tidak ada efek ripple saat diklik. Pakai helper `noRippleClickable`, bukan `clickable` biasa.
- Lebar tiap item saat ini fixed 115dp (3 item = 345dp). Di layar kurang dari 360dp bar bisa meluap. Kalau mengubah bar ini, pertimbangkan `weight(1f).widthIn(max = 115.dp)`.

## Bahasa

- Teks yang tampil ke pengguna: bahasa Inggris (mengikuti yang sudah ada).
- Komentar kode: singkat, hanya untuk menjelaskan alasan.
