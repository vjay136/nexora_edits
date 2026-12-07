alter table nexora_private.global_providers drop constraint global_providers_provider_id_check;
alter table nexora_private.global_providers add constraint global_providers_provider_id_check
  check(provider_id in ('gemini','cloudflare','replicate','gemini-image','comfyui'));

create table nexora_private.image_route (
  singleton boolean primary key default true check(singleton),
  provider text not null check(provider in ('cloudflare','comfyui','gemini-image','off')),
  daily_limit integer not null check(daily_limit between 1 and 10000)
);
insert into nexora_private.image_route values(true,'cloudflare',100);
create table nexora_private.image_runs (
  id uuid primary key default gen_random_uuid(),
  uid uuid not null references auth.users(id) on delete cascade,
  created_at timestamptz not null default now(),
  day date not null default (now() at time zone 'UTC')::date,
  provider text not null,
  model text not null,
  cost_class text not null check(cost_class in('free','paid','self-hosted')),
  estimated_usd numeric(12,6),
  estimated_neurons integer not null default 0,
  state text not null default 'started' check(state in('started','succeeded','failed','quota','unavailable')),
  output_path text
);
create index image_runs_daily on nexora_private.image_runs(day,provider);
create index image_runs_owner on nexora_private.image_runs(uid,created_at desc);
alter table nexora_private.image_route enable row level security;
alter table nexora_private.image_runs enable row level security;
grant select,update on nexora_private.image_route to service_role;
grant insert,select,update on nexora_private.image_runs to service_role;

create function public.nexora_ai_route_status() returns jsonb language sql stable security invoker set search_path='' as $$
 select jsonb_build_object('provider',r.provider,'dailyLimit',r.daily_limit,
 'attempts',count(a.id),'neurons',coalesce(sum(a.estimated_neurons),0),
 'quotaExhausted',coalesce(bool_or(a.state='quota'),false))
 from nexora_private.image_route r left join nexora_private.image_runs a
 on a.provider=r.provider and a.day=(now() at time zone 'UTC')::date
 group by r.provider,r.daily_limit
$$;
create function public.nexora_ai_route_set(uid uuid,selected text,cap integer,allow_paid boolean) returns void
language plpgsql security invoker set search_path='' as $$
begin
 perform nexora_private.require_operator(uid);
 if selected='gemini-image' and allow_paid is not true then raise exception 'Paid route requires confirmation'; end if;
 if selected<>'off' and not exists(select 1 from nexora_private.global_providers p where p.provider_id=selected) then
   raise exception 'Configure the selected provider first'; end if;
 update nexora_private.image_route set provider=selected,daily_limit=cap where singleton;
end $$;
create function public.nexora_ai_route_usage(uid uuid) returns jsonb
language plpgsql stable security invoker set search_path='' as $$
begin
 perform nexora_private.require_operator(uid);
 return coalesce((select jsonb_agg(to_jsonb(t)) from (
   select provider,cost_class,count(*) attempts,count(*) filter(where state='succeeded') successes,
   count(*) filter(where state='failed' or state='unavailable') failures,
   count(*) filter(where state='quota') quota_exhaustions,
   sum(estimated_usd) estimated_usd,sum(estimated_neurons) estimated_neurons
   from nexora_private.image_runs where day=(now() at time zone 'UTC')::date
   group by provider,cost_class order by provider
 ) t),'[]'::jsonb);
end $$;
create function public.nexora_ai_image_begin(owner uuid,selected text,model_id text,steps integer) returns uuid
language plpgsql security invoker set search_path='' as $$
declare r nexora_private.image_route%rowtype; stats jsonb; result_id uuid;
        estimate numeric; neurons int:=0; kind text;
begin
 select * into strict r from nexora_private.image_route for update;
 if selected<>r.provider or selected='off' then raise sqlstate 'PT409' using message='Image availability changed'; end if;
 stats:=public.nexora_ai_route_status();
 if steps not between 1 and 8 then raise exception 'Invalid steps'; end if;
 if selected='cloudflare' then kind:='free';estimate:=0;neurons:=ceil(19.2 + 9.6*steps);
 elsif selected='gemini-image' then
   kind:='paid';select (config->>'estimateUsd')::numeric into strict estimate from nexora_private.global_providers where provider_id=selected;
   if estimate is null or estimate<=0 then raise exception 'Missing paid estimate';end if;
 else kind:='self-hosted';end if;
 if (stats->>'attempts')::int>=r.daily_limit or (stats->>'quotaExhausted')::boolean
 or (selected='cloudflare' and (stats->>'neurons')::int+neurons>10000) then
   raise sqlstate 'PT429' using message='Daily image quota exhausted';end if;
 if not public.nexora_ai_reserve(owner,'image') then raise sqlstate 'PT429' using message='Daily image quota exhausted';end if;
 insert into nexora_private.image_runs(uid,provider,model,cost_class,estimated_usd,estimated_neurons)
 values(owner,selected,model_id,kind,estimate,neurons) returning id into result_id;
 return result_id;
end $$;
create function public.nexora_ai_image_finish(owner uuid,run_id uuid,outcome text,path text)
returns void language sql security invoker set search_path='' as $$
 update nexora_private.image_runs set state=outcome,output_path=path where id=run_id and uid=owner and state='started'
$$;
revoke all on function public.nexora_ai_route_status(),public.nexora_ai_route_set(uuid,text,integer,boolean),
public.nexora_ai_route_usage(uuid),public.nexora_ai_image_begin(uuid,text,text,integer),public.nexora_ai_image_finish(uuid,uuid,text,text)
from public,anon,authenticated;
grant execute on function public.nexora_ai_route_status(),public.nexora_ai_route_set(uuid,text,integer,boolean),
public.nexora_ai_route_usage(uuid),public.nexora_ai_image_begin(uuid,text,text,integer),public.nexora_ai_image_finish(uuid,uuid,text,text)
to service_role;
