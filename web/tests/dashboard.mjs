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
          if(path.includes('/auth/v1/logout'))return Response.json({});
          if(path==='/api/admin/providers')return Response.json({providers:[]});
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
    await click("Sign out");await see("Sign in")
    await visit("/admin",false);await login();await see("This account does not have operator access")
    assert.equal(await execute("return document.body.innerText.includes('Studio AI providers')"),false)
    await visit("/admin",true);await login();await see("Verified accounts");await see("Studio AI providers")
    await click("Sign out");await see("Sign in")
  } finally {
    if(session) await fetch(chrome+"/session/"+session,{method:"DELETE"}).catch(()=>{})
    driver.kill();server.kill()
  }
})

