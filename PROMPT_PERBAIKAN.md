# Prompt Perbaikan — Calories

Dokumen ini berisi prompt siap-tempel untuk agent perbaikan kode. Disusun dari audit codebase per 11 Des 2026.

## Cara pakai

1. Buka sesi agent baru di repo ini.
2. Tempel **Prompt Master**, lalu tempel **satu** prompt modul di bawahnya.
3. Satu modul = satu commit/PR. Jangan menggabungkan beberapa modul dalam satu diff besar.
4. Jangan menjalankan dua prompt yang sama-sama membuat migrasi Room secara paralel.
5. Prompt RLS hanya menghasilkan file SQL. Kamu sendiri yang apply ke Supabase setelah review.
6. Prompt tidak mengizinkan agent commit, push, mengubah `local.properties`, atau menaruh secret.

Urutan yang disarankan:

1. Prompt 1 — RLS, policy, trigger, bucket
2. Prompt 3 — Privasi sign-out dan backup
3. Prompt 4 — Keandalan sync
4. Prompt 5 — Isolasi data antar akun
5. Prompt 2 — Quick wins aman
6. Prompt 6 — Auth: PKCE, deep link, reset password
7. Prompt 7 — Hapus akun dan privacy policy
8. Prompt 8 — Kesiapan rilis
9. Prompt 9 — Performa dan validasi input (opsional)

---

## Prompt Master (tempel di awal setiap sesi)

```text
Kamu bekerja di repo Android Kotlin: /Users/al/development/calories.

Stack: Jetpack Compose (Material 3), Room, Supabase-kt 3.2.6 (Auth, Postgrest, Storage), WorkManager, AI BYO-key (Anthropic/OpenAI-compatible). Package: com.muhammadfadhil0.calories.

Tugasmu: memperbaiki temuan audit yang disebut di prompt modul. Jangan mengerjakan hal lain.

Aturan wajib:
1. Baca AGENTS.md dan ikuti struktur folder, nama file, teks UI bahasa Inggris, komentar singkat, dan aturan Compose.
2. Jangan commit, push, atau mengubah local.properties. Jangan menambahkan secret.
3. Jangan menambah dependency baru tanpa bertanya.
4. Jangan mengakses dashboard/Supabase dari sesi ini. Untuk perubahan database, buat file migrasi SQL dan instruksi manual; jangan mengklaim sudah diterapkan.
5. Jangan mengubah perilaku atau file di luar scope. Diff sekecil mungkin; jangan refactor kosmetik.
6. Jika butuh keputusan produk (mis. hapus API key saat sign-out, allowBackup), tanya dulu; jangan mengarang.
7. Setelah selesai: jalankan verifikasi yang relevan (minimal ./gradlew :app:compileDebugKotlin dan unit test terkait), lalu laporkan: file yang berubah, ringkasan diff, hasil verifikasi, langkah manual, dan risiko.
8. Jika tes yang sudah ada gagal karena perubahanmu, perbaiki. Jika gagal karena sudah gagal sebelumnya, laporkan.
9. Line number di prompt adalah petunjuk; cari simbolnya karena bisa bergeser.
```

---

## Prompt 1 — RLS, policy, trigger, dan bucket (SEC-01)

```text
Scope: SEC-01 saja. Jangan ubah kode Kotlin.

Tugas:
1. Buat folder supabase/migrations/ jika belum ada.
2. Tulis satu migrasi SQL idempotent untuk:
   - enable RLS pada public.food_entries dan public.profiles;
   - policy SELECT/INSERT/UPDATE/DELETE food_entries dengan auth.uid() = user_id pada using DAN with_check;
   - policy SELECT/INSERT/UPDATE/DELETE profiles dengan auth.uid() = id pada using DAN with_check;
   - policy storage.objects untuk bucket meal-photos yang mensyaratkan folder pertama = auth.uid()::text;
   - set bucket meal-photos menjadi private, beri file_size_limit dan allowed_mime_types image/jpeg;
   - trigger updated_at untuk food_entries (before update, set now());
   - trigger pembuatan baris profiles saat auth.users insert (security definer + set search_path);
   - index (user_id, updated_at) pada food_entries.
3. Gunakan hanya kolom yang benar-benar dipakai RemoteFood/FoodSync.kt dan RemoteProfile/ProfileSync.kt. Jangan mengarang kolom. Jika butuh kolom yang tidak ada di kode, tulis TODO dan tanya.
4. Gunakan drop policy if exists sebelum create policy, create index if not exists, dan drop trigger if exists agar aman dijalankan ulang.
5. Buat docs/security-rls.md berisi: cara apply, query verifikasi, expected result, dan catatan rollback.

Acceptance:
- File migrasi ada dan tidak mengandung policy with true.
- Nama policy jelas dan idempotent.
- Dokumentasi menyebut tabel, bucket, dan query verifikasi.
- Tidak ada perubahan Kotlin di luar scope.
- Laporkan asumsi skema yang kamu pakai.
```

---

## Prompt 2 — Quick wins aman (ARCH-03, ARCH-04, SEC-07, ARCH-07)

```text
Scope: perbaikan kecil berikut saja. Jangan sentuh manifest, sync, auth, atau database.

Tugas:
1. ui/components/EditSheets.kt:122 — TextSheet memakai onValueChange = { text = it.trim() } sehingga spasi tidak bisa diketik. Ubah agar nilai disimpan apa adanya; trim hanya saat onSave. Pastikan nama "John Doe" bisa diketik.
2. MainActivity.kt:183 dan ui/pages/Home.kt:72-78,195:
   - Jika parameter name di Home memang tidak dipakai, hapus parameter itu dan argumen "Android" dari call site serta preview. Jangan menambah fitur sapaan baru.
   - Ganti teks "Buka Analisis Anda" menjadi bahasa Inggris yang setara, mis. "Open your analysis".
3. ui/pages/Login.kt:66 — password gunakan remember, bukan rememberSaveable. Email tetap rememberSaveable.
4. app/build.gradle.kts:25-33 — gagalkan build dengan pesan jelas jika SUPABASE_URL atau SUPABASE_PUBLISHABLE_KEY kosong. Jangan fallback ke string kosong. Jangan mengubah local.properties.
5. ui/pages/tampilan/Tentang.kt:24 — tampilkan BuildConfig.VERSION_NAME, bukan konstanta "1.0".

Acceptance:
- Nama dengan spasi bisa disimpan.
- Tidak ada lagi teks "Android" sebagai nama pengguna dan tidak ada string Indonesia di UI.
- Password tidak masuk saved instance state.
- Build gagal cepat dengan pesan yang menyebut local.properties jika key kosong.
- Halaman About menampilkan versi dari BuildConfig.
- compileDebugKotlin dan unit test lulus.
```

---

## Prompt 3 — Privasi sign-out dan backup (SEC-02, SEC-03)

```text
Scope: SEC-02 dan SEC-03 saja. Jangan ubah sync atau auth flow.

Tugas:
1. data/akun/AuthRepository.kt:85-91 — perluas pembersihan sign-out:
   - clear food_entries;
   - clear AiLogEntry;
   - clear AiInsightEntry (tambahkan method clearAll() di AiInsightDao bila belum ada);
   - hapus folder filesDir/scans dan filesDir/ai_logs;
   - hapus prefs: ProfileSync.KEYS, DIRTY_KEY, USER_KEY, FoodSync.CURSOR_KEY, api_key, provider, endpoint, model, skip_insight_consent.
2. Perbarui teks dialog sign-out di ui/pages/akun/Akun.kt agar menyebut data AI lokal juga dihapus.
3. app/src/main/AndroidManifest.xml:12 — set android:allowBackup="false". Pilih pendekatan ini saja; jangan sekaligus membuat exclusion rules. Jika produk butuh backup, minta konfirmasi dulu.
4. Jangan enkripsi API key di prompt ini; catat sebagai follow-up di laporan.

Acceptance:
- Setelah signOut: tidak ada baris AiLogEntry/AiInsightEntry, folder ai_logs tidak ada, api_key kosong, skip_insight_consent false.
- Manifest tidak mengizinkan backup.
- Tidak ada data pengguna lama yang tersisa untuk akun berikutnya.
- compileDebugKotlin lulus.
- Berikan checklist manual untuk menguji sign-out.
```

---

## Prompt 4 — Keandalan sync (REL-01, REL-02, REL-04)

```text
Scope: ProfileSync, FoodSync, dan SyncWorker. Jangan ubah pagination/cursor dan jangan tambah kolom Room.

Tugas:
1. data/sync/ProfileSync.kt:
   - Buat field RemoteProfile nullable/default agar satu nilai null dari database tidak membuat deserialisasi gagal.
   - Di push(), setelah update minta return rows (select) dan periksa hasilnya. Jika 0 baris, jangan hapus DIRTY_KEY; laporkan error yang jelas. Jangan memakai upsert kecuali kamu yakin baris profiles punya default lengkap.
2. data/sync/FoodSync.kt:51-70:
   - Bungkus pemrosesan tiap entry dengan try/catch.
   - CancellationException harus di-rethrow.
   - PostgrestRestException 4xx: log entry id dan lanjut ke entry berikutnya; jangan menghentikan seluruh loop.
   - Error jaringan/timeout: biarkan naik agar worker retry.
   - Jangan menambah kolom syncAttempts di prompt ini.
3. data/sync/SyncWorker.kt:27-29:
   - Jalankan ProfileSync dan FoodSync secara independen. Jika ProfileSync gagal, FoodSync tetap dijalankan.
   - Simpan pesan error terakhir ke prefs (mis. last_sync_error) untuk observability; jangan membangun UI baru.
4. Tambahkan unit test kecil untuk klasifikasi error permanen vs sementara jika logikanya diekstrak ke fungsi murni.

Acceptance:
- Satu baris bermasalah tidak memblokir baris lain.
- Profile sync gagal tidak memblokir food sync.
- Error permanen tidak memicu retry seluruh worker.
- Tidak ada perubahan skema Room.
- Unit test dan compileDebugKotlin lulus.
```

---

## Prompt 5 — Isolasi data antar akun (REL-03)

```text
Scope: REL-03 saja. Jalankan setelah Prompt 3 dan Prompt 4.

Tugas:
1. Tambahkan pengecekan uid terakhir:
   - Simpan last_uid di settings prefs.
   - Saat worker mulai, jika last_uid != null dan last_uid != uid saat ini, bersihkan cache lokal sebelum sync: food_entries, AiLogEntry, AiInsightEntry, folder scans, folder ai_logs, cursor, dan cache profil.
   - Jangan membersihkan data saat status RefreshFailure; hanya saat uid benar-benar berbeda.
2. Jadikan cursor per uid: sync_food_cursor_<uid>, bukan satu CURSOR_KEY global.
3. ProfileSync: saat uid berubah, lakukan pull dari profil baru, jangan push setting lama ke akun baru.
4. Ekstrak keputusan reset ke fungsi murni (mis. shouldResetForUser(lastUid, currentUid)) dan tambahkan unit test.

Acceptance:
- Akun baru tidak melihat meal/setting akun lama.
- Setting akun lama tidak ter-push ke akun baru.
- Cursor tidak mencampur data dua akun.
- Sesi yang hanya gagal refresh (offline) tidak menghapus data.
- Unit test dan compileDebugKotlin lulus.
```

---

## Prompt 6 — Auth: PKCE, deep link, reset password (SEC-04)

```text
Scope: SEC-04 saja. Jangan implementasi hapus akun di prompt ini.

Tugas:
1. data/SupabaseClient.kt:11-17 — konfigurasi Auth:
   - flowType = FlowType.PKCE;
   - scheme dan host untuk deep link. Gunakan placeholder yang jelas dan minta konfirmasi sebelum mengarang domain.
2. app/src/main/AndroidManifest.xml — tambahkan intent-filter untuk scheme/host tersebut. Jika tersedia domain HTTPS, gunakan App Links dengan autoVerify; jika tidak, gunakan custom scheme dan jelaskan risikonya.
3. MainActivity — tangani intent deep link di onCreate dan onNewIntent dengan API handleDeeplinks dari library. Pastikan session ter-import sebelum SignedInGate menampilkan app.
4. UI Login:
   - Tambahkan tombol "Forgot password?".
   - Panggil resetPasswordForEmail dengan redirect URL yang sesuai.
   - Tampilkan pesan sukses/gagal yang jelas.
5. Tambahkan layar/flow untuk mengisi password baru setelah deep link recovery, lalu panggil updateUser dengan password baru.

Acceptance:
- Link recovery membuka app, bukan hanya browser.
- Setelah set password baru, pengguna bisa login dengan password tersebut.
- Login email/Google yang lama tetap berfungsi.
- Tidak ada secret baru di repo.
- Berikan langkah manual untuk menambahkan redirect URL di dashboard Supabase.
```

---

## Prompt 7 — Hapus akun dan privacy policy (SEC-05)

```text
Scope: SEC-05 saja. Jangan mengubah sync.

Tugas:
1. Buat Edge Function supabase/functions/delete-account/index.ts:
   - Verifikasi JWT pemanggil.
   - Gunakan service_role hanya dari environment server.
   - Hapus objek Storage dengan prefix uid, hapus data pengguna, lalu hapus auth user lewat admin API.
   - Kembalikan JSON sukses/gagal yang tidak membocorkan detail internal.
2. UI di ui/pages/akun/Akun.kt:
   - Tambahkan "Delete account" dengan dialog konfirmasi (mis. ketik "DELETE").
   - Panggil function dengan access token pengguna.
   - Setelah sukses, panggil signOut lokal dan kembali ke Login.
3. ui/pages/tampilan/Tentang.kt:
   - Tambahkan link privacy policy. Jika URL belum ada, gunakan placeholder dan minta konfirmasi; jangan mengarang URL.
4. Jika perlu menambah dependency supabase-functions, tanya dulu. Alternatifnya panggil function lewat HTTP dengan access token yang ada.
5. Jangan menaruh service_role di APK.

Acceptance:
- Tidak ada service_role di source/app.
- Function menolak request tanpa JWT valid.
- Akun, data, dan foto pengguna terhapus.
- UI menangani error jaringan/otorisasi.
- Berikan langkah deploy, set secret, dan uji manual.
```

---

## Prompt 8 — Kesiapan rilis (ARCH-05)

```text
Scope: build release saja. Jangan upgrade dependency di prompt ini.

Tugas:
1. app/build.gradle.kts:
   - Aktifkan R8/minify untuk release.
   - Tambahkan proguard rules yang diperlukan untuk Compose, kotlinx.serialization, Room, Supabase-kt, dan Anthropic SDK.
   - Tambahkan signingConfig yang membaca keystore.properties (file ini harus masuk .gitignore). Jika file tidak ada, beri pesan jelas; jangan hardcode password.
2. Pastikan versi About memakai BuildConfig.VERSION_NAME (jika belum dikerjakan di Prompt 2).
3. Jangan menambahkan Crashlytics/Sentry tanpa persetujuan. Catat sebagai rekomendasi.
4. Buat docs/release.md berisi langkah build, signing, dan checklist uji setelah R8 (login, scan, sync, buka detail meal).

Acceptance:
- ./gradlew :app:assembleRelease berhasil.
- Mapping file R8 dihasilkan.
- Tidak ada password/keystore di repo.
- Checklist uji manual tersedia.
- Jika R8 memecahkan serialization/reflection, tambahkan rules dan jelaskan.
```

---

## Prompt 9 — Performa dan validasi input (opsional, PERF-01, ARCH-08)

```text
Scope: dua perbaikan kecil. Jalankan hanya jika migrasi Room berikutnya belum dipakai prompt lain.

Tugas:
1. data/FoodDatabase.kt:
   - Tambahkan @Index("eatenAt") pada entity FoodEntry.
   - Naikkan versi database dan tambahkan migrasi yang sesuai. Gunakan nomor versi berikutnya yang belum dipakai; jangan menimpa migrasi orang lain.
2. data/FoodAnalyzer.kt:97-108:
   - Clamp kcal/protein/carbs/fat ke rentang wajar (mis. 0..10000 untuk kcal, 0..1000 untuk gram) sebelum menyimpan.
3. data/FoodEntries.kt:99-105:
   - Bungkus toAnalysis dengan fallback yang aman agar JSON rusak tidak membuat app crash saat detail meal dibuka.
4. Tambahkan unit test untuk clamping dan fallback.

Acceptance:
- Query harian memakai index eatenAt.
- Nilai negatif/ekstrem dari AI tidak masuk database.
- Detail meal tidak crash saat itemsJson rusak.
- Migrasi dan unit test lulus.
```

---

## Catatan

- Prompt 1 hanya membuat SQL; apply manual lewat Supabase SQL Editor setelah review.
- Prompt 6 dan 7 membutuhkan pengaturan dashboard Supabase (redirect URL, deploy Edge Function, secret). Prompt hanya menyiapkan kode dan instruksi.
- Prompt 4, 5, dan 9 dapat menyentuh `FoodDatabase.kt` atau migrasi. Jalankan berurutan, bukan paralel.
- Jika agent menemukan ketidaksesuaian antara kode dan skema Supabase, minta agent berhenti dan melapor, bukan mengarang kolom.
