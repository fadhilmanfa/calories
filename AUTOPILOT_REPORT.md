# AUTOPILOT REPORT — Calories (11 Des 2026)

## 0. Safety check & baseline

- `get_project_url` = `https://ksalbokseunnecvlmktk.supabase.co`; cocok dengan `SUPABASE_URL` di `local.properties` (dibandingkan tanpa mencetak nilainya).
- Baseline migrasi: `20261210143525_init_calories_schema`; edge functions: tidak ada; advisor critical: tidak ada.
- Baseline RLS: aktif, tetapi policy DELETE `food_entries`, policy INSERT/DELETE `profiles`, trigger `on_auth_user_created`, dan hak DML yang benar belum lengkap.
- Bucket `meal-photos`: private, 2 MiB, hanya `image/jpeg`; 4 policy storage memakai folder pertama = uid.

Putaran kedua memperbaiki temuan review: flag recovery, Storage 4xx, privilege berlebih, ProfileSync 0 baris, dan keamanan delete account.

## 1. Ringkasan tiap fase

| Fase | Hasil |
|---|---|
| 1 — RLS/policy/trigger/bucket | 3 migrasi. Semua akses owner-only, tidak ada policy `true`, bucket tetap private. |
| 2 — Privasi sign-out | Sign-out menghapus makanan, AI log + foto, rekomendasi AI, `scans`/`ai_logs`, cursor, setelan tersinkron, API key, flag recovery, dan flag delete. `allowBackup="false"`. |
| 3 — Keandalan sync | Push per-entry tahan 4xx dari PostgREST **dan** Storage, profile push memakai update+select dengan fallback INSERT, tiap langkah sync independen, `last_sync_error` disimpan, cache di-reset saat uid berganti, cursor per uid, profile pull saat uid baru. |
| 4 — Auth | PKCE + deep link `com.muhammadfadhil0.calories://auth-callback`, `handleDeeplinks`, Forgot password, layar set password dengan tombol “Back to sign in”. |
| 5 — Hapus akun & privacy | Edge Function v3: verifikasi JWT, hapus storage/rows/user lewat admin API, idempotent dengan retry. Client membatalkan sync dan memasang guard 2 menit sebelum memanggil. Script E2E disiapkan. |
| 6 — Rilis | R8 aktif, `proguard-rules.pro`, signing opsional dari `keystore.properties` (gitignored), versi About memakai `BuildConfig.VERSION_NAME`. |
| 7 — Verifikasi | 28 unit test lulus; compile debug, assemble debug, assemble release (R8) lulus; endpoint function merespons 401 tanpa token; advisor critical kosong. |

## 2. Migrasi yang diterapkan

| Nama | Versi registry | File repo |
|---|---|---|
| `sec01_rls` | `20261211012228` | `supabase/migrations/20261211012228_sec01_rls.sql` |
| `sec02_least_privilege` | `20261211020520` | `supabase/migrations/20261211020520_sec02_least_privilege.sql` |
| `sec02b_service_role_grants` | `20261211020548` | `supabase/migrations/20261211020548_sec02b_service_role_grants.sql` |

Masing-masing diterapkan tepat satu kali; file idempotent. Draft awal `20261211000000_sec01_rls.sql` di-rename agar sesuai versi registry.

## 3. Perubahan policy, bucket, trigger, grant

- `food_entries`: SELECT/INSERT/UPDATE/DELETE untuk `authenticated`, `auth.uid() = user_id` pada `using`/`with_check`.
- `profiles`: SELECT/INSERT/UPDATE/DELETE untuk `authenticated`, `auth.uid() = id`.
- `storage.objects` (`meal-photos`): SELECT/INSERT/UPDATE/DELETE, syarat bucket dan `(storage.foldername(name))[1] = auth.uid()::text`.
- Bucket `meal-photos`: `public = false`, `file_size_limit = 2097152`, `allowed_mime_types = {image/jpeg}`.
- Grant `authenticated`: **hanya** `SELECT, INSERT, UPDATE, DELETE` (TRUNCATE/REFERENCES/TRIGGER dicabut; TRUNCATE tidak tunduk RLS).
- Grant `anon`: tidak ada (sudah diverifikasi `anon` mendapat permission denied).
- Grant `service_role`: `SELECT, INSERT, UPDATE, DELETE` pada kedua tabel. Ini bug yang ditemukan saat verifikasi: tanpa grant ini Edge Function tidak bisa menghapus baris meskipun memakai service key.
- Trigger: `food_entries_set_updated_at`, dan `on_auth_user_created` pada `auth.users` memakai `private.handle_new_user()` (`security definer`, `search_path = ''`, `on conflict do nothing`).
- Index: `food_entries_user_updated_idx (user_id, updated_at)`.
- Verifikasi role: `anon` ditolak; uid palsu melihat 0 baris; insert baris uid lain ditolak; policy sendiri berfungsi di dalam transaksi + rollback.

## 4. Perbaikan dari review

1. **Flag recovery** — `resetPassword` hanya mengirim email dengan redirect `…://auth-callback?type=recovery`; flag di-set di `MainActivity` saat deep link membawa `code` dan bukan `error`. Link kedaluwarsa tidak menyalakan flag. Flag dibersihkan saat `signIn`, `signInWithGoogle`, `updatePassword`, `signOut`, `cancelPasswordRecovery`, dan `clearLocalCache`. `SetPassword` punya tombol “Back to sign in” yang menghapus sesi recovery dan kembali ke Login.
2. **Storage 4xx** — `FoodSync.push` menangkap `RestException` (induk `PostgrestRestException` dan error Storage seperti 413/415), mencatat entry, lalu `continue`. Error non-4xx/network tetap naik.
3. **Privilege** — lihat migrasi SEC-02; `authenticated` tidak lagi memegang TRUNCATE/REFERENCES/TRIGGER.
4. **ProfileSync 0 baris** — update+select; bila 0 baris, fallback INSERT dengan `id = uid` lalu select. Bila masih gagal, exception dilempar sehingga `last_sync_error` terisi dan worker retry.
5. **Delete account** — client: `SyncWorker.cancel()` + guard `account_deleting` (timestamp, kedaluwarsa 120 detik) sebelum HTTP. Function: hapus foto, lalu ulangi pasangan hapus-rows + `deleteUser` sampai 3 kali; `deleteUser` 404 dianggap sukses. Harness E2E ada di `scripts/e2e_delete_account.py`.

## 5. File Kotlin / build yang berubah

- `app/src/main/AndroidManifest.xml` — `allowBackup=false`, `launchMode=singleTop`, intent-filter deep link auth.
- `MainActivity.kt` — deteksi recovery + `handleDeeplinks` di `onCreate`/`onNewIntent`, layar set password.
- `data/SupabaseClient.kt` — `FlowType.PKCE`, `scheme`, `host`.
- `data/akun/AuthRepository.kt` — sign-out cleanup penuh, reset/update/cancel password, delete-account lewat HTTP + guard sync.
- `data/FoodDatabase.kt` — `AiInsightDao.clearAll()`.
- `data/sync/FoodSync.kt` — cursor per uid, push per-entry dengan `RestException` 4xx.
- `data/sync/ProfileSync.kt` — model remote nullable/default, update+select, fallback INSERT, pull saat uid berubah.
- `data/sync/SyncWorker.kt` — langkah sync independen, `last_sync_error`, reset cache saat uid berubah, guard delete, `shouldResetForUser`.
- `ui/pages/Login.kt` — Forgot password, `SetPassword` + tombol batal.
- `ui/pages/akun/Akun.kt` — teks sign-out baru, dialog delete account ketik `DELETE`.
- `ui/pages/tampilan/Tentang.kt` — `BuildConfig.VERSION_NAME`, baris Privacy policy.
- `app/src/test/.../SyncPolicyTest.kt` — 3 test `shouldResetForUser`.
- `app/build.gradle.kts` — R8 release, signing config opsional.
- `app/proguard-rules.pro` — Compose, kotlinx.serialization, Room, Supabase-kt, Anthropic/Jackson, Ktor.
- `.gitignore` — `keystore.properties`, `*.jks`, `*.keystore`.
- `supabase/functions/delete-account/index.ts` — Edge Function v3.
- `scripts/e2e_delete_account.py` — uji E2E delete account.
- `docs/security-rls.md` — status + migrasi lanjutan.

Tidak ada dependency baru. Tidak ada perubahan `local.properties`. Tidak ada commit/push.

## 6. Hasil test / compile

- `./gradlew :app:testDebugUnitTest` — **lulus**, 28 test, 0 failure.
- `./gradlew :app:compileDebugKotlin` — **lulus**.
- `./gradlew :app:assembleDebug` — **lulus**.
- `./gradlew :app:assembleRelease` — **lulus** (R8; termasuk rerun `--rerun-tasks`). APK unsigned karena `keystore.properties` belum ada.
- `POST /functions/v1/delete-account` tanpa token — 401 `UNAUTHORIZED_NO_AUTH_HEADER`.
- Advisor: tidak ada critical. Warning lama `auth_leaked_password_protection`; info `unused_index`.
- `scripts/e2e_delete_account.py` — syntax OK, belum dijalankan (butuh akun sekali-pakai terkonfirmasi).

## 7. Langkah manual yang tidak bisa diotomatiskan

1. **Auth → URL Configuration**: tambahkan `com.muhammadfadhil0.calories://auth-callback` (query `?type=recovery` ikut diizinkan oleh Supabase).
2. **Auth → Email → Password security**: aktifkan leaked password protection.
3. **Privacy policy**: isi `PRIVACY_POLICY_URL` di `Tentang.kt`; saat ini “Not published yet”.
4. **Release signing**: buat `keystore.properties` (`storeFile`, `storePassword`, `keyAlias`, `keyPassword`).
5. **Jalankan E2E delete account**:
   ```bash
   E2E_EMAIL=disposable@example.com E2E_PASSWORD='...' python3 scripts/e2e_delete_account.py
   ```
   Script membuat satu meal, update profile, upload foto, memanggil function, lalu memastikan token lama 401, sign-in gagal, dan foto tidak bisa diunduh. Konfirmasi interaktif `DELETE-TEST`; `E2E_YES=1` untuk non-interaktif.
6. **Uji release build di perangkat** setelah signing (risiko refleksi R8 pada Supabase/Anthropic/Room).

## 8. Rollback plan

- **Database**: buat migrasi baru yang mengembalikan grant lama bila perlu; untuk policy, drop tiga policy tambahan (`Users delete own food`, `Users add own profile`, `Users delete own profile`). Jangan drop tabel/kolom. Trigger `on_auth_user_created` bisa di-drop; fungsi `private.handle_new_user()` dibiarkan karena sudah ada sebelum migrasi. Bucket tidak berubah.
- **Edge Function**: deploy ulang versi sebelumnya lewat MCP atau nonaktifkan di dashboard. Rollback tidak menghapus data.
- **Aplikasi**: revert file di bagian 5. Prefs baru (`last_uid`, `last_sync_error`, `password_recovery_pending`, `account_deleting`, `sync_food_cursor_<uid>`) aman ditinggal.
- Data yang sudah dihapus oleh delete-account/sign-out tidak bisa dipulihkan dari aplikasi.

## 9. Risiko yang tersisa

- **API key AI plaintext** di SharedPreferences (follow-up: Android Keystore).
- **Baris 4xx** (sekarang termasuk Storage) dilewati dan tetap `pendingSync`, dicoba lagi tiap sync; hanya terlihat di logcat.
- **SyncWorker masih retry semua error**, termasuk error permanen; fallback INSERT profile menutup kasus paling umum, klasifikasi error belum dibuat.
- **Recovery PKCE bersifat per-perangkat**: code verifier disimpan di HP yang meminta reset, jadi membuka link di HP lain tidak akan menyelesaikan exchange. Flag tidak lagi salah, tetapi flow lintas perangkat memang tidak didukung PKCE.
- **Delete account** belum dijalankan E2E; function sudah idempotent + retry, dan grant `service_role` yang sebelumnya hilang sudah diperbaiki.
- **R8** baru diverifikasi lewat build, belum runtime di perangkat.
- **Sign-out** menghapus edit lokal yang belum tersinkron (dialog sudah menjelaskan).
- **Belum dikerjakan dari audit awal** (bukan regresi): trim nama di `EditSheets.kt`, nama “Android”/teks Indonesia di Home, password di `rememberSaveable`, Room `version=5`/`exportSchema=false`/index `eatenAt`, clamp nilai AI dan JSON rusak, validasi `local.properties`, pagination cursor + tombstone, klasifikasi error sync.

## Asumsi

- Sign-out menghapus API key dan seluruh data AI lokal.
- `allowBackup=false` tanpa exclusion rules terpisah.
- Deep link memakai custom scheme + host `auth-callback`.
- Saat uid berubah, setelan `profiles` lokal ikut dibersihkan sebelum pull.
- Tidak menambah crash reporting dan tidak meng-upgrade dependency.
