import {test,after} from "node:test"
import assert from "node:assert/strict"
import {imageAction} from "../functions/ai-plan/image.mjs"
const original = globalThis.fetch
after(()=>{globalThis.fetch=original})
test("Cloudflare credentials validate, store encrypted, generate into isolated storage, and detach",async()=>{
  const uid="7a5e1a16-df09-475e-af1f-fdd74f90c950"
  const account="a".repeat(32)
  const key="test-cloudflare-token-12345"
  let saved
  const storage = []
  const limits=[]
  const settings={AI_KEY_ENCRYPTION_KEY:btoa("e".repeat(32)),SUPABASE_URL:"https://db.example",SUPABASE_ANON_KEY:"anon"}
  const context={uid,auth:"Bearer user",env:n=>settings[n],reserve:async(id,category)=>limits.push([id,category]),rpc:async(name,args)=>{
    assert.equal(args.uid,uid)
    if(name==="image_get")return saved?[saved]:[]
    if(name==="image_set"){ saved={account_id:args.account,ciphertext:args.sealed}; return }
    if(name==="image_remove"){saved=undefined; return}
    assert.fail(name)
  }}
  const invoke=input=>imageAction({...context,input})
  globalThis.fetch=async(url,opts)=>{
    if(url.startsWith("https://api.cloudflare.com")) {
      assert.equal(opts.headers.Authorization,"Bearer "+key)
      if(url.includes("models/search")) return Response.json({success:true,result:[{name:"@cf/black-forest-labs/flux-1-schnell"}]})
      assert.deepEqual(JSON.parse(opts.body),{prompt:"aurora",steps:4})
      return Response.json({success:true,result:{image:btoa(String.fromCharCode(255,216,255,217))}})
    }
    assert.ok(url.startsWith("https://db.example/storage/v1/object/generated-media/"+uid+"/"))
    assert.equal(opts.headers.Authorization,"Bearer user")
    storage.push(opts.body)
    return new Response("{}",{status:200})
  }
  assert.equal((await invoke({action:"image-status"})).available,false)
  await invoke({action:"image-attach",key,account})
  assert.ok(saved.ciphertext && !saved.ciphertext.includes(key))
  assert.equal((await invoke({action:"image-status"})).attached,true)
  const result=await invoke({action:"image-generate",prompt:"aurora",steps:4})
  assert.ok(result.path.startsWith(uid+"/"))
  assert.deepEqual([...storage[0]],[255,216,255,217])
  assert.deepEqual(limits,[[uid,"attach"],[uid,"image"]])
  await invoke({action:"image-detach"})
  assert.equal((await invoke({action:"image-status"})).available,false)
})
test("invalid prompts, missing credentials and denied quota produce actionable failures", async()=>{
  const empty={uid:"user",rpc:async()=>[],env:()=>"",reserve:()=>assert.fail("unexpected quota")}
  await assert.rejects(imageAction({...empty,input:{action:"image-generate",prompt:"",steps:1}}),e=>e.status===400)
  await assert.rejects(imageAction({...empty,input:{action:"image-generate",prompt:"ok",steps:4}}),e=>e.status===409)
  await assert.rejects(imageAction({...empty,env:()=>"set",reserve:()=>{throw new Error("quota")},
    input:{action:"image-generate",prompt:"ok",steps:4}}),/quota/)
})
