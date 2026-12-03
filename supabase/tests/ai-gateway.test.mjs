import { after, test } from "node:test"
import assert from "node:assert/strict"

const savedFetch = globalThis.fetch
const master = btoa("k".repeat(32))
const vars = { SUPABASE_URL:"https://db.example", SUPABASE_SERVICE_ROLE_KEY:"service", AI_KEY_ENCRYPTION_KEY:master }
let handler
globalThis.Deno = {env:{get:key=>vars[key]}, serve:fn=>{handler=fn}}
await import("../functions/ai-plan/index.ts")
after(()=>{globalThis.fetch=savedFetch; delete globalThis.Deno})

function environment() {
  const storage = new Map()
  const quotas = new Map()
  const generated = []
  let next = {operations:[{type:"rotate",value:90}]}
  globalThis.fetch = async (url, options) => {
    if (url.endsWith("/auth/v1/user")) {
      const uid = options.headers.Authorization.slice(7)
      return uid === "invalid" ? Response.json({}, {status:401}) :
        Response.json({id:uid, app_metadata:{nexora_role:uid === "admin"?"admin":"user"}, user_metadata:{nexora_role:"admin"}, email_confirmed_at:uid === "unverified" ? null:"2026-01-01"})
    }
    const args=options.body && JSON.parse(options.body)
    if (url.includes("/rpc/")) {
      assert.equal(options.headers.apikey,"service")
      switch(url.split("nexora_ai_").pop()) {
        case "global_get": return Response.json(storage.has(args.provider_id)?[storage.get(args.provider_id)]:[])
        case "global_list": return Response.json([...storage.entries()].map(([provider_id,row])=>({provider_id,config:row.config})))
        case "global_set": if(args.sealed) storage.set(args.provider_id,{ciphertext:args.sealed,config:args.settings}); else storage.delete(args.provider_id); return new Response(null,{status:204})
        case "reserve": {
          const id = args.uid + ":" + args.category
          const used = quotas.get(id) ?? 0
          quotas.set(id,used+1)
          return Response.json(used < (args.category === "plan"?20:5))
        }
      }
    }
    assert.ok(url.startsWith("https://generativelanguage.googleapis.com/v1beta/models/"))
    if (!options.body) return Response.json({supportedGenerationMethods:["generateContent"]})
    generated.push({key:options.headers["x-goog-api-key"],args})
    return Response.json({candidates:[{content:{parts:[{text:JSON.stringify(next)}]}}]})
  }
  return {storage,generated,quotas,plan(value){next=value}}
}

async function send(body,token="tester") {
  const request = new Request("https://test.example/ai-plan",{method:"POST",body:JSON.stringify(body),
    headers:token?{Authorization:"Bearer " + token}:{}})
  const res = await handler(request)
  return {status:res.status,data:await res.json()}
}
test("only current admin role configures global credentials, ordinary users execute plans without any key",async()=>{
  const fixture=environment()
  const key="test-gemini-key-123456789"
  const model="gemini-3.5-flash-lite"
  const save={action:"admin-save",provider:"gemini",key,model}
  for(const action of ["admin-list","admin-save","admin-remove","attach","detach","image-attach","image-detach"]){
    assert.equal((await send({...save,action})).status,403)
  }
  assert.equal(fixture.storage.size,0)
  assert.equal((await send(save,"admin")).status,200)
  assert.ok(!fixture.storage.get("gemini").ciphertext.includes(key))
  assert.deepEqual((await send({action:"admin-list"},"admin")).data.providers,[{provider_id:"gemini",config:{model}}])
  assert.deepEqual((await send({prompt:"rotate image"},"another")).data.operations,[{type:"rotate",value:90}])
  assert.equal(fixture.generated[0].key,key)
  assert.equal((await send({action:"admin-remove",provider:"gemini"},"admin")).status,200)
  assert.equal((await send({prompt:"rotate image"})).status,409)
})
test("anonymous, invalid and unverified accounts cannot reach provider RPCs",async()=>{
  const fixture=environment()
  for (const [token,expected] of [["",401],["invalid",401],["unverified",403]]) {
    assert.equal((await send({action:"attach",key:"test-gemini-key-123456789",model:"gemini-test"},token)).status,expected)
  }
  assert.equal(fixture.storage.size,0)
  assert.equal(fixture.quotas.size,0)
})
test("gateway enforces quota and validates provider output before returning commands",async()=>{
  const fixture=environment()
  await send({action:"admin-save",provider:"gemini",key:"test-gemini-key-123456789",model:"gemini-test"},"admin")
  try {
    assert.equal((await send({prompt:""})).status,400)
    fixture.plan({operations:[{type:"deleteSource"}]})
    assert.equal((await send({prompt:"delete"})).status,422)
    fixture.quotas.set("tester:plan",20)
    assert.equal((await send({prompt:"rotate"})).status,429)
    assert.equal(fixture.generated.length,1)
  } finally {delete vars.GEMINI_API_KEY}
})

test("storyboard returns validated timed shots and shares the edit planning quota",async()=>{
  const fixture=environment()
  await send({action:"admin-save",provider:"gemini",key:"test-gemini-key-123456789",model:"gemini-test"},"admin")
  const shot={scene:"A runner crests the ridge",camera:"Wide tracking shot",seconds:4,overlay:"",voiceover:"At dawn",music:"Solo piano"}
  fixture.plan({title:"Morning",shots:[shot]})
  assert.deepEqual((await send({action:"storyboard",prompt:"A morning run"})).data,{title:"Morning",shots:[shot]})
  assert.equal(fixture.quotas.get("tester:plan"),1)
  for(const bad of [{seconds:0},{seconds:61},{seconds:"2"},{camera:""},{overlay:"x".repeat(101)}]){
    fixture.plan({title:"Morning",shots:[{...shot,...bad}]})
    assert.equal((await send({action:"storyboard",prompt:"A morning run"})).status,422)
  }
  fixture.plan({title:"Morning",shots:Array(9).fill(shot)})
  assert.equal((await send({action:"storyboard",prompt:"A morning run"})).status,422)
})
