"use client"

import {useState, useCallback, useEffect, type FormEvent} from "react"

type Route = "cloudflare"|"comfyui"|"gemini-image"|"off"
type Usage = {provider:string,cost_class:string,attempts:number,successes:number,failures:number,quota_exhaustions:number,estimated_usd:number|null,estimated_neurons:number}
type Status = {route:{provider:Route,dailyLimit:number,attempts:number,neurons:number,quotaExhausted:boolean,fallbackEnabled:boolean,temporarilyUnavailable:boolean},usage:Usage[]}
const names: Record<Route,string> = {cloudflare:"Cloudflare FLUX · free only",comfyui:"ComfyUI · self-hosted","gemini-image":"Gemini image · paid",off:"Disabled"}

export default function ImageRouting({invoke,configured}:{invoke:(body:Record<string,unknown>)=>Promise<unknown>,configured:string[]}) {
  const [status,setStatus]=useState<Status|null>(null)
  const [route,setRoute]=useState<Route>("cloudflare")
  const [cap,setCap]=useState(100)
  const [fallback,setFallback]=useState(false)
  const [paid,setPaid]=useState(false)
  const [busy,setBusy]=useState(false)
  const [message,setMessage]=useState("")
  const refresh=useCallback(async()=>{
    const result=await invoke({action:"admin-image-status"}) as Status
    setStatus(result);setRoute(result.route.provider);setCap(result.route.dailyLimit);setPaid(false);setFallback(Boolean(result.route.fallbackEnabled))
  },[invoke])
  useEffect(()=>{refresh().catch(e=>setMessage(e.message))},[refresh])
  async function save(event:FormEvent) {
    event.preventDefault();setBusy(true)
    try { await invoke({action:"admin-image-route",provider:route,limit:cap,confirmPaid:paid,freeFallback:route==="cloudflare" && fallback});await refresh();setMessage("Image routing updated.") }
    catch(e){setMessage(e instanceof Error?e.message:"Unable to save routing")}finally{setBusy(false)}
  }
  return <section><h2>Image routing</h2>
    {status && <p>Active route · {names[status.route.provider]} · {status.route.quotaExhausted?"Quota exhausted":!configured.includes(status.route.provider)?"Unavailable":status.route.attempts>=status.route.dailyLimit?"Daily cap reached":status.route.temporarilyUnavailable?"Temporarily unavailable":"Configured"}</p>}
    <form onSubmit={save}>
      <label>Image provider<select value={route} onChange={e=>{setRoute(e.target.value as Route);setPaid(false)}}>
        {(Object.keys(names) as Route[]).map(id=><option key={id} value={id} disabled={id!=="off" && !configured.includes(id)}>{names[id]}</option>)}
      </select></label>
      <label>Studio-wide requests per UTC day<input type="number" required min={1} max={10000} value={cap} onChange={e=>setCap(Number(e.target.value))}/></label>
      {route==="cloudflare" && <label><input type="checkbox" checked={fallback} disabled={!configured.includes("comfyui")} onChange={e=>setFallback(e.target.checked)}/>Use configured self-hosted ComfyUI when free inference is unavailable or exhausted</label>}
      {route==="gemini-image" && <label><input type="checkbox" checked={paid} required onChange={e=>setPaid(e.target.checked)}/>Authorize billable Gemini image generation for studio users</label>}
      <button disabled={busy || !status || (route!=="off" && !configured.includes(route))}>Apply routing</button>
    </form>
    {status?.usage.length ? <><h3>Today’s image usage</h3><ul>{status.usage.map(row=><li key={row.provider}>
      {names[row.provider as Route]} · {row.successes}/{row.attempts} completed · {row.failures} failed · {row.quota_exhaustions} quota responses · {row.estimated_usd===null?"Host cost unmeasured":"Estimated $"+Number(row.estimated_usd).toFixed(4)}{row.estimated_neurons>0?" · "+row.estimated_neurons+" neurons reserved":""}
    </li>)}</ul></>:null}
    <button type="button" disabled={busy} onClick={()=>refresh().catch(e=>setMessage(e.message))}>Refresh usage</button>
    <p role="status">{message}</p></section>
}
