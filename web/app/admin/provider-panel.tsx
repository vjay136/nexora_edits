"use client"

import {useCallback,useEffect,useState,type FormEvent} from "react"
import ImageRouting from "./image-routing"

type Provider = "gemini" | "cloudflare" | "replicate" | "comfyui" | "gemini-image"
type Entry = {provider_id:Provider,config:{account?:string,model?:string,enabled?:boolean,estimateUsd?:number,family?:string,checkpoint?:string,clipL?:string,t5?:string,vae?:string}}
const labels: Record<Provider,string> = {gemini:"Gemini reasoning",cloudflare:"Cloudflare FLUX free only",replicate:"Replicate video generation",comfyui:"Self-hosted ComfyUI","gemini-image":"Gemini paid image generation"}

export default function AdminProviderPanel({token}:{token:string}) {
  const [selected,select]=useState<Provider>("gemini")
  const [entries,setEntries]=useState<Entry[]>([])
  const [busy,setBusy]=useState(false)
  const [loaded,setLoaded]=useState(false)
  const [message,setMessage]=useState("")
  const [family,setFamily]=useState("sd")
  const selectedEntry=entries.find(e=>e.provider_id===selected)
  const invoke=useCallback(async (body:Record<string,unknown>)=>{
    const res=await fetch("/api/admin/providers",{method:"POST",cache:"no-store",headers:{
      Authorization:"Bearer "+token,"Content-Type":"application/json"},body:JSON.stringify(body)})
    const result=await res.json()
    if(!res.ok)throw Error(result.error || "Provider request failed")
    return result
  },[token])
  const refresh=useCallback(async()=>{ const result=await invoke({action:"admin-list"}); if(!Array.isArray(result.providers))throw Error("Provider status is unavailable"); setEntries(result.providers);setLoaded(true) },[invoke])
  useEffect(()=>{refresh().catch(e=>setMessage(e.message))},[refresh])
  async function submit(event:FormEvent<HTMLFormElement>){
    event.preventDefault()
    const form=event.currentTarget
    const data=new FormData(form)
    const credential=form.elements.namedItem("credential") as HTMLInputElement
    const key=credential.value.trim()
    credential.value=""
    setBusy(true)
    try {
      await invoke({action:"admin-save",provider:selected,key,account:data.get("account"),model:data.get("model"),
        enablePaidVideo:data.get("paid")==="on",estimateUsd:Number(data.get("estimate")),family,checkpoint:data.get("checkpoint"),clipL:data.get("clipL"),t5:data.get("t5"),vae:data.get("vae")})
      await refresh()
      setMessage("Credential verified and saved.")
    }catch(e){setMessage(e instanceof Error ? e.message:"Save failed")}finally{setBusy(false)}
  }
  async function remove(){
    if(!window.confirm("Remove this credential for all studio users?"))return
    setBusy(true)
    try{await invoke({action:"admin-remove",provider:selected});await refresh();setMessage("Credential removed.")}
    catch(e){setMessage(e instanceof Error?e.message:"Remove failed")}finally{setBusy(false)}
  }
  return <section><h2>Studio AI providers</h2>
    <label>Service <select value={selected} disabled={busy} onChange={e=>{select(e.target.value as Provider);setFamily(entries.find(entry=>entry.provider_id===e.target.value)?.config.family || "sd");setMessage("")}}>
      {Object.entries(labels).map(([id,label])=><option value={id} key={id}>{label}</option>)}</select></label>
    <p role="status">{loaded ? (selectedEntry ? "Credential configured" : "Credential required") : "Checking provider configuration…"}</p>
    {!loaded && message && <button type="button" onClick={()=>refresh().catch(e=>setMessage(e.message))}>Retry provider status</button>}
    <form key={selected+JSON.stringify(selectedEntry?.config)} onSubmit={submit} autoComplete="off">
      {selected==="gemini" && <label>Gemini model ID<input required name="model" defaultValue={selectedEntry?.config.model || "gemini-3.5-flash-lite"}/></label>}
      {selected==="gemini-image" && <><label>Image model<select name="model" defaultValue={selectedEntry?.config.model || "gemini-3.1-flash-lite-image"}>
        {["gemini-3.1-flash-lite-image","gemini-3.1-flash-image","gemini-2.5-flash-image","gemini-nano-banana-2.1"].map(id=><option key={id}>{id}</option>)}
      </select></label><label>Estimated USD per request<input type="number" step="0.000001" min="0.000001" max="100" name="estimate" required defaultValue={selectedEntry?.config.estimateUsd}/></label></>}
      {selected==="comfyui" && <><label>Workflow<select value={family} onChange={e=>setFamily(e.target.value)}><option value="sd">Stable Diffusion</option><option value="flux">FLUX.1 Schnell</option></select></label>
        <label>Checkpoint filename<input required name="checkpoint" defaultValue={selectedEntry?.config.checkpoint}/></label>
        {family==="flux" && <>{(["clipL","t5","vae"] as const).map(field=><label key={field}>{field} model filename<input name={field} required defaultValue={selectedEntry?.config[field]}/></label>)}</>}
        <p>Set COMFYUI_ORIGIN in the Edge deployment. Use the HTTPS reverse proxy bearer token below.</p></>}
      {selected==="cloudflare" && <label>Cloudflare account ID<input name="account" required pattern="[a-f0-9]{32}" defaultValue={selectedEntry?.config.account}/></label>}
      {selected==="cloudflare" && <p>Use a dedicated Workers Free account. The token needs Workers AI Read/Edit and Account Billing Read.</p>}
      <label>{selectedEntry?"Replacement API credential":"API credential"}<input type="password" required autoComplete="new-password" name="credential" minLength={20} maxLength={200}/></label>
      {selected==="replicate" && <label><input type="checkbox" name="paid" defaultChecked={selectedEntry?.config.enabled}/>Enable billable video jobs for studio users</label>}
      <div className="actions"><button disabled={busy || !loaded}>Verify and save</button>
      {selectedEntry && <button type="button" disabled={busy} onClick={remove}>Remove credential</button>}</div>
    </form><p role="status">{busy?"Contacting provider…":message}</p><ImageRouting invoke={invoke} configured={entries.map(entry=>entry.provider_id)}/></section>
}
