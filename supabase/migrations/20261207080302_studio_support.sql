begin;
create table public.support_tickets (
    id uuid primary key, user_id uuid not null references auth.users on delete cascade,
    created_at timestamptz not null default now(), subject text not null check(length(subject) between 1 and 120),
    message text not null check(length(message) between 1 and 2400),
    reply text check(length(reply) between 1 and 2400), resolved_at timestamptz,
    check((reply is null)=(resolved_at is null))
);
create index support_owner_created on public.support_tickets(user_id,created_at desc);
create index support_created on public.support_tickets(created_at desc,id);
alter table public.support_tickets enable row level security;
revoke all on public.support_tickets from public,anon,authenticated;
grant select on public.support_tickets to authenticated;
grant all on public.support_tickets to service_role;
create policy support_owner_read on public.support_tickets for select to authenticated using(user_id=(select auth.uid()));

create function nexora_private.support_submit(request_id uuid,subject text,message text) returns void
language plpgsql security definer set search_path='' as $$
declare actor uuid := auth.uid();
begin
    if actor is null or not exists(select 1 from auth.users where id=actor and email_confirmed_at is not null)
    then raise insufficient_privilege using message='Verified account required'; end if;
    perform pg_advisory_xact_lock(hashtextextended(actor::text,2601));
    if exists(select 1 from public.support_tickets t where t.id=$1 and t.user_id=actor and t.subject=trim($2) and t.message=trim($3))
    then return; end if;
    if (select count(*) from public.support_tickets t where t.user_id=actor and t.created_at>=now()-interval '24 hours')>=5
    then raise sqlstate 'PT429' using message='Five support requests are available per 24 hours'; end if;
    insert into public.support_tickets(id,user_id,subject,message) values($1,actor,trim($2),trim($3));
    insert into public.audit_logs(user_id,event,details) values(actor,'support.submitted',jsonb_build_object('ticket',$1));
end $$;

create function nexora_private.support_list(as_operator boolean,page_offset integer) returns jsonb
language plpgsql stable security definer set search_path='' as $$
declare actor uuid := auth.uid();
begin
    if actor is null then raise insufficient_privilege; end if;
    if as_operator then perform nexora_private.require_operator(actor); end if;
    if page_offset is null or page_offset<0 then raise sqlstate 'PT400' using message='Invalid page'; end if;
    return (select jsonb_build_object('tickets',coalesce(jsonb_agg(to_jsonb(p) order by p.created_at desc,p.id),'[]'::jsonb))
      from (select t.id,t.subject,t.message,t.reply,t.created_at,t.resolved_at from public.support_tickets t
        where as_operator or t.user_id=actor order by t.created_at desc,t.id limit 21 offset page_offset) p);
end $$;

create function nexora_private.support_resolve(ticket_id uuid,response text) returns void
language plpgsql security definer set search_path='' as $$
declare actor uuid := auth.uid(); target uuid;
begin
    perform nexora_private.require_operator(actor);
    update public.support_tickets set reply=trim($2),resolved_at=now() where id=$1 and resolved_at is null returning user_id into target;
    if target is null then raise sqlstate 'PT409' using message='Ticket changed. Refresh the inbox.'; end if;
    insert into public.notifications(user_id,title,body) values(target,'Support replied','Open your support request to read the response.');
    insert into public.audit_logs(user_id,event,details) values(actor,'support.resolved',jsonb_build_object('ticket',$1));
end $$;

create function public.studio_support_submit(request_id uuid,subject text,message text) returns void
language sql security invoker set search_path='' return nexora_private.support_submit(request_id,subject,message);
create function public.studio_support_list(as_operator boolean default false,page_offset integer default 0) returns jsonb
language sql stable security invoker set search_path='' return nexora_private.support_list(as_operator,page_offset);
create function public.studio_support_resolve(ticket_id uuid,response text) returns void
language sql security invoker set search_path='' return nexora_private.support_resolve(ticket_id,response);

grant update(read_at) on public.notifications to authenticated;
create policy notifications_mark_read on public.notifications for update to authenticated
using(user_id=(select auth.uid())) with check(user_id=(select auth.uid()));

revoke all on function nexora_private.support_submit(uuid,text,text),nexora_private.support_list(boolean,integer),nexora_private.support_resolve(uuid,text),
    public.studio_support_submit(uuid,text,text),public.studio_support_list(boolean,integer),public.studio_support_resolve(uuid,text) from public,anon,authenticated;
grant execute on function nexora_private.support_submit(uuid,text,text),nexora_private.support_list(boolean,integer),nexora_private.support_resolve(uuid,text),
    public.studio_support_submit(uuid,text,text),public.studio_support_list(boolean,integer),public.studio_support_resolve(uuid,text) to authenticated;
commit;
