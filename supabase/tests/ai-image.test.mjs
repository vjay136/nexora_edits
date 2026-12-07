import {test,after} from "node:test"
import assert from "node:assert/strict"
import {imageAction} from "../functions/ai-plan/image.mjs"
import {seal} from "../functions/ai-plan/logic.mjs"
import {checkFreeAccount,freeModel} from "../functions/ai-plan/image-providers.mjs"
import {comfyOrigin,comfyConfig,checkComfy,buildWorkflow} from "../functions/ai-plan/comfy.mjs"
import {adminAction} from "../functions/ai-plan/admin.mjs"

const original=globalThis.fetch
after(()=>{globalThis.fetch=original})
const uid="109ec4b5-1a51-43f6-a2a1-aa10a3edf7fd"
const run="8dcd04f5-e747-4bc9-a1c3-bcfdb30668f1"
const master=btoa("k".repeat(32))
const png=Uint8Array.of(137,80,78,71,13,10,26,10)
async function fixture(provider,config,standby=null){
  const status={provider,dailyLimit:50,attempts:0,neurons:0,quotaExhausted:false}
  const events=[]
  const key="test-image-key"
  const ciphertext=await seal(key,"studio/"+provider,master)
  const backupKey=standby?await seal(key,"studio/comfyui",master):null
  status.fallbackEnabled=Boolean(standby)
  const env=name=>({AI_KEY_ENCRYPTION_KEY:master,SUPABASE_URL:"https://db.example",COMFYUI_ORIGIN:"https://gpu.example.org"})[name]
  const rpc=async(name,args)=>{
    events.push([name,args])
    if(name==="route_status")return status
    if(name==="global_get" && args.provider_id==="comfyui" && standby)return [{ciphertext:backupKey,config:standby}]
    if(name==="global_get")return config?[{ciphertext,config}]:[]
    if(name==="image_begin")return run
    if(name==="image_finish")return null
    assert.fail(name)
  }
  const invoke=(data={})=>imageAction({uid,auth:"Bearer user",publishable:"public",rpc,env,input:{action:"image-generate",prompt:"Aurora",steps:4,...data}})
  return {status,events,invoke}
}
function storage(url,options,expected){
  assert.equal(url,"https://db.example/storage/v1/object/generated-media/"+uid+"/"+run+"."+expected)
  assert.equal(options.headers.Authorization,"Bearer user")
  return new Response("{}",{status:200})
}
test("free route verifies billing, limits rendering to FLUX, stores JPEG, and records a successful attempt",async()=>{
  const f=await fixture("cloudflare",{account:"a".repeat(32)})
  const calls=[]
  globalThis.fetch=async(url,opts)=>{
    calls.push(url)
    if(url.endsWith("/subscriptions"))return Response.json({success:true,result:[]})
    if(url.includes("/ai/run/")){
      assert.ok(url.endsWith(freeModel));assert.deepEqual(JSON.parse(opts.body),{prompt:"Aurora",steps:4})
      return Response.json({success:true,result:{image:btoa(String.fromCharCode(255,216,255,217))}})
    }
    return storage(url,opts,"jpg")
  }
  assert.equal((await f.invoke({action:"image-status"})).available,true)
  assert.equal((await f.invoke()).path,uid+"/"+run+".jpg")
  assert.equal(calls.length,3);assert.equal(f.events.at(-1)[1].outcome,"succeeded")
})
test("quota exhausted, unavailable keys and invalid prompts stop without any fallback",async()=>{
  const f=await fixture("cloudflare",{account:"a".repeat(32)})
  let urls=[]
  globalThis.fetch=async url=>{
    urls.push(url)
    if(url.endsWith("/subscriptions"))return Response.json({success:true,result:[]})
    return Response.json({errors:[{message:"daily free allocation exceeded"}]},{status:429})
  }
  await assert.rejects(f.invoke(),e=>e.status===429 && /quota exhausted/.test(e.message))
  assert.equal(f.events.at(-1)[1].outcome,"quota")
  assert.ok(urls.every(url=>url.startsWith("https://api.cloudflare.com")))
  urls=[];f.status.quotaExhausted=true
  assert.deepEqual(await f.invoke({action:"image-status"}),{available:false,quotaExhausted:true,costClass:"free"})
  await assert.rejects(f.invoke(),e=>e.status===429)
  await assert.rejects(f.invoke({prompt:""}),e=>e.status===400)
  const unconfigured=await fixture("cloudflare",null)
  await assert.rejects(unconfigured.invoke(),e=>e.status===409)
  assert.equal(urls.length,0)
})
test("paid, unrecognized, incomplete or inaccessible Cloudflare billing refuses inference",async()=>{
  for(const body of [{success:true,result:[{rate_plan:{id:"workers_paid"},price:5}]},{success:true,result:[{}]},
    {success:true,result:[],result_info:{total_pages:2}},{success:false,result:[]}]){
    globalThis.fetch=async()=>Response.json(body)
    await assert.rejects(checkFreeAccount("acct","key"),e=>e.status===409)
  }
  globalThis.fetch=async()=>new Response(null,{status:403})
  await assert.rejects(checkFreeAccount("acct","key"),e=>e.status===409)
})
test("only the selected paid image model generates, and actual output determines the stored format",async()=>{
  const model="gemini-3.1-flash-lite-image"
  const f=await fixture("gemini-image",{model,estimateUsd:0.05})
  globalThis.fetch=async(url,opts)=>{
    if(url.startsWith("https://generativelanguage.googleapis.com/")){
      assert.ok(url.endsWith(model+":generateContent"))
      assert.equal(opts.headers["x-goog-api-key"],"test-image-key")
      return Response.json({candidates:[{content:{parts:[{inlineData:{mimeType:"image/png",data:btoa(String.fromCharCode(...png))}}]}}]})
    }
    return storage(url,opts,"png")
  }
  assert.equal((await f.invoke({action:"image-status"})).costClass,"paid")
  await assert.rejects(f.invoke(),/requires confirmation/)
  assert.deepEqual(f.events.filter(([name])=>name==="image_begin"),[])
  assert.equal((await f.invoke({confirmPaid:true})).path,uid+"/"+run+".png")
})
test("self-hosted Stable Diffusion and FLUX use fixed workflow graphs and only the configured HTTPS origin",async()=>{
  for(const family of ["sd","flux"]){
    const config={family,checkpoint:"weights.safetensors",clipL:"clip.safetensors",t5:"t5.safetensors",vae:"vae.safetensors"}
    const f=await fixture("comfyui",config)
    let graph
    globalThis.fetch=async(url,opts)=>{
      if(url.startsWith("https://db.example"))return storage(url,opts,"png")
      assert.equal(new URL(url).origin,"https://gpu.example.org");assert.equal(opts.redirect,"error")
      assert.equal(opts.headers.Authorization,"Bearer test-image-key")
      if(url.endsWith("/prompt")){
        graph=JSON.parse(opts.body).prompt
        assert.equal(graph["2"].inputs.text,"Aurora")
        assert.equal(graph["1"].class_type,family==="sd"?"CheckpointLoaderSimple":"UNETLoader")
        return Response.json({prompt_id:run})
      }
      if(url.endsWith("/history/"+run))return Response.json({[run]:{outputs:{"7":{images:[{filename:"nexora_123.png",subfolder:"",type:"output"}]}}}})
      if(url.includes("/view?"))return new Response(png)
      assert.fail(url)
    }
    assert.equal((await f.invoke({origin:"https://other.example",workflow:{}})).path,uid+"/"+run+".png")
  }
  for(const origin of ["http://gpu.example.org","https://127.0.0.1","https://a.local","https://a:b@gpu.example.org/test"])
    assert.throws(()=>comfyOrigin(()=>origin))
  assert.throws(()=>comfyConfig({family:"sd",checkpoint:"../weights.safetensors"}))
  const valid={family:"sd",checkpoint:"model.safetensors"}
  globalThis.fetch=async url=>{
    if(url.endsWith("/system_stats"))return new Response(null,{status:401})
    const name=url.split("/").at(-1)
    return Response.json({[name]:{input:{required:{ckpt_name:[["missing.safetensors"]]}}}})
  }
  await assert.rejects(checkComfy(valid,()=>"https://gpu.example.org","test"),/missing/)
  assert.equal(buildWorkflow(valid,"text",4,4)["5"].inputs.steps,16)
})
test("admin selection of paid image generation requires explicit opt-in and verified operator privileges",async()=>{
  const user={id:uid,email_confirmed_at:"test",app_metadata:{nexora_role:"admin"}}
  const input={action:"admin-image-route",provider:"gemini-image",limit:3}
  const calls=[]
  const rpc=async(name,args)=>{calls.push([name,args]);return null}
  await assert.rejects(adminAction({input,user,rpc}),e=>e.status===400)
  await assert.rejects(adminAction({input:{...input,confirmPaid:true},user:{...user,app_metadata:{}},rpc}),e=>e.status===403)
  assert.equal(calls.length,0)
  assert.deepEqual(await adminAction({input:{...input,confirmPaid:true},user,rpc}),{saved:true})
  assert.equal(calls[0][0],"route_set")
})

test("explicit free fallback uses one linked self-hosted attempt after definitive rejection and never retries uncertain delivery",async()=>{
  const standby={family:"sd",checkpoint:"model.safetensors"}
  for(const mode of ["quota","ambiguous","storage failure","ambiguous HTTP 503"]){
    const f=await fixture("cloudflare",{account:"acct"},standby)
    const routes=[]
    globalThis.fetch=async(url,opts)=>{
      if(url.endsWith("/subscriptions"))return Response.json({success:true,result:[]})
      if(url.includes("/ai/run/")){
        if(mode==="ambiguous")throw new Error("connection closed")
        if(mode==="ambiguous HTTP 503")return new Response(null,{status:503})
        if(mode==="storage failure")return Response.json({success:true,result:{image:btoa(String.fromCharCode(255,216,255,217))}})
        return Response.json({errors:[{message:"Daily free allocation exhausted"}]},{status:429})
      }
      if(url.includes("gpu.example.org")){
        routes.push(url)
        if(url.endsWith("/prompt"))return Response.json({prompt_id:run})
        if(url.endsWith("/history/"+run))return Response.json({[run]:{outputs:{"7":{images:[{filename:"nexora_1.png",subfolder:"",type:"output"}]}}}})
        return new Response(png)
      }
      if(mode==="storage failure")return new Response(null,{status:503})
      return storage(url,opts,"png")
    }
    if(mode==="quota"){
      assert.equal((await f.invoke()).path,uid+"/"+run+".png")
      assert.deepEqual(f.events.filter(([name])=>name==="image_begin").map(([,args])=>[args.selected,args.prior_run]),[["cloudflare",null],["comfyui",run]])
      assert.ok(routes.length>=3)
    }else{
      await assert.rejects(f.invoke())
      assert.equal(routes.length,0)
      assert.equal(f.events.filter(([name])=>name==="image_begin").length,1)
    }
  }
})
