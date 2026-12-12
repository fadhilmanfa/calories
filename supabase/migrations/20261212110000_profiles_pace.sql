-- Weekly weight-change pace chosen on Welcome or Body & goal (kg per week). Safe to re-run.
alter table public.profiles
  add column if not exists pace numeric not null default 0.5 check (pace in (0.25, 0.5, 0.75, 1));
