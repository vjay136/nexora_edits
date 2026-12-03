"use client"
import { useState, type FormEvent } from "react"
type Project = { id: string, title: string, kind: string, updated_at: string }
const base = process.env.NEXT_PUBLIC_SUPABASE_URL || "https://gnwnthgehiwaejzhmwyd.supabase.co"
const key = process.env.NEXT_PUBLIC_SUPABASE_PUBLISHABLE_KEY || "sb_publishable_xX01RE1fNGBEpXF71eypZA_5MwWLvnC"
export default function Dashboard() {
  const [projects, setProjects] = useState<Project[]>([])
  const [token, setToken] = useState("")
  const [message, setMessage] = useState("")
  const [busy, setBusy] = useState(false)
  const [page, setPage] = useState(0)
  async function list(access: string, index: number) {
    const res = await fetch(base + "/rest/v1/projects?select=id,title,kind,updated_at&order=updated_at.desc,id.asc&limit=20&offset=" + index*20,
      { headers: {apikey:key, Authorization:"Bearer " + access}, cache:"no-store" })
    if (!res.ok) throw Error("Could not load projects. Check the database deployment and your session.")
    setProjects(await res.json()); setPage(index)
  }
  async function login(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    const form = event.currentTarget
    const data = new FormData(form)
    await run(async () => {
      const res = await fetch(base + "/auth/v1/token?grant_type=password", {method:"POST",headers:{apikey:key,"Content-Type":"application/json"},
        body:JSON.stringify({email:data.get("email"),password:data.get("password")})})
      if (!res.ok) throw Error("Sign-in failed. Check your email, password, and email verification.")
      const session = await res.json()
      if (!session.user?.email_confirmed_at) throw Error("Verify your email to open the dashboard.")
      form.reset(); setToken(session.access_token); await list(session.access_token,0)
    })
  }
  async function run(action: () => Promise<void>) {
    setBusy(true); setMessage("")
    try {await action()} catch(error) {setMessage(error instanceof Error ? error.message : "Request failed")} finally {setBusy(false)}
  }
  return <section id="dashboard"><h2>Project dashboard</h2>{!token ?
    <form onSubmit={login}><label>Email<input name="email" type="email" required autoComplete="email"/></label>
    <label>Password<input name="password" type="password" required autoComplete="current-password"/></label><button disabled={busy}>Sign in</button></form> :
    <><div className="actions"><button disabled={busy} onClick={()=>run(()=>list(token,page))}>Refresh</button>
    <button disabled={busy} onClick={()=>run(async()=>{try { await fetch(base+"/auth/v1/logout?scope=local",{method:"POST",headers:{apikey:key,Authorization:"Bearer "+token}}) } finally {setToken("");setProjects([]);setPage(0)}})}>Sign out</button></div>
    {projects.length===0 ? <p>No projects on this page.</p> : <ul>{projects.map(p=><li key={p.id}><strong>{p.title}</strong><span>{p.kind} · {new Date(p.updated_at).toLocaleString()}</span></li>)}</ul>}
    <div className="actions"><button disabled={busy || page===0} onClick={()=>run(()=>list(token,page-1))}>Previous</button><button disabled={busy || projects.length<20} onClick={()=>run(()=>list(token,page+1))}>Next</button></div></>}
    <p role="status">{busy ? "Contacting Supabase…" : message}</p></section>
}
