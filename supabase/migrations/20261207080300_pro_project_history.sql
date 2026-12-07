begin;

alter table public.projects drop constraint projects_kind_check;
alter table public.projects add constraint projects_kind_check check(kind in ('photo','video','motion'));
alter table public.project_versions add column title text, add column kind text;
revoke insert,update,delete on public.project_versions from authenticated;
drop policy insert_own on public.project_versions;
drop policy update_own on public.project_versions;
drop policy delete_own on public.project_versions;

-- Existing snapshots keep their original payload; append a baseline for each current draft.
insert into public.project_versions(user_id,project_id,revision,document,title,kind)
select p.user_id,p.id,coalesce((select max(v.revision) from public.project_versions v where v.project_id=p.id),0)+1,
       p.document,p.title,p.kind
from public.projects p;

create function nexora_private.snapshot_project() returns trigger
language plpgsql security definer set search_path='' as $$
begin
    if tg_op='UPDATE' and (old.document,old.title,old.kind) is not distinct from (new.document,new.title,new.kind)
    then return null; end if;
    insert into public.project_versions(user_id,project_id,revision,document,title,kind)
    select new.user_id,new.id,coalesce(max(revision),0)+1,new.document,new.title,new.kind
    from public.project_versions where project_id=new.id;
    return null;
end $$;
revoke all on function nexora_private.snapshot_project() from public,anon,authenticated;
create trigger snapshot_project after insert or update of document,title,kind on public.projects
for each row execute function nexora_private.snapshot_project();

create function public.save_studio_project_revision(project_id uuid,project_title text,project_kind text,
  edit_document jsonb,expected_revision bigint) returns jsonb
language plpgsql security invoker set search_path='' as $$
declare latest bigint; saved_at timestamptz;
begin
    if expected_revision is null or expected_revision<0 or octet_length(edit_document::text)>262144 then
        raise sqlstate 'PT400' using message='Invalid revision or document size';
    end if;
    if expected_revision=0 then
        insert into public.projects(id,title,kind,document) values($1,$2,$3,$4)
        on conflict(id) do nothing returning updated_at into saved_at;
    else
        perform id from public.projects where id=$1 for update;
        select max(v.revision) into latest from public.project_versions v where v.project_id=$1;
        if latest=expected_revision then
            update public.projects set title=$2,kind=$3,document=$4 where id=$1 returning updated_at into saved_at;
        end if;
    end if;
    if saved_at is null then raise sqlstate 'PT409' using message='Project revision changed'; end if;
    select max(v.revision) into latest from public.project_versions v where v.project_id=$1;
    return jsonb_build_object('revision',latest,'updated_at',saved_at);
end $$;

create function public.restore_studio_project_revision(project_id uuid,restore_revision bigint,expected_revision bigint)
returns jsonb language plpgsql security invoker set search_path='' as $$
declare source public.project_versions; current_project public.projects;
begin
    select p.* into current_project from public.projects p where p.id=$1 for update;
    select v.* into source from public.project_versions v where v.project_id=$1 and v.revision=$2;
    if source.id is null or current_project.id is null then raise sqlstate 'PT404' using message='Revision unavailable'; end if;
    return public.save_studio_project_revision($1,coalesce(source.title,current_project.title),
        coalesce(source.kind,current_project.kind),source.document,expected_revision);
end $$;

revoke all on function public.save_studio_project_revision(uuid,text,text,jsonb,bigint),
  public.restore_studio_project_revision(uuid,bigint,bigint) from public,anon;
grant execute on function public.save_studio_project_revision(uuid,text,text,jsonb,bigint),
  public.restore_studio_project_revision(uuid,bigint,bigint) to authenticated;

insert into public.app_configuration(name,value) values('beta_access',
  '{"professional_editing":true,"export_watermark_required":false,"payments_enabled":false}'::jsonb)
on conflict(name) do nothing;
create or replace function public.studio_sync_status() returns jsonb language sql stable security invoker set search_path='' as $$
  select jsonb_build_object('revisions',true,'projects',coalesce(jsonb_agg(to_jsonb(p)), '[]'::jsonb))
  from (select p.id,p.title,p.kind,p.updated_at,
          (select max(v.revision) from public.project_versions v where v.project_id=p.id) as revision
        from public.projects p where p.user_id=(select auth.uid()) order by p.updated_at desc,p.id limit 200) p
$$;

create function public.studio_project_history(project_id uuid,before_revision bigint default null)
returns jsonb language sql stable security invoker set search_path='' as $$
    select jsonb_build_object('versions',coalesce(jsonb_agg(to_jsonb(page) order by revision desc),'[]'::jsonb))
    from (select v.revision,v.title,v.created_at from public.project_versions v where v.project_id=$1
        and ($2 is null or v.revision<$2) order by v.revision desc limit 20) page
$$;
revoke all on function public.studio_project_history(uuid,bigint) from public,anon;
grant execute on function public.studio_project_history(uuid,bigint) to authenticated;
commit;
