-- D2UP 账号同步表。在 Supabase 控制台 SQL Editor 里整段运行一次。
-- 每个账号一行，data 存同步文档（进度、打卡、错题、问答笔记），格式见 docs/SYNC.md。

create table if not exists public.user_data (
  user_id uuid primary key references auth.users (id) on delete cascade,
  data jsonb not null default '{}'::jsonb,
  updated_at timestamptz not null default now()
);

alter table public.user_data enable row level security;

drop policy if exists "own row select" on public.user_data;
drop policy if exists "own row insert" on public.user_data;
drop policy if exists "own row update" on public.user_data;
drop policy if exists "own row delete" on public.user_data;

create policy "own row select" on public.user_data
  for select using ((select auth.uid()) = user_id);
create policy "own row insert" on public.user_data
  for insert with check ((select auth.uid()) = user_id);
create policy "own row update" on public.user_data
  for update using ((select auth.uid()) = user_id) with check ((select auth.uid()) = user_id);
create policy "own row delete" on public.user_data
  for delete using ((select auth.uid()) = user_id);

grant select, insert, update, delete on public.user_data to authenticated;
