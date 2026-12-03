import { PGlite } from '@electric-sql/pglite';
import fs from 'node:fs/promises';
import assert from 'node:assert/strict';
import { test } from 'node:test';

async function initializeStudio(db) {
    await db.exec(`
      create role anon; create role authenticated; create role service_role bypassrls;
      create schema auth; create schema storage;
      create table auth.users(id uuid primary key,email text default 'test@example.invalid',email_confirmed_at timestamptz default now(),raw_app_meta_data jsonb,raw_user_meta_data jsonb);
      create function auth.uid() returns uuid stable language sql as $$
        select nullif(current_setting('request.jwt.claim.sub',true),'')::uuid
      $$;
      create function storage.foldername(text) returns text[] immutable language sql as $$
        select (string_to_array($1,'/'))[1:array_length(string_to_array($1,'/'),1)-1]
      $$;
      create table storage.buckets(id text primary key,name text,public boolean,file_size_limit bigint,allowed_mime_types text[]);
      create table storage.objects(id uuid primary key default gen_random_uuid(),bucket_id text references storage.buckets(id),name text,metadata jsonb);
      alter table storage.objects enable row level security;
      grant usage on schema storage,auth to authenticated;
      grant select,insert,update,delete on storage.objects to authenticated;
    `);
    const migrations = new URL('../migrations/',import.meta.url);
    for (const file of (await fs.readdir(migrations)).filter(file => file.endsWith('.sql')).sort()) {
      await db.exec(await fs.readFile(new URL(file,migrations),'utf8'));
    }
}

test('PostgreSQL migration, RLS, ownership, entitlement and storage checks', async () => {
  const db = new PGlite();
  try {
    await initializeStudio(db);
    const count = async (sql) => Number((await db.query(sql)).rows[0].n);
    assert.equal(await count("select count(*) n from pg_tables where schemaname='public' and not rowsecurity"),0);
    assert.equal(await count("select count(*) n from storage.buckets where not public"),6);
    const alice='11111111-1111-4111-8111-111111111111';
    const bob='22222222-2222-4222-8222-222222222222';
    await db.query("insert into auth.users values($1),($2)",[alice,bob]);
    await db.query("update auth.users set raw_user_meta_data=$1 where id=$2",[{nexora_role:'admin'},alice]);
    await db.query("update auth.users set raw_app_meta_data=$1 where id=$2",[{nexora_role:'admin'},bob]);
    assert.equal(await count("select count(*) n from public.user_entitlements e join public.subscription_plans p on p.id=e.plan_id where p.code='free'"),2);
    await db.exec("set role service_role");
    const attach=[bob,'gemini','synthetic-encrypted-provider-key',{model:'test-model'}];
    await assert.rejects(db.query("select public.nexora_ai_global_set($1,$2,$3,$4)",[alice,...attach.slice(1)]),/Operator access required/i);
    await db.query("select public.nexora_ai_global_set($1,$2,$3,$4)",attach);
    assert.equal((await db.query("select * from public.nexora_ai_global_get('gemini')")).rows[0].ciphertext,attach[2]);
    const configured=(await db.query("select * from public.nexora_ai_global_list($1)",[bob])).rows[0];
    assert.deepEqual(configured,{provider_id:'gemini',config:{model:'test-model'}});
    await db.query("select public.nexora_ai_global_set($1,'gemini',null,'{}')",[bob]);
    assert.equal((await db.query("select * from public.nexora_ai_global_get('gemini')")).rows.length,0);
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
    await assert.rejects(db.query("select public.nexora_ai_global_list($1)",[bob]),/permission denied/i);
    const project=(await db.query("insert into public.projects(title,kind) values('Alice project','video') returning id")).rows[0].id;
    await db.query("insert into storage.objects(bucket_id,name) values('user-media',$1)",[alice+'/source.mp4']);
    const payload = [project,'Sync project','video',{version:1}];
    await db.query("select public.save_studio_project($1,$2,$3,$4)",payload);
    assert.equal((await db.query("select public.studio_sync_status() as result")).rows[0].result.projects.length,1);
    const insertObject=(name,metadata)=>db.query("insert into storage.objects(bucket_id,name,metadata) values('user-media',$1,$2)",[alice+'/'+name,metadata]);
    await assert.rejects(insertObject('too-large.mp4',{size:52428801,mimetype:'video/mp4'}),/bucket size limit/i);
    await assert.rejects(insertObject('invalid.exe',{size:5,mimetype:'application/octet-stream'}),/unsupported object MIME/i);
    for (let i=0;i<4;i++) await insertObject(i+'.mp4',{size:52428800,mimetype:'video/mp4'});
    await assert.rejects(insertObject('overquota.mp4',{size:52428800,mimetype:'video/mp4'}),/storage quota/i);
    await db.query("delete from storage.objects where name=$1",[alice+'/0.mp4']);
    await insertObject('replacement.mp4',{size:52428800,mimetype:'video/mp4'});
    const dashboard = async() => (await db.query("select public.studio_dashboard_usage() as summary")).rows[0].summary;
    const own = await dashboard();
    assert.equal(own.projects,1);
    assert.equal(own.plan,'free');
    assert.equal(own.storageObjects,5);
    assert.equal(own.operator,undefined);
    await login(bob);
    const admin=await dashboard();
    assert.equal(admin.projects,0);
    assert.equal(admin.operator.accounts,2);
    assert.equal(admin.operator.projects,1);
    assert.equal(admin.operator.storageBytes,5*52428800);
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
    await assert.rejects(db.query("select public.nexora_ai_global_list($1)",[bob]),/permission denied/i);
    assert.equal(await count("select count(*) n from public.projects"),1);
    await db.exec("update public.projects set title='Renamed'; delete from public.projects");
    assert.equal(await count("select count(*) n from public.projects"),0);
    await db.exec("reset role; set role anon");
    await assert.rejects(db.query("select * from public.projects"),/permission denied/i);
  } finally {
    await db.close();
  }
});



test('10,000 pilot accounts receive free entitlements and isolated project lists', async () => {
  const db = new PGlite();
  try {
    await initializeStudio(db);
    await db.exec(`
      insert into auth.users(id) select gen_random_uuid() from generate_series(1,10000);
      insert into public.projects(user_id,title,kind)
      select id,'Pilot project','photo' from auth.users;
      analyze public.projects;
    `);
    const counts = await db.query(`
      select count(*)::int as entitled from public.user_entitlements e
      join public.subscription_plans p on p.id=e.plan_id where p.code='free'
    `);
    assert.equal(counts.rows[0].entitled,10000);
    const owner = (await db.query('select id from auth.users limit 1')).rows[0].id;
    await db.exec('set role authenticated');
    await db.query("select set_config('request.jwt.claim.sub',$1,false)",[owner]);
    const visible = (await db.query('select user_id from public.projects')).rows;
    assert.deepEqual(visible,[{user_id:owner}]);
  } finally { await db.close(); }
});
