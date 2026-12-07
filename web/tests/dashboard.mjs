import assert from "node:assert/strict"
import { spawn } from "node:child_process"
import { setTimeout as delay } from "node:timers/promises"
import test from "node:test"

const origin="http://127.0.0.1:3234"
const chrome="http://127.0.0.1:9515"

async function ready(url) {
  for (let i=0;i<100;i++) {
    try {if ((await fetch(url)).ok) return} catch {}
    await delay(300)
  }
  throw Error("Startup timeout for "+url)
}

test("browser flows for projects, usage, operator denial and operator overview",async()=>{
  const server=spawn(process.execPath,["node_modules/next/dist/bin/next","start","-p","3234"],{stdio:"inherit"})
  const driver=spawn("chromedriver",["--port=9515"],{stdio:"inherit"})
  let session
  try {
    await Promise.all([ready(origin),ready(chrome+"/status")])
    async function command(method,path,data) {
      const res=await fetch(chrome+path,{method,headers:{"Content-Type":"application/json"},body:data===undefined?undefined:JSON.stringify(data)})
      const {value}=await res.json()
      if (!res.ok) throw Error(value?.message || res.statusText)
      return value
    }
    session=(await command("POST","/session",{capabilities:{alwaysMatch:{browserName:"chrome","goog:chromeOptions":{args:["--headless=new","--disable-dev-shm-usage","--no-sandbox"]}}}})).sessionId
    const execute=(script,...args)=>command("POST","/session/"+session+"/execute/sync",{script,args})
    async function visit(path,operator) {
      await command("POST","/session/"+session+"/url",{url:origin+path})
      await execute(`
        const operator=arguments[0];
        const originalFetch=window.fetch;
        let malformedStatus=true;
        let route={provider:'cloudflare',dailyLimit:100,attempts:1,neurons:58,quotaExhausted:false,fallbackEnabled:false,temporarilyUnavailable:false};
        const usage=[{provider:'cloudflare',cost_class:'free',attempts:1,successes:1,failures:0,quota_exhaustions:0,estimated_usd:0,estimated_neurons:58}];
        const tickets=operator?[{id:'test',subject:'Test export',message:'Where is my render?',reply:null,created_at:'2026-12-07',resolved_at:null}]:[];
        const notes=[{id:'note',title:'Support update',body:'Check your ticket.',read_at:null}];
        window.routingChanges=[];
        window.fetch=async(url,opts)=>{
          const path=String(url);
          if(path.includes('grant_type=password'))return Response.json({user:{email_confirmed_at:'now'},access_token:'fixture-token'});
          if(path.includes('studio_dashboard_usage'))return Response.json({
            email:'tester@example.invalid',displayName:'Tester',plan:'free',projects:21,storageBytes:1048576,storageObjects:2,planRequests:3,imageRequests:2,
            ...(operator?{operator:{accounts:2,verifiedAccounts:2,projects:21,storageBytes:1048576,requestsToday:5}}:{})
          });
          if(path.includes('/rest/v1/projects?')){
            const second=new URL(path).searchParams.get('offset')==='20';
            return Response.json(Array.from({length:second?1:21},(_,i)=>({id:String(i),title:second?'Final draft':'Draft '+i,kind:'photo',updated_at:'2026-12-01T12:00:00Z'})));
          }
          if(path.includes('/rpc/studio_support_list'))return Response.json({tickets});
          if(path.includes('/rpc/studio_support_submit')){
            const p=JSON.parse(opts.body);tickets.unshift({id:p.request_id,subject:p.subject,message:p.message,reply:null,created_at:'2026-12-07',resolved_at:null});return new Response(null,{status:204});
          }
          if(path.includes('/rpc/studio_support_resolve')){
            if(!operator)return Response.json({message:'Forbidden'},{status:403});
            const p=JSON.parse(opts.body),t=tickets.find(t=>t.id===p.ticket_id);t.reply=p.response;t.resolved_at='2026-12-07';return new Response(null,{status:204});
          }
          if(path.includes('/rest/v1/notifications')){
            if(opts.method==='PATCH'){notes[0].read_at='now';return new Response(null,{status:204})}
            return Response.json(notes)
          }
          if(path.includes('/auth/v1/logout'))return Response.json({});
          if(path==='/api/admin/providers'){
            if(!operator)return Response.json({error:'Administrator access required'},{status:403});
            const payload=JSON.parse(opts.body);
            if(payload.action==='admin-list')return Response.json({providers:['cloudflare','comfyui','gemini-image'].map(id=>({provider_id:id,config:{}}))});
            if(payload.action==='admin-image-status'){
              if(malformedStatus){malformedStatus=false;return Response.json({providers:[]})}
              return Response.json({route,usage});
            }
            if(payload.action==='admin-image-route'){
              window.routingChanges.push(payload);
              if(payload.provider==='gemini-image' && payload.confirmPaid!==true)return Response.json({error:'Paid confirmation required'},{status:400});
              route={...route,provider:payload.provider,dailyLimit:payload.limit,fallbackEnabled:payload.freeFallback};
              return Response.json({saved:true});
            }
            throw Error('Unmocked admin action '+payload.action);
          }
          if(new URL(path,location.origin).origin!==location.origin)throw Error('Unexpected external browser request');
          return originalFetch(url,opts);
        }
      `,operator)
    }
    async function see(text) {
      for(let i=0;i<50;i++) {
        if(await execute("return document.body.innerText.includes(arguments[0])",text)) return
        await delay(100)
      }
      throw Error("Text missing: "+text)
    }
    async function click(label) {
      for(let i=0;i<50;i++) {
        if(await execute("const b=[...document.querySelectorAll('button')].find(b=>b.textContent===arguments[0]);if(!b||b.disabled)return false;b.click();return true",label)) return
        await delay(100)
      }
      throw Error("Enabled button missing: "+label)
    }
    async function login() {
      await see("Sign in")
      await execute("document.querySelector('[name=email]').value='tester@example.invalid';document.querySelector('[name=password]').value='fixture-password';")
      await click("Sign in")
    }
    await visit("/",false)
    await login()
    await see("Draft 0")
    await click("Next");await see("Final draft")
    await click("Previous");await see("Draft 0")
    await click("Profile and usage");await see("tester@example.invalid");await see("1 MiB / 256 MiB")
    await click("Refresh");await see("tester@example.invalid")
    await click("Support and notifications");await see("Support update")
    await click("Mark read");await see("New support request")
    await execute("document.querySelector('[name=subject]').value='Export question';document.querySelector('[name=message]').value='Where can I find my file?'")
    await click("Send request");await see("Support request sent.");await see("Export question")
    await click("Sign out");await see("Sign in")
    await visit("/admin",false);await login();await see("This account does not have operator access")
    assert.equal(await execute("return document.body.innerText.includes('Studio AI providers')"),false)
    await visit("/admin",true);await login();await see("Verified accounts");await see("Studio AI providers")
    for(const width of [320,390,1024]){
      await command("POST","/session/"+session+"/window/rect",{width,height:820})
      assert.equal(await execute("return document.documentElement.scrollWidth<=window.innerWidth"),true,"Horizontal overflow at "+width)
      assert.equal(await execute("const el=document.querySelector('input[name=credential]');const r=el.getBoundingClientRect();return r.left>=0 && r.right<=innerWidth && r.height>=44"),true,"Credential input outside viewport")
    }
    const allowed=await fetch(origin+"/api/admin/providers",{method:"POST",headers:{Origin:origin,"Content-Type":"application/json"},body:"{}"})
    assert.equal(allowed.status,401)
    const foreign=await fetch(origin+"/api/admin/providers",{method:"POST",headers:{Origin:"https://unrelated.invalid","Content-Type":"application/json"},body:"{}"})
    assert.equal(foreign.status,403)
    await click("Support inbox");await see("Test export");await click("Reply")
    await execute("document.querySelector('[name=response]').value='Open the gallery.'")
    await click("Send response");await see("Response sent.");await see("Open the gallery.")
    await see("Image routing status is unavailable")
    await click("Refresh usage");await see("Today’s image usage");await see("58 neurons reserved")
    async function chooseRoute(value){
      await execute("const input=[...document.querySelectorAll('label')].find(e=>e.textContent.startsWith('Image provider')).querySelector('select');input.value=arguments[0];input.dispatchEvent(new Event('change',{bubbles:true}))",value)
    }
    async function check(label){
      await execute("const checkbox=[...document.querySelectorAll('label')].find(e=>e.textContent.includes(arguments[0])).querySelector('input[type=checkbox]');checkbox.click()",label)
    }
    await check("Use configured self-hosted");await click("Apply routing");await see("Image routing updated")
    assert.equal(await execute("return window.routingChanges.at(-1).freeFallback"),true)
    await chooseRoute("gemini-image");await see("Authorize billable Gemini")
    assert.equal(await execute("return [...document.querySelectorAll('form')].find(f=>f.innerText.includes('Apply routing')).checkValidity()"),false)
    await check("Authorize billable Gemini");await click("Apply routing");await see("Active route · Gemini image · paid")
    assert.equal(await execute("return window.routingChanges.at(-1).confirmPaid"),true)
    await chooseRoute("off");await click("Apply routing");await see("Active route · Disabled")
    await click("Sign out");await see("Sign in")
  } finally {
    if(session) await fetch(chrome+"/session/"+session,{method:"DELETE"}).catch(()=>{})
    driver.kill();server.kill()
  }
})
