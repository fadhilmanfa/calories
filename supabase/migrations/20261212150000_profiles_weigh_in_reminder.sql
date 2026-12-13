-- Weekly weigh-in reminder (Profile → Notifications). `reminders` stays the on/off switch.
-- Day is ISO (1 = Monday … 7 = Sunday); time is local to the phone. Safe to re-run.
alter table public.profiles
  add column if not exists weigh_in_day smallint check (weigh_in_day between 1 and 7),
  add column if not exists weigh_in_time time;
