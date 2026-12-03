create function public.save_studio_project(project_id uuid, project_title text, project_kind text, edit_document jsonb)
returns jsonb language plpgsql security invoker set search_path = '' as $$
declare saved timestamptz;
begin
  if octet_length(edit_document::text) > 262144 then raise exception 'Project exceeds size limit'; end if;
  insert into public.projects(id,title,kind,document) values(project_id,project_title,project_kind,edit_document)
  on conflict(id) do update set title=excluded.title,kind=excluded.kind,document=excluded.document
  returning updated_at into saved;
  return jsonb_build_object('updated_at',saved);
end $$;
create function public.studio_sync_status() returns jsonb language sql stable security invoker set search_path = '' as $$
  select jsonb_build_object('projects',coalesce(jsonb_agg(to_jsonb(p)), '[]'::jsonb))
  from (select id,updated_at from public.projects where user_id=(select auth.uid()) order by updated_at desc limit 200) p;
$$;
revoke all on function public.save_studio_project(uuid,text,text,jsonb), public.studio_sync_status() from public,anon;
grant execute on function public.save_studio_project(uuid,text,text,jsonb), public.studio_sync_status() to authenticated;
