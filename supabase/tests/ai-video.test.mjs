import {after,test} from "node:test"
import assert from "node:assert/strict"
import {videoAction,outputURL} from "../functions/ai-plan/video.mjs"
const original=globalThis.fetch
after(()=>{globalThis.fetch=original})
function setup(){
  const uid="56964d84-44a9-4dad-a89f-b08b6eb349fb"
  const job="5ed0b38e-0322-4349-9a6f-9f323d9e04a3"
  let record=null, state="starting", creates=0, params
  const vars={ENABLE_PAID_VIDEO:"true",REPLICATE_API_TOKEN:"fake",SUPABASE_URL:"https://db.test"}
  globalThis.fetch=async(url,opts)=>{
    if(url.startsWith(vars.SUPABASE_URL+"/storage/v1/object/sign/user-media/")){
      const path=url.substring((vars.SUPABASE_URL+"/storage/v1").length).replace("/object/sign/","/object/sign/")
      return Response.json({signedURL:path+"?token=signed"})
    }
    if(url.startsWith(vars.SUPABASE_URL)){
      assert.ok(url.includes("owner_id=eq."+uid))
      if(opts.method==="PATCH"){Object.assign(record,JSON.parse(opts.body));return new Response(null,{status:204})}
      return Response.json(record?[record]:[])
    }
    if(url.includes("models/wan-video/"))return Response.json({latest_version:{id:"a".repeat(64),
      openapi_schema:{components:{schemas:{Input:{properties:{prompt:{},image:{}}}}}}}})
    if(url.endsWith("/cancel")){state="canceled";return Response.json({status:state})}
    if(opts.method==="POST"){creates++;params=JSON.parse(opts.body).input;return Response.json({id:"prediction01",status:state})}
    return Response.json({status:state,output:"https://cdn.replicate.delivery/file/output.mp4"})
  }
  const rpc=async(name,args)=>{
    assert.equal(name,"video_claim")
    if(record)return false
    record={id:job,status:"submitting",prompt:args.instruction}
    return true
  }
  return {job,uid,vars,run:input=>videoAction({uid,auth:"Bearer test",service:"service",publishable:"anon",env:n=>vars[n],
    rpc,config:{key:vars.REPLICATE_API_TOKEN,enabled:vars.ENABLE_PAID_VIDEO==="true"},input:{job,prompt:"Orbit a mountain",...input}}),setState:value=>{state=value},get creates(){return creates},get params(){return params}}
}
test("video requires double opt-in, validates input owner, and keeps disabled accounts read-only",async()=>{
  const s=setup()
  await assert.rejects(s.run({action:"video-create"}),e=>e.status===400)
  await assert.rejects(s.run({action:"video-create",confirmCost:true,image:"outside/image.jpg"}),e=>e.status===400)
  s.vars.ENABLE_PAID_VIDEO="false"
  await assert.rejects(s.run({action:"video-create",confirmCost:true}),e=>e.status===409)
  assert.equal((await s.run({action:"video-list"})).enabled,false)
  assert.equal(s.creates,0)
})
test("idempotent text submission, polling and playable output",async()=>{
  const s=setup()
  const input={action:"video-create",confirmCost:true}
  await s.run(input);await s.run(input)
  assert.equal(s.creates,1)
  assert.deepEqual(s.params,{prompt:"Orbit a mountain"})
  s.setState("processing")
  assert.equal((await s.run({action:"video-status"})).status,"processing")
  s.setState("succeeded")
  assert.deepEqual(await s.run({action:"video-status"}),{id:s.job,prompt:"Orbit a mountain",status:"succeeded",output:"https://cdn.replicate.delivery/file/output.mp4"})
  assert.equal(outputURL("http://cdn.replicate.delivery/test"),null)
  assert.equal(outputURL("https://replicate.delivery.other.test/test"),null)
})
test("image-to-video routes signed owner image to versioned model and cancels active job",async()=>{
  const s=setup()
  await s.run({action:"video-create",confirmCost:true,image:s.uid+"/"+s.job+".jpg"})
  assert.match(s.params.image,/\/storage\/v1\/object\/sign\/user-media\/.+token=signed$/)
  assert.equal((await s.run({action:"video-cancel"})).status,"canceled")
})
