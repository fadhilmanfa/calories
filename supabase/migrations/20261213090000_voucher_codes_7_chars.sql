-- Voucher codes are exactly 7 letters or digits, to match the 7 boxes in the app's redeem sheet.
-- Safe to re-run.

alter table public.vouchers drop constraint if exists vouchers_code_check;
alter table public.vouchers drop constraint if exists vouchers_code_format;
alter table public.vouchers add constraint vouchers_code_format check (code ~ '^[A-Z0-9]{7}$');

drop function if exists public.generate_vouchers(int, int, text, int, timestamptz, text);

-- Admin helper for the SQL editor: makes p_count random 7-character codes like "7KQ2M9X".
-- Example: select * from public.generate_vouchers(20, 7, 1, now() + interval '30 days', 'Launch week');
create or replace function public.generate_vouchers(
  p_count int,
  p_days int,
  p_max_redemptions int default 1,
  p_valid_until timestamptz default null,
  p_note text default null
)
returns setof text
language plpgsql
security invoker
set search_path = ''
as $$
declare
  -- No 0/O or 1/I, so codes read aloud or typed from a screenshot don't get mixed up.
  alphabet constant text := 'ABCDEFGHJKLMNPQRSTUVWXYZ23456789';
  bytes bytea;
  new_code text;
  made int := 0;
begin
  if p_count not between 1 and 1000 then
    raise exception 'p_count must be 1-1000';
  end if;
  while made < p_count loop
    bytes := extensions.gen_random_bytes(7);
    new_code := '';
    for i in 0..6 loop
      new_code := new_code || substr(alphabet, get_byte(bytes, i) % 32 + 1, 1);
    end loop;
    insert into public.vouchers (code, duration_days, max_redemptions, valid_until, note)
      values (new_code, p_days, p_max_redemptions, p_valid_until, p_note)
      on conflict (code) do nothing;
    if found then
      made := made + 1;
      return next new_code;
    end if;
  end loop;
end;
$$;
revoke all on function public.generate_vouchers(int, int, int, timestamptz, text) from public, anon, authenticated;
grant execute on function public.generate_vouchers(int, int, int, timestamptz, text) to service_role;
