alter table nexora_private.image_route add column fallback_enabled boolean not null default false;
alter table nexora_private.image_runs add column fallback_of uuid unique references nexora_private.image_runs(id) on delete cascade;

create or replace function public.nexora_ai_route_status() returns jsonb language sql stable security invoker set search_path='' as $$
 select jsonb_build_object('provider',r.provider,'dailyLimit',r.daily_limit,'fallbackEnabled',r.fallback_enabled,
 'attempts',count(a.id) filter(where a.fallback_of is null),'neurons',coalesce(sum(a.estimated_neurons),0),
 'quotaExhausted',coalesce(bool_or(a.state='quota') filter(where a.provider=r.provider),false),
 'temporarilyUnavailable',coalesce((select state='unavailable' and created_at>now()-interval '60 seconds'
   from nexora_private.image_runs where provider=r.provider order by created_at desc,id desc limit 1),false))
 from nexora_private.image_route r left join nexora_private.image_runs a on a.day=(now() at time zone 'UTC')::date
 group by r.provider,r.daily_limit,r.fallback_enabled
$$;

create function public.nexora_ai_route_set(uid uuid,selected text,cap integer,allow_paid boolean,enable_fallback boolean)
returns void language plpgsql security invoker set search_path='' as $$
begin
 perform public.nexora_ai_route_set(uid,selected,cap,allow_paid);
 if enable_fallback and (selected<>'cloudflare' or not exists(select 1 from nexora_private.global_providers where provider_id='comfyui'))
 then raise exception 'Configure ComfyUI before enabling free fallback';end if;
 update nexora_private.image_route set fallback_enabled=enable_fallback where singleton;
end $$;

create function public.nexora_ai_image_begin(owner uuid,selected text,model_id text,steps integer,prior_run uuid)
returns uuid language plpgsql security invoker set search_path='' as $$
declare r nexora_private.image_route%rowtype; s jsonb; kind text; estimate numeric; neurons int:=0; new_id uuid;
begin
 select * into strict r from nexora_private.image_route for update;
 s:=public.nexora_ai_route_status();
 if selected='off' or (selected<>r.provider and not (r.provider='cloudflare' and selected='comfyui' and r.fallback_enabled)) then
   raise sqlstate 'PT409' using message='Image availability changed';end if;
 if steps not between 1 and 8 then raise exception 'Invalid steps';end if;
 if prior_run is not null then
   if not(r.fallback_enabled and r.provider='cloudflare' and selected='comfyui') or not exists(
     select 1 from nexora_private.image_runs a where a.id=prior_run and a.uid=owner and a.provider='cloudflare'
       and a.state in('unavailable','quota') and a.day=(now() at time zone 'UTC')::date
   ) then raise sqlstate 'PT409' using message='Primary attempt cannot be retried';end if;
 elsif (s->>'attempts')::int>=r.daily_limit then
   raise sqlstate 'PT429' using message='Studio daily image limit reached';
 end if;
 if selected='cloudflare' then
   neurons:=ceil(19.2 + 9.6*steps);kind:='free';estimate:=0;
   if (s->>'quotaExhausted')::boolean or (s->>'neurons')::int+neurons>10000 then
     raise sqlstate 'PT428' using message='Cloudflare free allocation exhausted';end if;
 elsif selected='gemini-image' then
   kind:='paid';select (config->>'estimateUsd')::numeric into strict estimate from nexora_private.global_providers where provider_id=selected;
   if estimate is null or estimate<=0 then raise exception 'Missing paid estimate';end if;
 else kind:='self-hosted';end if;
 if prior_run is null and not public.nexora_ai_reserve(owner,'image') then
   raise sqlstate 'PT429' using message='Daily image quota exhausted';end if;
 insert into nexora_private.image_runs(uid,provider,model,cost_class,estimated_usd,estimated_neurons,fallback_of)
 values(owner,selected,model_id,kind,estimate,neurons,prior_run) returning id into new_id;
 return new_id;
end $$;
create or replace function public.nexora_ai_image_begin(owner uuid,selected text,model_id text,steps integer)
returns uuid language sql security invoker set search_path=''
as $$ select public.nexora_ai_image_begin(owner,selected,model_id,steps,null) $$;

revoke all on function public.nexora_ai_route_set(uuid,text,integer,boolean,boolean),
public.nexora_ai_image_begin(uuid,text,text,integer,uuid) from public,anon,authenticated;
grant execute on function public.nexora_ai_route_set(uuid,text,integer,boolean,boolean),
public.nexora_ai_image_begin(uuid,text,text,integer,uuid) to service_role;
