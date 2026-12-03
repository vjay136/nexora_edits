-- Current role is re-read from Auth on every dashboard refresh.
create function nexora_private.dashboard_usage() returns jsonb
language plpgsql stable security definer set search_path='' as $$
declare
    uid uuid := (select auth.uid());
    account_email text;
    is_operator boolean;
    summary jsonb;
begin
    select email,coalesce(raw_app_meta_data->>'nexora_role'='admin',false)
      into account_email,is_operator
      from auth.users where id=uid and email_confirmed_at is not null;
    if account_email is null then raise insufficient_privilege using message='Verified account required'; end if;
    select jsonb_build_object(
      'email',account_email,
      'displayName',coalesce((select display_name from public.profiles where user_id=uid),''),
      'plan',(select p.code from public.user_entitlements e join public.subscription_plans p on p.id=e.plan_id where e.user_id=uid),
      'projects',(select count(*) from public.projects where user_id=uid),
      'storageBytes',coalesce((select used_bytes from nexora_private.storage_usage where user_id=uid),0),
      'storageObjects',coalesce((select object_count from nexora_private.storage_usage where user_id=uid),0),
      'planRequests',coalesce((select calls from nexora_private.nexora_ai_quota where owner_id=uid and bucket='plan' and day=(now() at time zone 'UTC')::date),0),
      'imageRequests',coalesce((select calls from nexora_private.nexora_ai_quota where owner_id=uid and bucket='image' and day=(now() at time zone 'UTC')::date),0)
    ) into summary;
    if is_operator then
      summary=summary||jsonb_build_object('operator',jsonb_build_object(
        'accounts',(select count(*) from auth.users),
        'verifiedAccounts',(select count(*) from auth.users where email_confirmed_at is not null),
        'projects',(select count(*) from public.projects),
        'storageBytes',(select coalesce(sum(used_bytes),0) from nexora_private.storage_usage),
        'requestsToday',(select coalesce(sum(calls),0) from nexora_private.nexora_ai_quota where bucket in ('plan','image') and day=(now() at time zone 'UTC')::date)
      ));
    end if;
    return summary;
end $$;
revoke all on function nexora_private.dashboard_usage() from public,anon;
grant execute on function nexora_private.dashboard_usage() to authenticated;
-- Parsed SQL body binds the private function when the wrapper is created.
create function public.studio_dashboard_usage() returns jsonb language sql stable security invoker
set search_path='' return nexora_private.dashboard_usage();
revoke all on function public.studio_dashboard_usage() from public,anon;
grant execute on function public.studio_dashboard_usage() to authenticated;

