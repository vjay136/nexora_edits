begin;
-- Storage writes the authoritative object size during upload finalization.
-- Reserve the bucket maximum for temporary rows without a known size.
create table nexora_private.storage_usage (
    user_id uuid primary key references auth.users(id) on delete cascade,
    used_bytes bigint not null check(used_bytes>=0),
    object_count bigint not null check(object_count>=0)
);
alter table nexora_private.storage_usage enable row level security;

create function nexora_private.storage_quota_delta(owner uuid, bytes_delta bigint, count_delta int)
returns void language plpgsql set search_path='' as $$
declare usage_row nexora_private.storage_usage;
begin
    insert into nexora_private.storage_usage values(owner,0,0) on conflict do nothing;
    update nexora_private.storage_usage set used_bytes=used_bytes+bytes_delta,object_count=object_count+count_delta
        where user_id=owner returning * into usage_row;
    if (bytes_delta>0 and usage_row.used_bytes>268435456) or
       (count_delta>0 and usage_row.object_count>1000) then
        raise exception 'Nexora storage quota exceeded';
    end if;
end $$;

create function nexora_private.account_storage_change() returns trigger
language plpgsql security definer set search_path='' as $$
declare
    buckets constant text[] := array['user-media','project-assets','thumbnails','generated-media','exports','profile-images'];
    max_bytes bigint;
    mime_types text[];
    old_bytes bigint;
    new_bytes bigint;
    old_owner uuid;
    new_owner uuid;
begin
    if tg_op<>'INSERT' and old.bucket_id=any(buckets) then
        select file_size_limit into max_bytes from storage.buckets where id=old.bucket_id;
        old_bytes=coalesce((old.metadata->>'size')::bigint,max_bytes);
        old_owner=split_part(old.name,'/',1)::uuid;
    end if;
    if tg_op<>'DELETE' and new.bucket_id=any(buckets) then
        select file_size_limit,allowed_mime_types into max_bytes,mime_types from storage.buckets where id=new.bucket_id;
        new_owner=split_part(new.name,'/',1)::uuid;
        new_bytes=coalesce((new.metadata->>'size')::bigint,max_bytes);
        if new_bytes<0 or new_bytes>max_bytes then raise exception 'Object exceeds bucket size limit'; end if;
        if new.metadata->>'mimetype' is not null and not (lower(split_part(new.metadata->>'mimetype',';',1))=any(mime_types))
            then raise exception 'Unsupported object MIME type'; end if;
    end if;
    if old_owner is not null and old_owner=new_owner then
        perform nexora_private.storage_quota_delta(old_owner,new_bytes-old_bytes,0);
    else
        if old_owner is not null then perform nexora_private.storage_quota_delta(old_owner,-old_bytes,-1); end if;
        if new_owner is not null then perform nexora_private.storage_quota_delta(new_owner,new_bytes,1); end if;
    end if;
    return null;
end $$;
revoke all on function nexora_private.storage_quota_delta(uuid,bigint,int), nexora_private.account_storage_change() from public, anon, authenticated;

lock table storage.objects in share row exclusive mode;
insert into nexora_private.storage_usage
select split_part(o.name,'/',1)::uuid,sum(coalesce((o.metadata->>'size')::bigint,b.file_size_limit)),count(*)
from storage.objects o join storage.buckets b on b.id=o.bucket_id
where b.id in ('user-media','project-assets','thumbnails','generated-media','exports','profile-images')
group by 1;
create trigger nexora_account_storage after insert or update or delete on storage.objects
for each row execute function nexora_private.account_storage_change();
commit;
