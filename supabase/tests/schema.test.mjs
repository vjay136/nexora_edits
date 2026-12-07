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
    const attachGlobal=(id,settings)=>db.query("select public.nexora_ai_global_set($1,$2,$3,$4)",[bob,id,'synthetic-encrypted-provider-key',settings]);
    await attachGlobal('cloudflare',{account:'test'});await attachGlobal('comfyui',{family:'sd'});await attachGlobal('gemini-image',{estimateUsd:0.07});
    const setRoute=(actor,id,paid,standby)=>db.query("select public.nexora_ai_route_set($1,$2,1,$3,$4)",[actor,id,paid,standby]);
    await assert.rejects(setRoute(alice,'gemini-image',true,false),/Operator access required/);
    await assert.rejects(setRoute(bob,'gemini-image',false,false),/Paid route requires confirmation/);
    await setRoute(bob,'cloudflare',false,true);
    const claim=async(id,parent=null)=>(await db.query("select public.nexora_ai_image_begin($1,$2,'fixture',4,$3) as id",[alice,id,parent])).rows[0].id;
    const firstImage=await claim('cloudflare');
    await assert.rejects(claim('gemini-image',firstImage),/Image availability changed/);
    await assert.rejects(claim('comfyui',firstImage),/Primary attempt cannot be retried/);
    await db.query("select public.nexora_ai_image_finish($1,$2,'quota',null)",[alice,firstImage]);
    const secondImage=await claim('comfyui',firstImage);
    await db.query("select public.nexora_ai_image_finish($1,$2,'succeeded','fixture.png')",[alice,secondImage]);
    await assert.rejects(claim('comfyui',firstImage),/duplicate key/);
    await assert.rejects(claim('comfyui'),/Studio daily image limit/);
    const routeState=(await db.query("select public.nexora_ai_route_status() as s")).rows[0].s;
    assert.equal(routeState.attempts,1); assert.equal(routeState.quotaExhausted,true);
    const usage=(await db.query("select public.nexora_ai_route_usage($1) as usage",[bob])).rows[0].usage;
    assert.equal(usage.find(row=>row.provider==='cloudflare').estimated_usd,0);
    assert.equal(usage.find(row=>row.provider==='comfyui').successes,1);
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
    const bundlePath=alice+'/backups/test.zip';
    await db.query("insert into storage.objects(bucket_id,name,metadata) values('project-assets',$1,$2)",[bundlePath,{size:256,mimetype:'application/zip'}]);
    await assert.rejects(db.query("insert into storage.objects(bucket_id,name,metadata) values('user-media',$1,$2)",[bundlePath,{size:256,mimetype:'application/zip'}]),/MIME/i);
    await login(bob);
    assert.equal((await db.query("select name from storage.objects where name=$1",[bundlePath])).rows.length,0);
    await login(alice);
    await db.query("delete from storage.objects where name=$1",[bundlePath]);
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
    await assert.rejects(db.query("insert into public.project_versions(project_id,revision,document) values($1,1,'{}')",[project]),/permission denied/i);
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

test('motion documents, immutable version history, stale saves, owner restore and beta access', async () => {
  const db = new PGlite();
  try {
    await initializeStudio(db);
    const owner = '11111111-1111-4111-8111-111111111111';
    const other = '22222222-2222-4222-8222-222222222222';
    const project = '33333333-3333-4333-8333-333333333333';
    await db.query('insert into auth.users(id) values($1),($2)',[owner,other]);
    await db.exec('set role authenticated');
    const login = id => db.query("select set_config('request.jwt.claim.sub',$1,false)",[id]);
    const save = (document,revision) => db.query(
      "select public.save_studio_project_revision($1,'Animation','motion',$2,$3) as result",
      [project,document,revision]);
    const restore = rev => db.query("select public.restore_studio_project_revision($1,1,$2) as result",[project,rev]);
    await login(owner);
    assert.deepEqual((await db.query("select value from public.app_configuration where name='beta_access'")).rows[0].value,
      {professional_editing:true,export_watermark_required:false,payments_enabled:false});
    assert.equal((await save({frames:3},0)).rows[0].result.revision,1);
    assert.equal((await save({frames:4},1)).rows[0].result.revision,2);
    assert.equal((await save({frames:4},2)).rows[0].result.revision,2);
    await assert.rejects(save({frames:10},1),/revision changed/);
    await assert.rejects(restore(1),/revision changed/);
    assert.equal((await restore(2)).rows[0].result.revision,3);
    assert.deepEqual((await db.query("select document from public.projects where id=$1",[project])).rows[0].document,{frames:3});
    await assert.rejects(db.query("update public.project_versions set document='{}' where project_id=$1",[project]),/permission denied/);
    await login(other);
    assert.equal((await db.query("select revision from public.project_versions where project_id=$1",[project])).rows.length,0);
    const history = async before => (await db.query("select public.studio_project_history($1,$2) as result",[project,before])).rows[0].result.versions;
    assert.deepEqual(await history(null),[]);
    await login(owner);
    const status = (await db.query("select public.studio_sync_status() as result")).rows[0].result;
    assert.equal(status.revisions,true);
    assert.equal(status.projects[0].revision,3);
    assert.equal(status.projects[0].kind,'motion');
    assert.deepEqual((await history(null)).map(row=>row.revision),[3,2,1]);
    assert.deepEqual((await history(2)).map(row=>row.revision),[1]);
    await login(other);
    await assert.rejects(restore(3),/Revision unavailable/);
    await assert.rejects(save({frames:10},3),/revision changed/);
    await db.exec('reset role; set role anon');
    await assert.rejects(restore(3),/permission denied/);
  } finally {
    await db.close();
  }
});

test('verified support submissions, operator resolution, private notices and retry-safe audit',async()=>{
  const db=new PGlite()
  try{
    await initializeStudio(db)
    const owner='11111111-1111-4111-8111-111111111111',other='22222222-2222-4222-8222-222222222222',operator='33333333-3333-4333-8333-333333333333',id='44444444-4444-4444-8444-444444444444'
    await db.query('insert into auth.users(id) values($1),($2),($3)',[owner,other,operator])
    await db.query('update auth.users set raw_app_meta_data=$1 where id=$2',[{nexora_role:'admin'},operator])
    await db.exec('set role authenticated')
    const login=id=>db.query("select set_config('request.jwt.claim.sub',$1,false)",[id])
    const submit=uid=>db.query("select public.studio_support_submit($1,'Editing question','How do I recover my project?')",[uid])
    const list=async(isOperator=false)=>(await db.query("select public.studio_support_list($1,0) as data",[isOperator])).rows[0].data.tickets
    const resolve=()=>db.query("select public.studio_support_resolve($1,'Open Sync and select Versions.')",[id])
    await login(owner);await submit(id);await submit(id)
    assert.equal((await list()).length,1)
    await assert.rejects(resolve(),/Operator access required/)
    await login(other);assert.equal((await list()).length,0)
    await assert.rejects(list(true),/Operator access required/)
    await login(operator);assert.equal((await list(true)).length,1);await resolve()
    await assert.rejects(resolve(),/Ticket changed/)
    await db.exec("reset role")
    assert.equal((await db.query("select event from public.audit_logs where event='support.resolved'")).rows.length,1)
    await db.exec("set role authenticated")
    await login(other);assert.equal((await db.query("select title from public.notifications")).rows.length,0)
    await login(owner);assert.match((await list())[0].reply,/Versions/)
    const note=(await db.query("select id from public.notifications")).rows[0].id
    await db.query("update public.notifications set read_at=now() where id=$1",[note])
    await assert.rejects(db.query("update public.notifications set body='forged' where id=$1",[note]),/permission denied/)
    await assert.rejects(db.query("insert into public.audit_logs(event) values('forged')"),/permission denied/)
    for(let n=0;n<4;n++)await submit(crypto.randomUUID())
    await assert.rejects(submit(crypto.randomUUID()),/Five support requests/)
    await db.exec("reset role; set role anon")
    await assert.rejects(list(),/permission denied/)
  }finally{await db.close()}
})
