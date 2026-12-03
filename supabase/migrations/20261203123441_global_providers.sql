create table nexora_private.global_providers (
    provider_id text primary key check (provider_id in ('gemini','cloudflare','replicate')),
    ciphertext text not null check(length(ciphertext) between 20 and 3000),
    config jsonb not null check(jsonb_typeof(config)='object' and octet_length(config::text)<=2048),
    updated_at timestamptz not null default now()
);
alter table nexora_private.global_providers enable row level security;
grant select,insert,update,delete on nexora_private.global_providers to service_role;

create function nexora_private.require_operator(uid uuid) returns void
language plpgsql stable security definer set search_path='' as $$
begin
    if not exists(select 1 from auth.users u where u.id=uid and u.email_confirmed_at is not null
        and u.raw_app_meta_data->>'nexora_role'='admin') then
        raise insufficient_privilege using message='Operator access required';
    end if;
end $$;
revoke all on function nexora_private.require_operator(uuid) from public,anon,authenticated;
grant execute on function nexora_private.require_operator(uuid) to service_role;

create function public.nexora_ai_global_get(provider_id text)
returns table(ciphertext text,config jsonb) language sql stable security invoker set search_path=''
as $$ select p.ciphertext,p.config from nexora_private.global_providers p where p.provider_id=$1 $$;

create function public.nexora_ai_global_list(uid uuid)
returns table(provider_id text,config jsonb) language plpgsql stable security invoker set search_path='' as $$
begin
    perform nexora_private.require_operator(uid);
    return query select p.provider_id,p.config from nexora_private.global_providers p order by p.provider_id;
end $$;

create function public.nexora_ai_global_set(uid uuid,provider_id text,sealed text,settings jsonb)
returns void language plpgsql security invoker set search_path='' as $$
begin
    perform nexora_private.require_operator(uid);
    if sealed is null then
        delete from nexora_private.global_providers p where p.provider_id=$2;
    else
        insert into nexora_private.global_providers as p(provider_id,ciphertext,config) values($2,$3,$4)
        on conflict on constraint global_providers_pkey do update
            set ciphertext=excluded.ciphertext,config=excluded.config,updated_at=now();
    end if;
end $$;
revoke all on function public.nexora_ai_global_get(text),public.nexora_ai_global_list(uuid),public.nexora_ai_global_set(uuid,text,text,jsonb) from public,anon,authenticated;
grant execute on function public.nexora_ai_global_get(text),public.nexora_ai_global_list(uuid),public.nexora_ai_global_set(uuid,text,text,jsonb) to service_role;

