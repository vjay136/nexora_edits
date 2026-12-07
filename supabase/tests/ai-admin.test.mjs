import {test,after} from "node:test"
import assert from "node:assert/strict"
import {adminAction,sharedConfig} from "../functions/ai-plan/admin.mjs"
const original=globalThis.fetch
after(()=>{globalThis.fetch=original})
function fixture(){
  const rows=new Map()
  const rpc=async(name,args)=>{
    switch(name){
      case "global_list":return [...rows].map(([provider_id,row])=>({provider_id,config:row.config}))
      case "global_set": if(args.sealed)rows.set(args.provider_id,{ciphertext:args.sealed,config:args.settings});else rows.delete(args.provider_id);return
      case "global_get":return rows.has(args.provider_id)?[rows.get(args.provider_id)]:[]
      default:assert.fail(name)
    }
  }
  const env=()=>btoa("m".repeat(32))
  const admin={id:"admin",email_confirmed_at:"2026-01-01",app_metadata:{nexora_role:"admin"}}
  return {rows,rpc,env,call:(input,user=admin)=>adminAction({input,user,rpc,env})}
}
test("operator provisions, rotates and removes a shared image or video credential",async()=>{
  const f=fixture()
  const model="@cf/black-forest-labs/flux-1-schnell"
  globalThis.fetch=async url=>Response.json(url.endsWith("/subscriptions")?{success:true,result:[]}:url.includes("cloudflare.com")?{success:true,result:[{name:model}]}:{username:"studio"})
  for(const provider of ["cloudflare","replicate"]){
    const input={action:"admin-save",provider,key:"test-credential-123456789",account:"a".repeat(32),enablePaidVideo:false}
    await f.call(input)
    const first=await sharedConfig(provider,f.rpc,f.env)
    assert.equal(first.key,input.key)
    if(provider==="replicate")assert.equal(first.enabled,false)
    await f.call({...input,key:"rotated-credential-123456789",enablePaidVideo:true})
    const second=await sharedConfig(provider,f.rpc,f.env)
    assert.notEqual(first.key,second.key)
    if(provider==="replicate")assert.equal(second.enabled,true)
    const listed=JSON.stringify(await f.call({action:"admin-list"}))
    assert.ok(!listed.includes("ciphertext") && !listed.includes("credential"))
    await f.call({action:"admin-remove",provider})
    assert.equal(await sharedConfig(provider,f.rpc,f.env),null)
  }
})
test("invalid provider credentials and self-asserted admin metadata cannot change shared configuration",async()=>{
  const f=fixture()
  let calls=0
  globalThis.fetch=async()=>{calls++;return Response.json({}, {status:403})}
  const save={action:"admin-save",provider:"replicate",key:"test-credential-123456789"}
  await assert.rejects(f.call(save,{id:"ordinary",email_confirmed_at:"today",user_metadata:{nexora_role:"admin"}}),e=>e.status===403)
  assert.equal(calls,0)
  await assert.rejects(f.call(save),e=>e.status===422)
  assert.equal(f.rows.size,0)
})
