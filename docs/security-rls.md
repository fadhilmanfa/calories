# SEC-01 — RLS, policy, trigger, dan bucket `meal-photos`

Migrasi: `supabase/migrations/20261211012228_sec01_rls.sql`.

Status: **diterapkan** pada 11 Des 2026 sebagai migrasi `20261211012228_sec01_rls` (versi tercatat di `supabase_migrations.schema_migrations`). Catatan kondisi di bawah berasal dari audit read-only sebelum apply.

Migrasi lanjutan:
- `20261211020520_sec02_least_privilege` — mencabut semua grant `anon`/`authenticated` lalu memberi hanya `select, insert, update, delete` ke `authenticated` (TRUNCATE/REFERENCES/TRIGGER dicabut; TRUNCATE tidak tunduk RLS).
- `20261211020548_sec02b_service_role_grants` — memberi `select, insert, update, delete` ke `service_role`, yang dibutuhkan Edge Function `delete-account` (bypass RLS tidak otomatis memberi privilege tabel).

## Kondisi yang ditemukan

- RLS sudah aktif di `public.food_entries` dan `public.profiles`.
- `food_entries` sudah punya policy SELECT, INSERT, UPDATE; belum ada DELETE.
- `profiles` sudah punya policy SELECT dan UPDATE; belum ada INSERT dan DELETE.
- `storage.objects` sudah punya 4 policy `meal-photos` (SELECT/INSERT/UPDATE/DELETE) dengan
  syarat folder pertama = uid.
- Bucket `meal-photos` sudah private, `file_size_limit = 2097152` (2 MiB), hanya `image/jpeg`.
- Trigger `food_entries_set_updated_at` dan `profiles_set_updated_at` memakai
  `private.set_updated_at()`. Trigger `on_auth_user_created` **belum ada** saat audit;
  migrasi yang membuatnya memakai `private.handle_new_user()`.
- `private.handle_new_user()` sudah `security definer` dengan `search_path = ''`, dan juga
  menyalin `full_name`/`name` dari metadata auth.
- Index `food_entries_user_updated_idx` pada `(user_id, updated_at)` sudah ada.

Karena itu migrasi memakai **nama policy yang sudah ada**. Policy di-drop lalu dibuat ulang
dengan definisi yang sama (ditambah 3 policy yang kurang), sehingga tidak muncul policy duplikat.

## Yang dilakukan migrasi

- Mengaktifkan RLS (idempotent, saat ini sudah aktif).
- Membuat 8 policy tabel: 5 memakai nama yang sudah ada, 3 policy baru.
  - `food_entries`: `"Users read own food"`, `"Users add own food"`, `"Users update own food"`,
    `"Users delete own food"` (baru).
  - `profiles`: `"Users read own profile"`, `"Users add own profile"` (baru),
    `"Users update own profile"`, `"Users delete own profile"` (baru).
- Membuat ulang 4 policy storage: `"Users read own meal photos"`,
  `"Users upload own meal photos"`, `"Users replace own meal photos"`,
  `"Users delete own meal photos"`.
- Memastikan bucket `meal-photos` private, 2 MiB, hanya `image/jpeg` (nilai yang sudah ada).
- Membuat schema `private` jika belum ada, lalu membuat ulang fungsi `private.set_updated_at()`
  dan `private.handle_new_user()`.
- Membuat ulang trigger `food_entries_set_updated_at` dan `on_auth_user_created` memakai fungsi
  `private` tersebut.
- Memastikan index `food_entries_user_updated_idx` ada.

Tidak ada policy yang mengizinkan semua baris tanpa syarat. Semua perubahan berjalan dalam satu
transaksi (`begin`/`commit`). `drop policy if exists` dan `drop trigger if exists` membuat file
aman dijalankan ulang.

## Skema yang diasumsikan

Kolom di bawah adalah yang dipakai `RemoteFood`/`RemoteProfile` dan sync; tipe, default, dan
constraint berasal dari audit sebelumnya. Migrasi tidak membuat tabel atau kolom: jika salah satu
kolom belum ada, migrasi gagal dan skema harus dilengkapi manual. `profiles.name` boleh null
karena `RemoteProfile.name` default `null`; `updated_at` butuh default `now()` agar INSERT dari
`FoodSync` (yang tidak mengirim `updated_at`) berhasil.

`public.food_entries`:

| Kolom | Tipe | Default / catatan |
|---|---|---|
| `id` | `uuid` | primary key |
| `user_id` | `uuid` | default `auth.uid()`, FK ke `auth.users.id` |
| `eaten_at` | `timestamptz` | |
| `meal_type` | `text` | |
| `name` | `text` | |
| `kcal` | `int4` | check `>= 0` |
| `protein_g`, `carbs_g`, `fat_g` | `int4` | default `0`, check `>= 0` |
| `items` | `jsonb` | default `'[]'` |
| `photo_path` | `text` | nullable |
| `created_at` | `timestamptz` | default `now()`; tidak dipakai sync |
| `updated_at` | `timestamptz` | default `now()`; diisi trigger saat UPDATE |
| `deleted_at` | `timestamptz` | nullable |

`public.profiles`:

| Kolom | Tipe | Default / catatan |
|---|---|---|
| `id` | `uuid` | primary key, FK ke `auth.users.id` |
| `name` | `text` | nullable |
| `height` | `numeric` | default `170`, check `> 0` |
| `weight` | `numeric` | default `68`, check `> 0` |
| `target_weight` | `numeric` | default `63`, check `> 0` |
| `daily_goal` | `int4` | default `2000`, check `> 0` |
| `activity` | `text` | default `'Moderate'`, check Low/Moderate/High |
| `protein_goal` | `int4` | nullable, check `> 0` |
| `theme` | `text` | default `'System'`, check System/Light/Dark |
| `reminders` | `bool` | default `true` |
| `onboarded` | `bool` | default `false`; true setelah Welcome selesai (akun lama di-backfill true) |
| `sex` | `text` | nullable, check Male/Female; diisi di Welcome atau Profile → Account |
| `age` | `int4` | nullable, check `between 10 and 120` |
| `pace` | `numeric` | default `0.5`, check 0.25/0.5/0.75/1 (kg per minggu menuju target weight) |
| `daily_goal_auto` | `bool` | default `true`; true = aplikasi menghitung `daily_goal` dari data tubuh dan pace |
| `birth_date` | `date` | nullable, check `>= 1900-01-01`; umur dihitung dari sini, `age` tetap diisi untuk versi lama |
| `weigh_in_day` | `int2` | nullable, check `between 1 and 7` (ISO, 1 = Senin); hari pengingat timbang |
| `weigh_in_time` | `time` | nullable; jam pengingat, waktu lokal HP. `reminders` = on/off pengingat |
| `updated_at` | `timestamptz` | default `now()`; trigger `profiles_set_updated_at` |

`public.weight_entries` (timbang mingguan, `WeightSync.kt`): `id uuid` (dibuat aplikasi), `user_id`
(FK `auth.users`, cascade), `measured_at`, `weight_kg` (check `between 20 and 400`), `updated_at`
(trigger `weight_entries_set_updated_at`), `deleted_at` (hapus lunak, sama seperti `food_entries`).
Index `(user_id, updated_at)` untuk pull. RLS aktif dengan policy pemilik yang sama seperti
`food_entries`: `"Users read own weight"`, `"Users add own weight"`, `"Users update own weight"`,
`"Users delete own weight"`, semuanya `(select auth.uid()) = user_id`; `anon` tidak punya grant.

`public.ai_config` (satu baris, `id = 1`): `provider`, `endpoint`, `model`, `api_key`, `updated_at`.
Key AI bersama untuk Edge Function `recommend-calories`. **RLS aktif tanpa policy dan tanpa grant
untuk `anon`/`authenticated`**: hanya `service_role` yang bisa membaca, jadi key tidak pernah sampai
ke aplikasi. Diisi manual lewat Table Editor.

Batas pemakaian ada di `ai_config` dan bisa diubah tanpa deploy: `per_user_daily_limit` (default 5),
`global_daily_limit` (default 300, semua user), `cooldown_seconds` (default 10). Jendela 24 jam bergulir.

`public.ai_calls`: `id`, `user_id` (FK `auth.users`, cascade), `feature`, `created_at`, `input_hash`,
`result`. Satu baris per panggilan AI yang diklaim; `result` dipakai sebagai cache untuk input yang sama
(tidak memakai kuota). RLS aktif tanpa policy, hanya `service_role`.

`public.ai_claim_call(user, feature, input_hash)`: cek cooldown, batas per user, dan batas global lalu
mencatat panggilan dalam satu transaksi (advisory lock per fitur), jadi permintaan paralel tidak bisa
melewati batas. `execute` hanya untuk `service_role`.

Fungsi trigger yang dipakai:

- `private.set_updated_at()`: `new.updated_at := now()`, `search_path = ''`.
- `private.handle_new_user()`: `security definer`, `search_path = ''`, insert
  `public.profiles (id, name)` dengan default kolom lain. Migrasi membuat ulang fungsi ini dengan
  body yang sama, termasuk penyalinan `full_name`/`name` dari metadata auth.

## Cara apply

Jalankan sebagai owner database (Dashboard SQL Editor atau koneksi admin), setelah review.

1. **SQL Editor:** buka project Supabase → SQL Editor → tempel seluruh isi migrasi → Run.
2. **psql:** `psql "$DATABASE_URL" -f supabase/migrations/20261211012228_sec01_rls.sql`
   dengan URL koneksi dari dashboard.

Project ini belum punya `supabase/config.toml`, jadi `supabase db push` tidak jalan tanpa
`supabase init`/`link`. Jangan menaruh database password, `service_role`, atau secret lain di
repo/aplikasi. Aplikasi tetap memakai `SUPABASE_PUBLISHABLE_KEY` (`data/SupabaseClient.kt`).

### Sebelum apply

Simpan kondisi lama untuk rollback:

```sql
select * from storage.buckets where id = 'meal-photos';

select schemaname, tablename, policyname, cmd, roles, qual, with_check
from pg_policies
where (schemaname = 'public' and tablename in ('food_entries', 'profiles'))
   or (schemaname = 'storage' and tablename = 'objects')
order by schemaname, tablename, policyname;
```

Terapkan saat trafik rendah: `drop policy`/`create policy` mengambil lock pada tabel sampai
transaksi selesai.

## Query verifikasi

### 1. RLS aktif

```sql
select tablename, rowsecurity
from pg_tables
where schemaname = 'public'
  and tablename in ('food_entries', 'profiles')
order by tablename;
```

Expected: dua baris, `rowsecurity = true`.

### 2. Policy tabel

```sql
select tablename, policyname, cmd, roles, qual, with_check
from pg_policies
where schemaname = 'public'
  and tablename in ('food_entries', 'profiles')
order by tablename, cmd, policyname;
```

Expected: 8 baris, semuanya `roles = {authenticated}`.

| Tabel | Command | Policy |
|---|---|---|
| `food_entries` | SELECT | `Users read own food` |
| `food_entries` | INSERT | `Users add own food` |
| `food_entries` | UPDATE | `Users update own food` |
| `food_entries` | DELETE | `Users delete own food` |
| `profiles` | SELECT | `Users read own profile` |
| `profiles` | INSERT | `Users add own profile` |
| `profiles` | UPDATE | `Users update own profile` |
| `profiles` | DELETE | `Users delete own profile` |

Ekspresi harus memakai `user_id` (food_entries) atau `id` (profiles), bukan `true`.
SELECT/DELETE hanya punya `qual`; INSERT hanya `with_check`; UPDATE punya keduanya.
(`WITH CHECK` tidak valid untuk SELECT/DELETE di PostgreSQL.)

### 3. Policy storage

```sql
select policyname, cmd, roles, qual, with_check
from pg_policies
where schemaname = 'storage'
  and tablename = 'objects'
  and policyname like 'Users % own meal photos'
order by policyname;
```

Expected: 4 baris, semuanya menyebut `bucket_id = 'meal-photos'` dan
`storage.foldername(name))[1] = (select auth.uid()::text)`.

### 4. Bucket

```sql
select id, public, file_size_limit, allowed_mime_types
from storage.buckets
where id = 'meal-photos';
```

Expected:

```text
id          | public | file_size_limit | allowed_mime_types
meal-photos | false  | 2097152         | {image/jpeg}
```

### 5. Trigger dan fungsi

```sql
select n.nspname as schema, c.relname as table_name, t.tgname,
       pg_get_triggerdef(t.oid) as definition
from pg_trigger t
join pg_class c on c.oid = t.tgrelid
join pg_namespace n on n.oid = c.relnamespace
where not t.tgisinternal
  and ((n.nspname = 'public' and c.relname = 'food_entries')
    or (n.nspname = 'auth' and c.relname = 'users'))
order by n.nspname, c.relname, t.tgname;
```

Expected: `food_entries_set_updated_at` (BEFORE UPDATE, memanggil `private.set_updated_at()`)
dan `on_auth_user_created` (AFTER INSERT, memanggil `private.handle_new_user()`).

```sql
select n.nspname, p.proname, p.prosecdef, p.proconfig
from pg_proc p
join pg_namespace n on n.oid = p.pronamespace
where n.nspname = 'private'
  and p.proname in ('set_updated_at', 'handle_new_user');
```

Expected: `handle_new_user` dengan `prosecdef = true` dan `proconfig = {search_path=""}`;
`set_updated_at` dengan `prosecdef = false` dan `search_path` kosong.

### 6. Index

```sql
select indexname, indexdef
from pg_indexes
where schemaname = 'public'
  and tablename = 'food_entries'
  and indexname = 'food_entries_user_updated_idx';
```

Expected: satu baris, `indexdef` berisi `(user_id, updated_at)`.

### 7. Uji isolasi (setelah apply)

1. Login akun A, buat satu meal dan satu foto. Pastikan `food_entries.user_id` = uid A dan
   object storage ada di `A/<meal-uuid>.jpg`.
2. Login akun B di perangkat lain. Pastikan meal A tidak muncul dan foto A tidak bisa diunduh.
3. Login akun A lagi. Pastikan meal dan foto masih bisa diunduh (bucket private).
4. Daftar akun baru. Pastikan baris `profiles` otomatis dibuat dan sign-up tidak gagal.

SQL Editor berjalan sebagai `postgres`, yang melewati RLS. Untuk meniru user A, jalankan dalam
transaksi dan ganti `<UID_A>`:

```sql
begin;
set local role authenticated;
set local request.jwt.claims = '{"sub":"<UID_A>","role":"authenticated"}';

select count(*) from public.food_entries;
select count(*) from public.profiles;
select name from storage.objects where bucket_id = 'meal-photos';

rollback;
```

Expected: hanya baris milik A; object akun lain tidak terlihat. Ulangi dengan `<UID_B>`.

## Rollback

Migrasi membuat ulang 9 policy lama dengan nama dan definisi yang sama, lalu menambah 3 policy
baru. Trigger dibuat ulang dengan definisi yang sama; index hanya dipastikan ada. Rollback
perilaku cukup menghapus 3 policy baru:

```sql
drop policy if exists "Users delete own food" on public.food_entries;
drop policy if exists "Users add own profile" on public.profiles;
drop policy if exists "Users delete own profile" on public.profiles;
```

Sembilan policy lain, trigger, bucket, dan index tetap seperti sebelum apply karena nama,
definisi, dan nilainya tidak berubah. Tidak perlu menghapusnya saat rollback.

Catatan rollback:

- Bucket dikembalikan dengan baris `storage.buckets` yang disimpan di langkah "Sebelum apply":
  `update storage.buckets set public = ..., file_size_limit = ..., allowed_mime_types = ... where id = 'meal-photos';`
- `disable row level security` **hanya** jika sebelum migrasi RLS memang belum aktif. Saat ini RLS
  sudah aktif, jadi jangan dimatikan.
- Baris `profiles` yang sudah dibuat trigger tidak ikut terhapus.
- `updated_at` yang sudah diubah trigger tidak dikembalikan.
- Jika project berubah sebelum apply, ambil definisi policy lama dari query "Sebelum apply".

## Risiko

- `drop policy`/`create policy` mengunci tabel sampai transaksi commit. Apply saat trafik rendah.
- Migrasi harus dijalankan role owner/ber-izin pada `public`, `storage`, dan `auth`. Jika tidak,
  seluruh transaksi dibatalkan dan tidak ada yang berubah.
- Policy baru DELETE untuk `food_entries` dan `profiles`, serta INSERT untuk `profiles`. Aplikasi
  saat ini tidak memakai DELETE remote (food memakai soft delete), jadi perilaku app tidak berubah.
- Policy lama dengan nama berbeda tidak dihapus dan tetap berlaku (OR). Itu berlaku untuk
  `food_entries`, `profiles`, dan `storage.objects`; audit `pg_policies` setelah apply dan hapus
  policy yang tidak diinginkan.
- Upload selain JPEG atau di atas 2 MiB ditolak Storage. `FoodSync.kt` selalu upload JPEG dan
  foto sudah dikompres; naikkan limit jika ternyata kurang.
- Bucket `meal-photos` dibuat jika belum ada; nilai public/limit/MIME yang ada akan ditimpa
  dengan nilai di migrasi.
