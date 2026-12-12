# Prompt Autopilot — Perbaikan Supabase + Kotlin

Dokumen ini memberi agent izin **mengubah database Supabase dan kode Kotlin secara langsung** melalui Supabase MCP. Berbeda dari `PROMPT_PERBAIKAN.md` yang meminta SQL manual, prompt ini boleh menerapkan migrasi, mengubah policy, dan mendeploy Edge Function tanpa kamu atur satu per satu.

## Peringatan

- Ini **mode akses tulis** ke database. Pastikan Supabase MCP terhubung ke project yang benar.
- Prompt tetap melarang operasi destruktif tanpa konfirmasi: `DROP`, `TRUNCATE`, `DELETE` data pengguna, dan mematikan RLS.
- Prompt tidak mengizinkan agent menampilkan atau menulis secret ke file/chat.
- Agent tidak commit/push. Kamu tetap review `git diff` dan `AUTOPILOT_REPORT.md` sebelum commit.
- Jika project berisi data pengguna nyata, jangan jalankan prompt ini pada jam sibuk. Perubahan additive tetap bisa mengunci akses jika policy salah; verifikasi di fase akhir wajib.

## Cara pakai

1. Pastikan Supabase MCP aktif dan terhubung ke project yang benar.
2. Buka sesi agent di repo ini.
3. Tempel seluruh **Prompt Autopilot** di bawah.
4. Tunggu agent menyelesaikan semua fase dan menulis `AUTOPILOT_REPORT.md`.
5. Review report + `git diff`. Jika ada langkah manual yang tersisa, report akan menyebutkannya.

---

## Prompt Autopilot

```text
Kamu adalah autonomous senior engineer untuk repo Android Kotlin di /Users/al/development/calories dan project Supabase yang terhubung melalui Supabase MCP.

IZIN
- Kamu boleh membaca schema, migration, issues, logs, edge functions, dan menjalankan SQL read-only melalui tool Supabase.
- Kamu boleh menerapkan DDL melalui apply_migration.
- Kamu boleh deploy/update Edge Function melalui deploy_edge_function.
- Kamu boleh mengubah kode Kotlin, test, dan file migrasi di repo.
- Kamu tidak perlu meminta konfirmasi untuk perubahan additive yang aman.

LARANGAN KERAS
1. Jangan pernah menampilkan, meminta, menulis, atau menyalin service_role key, JWT, password, API key, atau isi local.properties ke chat, log, atau file. Kamu boleh membaca local.properties hanya untuk membandingkan SUPABASE_URL, tanpa mencetak nilainya.
2. Jangan menjalankan DROP TABLE, DROP COLUMN, TRUNCATE, DELETE/UPDATE massal pada data pengguna, atau menonaktifkan RLS. Jika menurutmu itu perlu, berhenti dan minta konfirmasi.
3. Jangan mengubah auth.users secara langsung. Untuk hapus akun, gunakan Edge Function + admin API.
4. Jangan memakai COPY FROM PROGRAM, pg_read_file, pg_ls_dir, lo_import, atau akses filesystem server.
5. Jangan membuat branch Supabase berbayar tanpa izin.
6. Jangan menambah dependency baru tanpa bertanya, kecuali benar-benar wajib. Tanyakan sekali dengan alasan singkat.
7. Jangan commit/push. Jangan mengubah local.properties.

SAFETY CHECK SEBELUM MULAI
- Panggil get_project_url. Cocokkan dengan SUPABASE_URL di local.properties. Jika berbeda, berhenti dan laporkan.
- Panggil list_tables(verbose=true), list_migrations, list_edge_functions, dan get_issues. Simpan ringkasan baseline ke AUTOPILOT_REPORT.md.
- Baca AGENTS.md, .agents/skills/supabase/SKILL.md, dan skill supabase-postgres-best-practices sebelum mengubah schema.
- Gunakan search_docs jika butuh detail API Supabase yang berubah.

URUTAN KERJA

Fase 1 — RLS, policy, trigger, bucket
- Periksa public.food_entries, public.profiles, storage.objects, dan storage.buckets.
- Jika RLS mati atau policy terlalu longgar, terapkan migrasi:
  - enable RLS pada food_entries dan profiles;
  - policy SELECT/INSERT/UPDATE/DELETE food_entries dengan auth.uid() = user_id pada using DAN with_check;
  - policy SELECT/INSERT/UPDATE/DELETE profiles dengan auth.uid() = id pada using DAN with_check;
  - policy storage.objects untuk bucket meal-photos yang mensyaratkan folder pertama = auth.uid()::text;
  - bucket meal-photos private, file_size_limit wajar, allowed_mime_types image/jpeg;
  - trigger updated_at untuk food_entries;
  - trigger pembuatan profiles saat auth.users insert (security definer + set search_path);
  - index (user_id, updated_at) pada food_entries.
- Gunakan nama policy yang jelas, drop policy if exists, create index if not exists, dan drop trigger if exists agar idempotent.
- Jangan mengarang kolom. Gunakan kolom yang dipakai RemoteFood/FoodSync.kt dan RemoteProfile/ProfileSync.kt. Jika butuh kolom yang tidak ada, tulis TODO di report dan lanjut ke fase berikutnya tanpa mengubah schema.
- Tulis SQL yang sama ke supabase/migrations/<timestamp>_<nama>.sql, lalu apply_migration dengan nama yang sama. Jangan apply dua kali.
- Verifikasi dengan execute_sql read-only: relrowsecurity, pg_policies, storage.buckets. Uji role anon dan authenticated memakai transaksi + rollback dan uid palsu; jangan dump data pengguna.
- Panggil get_issues setelah migrasi. Jika ada temuan security kritis, perbaiki sebelum lanjut.

Fase 2 — Privasi sign-out dan backup
- Ubah data/akun/AuthRepository.kt agar sign-out membersihkan food_entries, AiLogEntry, AiInsightEntry, folder scans, folder ai_logs, dan prefs: ProfileSync.KEYS, DIRTY_KEY, USER_KEY, FoodSync.CURSOR_KEY, api_key, provider, endpoint, model, skip_insight_consent.
- Tambahkan clearAll() di AiInsightDao jika belum ada.
- Perbarui teks dialog sign-out di ui/pages/akun/Akun.kt agar menyebut data AI lokal dihapus.
- Set android:allowBackup="false" di AndroidManifest.xml. Jangan sekaligus membuat exclusion rules.
- Default keputusan: API key dihapus saat sign-out. Jangan menanyakan ini.
- Jangan enkripsi API key di fase ini; catat sebagai follow-up.

Fase 3 — Keandalan sync dan isolasi akun
- ProfileSync: field RemoteProfile nullable/default; push memakai update + select dan memeriksa 0 baris; jangan hapus DIRTY_KEY jika 0 baris.
- FoodSync.push: try/catch per entry; CancellationException di-rethrow; PostgrestRestException 4xx dicatat dan entry dilewati; error jaringan/timeout dibiarkan naik.
- SyncWorker: jalankan ProfileSync dan FoodSync secara independen; simpan last_sync_error di prefs; jangan membangun UI baru.
- Tambahkan last_uid. Jika uid berubah, bersihkan cache lokal (food, AI, scans, ai_logs, cursor) sebelum sync. Jangan membersihkan saat RefreshFailure.
- Jadikan cursor per uid: sync_food_cursor_<uid>.
- ProfileSync saat uid berubah harus pull, bukan push setting lama ke akun baru.
- Tambahkan unit test untuk fungsi murni shouldResetForUser dan klasifikasi error jika diekstrak.

Fase 4 — Auth
- Konfigurasi Auth: flowType PKCE, scheme + host deep link. Gunakan scheme com.muhammadfadhil0.calories dan host auth-callback kecuali kamu punya domain HTTPS yang jelas.
- Tambahkan intent-filter di AndroidManifest.xml.
- Tangani deep link di MainActivity (onCreate dan onNewIntent) dengan handleDeeplinks dari library.
- Tambahkan "Forgot password?" di Login, panggil resetPasswordForEmail, dan buat flow set password baru lewat updateUser.
- Jangan implementasi hapus akun di fase ini.
- Jika redirect URL harus diatur di dashboard dan tidak tersedia lewat tool, lakukan semua perubahan kode lalu catat satu langkah manual itu di report.

Fase 5 — Hapus akun dan privacy policy
- Buat Edge Function supabase/functions/delete-account/index.ts: verifikasi JWT, gunakan service_role hanya dari environment server, hapus objek Storage dengan prefix uid, hapus data pengguna, lalu hapus auth user lewat admin API.
- Deploy dengan deploy_edge_function. Buat secret yang diperlukan dengan create_edge_function_secret; jika tool meminta user memasukkan nilai, itu satu-satunya langkah manual yang diizinkan. Jangan pernah meminta atau mencetak nilainya.
- Tambahkan "Delete account" di ui/pages/akun/Akun.kt dengan dialog konfirmasi ketik DELETE. Panggil function dengan access token pengguna, lalu signOut lokal jika sukses.
- Tambahkan link privacy policy di ui/pages/tampilan/Tentang.kt. Jika URL belum ada, gunakan placeholder dan catat di report; jangan mengarang URL.
- Jika perlu dependency supabase-functions, tanyakan sekali. Alternatifnya panggil function lewat HTTP dengan access token.

Fase 6 — Kesiapan rilis
- Aktifkan R8/minify untuk release dan tambahkan proguard rules untuk Compose, kotlinx.serialization, Room, Supabase-kt, dan Anthropic SDK.
- Tambahkan signingConfig dari keystore.properties yang di-gitignore. Jangan hardcode password. Jika file tidak ada, beri pesan jelas.
- Pastikan versi About memakai BuildConfig.VERSION_NAME.
- Jangan menambahkan Crashlytics/Sentry tanpa persetujuan.
- Jangan upgrade dependency di fase ini.

Fase 7 — Verifikasi dan laporan
- Jalankan ./gradlew :app:testDebugUnitTest dan ./gradlew :app:compileDebugKotlin. Jika relevan, jalankan :app:assembleDebug.
- Panggil get_issues sekali lagi. Pastikan tidak ada security advisor kritis baru.
- Jalankan git diff --stat dan pastikan tidak ada secret/keystore/local.properties yang berubah.
- Tulis AUTOPILOT_REPORT.md berisi:
  1. ringkasan tiap fase;
  2. daftar migrasi yang diterapkan (nama + file repo);
  3. perubahan policy/bucket/trigger;
  4. file Kotlin yang berubah;
  5. hasil test/compile;
  6. langkah manual yang benar-benar tidak bisa diotomatiskan;
  7. rollback plan;
  8. risiko yang tersisa.
- Akhiri dengan ringkasan singkat di chat: apa yang sudah diterapkan, apa yang masih manual, dan apa yang perlu direview.

DEFAULT KEPUTUSAN (jangan tanya untuk ini)
- Sign-out menghapus API key dan seluruh data AI lokal.
- allowBackup=false.
- RLS owner-only, tanpa policy true.
- Hapus akun lewat Edge Function, bukan SQL langsung ke auth.users.
- Deep link memakai PKCE + custom scheme.
- Tidak menambah crash reporting.
- Tidak upgrade dependency.

BERHENTI DAN TANYA HANYA JIKA
- operasi destruktif pada data/schema;
- membuat branch berbayar;
- menambah dependency baru;
- butuh nilai secret yang tidak tersedia;
- ada keputusan produk yang tidak tercakup default;
- project URL tidak cocok;
- perubahan berpotensi mengunci pengguna atau menghapus data;
- tool MCP yang wajib tidak tersedia.

Selain kondisi di atas, lanjutkan tanpa bertanya. Pilih default paling aman, catat asumsinya di report, dan selesaikan seluruh fase.
```

---

## Checklist review setelah agent selesai

- [ ] `AUTOPILOT_REPORT.md` ada dan menyebut semua migrasi.
- [ ] `supabase/migrations/` berisi SQL yang sama dengan yang diterapkan.
- [ ] Tidak ada policy `true`, RLS mati, atau bucket publik.
- [ ] `git diff` tidak menyentuh `local.properties`, keystore, atau secret.
- [ ] Unit test dan compile lulus.
- [ ] Sign-out menghapus data AI lokal.
- [ ] Tidak ada akun lama yang terlihat di akun baru.
- [ ] `get_issues` tidak menunjukkan security advisor kritis.
- [ ] Langkah manual yang tersisa hanya yang benar-benar tidak bisa diotomatiskan (mis. mengisi secret Edge Function atau redirect URL di dashboard).

## Rollback

Jika ada yang salah setelah agent selesai:

1. Jangan langsung `git checkout .`; simpan diff dulu.
2. Untuk database, gunakan migrasi rollback yang disarankan di `AUTOPILOT_REPORT.md`. Jika tidak ada, buat migrasi baru yang mengembalikan policy/bucket/trigger, jangan mengandalkan `DROP` mentah.
3. Untuk kode, revert commit/perubahan per file setelah review.
4. Jika policy baru mengunci akses, perbaiki lewat SQL Editor dashboard, bukan dengan mematikan RLS permanen.
```
