import { PGlite } from '@electric-sql/pglite';
import fs from 'node:fs/promises';
import assert from 'node:assert/strict';
import { test } from 'node:test';

test('PostgreSQL migration, RLS, ownership, entitlement and storage checks', async () => {
  const db = new PGlite();
  try {
    await db.exec(`
      create role anon; create role authenticated; create role service_role bypassrls;
      create schema auth; create schema storage;
      create table auth.users(id uuid primary key);
      create function auth.uid() returns uuid stable language sql as $$
        select nullif(current_setting('request.jwt.claim.sub',true),'')::uuid
      $$;
      create function storage.foldername(text) returns text[] immutable language sql as $$
        select (string_to_array($1,'/'))[1:array_length(string_to_array($1,'/'),1)-1]
      $$;
      create table storage.buckets(id text primary key,name text,public boolean,file_size_limit bigint,allowed_mime_types text[]);
      create table storage.objects(id uuid primary key default gen_random_uuid(),bucket_id text references storage.buckets(id),name text);
      alter table storage.objects enable row level security;
      grant usage on schema storage,auth to authenticated;
      grant select,insert,update,delete on storage.objects to authenticated;
    `);
    const migrations = new URL('../migrations/',import.meta.url);
    for (const file of (await fs.readdir(migrations)).filter(file => file.endsWith('.sql')).sort()) {
      await db.exec(await fs.readFile(new URL(file,migrations),'utf8'));
    }
    const count = async (sql) => Number((await db.query(sql)).rows[0].n);
    assert.equal(await count("select count(*) n from pg_tables where schemaname='public' and rowsecurity"),24);
    assert.equal(await count("select count(*) n from storage.buckets where not public"),6);
    const alice='11111111-1111-4111-8111-111111111111';
    const bob='22222222-2222-4222-8222-222222222222';
    await db.query("insert into auth.users values($1),($2)",[alice,bob]);
    assert.equal(await count("select count(*) n from public.user_entitlements e join public.subscription_plans p on p.id=e.plan_id where p.code='free'"),2);
    await db.exec("set role service_role");
    for (let i=0;i<6;i++) {
      const row=(await db.query("select public.nexora_ai_reserve($1,'attach') as allowed",[alice])).rows[0];
      assert.equal(row.allowed,i<5);
    }
    await db.query("select public.nexora_ai_key_set($1,$2,'gemini-3.5-flash-lite')",[alice,'synthetic_test_ciphertext']);
    assert.equal((await db.query("select * from public.nexora_ai_key_get($1)",[alice])).rows.length,1);
    await db.query("select public.nexora_ai_key_remove($1)",[alice]);
    assert.equal((await db.query("select * from public.nexora_ai_key_get($1)",[alice])).rows.length,0);
    await db.exec("reset role; set role authenticated");
    await assert.rejects(db.query("select public.nexora_ai_key_get($1)",[alice]),/permission denied/i);
    const login = async id => db.query("select set_config('request.jwt.claim.sub',$1,false)",[id]);
    await login(alice);
    const project=(await db.query("insert into public.projects(title,kind) values('Alice project','video') returning id")).rows[0].id;
    await db.query("insert into storage.objects(bucket_id,name) values('user-media',$1)",[alice+'/source.mp4']);
    const payload = [project,'Sync project','video',{version:1}];
    await db.query("select public.save_studio_project($1,$2,$3,$4)",payload);
    assert.equal((await db.query("select public.studio_sync_status() as result")).rows[0].result.projects.length,1);
    await login(bob);
    assert.equal((await db.query("select public.studio_sync_status() as result")).rows[0].result.projects.length,0);
    await assert.rejects(db.query("select public.save_studio_project($1,$2,$3,$4)",payload),/row-level security/i);
    assert.equal(await count("select count(*) n from public.projects"),0);
    assert.equal(await count("select count(*) n from storage.objects"),0);
    await assert.rejects(db.query("insert into public.projects(user_id,title,kind) values($1,'forged','video')",[alice]),/row-level security/i);
    await assert.rejects(db.query("insert into public.project_versions(project_id,revision,document) values($1,1,'{}')",[project]),/foreign key/i);
    await assert.rejects(db.query("insert into storage.objects(bucket_id,name) values('user-media',$1)",[alice+'/write.mp4']),/row-level security/i);
    await assert.rejects(db.query("update public.user_entitlements set plan_id=gen_random_uuid()"),/permission denied/i);
    await assert.rejects(db.query("select * from public.ai_provider_configs"),/permission denied/i);
    await login(alice);
    assert.equal(await count("select count(*) n from public.projects"),1);
    await db.exec("update public.projects set title='Renamed'; delete from public.projects");
    assert.equal(await count("select count(*) n from public.projects"),0);
    await db.exec("reset role; set role anon");
    await assert.rejects(db.query("select * from public.projects"),/permission denied/i);
  } finally {
    await db.close();
  }
});

