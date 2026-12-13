-- Meal times from Body & goal. A scan is labelled with the window its time falls in; outside all three it is a Snack.
-- end is exclusive and may be earlier than start for a window that runs past midnight.
-- Defaults match the hours the app used before this was configurable.
-- Safe to re-run.

alter table public.profiles
  add column if not exists breakfast_start time not null default '04:00',
  add column if not exists breakfast_end   time not null default '11:00',
  add column if not exists lunch_start     time not null default '11:00',
  add column if not exists lunch_end       time not null default '16:00',
  add column if not exists dinner_start    time not null default '17:00',
  add column if not exists dinner_end      time not null default '22:00';
