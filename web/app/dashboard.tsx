"use client"
import { useState, type FormEvent, type ReactNode } from "react"

import SupportPanel from "./support-panel"

type Project = {id:string,title:string,kind:string,updated_at:string}
type Operator = {accounts:number,verifiedAccounts:number,projects:number,storageBytes:number,requestsToday:number}
type Usage = {email:string,displayName:string,plan:string,projects:number,storageBytes:number,storageObjects:number,planRequests:number,imageRequests:number,operator?:Operator}
const base=process.env.NEXT_PUBLIC_SUPABASE_URL || "https://fjxoaibaoenbigncqtxr.supabase.co"
const key=process.env.NEXT_PUBLIC_SUPABASE_PUBLISHABLE_KEY || "sb_publishable_j6dK2iYj16yTsknycBArxg_2wxSUytV"
const headers=(token:string)=>({apikey:key,Authorization:"Bearer "+token,"Content-Type":"application/json"})
const storage=(bytes:number)=>(bytes/1048576).toLocaleString(undefined,{maximumFractionDigits:1})+" MiB"

function Metrics({values}:{values:[string,string|number][]}) {
  return <dl className="metrics">{values.map(([label,value])=><div key={label}><dt>{label}</dt><dd>{value}</dd></div>)}</dl>
}

export default function Dashboard({operatorPanel}:{operatorPanel?:(token:string)=>ReactNode}) {
  const [projects,setProjects]=useState<Project[]>([])
  const [usage,setUsage]=useState<Usage|null>(null)
  const [token,setToken]=useState("")
  const [message,setMessage]=useState("")
  const [busy,setBusy]=useState(false)
  const [page,setPage]=useState(0)
  const [hasNext,setHasNext]=useState(false)
  const [tab,setTab]=useState<"projects"|"account">("projects")

  async function list(access:string,index:number) {
    const res=await fetch(base+"/rest/v1/projects?select=id,title,kind,updated_at&order=updated_at.desc,id.asc&limit=21&offset="+index*20,
      {headers:headers(access),cache:"no-store"})
    if (!res.ok) throw Error("Could not load projects. Check your connection and session.")
    const rows:Project[]=await res.json()
    setHasNext(rows.length>20); setProjects(rows.slice(0,20)); setPage(index)
  }
  async function load(access:string) {
    const res=await fetch(base+"/rest/v1/rpc/studio_dashboard_usage",{method:"POST",headers:headers(access),body:"{}",cache:"no-store"})
    if (!res.ok) throw Error("Could not verify dashboard access. Check your session and database deployment.")
    const result:Usage=await res.json()
    if (operatorPanel && !result.operator) throw Error("This account does not have operator access.")
    setUsage(result)
  }
  async function run(action:()=>Promise<void>) {
    setBusy(true); setMessage("")
    try {await action()} catch(error) {setMessage(error instanceof Error?error.message:"Request failed")} finally {setBusy(false)}
  }
  async function login(event:FormEvent<HTMLFormElement>) {
    event.preventDefault()
    const form=event.currentTarget
    const data=new FormData(form)
    await run(async()=>{
      const res=await fetch(base+"/auth/v1/token?grant_type=password",{method:"POST",headers:{apikey:key,"Content-Type":"application/json"},
        body:JSON.stringify({email:data.get("email"),password:data.get("password")})})
      if (!res.ok) throw Error("Sign-in failed. Check your email, password, and email verification.")
      const session=await res.json()
      if (!session.user?.email_confirmed_at) throw Error("Verify your email to open the dashboard.")
      form.reset()
      try {
        await load(session.access_token)
        if (!operatorPanel) await list(session.access_token,0)
        setToken(session.access_token)
      } catch(error) {
        setUsage(null)
        await logout(session.access_token)
        throw error
      }
    })
  }
  async function logout(access:string) {
    await fetch(base+"/auth/v1/logout?scope=local",{method:"POST",headers:headers(access)})
  }
  function clear() {
    setToken("");setUsage(null);setProjects([]);setPage(0);setTab("projects")
  }
  const admin=usage?.operator
  return <section id="dashboard"><h2>{operatorPanel?"Operator dashboard":"Your studio"}</h2>
    {!token || !usage ? <form onSubmit={login}>
      <label>Email<input name="email" type="email" required autoComplete="email"/></label>
      <label>Password<input name="password" type="password" required autoComplete="current-password"/></label>
      <button disabled={busy}>Sign in</button></form> : <>
      <div className="actions"><button disabled={busy} onClick={()=>run(async()=>{
        try {await load(token)} catch(error) {clear();throw error}
        if (!operatorPanel) await list(token,page)
      })}>Refresh</button>
      <button disabled={busy} onClick={()=>run(async()=>{try {await logout(token)} finally {clear()}})}>Sign out</button></div>
      {operatorPanel && admin ? <><Metrics values={[
        ["Accounts",admin.accounts],["Verified accounts",admin.verifiedAccounts],["Cloud projects",admin.projects],
        ["Accounted storage",storage(admin.storageBytes)],["Plan and image requests today (UTC)",admin.requestsToday],
      ]}/>{operatorPanel(token)}</> : <>
        <nav aria-label="Dashboard views" className="actions views">
          <button disabled={busy} aria-pressed={tab==="projects"} onClick={()=>setTab("projects")}>Projects</button>
          <button disabled={busy} aria-pressed={tab==="account"} onClick={()=>setTab("account")}>Profile and usage</button>
        </nav>
        {tab==="account" ? <Metrics values={[
          ["Email",usage.email],["Display name",usage.displayName || "Unset"],["Plan",usage.plan || "Unassigned"],
          ["Cloud projects",usage.projects],["Accounted storage",storage(usage.storageBytes)+" / 256 MiB"],
          ["Stored files",usage.storageObjects],["Edit plans today (UTC)",usage.planRequests],
          ["Image requests today (UTC)",usage.imageRequests],
        ]}/> : <>
          {projects.length===0?<p>No projects on this page.</p>:<ul>{projects.map(p=><li key={p.id}><strong>{p.title}</strong><span>{p.kind} · {new Date(p.updated_at).toLocaleString()}</span></li>)}</ul>}
          <div className="actions"><button disabled={busy||page===0} onClick={()=>run(()=>list(token,page-1))}>Previous</button>
            <button disabled={busy||!hasNext} onClick={()=>run(()=>list(token,page+1))}>Next</button></div>
        </>}
      </>}
      <SupportPanel base={base} apiKey={key} token={token} operator={Boolean(operatorPanel)}/>
    </>}
    <p role="status">{busy?"Contacting Supabase…":message}</p></section>
}
