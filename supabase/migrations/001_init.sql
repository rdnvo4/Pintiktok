-- Pintiktok shared configuration foundation.
-- Apply in Supabase SQL Editor. RLS is enabled; clients must authenticate.
create extension if not exists pgcrypto;

create table if not exists public.config_profiles (
  id uuid primary key default gen_random_uuid(),
  owner_id uuid not null references auth.users(id) on delete cascade default auth.uid(),
  name text not null default 'Pintiktok LIVE',
  config jsonb not null default '{
    "profileName":"Pintiktok LIVE","revision":1,
    "product":{"selectionMode":"ordinal","productIndex":1,"identityLock":true,"identityFingerprint":null},
    "schedule":{"pinSeconds":20,"unpinWaitSeconds":2},
    "safety":{"dryRun":true,"verifyBeforeAction":true,"verifyAfterAction":true,"pauseOnCaptcha":true,"stopOnUiChange":true}
  }'::jsonb,
  revision integer not null default 1,
  updated_at timestamptz not null default now()
);

create table if not exists public.devices (
  id uuid primary key default gen_random_uuid(),
  owner_id uuid not null references auth.users(id) on delete cascade,
  device_name text not null,
  platform text not null check (platform in ('android','pc')),
  last_seen_at timestamptz,
  created_at timestamptz not null default now()
);

create table if not exists public.control_leases (
  profile_id uuid primary key references public.config_profiles(id) on delete cascade,
  owner_id uuid not null references auth.users(id) on delete cascade,
  device_id uuid not null references public.devices(id) on delete cascade,
  expires_at timestamptz not null,
  updated_at timestamptz not null default now()
);

create table if not exists public.activity_logs (
  id bigint generated always as identity primary key,
  owner_id uuid not null references auth.users(id) on delete cascade,
  profile_id uuid references public.config_profiles(id) on delete set null,
  device_id uuid references public.devices(id) on delete set null,
  event_type text not null,
  severity text not null default 'info' check (severity in ('info','warning','error')),
  message text not null,
  details jsonb not null default '{}'::jsonb,
  created_at timestamptz not null default now()
);

alter table public.config_profiles enable row level security;
alter table public.devices enable row level security;
alter table public.control_leases enable row level security;
alter table public.activity_logs enable row level security;

create policy "owners manage config" on public.config_profiles
 for all using (owner_id = auth.uid()) with check (owner_id = auth.uid());
create policy "owners manage devices" on public.devices
 for all using (owner_id = auth.uid()) with check (owner_id = auth.uid());
create policy "owners read leases" on public.control_leases
 for select using (owner_id = auth.uid());
create policy "owners read logs" on public.activity_logs
 for select using (owner_id = auth.uid());
create policy "owners insert logs" on public.activity_logs
 for insert with check (owner_id = auth.uid());

-- Acquire a short control lease. Only one device may control a profile at once.
create or replace function public.acquire_control_lease(
  p_profile_id uuid, p_device_id uuid, p_ttl_seconds integer default 45
) returns boolean
language plpgsql security definer set search_path = public
as $$
declare v_owner uuid := auth.uid();
begin
  if v_owner is null then raise exception 'authentication required'; end if;
  if not exists (select 1 from config_profiles where id=p_profile_id and owner_id=v_owner) then
    raise exception 'profile not owned by user';
  end if;
  if not exists (select 1 from devices where id=p_device_id and owner_id=v_owner) then
    raise exception 'device not owned by user';
  end if;
  insert into control_leases(profile_id, owner_id, device_id, expires_at)
  values(p_profile_id, v_owner, p_device_id, now() + make_interval(secs => least(greatest(p_ttl_seconds,15),120)))
  on conflict(profile_id) do update
    set device_id=excluded.device_id, expires_at=excluded.expires_at, updated_at=now()
    where control_leases.owner_id=v_owner and
      (control_leases.expires_at < now() or control_leases.device_id=p_device_id);
  return exists(select 1 from control_leases where profile_id=p_profile_id
    and owner_id=v_owner and device_id=p_device_id and expires_at > now());
end; $$;

create or replace function public.release_control_lease(p_profile_id uuid, p_device_id uuid)
returns boolean language plpgsql security definer set search_path=public
as $$
begin
  delete from control_leases where profile_id=p_profile_id and device_id=p_device_id
    and owner_id=auth.uid();
  return true;
end; $$;

grant execute on function public.acquire_control_lease(uuid,uuid,integer) to authenticated;
grant execute on function public.release_control_lease(uuid,uuid) to authenticated;
