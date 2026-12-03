-- Nexora Edits core schema. Apply through the Supabase migration runner.
create schema if not exists nexora_private;
revoke all on schema nexora_private from public, anon, authenticated;
create function nexora_private.touch_updated_at() returns trigger language plpgsql set search_path = '' as $$
begin
 new.updated_at = now();
 return new;
end $$;

create table public.profiles (
    id uuid primary key default gen_random_uuid(),
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now(),
    user_id uuid not null default auth.uid() references auth.users(id) on delete cascade,
    display_name text not null default '' check(length(display_name)<=100),
    unique(user_id)
);
alter table public.profiles enable row level security;
revoke all on public.profiles from public, anon, authenticated;
grant all on public.profiles to service_role;
create trigger touch_updated_at before update on public.profiles for each row execute function nexora_private.touch_updated_at();
create index profiles_user_created on public.profiles(user_id,created_at desc);
grant select, insert, update, delete on public.profiles to authenticated;
create policy read_rows on public.profiles for select to authenticated using (user_id = (select auth.uid()));
create policy insert_own on public.profiles for insert to authenticated with check (user_id = (select auth.uid()));
create policy update_own on public.profiles for update to authenticated using (user_id = (select auth.uid())) with check (user_id = (select auth.uid()));
create policy delete_own on public.profiles for delete to authenticated using (user_id = (select auth.uid()));

create table public.user_settings (
    id uuid primary key default gen_random_uuid(),
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now(),
    user_id uuid not null default auth.uid() references auth.users(id) on delete cascade,
    settings jsonb not null default '{}' check(jsonb_typeof(settings)='object'),
    unique(user_id)
);
alter table public.user_settings enable row level security;
revoke all on public.user_settings from public, anon, authenticated;
grant all on public.user_settings to service_role;
create trigger touch_updated_at before update on public.user_settings for each row execute function nexora_private.touch_updated_at();
create index user_settings_user_created on public.user_settings(user_id,created_at desc);
grant select, insert, update, delete on public.user_settings to authenticated;
create policy read_rows on public.user_settings for select to authenticated using (user_id = (select auth.uid()));
create policy insert_own on public.user_settings for insert to authenticated with check (user_id = (select auth.uid()));
create policy update_own on public.user_settings for update to authenticated using (user_id = (select auth.uid())) with check (user_id = (select auth.uid()));
create policy delete_own on public.user_settings for delete to authenticated using (user_id = (select auth.uid()));

create table public.user_preferences (
    id uuid primary key default gen_random_uuid(),
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now(),
    user_id uuid not null default auth.uid() references auth.users(id) on delete cascade,
    preferences jsonb not null default '{}' check(jsonb_typeof(preferences)='object'),
    unique(user_id)
);
alter table public.user_preferences enable row level security;
revoke all on public.user_preferences from public, anon, authenticated;
grant all on public.user_preferences to service_role;
create trigger touch_updated_at before update on public.user_preferences for each row execute function nexora_private.touch_updated_at();
create index user_preferences_user_created on public.user_preferences(user_id,created_at desc);
grant select, insert, update, delete on public.user_preferences to authenticated;
create policy read_rows on public.user_preferences for select to authenticated using (user_id = (select auth.uid()));
create policy insert_own on public.user_preferences for insert to authenticated with check (user_id = (select auth.uid()));
create policy update_own on public.user_preferences for update to authenticated using (user_id = (select auth.uid())) with check (user_id = (select auth.uid()));
create policy delete_own on public.user_preferences for delete to authenticated using (user_id = (select auth.uid()));

create table public.projects (
    id uuid primary key default gen_random_uuid(),
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now(),
    user_id uuid not null default auth.uid() references auth.users(id) on delete cascade,
    title text not null check(length(trim(title)) between 1 and 120),
    kind text not null check(kind in ('photo','video')),
    document jsonb not null default '{}' check(jsonb_typeof(document)='object'),
    unique(user_id,id)
);
alter table public.projects enable row level security;
revoke all on public.projects from public, anon, authenticated;
grant all on public.projects to service_role;
create trigger touch_updated_at before update on public.projects for each row execute function nexora_private.touch_updated_at();
create index projects_user_created on public.projects(user_id,created_at desc);
grant select, insert, update, delete on public.projects to authenticated;
create policy read_rows on public.projects for select to authenticated using (user_id = (select auth.uid()));
create policy insert_own on public.projects for insert to authenticated with check (user_id = (select auth.uid()));
create policy update_own on public.projects for update to authenticated using (user_id = (select auth.uid())) with check (user_id = (select auth.uid()));
create policy delete_own on public.projects for delete to authenticated using (user_id = (select auth.uid()));

create table public.project_versions (
    id uuid primary key default gen_random_uuid(),
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now(),
    user_id uuid not null default auth.uid() references auth.users(id) on delete cascade,
    project_id uuid not null,
    revision bigint not null check(revision>0),
    document jsonb not null,
    unique(project_id,revision),
    foreign key(user_id,project_id) references public.projects(user_id,id) on delete cascade
);
alter table public.project_versions enable row level security;
revoke all on public.project_versions from public, anon, authenticated;
grant all on public.project_versions to service_role;
create trigger touch_updated_at before update on public.project_versions for each row execute function nexora_private.touch_updated_at();
create index project_versions_user_created on public.project_versions(user_id,created_at desc);
grant select, insert, update, delete on public.project_versions to authenticated;
create policy read_rows on public.project_versions for select to authenticated using (user_id = (select auth.uid()));
create policy insert_own on public.project_versions for insert to authenticated with check (user_id = (select auth.uid()));
create policy update_own on public.project_versions for update to authenticated using (user_id = (select auth.uid())) with check (user_id = (select auth.uid()));
create policy delete_own on public.project_versions for delete to authenticated using (user_id = (select auth.uid()));

create table public.media_files (
    id uuid primary key default gen_random_uuid(),
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now(),
    user_id uuid not null default auth.uid() references auth.users(id) on delete cascade,
    bucket text not null check(bucket in ('user-media','project-assets','thumbnails','generated-media','exports','profile-images')),
    path text not null check(split_part(path,'/',1)=user_id::text),
    mime_type text not null,
    size_bytes bigint not null check(size_bytes>=0),
    unique(bucket,path),
    unique(user_id,id)
);
alter table public.media_files enable row level security;
revoke all on public.media_files from public, anon, authenticated;
grant all on public.media_files to service_role;
create trigger touch_updated_at before update on public.media_files for each row execute function nexora_private.touch_updated_at();
create index media_files_user_created on public.media_files(user_id,created_at desc);
grant select, insert, update, delete on public.media_files to authenticated;
create policy read_rows on public.media_files for select to authenticated using (user_id = (select auth.uid()));
create policy insert_own on public.media_files for insert to authenticated with check (user_id = (select auth.uid()));
create policy update_own on public.media_files for update to authenticated using (user_id = (select auth.uid())) with check (user_id = (select auth.uid()));
create policy delete_own on public.media_files for delete to authenticated using (user_id = (select auth.uid()));

create table public.project_assets (
    id uuid primary key default gen_random_uuid(),
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now(),
    user_id uuid not null default auth.uid() references auth.users(id) on delete cascade,
    project_id uuid not null,
    media_id uuid not null,
    foreign key(user_id,project_id) references public.projects(user_id,id) on delete cascade,
    foreign key(user_id,media_id) references public.media_files(user_id,id) on delete cascade
);
alter table public.project_assets enable row level security;
revoke all on public.project_assets from public, anon, authenticated;
grant all on public.project_assets to service_role;
create trigger touch_updated_at before update on public.project_assets for each row execute function nexora_private.touch_updated_at();
create index project_assets_user_created on public.project_assets(user_id,created_at desc);
grant select, insert, update, delete on public.project_assets to authenticated;
create policy read_rows on public.project_assets for select to authenticated using (user_id = (select auth.uid()));
create policy insert_own on public.project_assets for insert to authenticated with check (user_id = (select auth.uid()));
create policy update_own on public.project_assets for update to authenticated using (user_id = (select auth.uid())) with check (user_id = (select auth.uid()));
create policy delete_own on public.project_assets for delete to authenticated using (user_id = (select auth.uid()));

create table public.export_jobs (
    id uuid primary key default gen_random_uuid(),
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now(),
    user_id uuid not null default auth.uid() references auth.users(id) on delete cascade,
    project_id uuid not null,
    status text not null default 'queued' check(status in ('queued','running','complete','failed','cancelled')),
    foreign key(user_id,project_id) references public.projects(user_id,id) on delete cascade
);
alter table public.export_jobs enable row level security;
revoke all on public.export_jobs from public, anon, authenticated;
grant all on public.export_jobs to service_role;
create trigger touch_updated_at before update on public.export_jobs for each row execute function nexora_private.touch_updated_at();
create index export_jobs_user_created on public.export_jobs(user_id,created_at desc);
grant select on public.export_jobs to authenticated;
create policy read_rows on public.export_jobs for select to authenticated using (user_id = (select auth.uid()));

create table public.ai_jobs (
    id uuid primary key default gen_random_uuid(),
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now(),
    user_id uuid not null default auth.uid() references auth.users(id) on delete cascade,
    operation text not null,
    status text not null check(status in ('queued','running','complete','failed','cancelled')),
    request_id uuid not null,
    unique(user_id,request_id)
);
alter table public.ai_jobs enable row level security;
revoke all on public.ai_jobs from public, anon, authenticated;
grant all on public.ai_jobs to service_role;
create trigger touch_updated_at before update on public.ai_jobs for each row execute function nexora_private.touch_updated_at();
create index ai_jobs_user_created on public.ai_jobs(user_id,created_at desc);
grant select on public.ai_jobs to authenticated;
create policy read_rows on public.ai_jobs for select to authenticated using (user_id = (select auth.uid()));

create table public.ai_usage (
    id uuid primary key default gen_random_uuid(),
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now(),
    user_id uuid not null default auth.uid() references auth.users(id) on delete cascade,
    requests int not null check(requests>=0),
    usage_date date not null,
    unique(user_id,usage_date)
);
alter table public.ai_usage enable row level security;
revoke all on public.ai_usage from public, anon, authenticated;
grant all on public.ai_usage to service_role;
create trigger touch_updated_at before update on public.ai_usage for each row execute function nexora_private.touch_updated_at();
create index ai_usage_user_created on public.ai_usage(user_id,created_at desc);
grant select on public.ai_usage to authenticated;
create policy read_rows on public.ai_usage for select to authenticated using (user_id = (select auth.uid()));

create table public.notifications (
    id uuid primary key default gen_random_uuid(),
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now(),
    user_id uuid not null default auth.uid() references auth.users(id) on delete cascade,
    title text not null,
    body text not null default '',
    read_at timestamptz
);
alter table public.notifications enable row level security;
revoke all on public.notifications from public, anon, authenticated;
grant all on public.notifications to service_role;
create trigger touch_updated_at before update on public.notifications for each row execute function nexora_private.touch_updated_at();
create index notifications_user_created on public.notifications(user_id,created_at desc);
grant select on public.notifications to authenticated;
create policy read_rows on public.notifications for select to authenticated using (user_id = (select auth.uid()));

create table public.audit_logs (
    id uuid primary key default gen_random_uuid(),
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now(),
    user_id uuid not null default auth.uid() references auth.users(id) on delete cascade,
    event text not null,
    details jsonb not null default '{}'
);
alter table public.audit_logs enable row level security;
revoke all on public.audit_logs from public, anon, authenticated;
grant all on public.audit_logs to service_role;
create trigger touch_updated_at before update on public.audit_logs for each row execute function nexora_private.touch_updated_at();
create index audit_logs_user_created on public.audit_logs(user_id,created_at desc);

create table public.subscription_plans (
    id uuid primary key default gen_random_uuid(),
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now(),
    code text not null unique,
    price_inr int not null check(price_inr>=0),
    duration_days int check(duration_days>0),
    available boolean not null default false
);
alter table public.subscription_plans enable row level security;
revoke all on public.subscription_plans from public, anon, authenticated;
grant all on public.subscription_plans to service_role;
create trigger touch_updated_at before update on public.subscription_plans for each row execute function nexora_private.touch_updated_at();
grant select on public.subscription_plans to authenticated;
create policy read_rows on public.subscription_plans for select to authenticated using (true);

create table public.user_entitlements (
    id uuid primary key default gen_random_uuid(),
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now(),
    user_id uuid not null default auth.uid() references auth.users(id) on delete cascade,
    plan_id uuid not null references public.subscription_plans(id),
    unique(user_id)
);
alter table public.user_entitlements enable row level security;
revoke all on public.user_entitlements from public, anon, authenticated;
grant all on public.user_entitlements to service_role;
create trigger touch_updated_at before update on public.user_entitlements for each row execute function nexora_private.touch_updated_at();
create index user_entitlements_user_created on public.user_entitlements(user_id,created_at desc);
grant select on public.user_entitlements to authenticated;
create policy read_rows on public.user_entitlements for select to authenticated using (user_id = (select auth.uid()));

create table public.user_subscriptions (
    id uuid primary key default gen_random_uuid(),
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now(),
    user_id uuid not null default auth.uid() references auth.users(id) on delete cascade,
    plan_id uuid not null references public.subscription_plans(id),
    starts_at timestamptz not null,
    expires_at timestamptz not null check(expires_at>starts_at)
);
alter table public.user_subscriptions enable row level security;
revoke all on public.user_subscriptions from public, anon, authenticated;
grant all on public.user_subscriptions to service_role;
create trigger touch_updated_at before update on public.user_subscriptions for each row execute function nexora_private.touch_updated_at();
create index user_subscriptions_user_created on public.user_subscriptions(user_id,created_at desc);
grant select on public.user_subscriptions to authenticated;
create policy read_rows on public.user_subscriptions for select to authenticated using (user_id = (select auth.uid()));

create table public.ai_provider_configs (
    id uuid primary key default gen_random_uuid(),
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now(),
    provider text not null,
    model text not null,
    enabled boolean not null default false,
    capabilities text[] not null default '{}',
    unique(provider,model)
);
alter table public.ai_provider_configs enable row level security;
revoke all on public.ai_provider_configs from public, anon, authenticated;
grant all on public.ai_provider_configs to service_role;
create trigger touch_updated_at before update on public.ai_provider_configs for each row execute function nexora_private.touch_updated_at();

create table public.feature_flags (
    id uuid primary key default gen_random_uuid(),
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now(),
    name text not null unique,
    enabled boolean not null default false
);
alter table public.feature_flags enable row level security;
revoke all on public.feature_flags from public, anon, authenticated;
grant all on public.feature_flags to service_role;
create trigger touch_updated_at before update on public.feature_flags for each row execute function nexora_private.touch_updated_at();
grant select on public.feature_flags to authenticated;
create policy read_rows on public.feature_flags for select to authenticated using (true);

create table public.app_configuration (
    id uuid primary key default gen_random_uuid(),
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now(),
    name text not null unique,
    value jsonb not null
);
alter table public.app_configuration enable row level security;
revoke all on public.app_configuration from public, anon, authenticated;
grant all on public.app_configuration to service_role;
create trigger touch_updated_at before update on public.app_configuration for each row execute function nexora_private.touch_updated_at();
grant select on public.app_configuration to authenticated;
create policy read_rows on public.app_configuration for select to authenticated using (true);

create table public.templates (
    id uuid primary key default gen_random_uuid(),
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now(),
    name text not null,
    descriptor jsonb not null,
    licence text not null
);
alter table public.templates enable row level security;
revoke all on public.templates from public, anon, authenticated;
grant all on public.templates to service_role;
create trigger touch_updated_at before update on public.templates for each row execute function nexora_private.touch_updated_at();
grant select on public.templates to authenticated;
create policy read_rows on public.templates for select to authenticated using (true);

create table public.template_assets (
    id uuid primary key default gen_random_uuid(),
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now(),
    template_id uuid not null references public.templates(id) on delete cascade,
    asset_path text not null,
    licence text not null
);
alter table public.template_assets enable row level security;
revoke all on public.template_assets from public, anon, authenticated;
grant all on public.template_assets to service_role;
create trigger touch_updated_at before update on public.template_assets for each row execute function nexora_private.touch_updated_at();
grant select on public.template_assets to authenticated;
create policy read_rows on public.template_assets for select to authenticated using (true);

create table public.fonts (
    id uuid primary key default gen_random_uuid(),
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now(),
    name text not null unique,
    asset_path text not null,
    licence text not null
);
alter table public.fonts enable row level security;
revoke all on public.fonts from public, anon, authenticated;
grant all on public.fonts to service_role;
create trigger touch_updated_at before update on public.fonts for each row execute function nexora_private.touch_updated_at();
grant select on public.fonts to authenticated;
create policy read_rows on public.fonts for select to authenticated using (true);

create table public.stickers (
    id uuid primary key default gen_random_uuid(),
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now(),
    name text not null,
    asset_path text not null,
    licence text not null
);
alter table public.stickers enable row level security;
revoke all on public.stickers from public, anon, authenticated;
grant all on public.stickers to service_role;
create trigger touch_updated_at before update on public.stickers for each row execute function nexora_private.touch_updated_at();
grant select on public.stickers to authenticated;
create policy read_rows on public.stickers for select to authenticated using (true);

create table public.effects (
    id uuid primary key default gen_random_uuid(),
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now(),
    name text not null unique,
    parameters jsonb not null
);
alter table public.effects enable row level security;
revoke all on public.effects from public, anon, authenticated;
grant all on public.effects to service_role;
create trigger touch_updated_at before update on public.effects for each row execute function nexora_private.touch_updated_at();
grant select on public.effects to authenticated;
create policy read_rows on public.effects for select to authenticated using (true);

create table public.filters (
    id uuid primary key default gen_random_uuid(),
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now(),
    name text not null unique,
    parameters jsonb not null
);
alter table public.filters enable row level security;
revoke all on public.filters from public, anon, authenticated;
grant all on public.filters to service_role;
create trigger touch_updated_at before update on public.filters for each row execute function nexora_private.touch_updated_at();
grant select on public.filters to authenticated;
create policy read_rows on public.filters for select to authenticated using (true);

insert into public.subscription_plans(code,price_inr,duration_days,available) values
('free',0,null,true), ('pro_monthly',99,30,false), ('pro_six_months',199,180,false), ('pro_yearly',299,365,false);
insert into public.feature_flags(name,enabled) values ('payments',false);
create function nexora_private.provision_user() returns trigger language plpgsql security definer set search_path = '' as $$
begin
    insert into public.profiles(user_id) values(new.id);
    insert into public.user_entitlements(user_id,plan_id) select new.id,id from public.subscription_plans where code='free';
    return new;
end $$;
revoke all on function nexora_private.provision_user() from public, anon, authenticated;
create trigger nexora_provision after insert on auth.users for each row execute function nexora_private.provision_user();
insert into public.profiles(user_id) select id from auth.users on conflict(user_id) do nothing;
insert into public.user_entitlements(user_id,plan_id) select u.id,p.id from auth.users u cross join public.subscription_plans p where p.code='free' on conflict(user_id) do nothing;
insert into storage.buckets(id,name,public,file_size_limit,allowed_mime_types) values
('user-media','user-media',false,52428800,array['image/jpeg','image/png','image/webp','image/gif','video/mp4','video/webm','audio/mpeg','audio/mp4','audio/wav']),
('project-assets','project-assets',false,52428800,array['image/jpeg','image/png','image/webp','image/gif','video/mp4','video/webm','audio/mpeg','audio/mp4','audio/wav']),
('thumbnails','thumbnails',false,2097152,array['image/jpeg','image/png','image/webp']),
('generated-media','generated-media',false,52428800,array['image/jpeg','image/png','image/webp','image/gif','video/mp4','video/webm','audio/mpeg','audio/mp4','audio/wav']),
('exports','exports',false,52428800,array['image/jpeg','image/png','image/webp','image/gif','video/mp4','video/webm','audio/mpeg','audio/mp4','audio/wav']),
('profile-images','profile-images',false,5242880,array['image/jpeg','image/png','image/webp']);
create policy nexora_select_media on storage.objects for select to authenticated using (bucket_id in ('user-media','project-assets','thumbnails','generated-media','exports','profile-images') and (storage.foldername(name))[1]=(select auth.uid())::text) ;
create policy nexora_insert_media on storage.objects for insert to authenticated  with check (bucket_id in ('user-media','project-assets','thumbnails','generated-media','exports','profile-images') and (storage.foldername(name))[1]=(select auth.uid())::text);
create policy nexora_update_media on storage.objects for update to authenticated using (bucket_id in ('user-media','project-assets','thumbnails','generated-media','exports','profile-images') and (storage.foldername(name))[1]=(select auth.uid())::text) with check (bucket_id in ('user-media','project-assets','thumbnails','generated-media','exports','profile-images') and (storage.foldername(name))[1]=(select auth.uid())::text);
create policy nexora_delete_media on storage.objects for delete to authenticated using (bucket_id in ('user-media','project-assets','thumbnails','generated-media','exports','profile-images') and (storage.foldername(name))[1]=(select auth.uid())::text) ;

