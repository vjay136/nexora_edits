create schema if not exists nexora_private;
revoke all on schema nexora_private from public, anon, authenticated;
create table nexora_private.nexora_ai_keys (
    owner_id uuid primary key references auth.users(id) on delete cascade,
    ciphertext text not null check (length(ciphertext) between 20 and 2000),
    model text not null check (model ~ '^gemini-[a-z0-9.-]{1,72}$')
);
create table nexora_private.nexora_ai_quota (
    owner_id uuid not null references auth.users(id) on delete cascade,
    bucket text not null,
    day date not null,
    calls integer not null,
    primary key (owner_id,bucket)
);
alter table nexora_private.nexora_ai_keys enable row level security;
alter table nexora_private.nexora_ai_quota enable row level security;
grant usage on schema nexora_private to service_role;
grant select, insert, update, delete on all tables in schema nexora_private to service_role;

create function public.nexora_ai_key_get(uid uuid)
returns table(ciphertext text, model text) language sql security invoker set search_path=''
as $$ select k.ciphertext,k.model from nexora_private.nexora_ai_keys k where owner_id=uid $$;

create function public.nexora_ai_key_set(uid uuid, sealed text, model_name text)
returns void language sql security invoker set search_path='' as $$
insert into nexora_private.nexora_ai_keys values(uid,sealed,model_name)
on conflict(owner_id) do update set ciphertext=excluded.ciphertext,model=excluded.model
$$;

create function public.nexora_ai_key_remove(uid uuid)
returns void language sql security invoker set search_path='' as $$
delete from nexora_private.nexora_ai_keys where owner_id=uid
$$;

create function public.nexora_ai_reserve(uid uuid, category text)
returns boolean language plpgsql security invoker set search_path='' as $$
declare today date := (now() at time zone 'UTC')::date;
declare cap integer := case category when 'plan' then 20 when 'image' then 3 when 'attach' then 5 else 0 end;
begin
    if cap = 0 then return false; end if;
    insert into nexora_private.nexora_ai_quota as q values(uid,category,today,1)
    on conflict(owner_id,bucket) do update set day=today,
        calls=case when q.day=today then q.calls+1 else 1 end
        where q.day<>today or q.calls<cap;
    return found;
end $$;

revoke all on function public.nexora_ai_key_get(uuid), public.nexora_ai_key_set(uuid,text,text),
public.nexora_ai_key_remove(uuid), public.nexora_ai_reserve(uuid,text) from public, anon, authenticated;
grant execute on function public.nexora_ai_key_get(uuid), public.nexora_ai_key_set(uuid,text,text),
public.nexora_ai_key_remove(uuid), public.nexora_ai_reserve(uuid,text) to service_role;

create table nexora_private.nexora_ai_image_keys (
    owner_id uuid primary key references auth.users(id) on delete cascade,
    account_id text not null check(account_id ~ '^[a-f0-9]{32}$'),
    ciphertext text not null check(length(ciphertext) between 20 and 2000)
);
alter table nexora_private.nexora_ai_image_keys enable row level security;
grant select, insert, update, delete on nexora_private.nexora_ai_image_keys to service_role;
create function public.nexora_ai_image_get(uid uuid)
returns table(ciphertext text, account_id text) language sql security invoker set search_path=''
as $$ select k.ciphertext,k.account_id from nexora_private.nexora_ai_image_keys k where owner_id=uid $$;
create function public.nexora_ai_image_set(uid uuid, sealed text, account text)
returns void language sql security invoker set search_path='' as $$
insert into nexora_private.nexora_ai_image_keys values(uid,account,sealed)
on conflict(owner_id) do update set ciphertext=excluded.ciphertext,account_id=excluded.account_id
$$;
create function public.nexora_ai_image_remove(uid uuid)
returns void language sql security invoker set search_path='' as $$
delete from nexora_private.nexora_ai_image_keys where owner_id=uid
$$;
revoke all on function public.nexora_ai_image_get(uuid),public.nexora_ai_image_set(uuid,text,text),public.nexora_ai_image_remove(uuid)
from public,anon,authenticated;
grant execute on function public.nexora_ai_image_get(uuid),public.nexora_ai_image_set(uuid,text,text),public.nexora_ai_image_remove(uuid)
to service_role;
