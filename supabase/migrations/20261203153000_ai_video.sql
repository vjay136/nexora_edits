create table public.nexora_video_jobs (
    id uuid primary key,
    owner_id uuid not null references auth.users(id) on delete cascade,
    created_at timestamptz not null default now(),
    model text not null,
    provider_id text unique,
    status text not null default 'submitting',
    prompt text not null check (length(prompt) between 1 and 1500)
);
create index nexora_video_jobs_owner_created on public.nexora_video_jobs(owner_id, created_at desc);
alter table public.nexora_video_jobs enable row level security;
revoke all on public.nexora_video_jobs from public, anon, authenticated;
grant select, insert, update, delete on public.nexora_video_jobs to service_role;

create function public.nexora_ai_video_claim(uid uuid, job uuid, model_id text, instruction text)
returns boolean language plpgsql security invoker set search_path='' as $$
begin
    perform pg_advisory_xact_lock(hashtextextended(uid::text, 17));
    if exists(select 1 from public.nexora_video_jobs where owner_id=uid and id=job) then return false; end if;
    if (select count(*) from public.nexora_video_jobs where owner_id=uid
        and created_at>=date_trunc('day',now() at time zone 'UTC') at time zone 'UTC')>=2 then
        raise sqlstate 'PT429' using message='Daily video limit reached';
    end if;
    insert into public.nexora_video_jobs (owner_id,id,model,prompt) values(uid,job,model_id,instruction);
    return true;
end $$;
revoke all on function public.nexora_ai_video_claim(uuid,uuid,text,text) from public,anon,authenticated;
grant execute on function public.nexora_ai_video_claim(uuid,uuid,text,text) to service_role;
