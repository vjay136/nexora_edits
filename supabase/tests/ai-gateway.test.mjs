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
        Response.json({id:uid, email_confirmed_at:uid === "unverified" ? null:"2026-01-01"})
    }
    const args=options.body && JSON.parse(options.body)
    if (url.includes("/rpc/")) {
      assert.equal(options.headers.apikey,"service")
      switch(url.split("nexora_ai_").pop()) {
        case "key_get": return Response.json(storage.has(args.uid)?[storage.get(args.uid)]:[])
        case "key_set": storage.set(args.uid,{ciphertext:args.sealed,model:args.model_name});return new Response(null,{status:204})
        case "key_remove": storage.delete(args.uid);return new Response(null,{status:204})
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
test("authenticated attachment, status, isolated planning and removal through the Edge handler",async()=>{
  const fixture=environment()
  const key="test-gemini-key-123456789"
  const model="gemini-3.5-flash-lite"
  assert.equal((await send({action:"attach",key,model})).status,200)
  assert.ok(!fixture.storage.get("tester").ciphertext.includes(key))
  const status=await send({action:"status"})
  assert.deepEqual(status.data,{attached:true,available:true,model})
  assert.equal((await send({prompt:"rotate image",uid:"tester"},"another")).status,409)
  assert.deepEqual((await send({prompt:"rotate image"})).data.operations,[{type:"rotate",value:90}])
  assert.equal(fixture.generated[0].key,key)
  assert.equal(fixture.generated[0].args.contents[0].parts[0].text,"rotate image")
  assert.equal((await send({action:"detach"})).status,200)
  assert.equal((await send({action:"status"})).data.available,false)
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
  vars.GEMINI_API_KEY="test-platform-key"
  try {
    assert.equal((await send({prompt:""})).status,400)
    fixture.plan({operations:[{type:"deleteSource"}]})
    assert.equal((await send({prompt:"delete"})).status,422)
    fixture.quotas.set("tester:plan",20)
    assert.equal((await send({prompt:"rotate"})).status,429)
    assert.equal(fixture.generated.length,1)
  } finally {delete vars.GEMINI_API_KEY}
})
