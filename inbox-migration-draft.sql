-- DRAFT — Phase 3 (Inbox / AutoCapture). DO NOT APPLY YET.
-- Written in Phase 0 so the schema is reviewable before any parser code exists.
-- When Phase 3 starts: renumber to the next free migration slot (web agent owns
-- 0007-0010), apply to the dev project, and verify RLS isolation with two users.
-- Follows repo conventions: RLS on every table, Data API grants per migrations
-- 0002, per-user ownership (auth.uid() = user_id), no SECURITY DEFINER policies.

create table public.captured_items (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null references auth.users (id) on delete cascade,
  -- SHA-256(sender || body || timestamp-bucket); unique per user = dedup layer 1.
  dedup_hash text not null,
  source text not null check (source in ('sms_backfill', 'sms_live', 'notification')),
  sender text not null default '',
  captured_at timestamptz not null,
  created_at timestamptz not null default now(),
  -- Raw body lives only while status='detected'; purged on add/dismiss.
  raw_body text,
  parsed jsonb not null default '{}'::jsonb,  -- amount, currency, direction, merchant, account_last4, ref, balance_after
  confidence text not null default 'low' check (confidence in ('high', 'medium', 'low')),
  status text not null default 'detected' check (status in ('detected', 'added', 'dismissed')),
  linked_transaction_id uuid references public.ledger_entries (id) on delete set null,
  possible_duplicate boolean not null default false,
  unique (user_id, dedup_hash)
);

create table public.capture_rules (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null references auth.users (id) on delete cascade,
  merchant_keyword text not null,
  category text,
  account_id uuid references public.money_accounts (id) on delete set null,
  created_at timestamptz not null default now(),
  unique (user_id, merchant_keyword)
);

alter table public.captured_items enable row level security;
alter table public.capture_rules enable row level security;

grant select, insert, update, delete on public.captured_items to authenticated;
grant select, insert, update, delete on public.capture_rules to authenticated;

create policy "captured_items_select_own" on public.captured_items
  for select to authenticated using ((select auth.uid()) = user_id);
create policy "captured_items_insert_own" on public.captured_items
  for insert to authenticated with check ((select auth.uid()) = user_id);
create policy "captured_items_update_own" on public.captured_items
  for update to authenticated
  using ((select auth.uid()) = user_id) with check ((select auth.uid()) = user_id);
create policy "captured_items_delete_own" on public.captured_items
  for delete to authenticated using ((select auth.uid()) = user_id);

create policy "capture_rules_select_own" on public.capture_rules
  for select to authenticated using ((select auth.uid()) = user_id);
create policy "capture_rules_insert_own" on public.capture_rules
  for insert to authenticated with check ((select auth.uid()) = user_id);
create policy "capture_rules_update_own" on public.capture_rules
  for update to authenticated
  using ((select auth.uid()) = user_id) with check ((select auth.uid()) = user_id);
create policy "capture_rules_delete_own" on public.capture_rules
  for delete to authenticated using ((select auth.uid()) = user_id);

create index captured_items_user_status_idx
  on public.captured_items (user_id, status, captured_at desc);
