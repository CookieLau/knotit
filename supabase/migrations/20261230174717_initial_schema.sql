-- Knot It (结绳记) Initial Schema, RLS Policies, and Storage Bucket
-- Aligned 100% with docs/TECH_SPEC.md Section 4 (idempotent for existing remote DBs)

-- 1. 用户档案表（同步昵称）
create table if not exists public.profiles (
    id uuid primary key references auth.users(id) on delete cascade,
    display_name text not null default '',
    updated_at timestamptz not null default now()
);
alter table public.profiles enable row level security;

do $$
begin
    if not exists (
        select 1 from pg_policies
        where schemaname = 'public' and tablename = 'profiles' and policyname = 'Users manage own profile'
    ) then
        create policy "Users manage own profile"
            on public.profiles for all
            using (auth.uid() = id)
            with check (auth.uid() = id);
    end if;
end $$;

-- 2. 事件表（一级与二级自关联）
create table if not exists public.events (
    id uuid primary key,
    user_id uuid not null references auth.users(id) on delete cascade,
    parent_id uuid references public.events(id) on delete cascade,
    name text not null,
    color_key text not null,
    cadence_type text not null,
    threshold_days integer,
    anchor_date text,
    remind_advance_days integer default 0,
    reminder_enabled boolean not null default false,
    sort_order integer not null default 0,
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now(),
    deleted_at timestamptz
);
create index if not exists idx_events_user_updated on public.events(user_id, updated_at);
alter table public.events enable row level security;

do $$
begin
    if not exists (
        select 1 from pg_policies
        where schemaname = 'public' and tablename = 'events' and policyname = 'Users manage own events'
    ) then
        create policy "Users manage own events"
            on public.events for all
            using (auth.uid() = user_id)
            with check (auth.uid() = user_id);
    end if;
end $$;

-- 3. 结绳记录表
create table if not exists public.knot_logs (
    id uuid primary key,
    user_id uuid not null references auth.users(id) on delete cascade,
    event_id uuid not null references public.events(id) on delete cascade,
    occurred_at timestamptz not null,
    ended_at timestamptz,
    local_date char(10) not null,
    pending_sub_selection boolean not null default false,
    note text not null default '',
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now(),
    deleted_at timestamptz
);

alter table public.knot_logs
    add column if not exists ended_at timestamptz,
    add column if not exists pending_sub_selection boolean not null default false;

do $$
begin
    if not exists (
        select 1 from pg_constraint
        where conname = 'knot_logs_ended_at_check'
          and conrelid = 'public.knot_logs'::regclass
    ) then
        alter table public.knot_logs
            add constraint knot_logs_ended_at_check
            check (ended_at is null or ended_at >= occurred_at);
    end if;
end $$;

create index if not exists idx_knot_logs_user_updated on public.knot_logs(user_id, updated_at);
create index if not exists idx_knot_logs_user_date on public.knot_logs(user_id, local_date);
create index if not exists idx_knot_logs_pending_triage on public.knot_logs(user_id)
    where pending_sub_selection = true and deleted_at is null;
alter table public.knot_logs enable row level security;

do $$
begin
    if not exists (
        select 1 from pg_policies
        where schemaname = 'public' and tablename = 'knot_logs' and policyname = 'Users manage own knot_logs'
    ) then
        create policy "Users manage own knot_logs"
            on public.knot_logs for all
            using (auth.uid() = user_id)
            with check (auth.uid() = user_id);
    end if;
end $$;

-- 4. 记录关联图片元数据表
create table if not exists public.knot_photos (
    id uuid primary key,
    user_id uuid not null references auth.users(id) on delete cascade,
    log_id uuid not null references public.knot_logs(id) on delete cascade,
    remote_path text not null,
    size_bytes integer not null check (size_bytes <= 153600), -- 服务端硬限制 <= 150KB 防恶意刷空间
    width integer not null,
    height integer not null,
    sort_order smallint not null check (sort_order between 0 and 2),
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now(),
    deleted_at timestamptz
);
create index if not exists idx_knot_photos_user_updated on public.knot_photos(user_id, updated_at);
alter table public.knot_photos enable row level security;

do $$
begin
    if not exists (
        select 1 from pg_policies
        where schemaname = 'public' and tablename = 'knot_photos' and policyname = 'Users manage own knot_photos'
    ) then
        create policy "Users manage own knot_photos"
            on public.knot_photos for all
            using (auth.uid() = user_id)
            with check (auth.uid() = user_id);
    end if;
end $$;

-- 5. 私有 Storage Bucket（限制单文件 <= 150KB 且仅允许 image/webp）
insert into storage.buckets (id, name, public, file_size_limit, allowed_mime_types)
values ('knot-photos', 'knot-photos', false, 153600, array['image/webp'])
on conflict (id) do update
set public = false, file_size_limit = 153600, allowed_mime_types = array['image/webp'];

do $$
begin
    if not exists (
        select 1 from pg_policies
        where schemaname = 'storage' and tablename = 'objects' and policyname = 'Users access own folder in knot-photos'
    ) then
        create policy "Users access own folder in knot-photos"
            on storage.objects for all
            using (
                bucket_id = 'knot-photos'
                and auth.uid()::text = (storage.foldername(name))[1]
            )
            with check (
                bucket_id = 'knot-photos'
                and auth.uid()::text = (storage.foldername(name))[1]
            );
    end if;
end $$;
